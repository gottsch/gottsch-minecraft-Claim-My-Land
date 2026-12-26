/*
 * This file is part of Claim My Land.
 * Copyright (c) 2026 Mark Gottschling (gottsch)
 *
 * Claim My Land is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Claim My Land is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with Claim My Land.  If not, see <http://www.gnu.org/licenses/lgpl>.
 *
 */
package mod.gottsch.neo.claimmyland.gametest;

import io.netty.buffer.Unpooled;
import mod.gottsch.neo.claimmyland.client.claim.ClientClaims;
import mod.gottsch.neo.claimmyland.client.claim.ClientPreview;
import mod.gottsch.neo.claimmyland.core.claim.BorderMark;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.Floor;
import mod.gottsch.neo.claimmyland.core.claim.Holding;
import mod.gottsch.neo.claimmyland.network.CelebrationPacket;
import mod.gottsch.neo.claimmyland.network.ClaimSettingsPacket;
import mod.gottsch.neo.claimmyland.network.EstateInfo;
import mod.gottsch.neo.claimmyland.network.EstateSnapshotPacket;
import mod.gottsch.neo.claimmyland.network.EstateUpdatePacket;
import mod.gottsch.neo.claimmyland.network.PreviewPacket;
import mod.gottsch.neo.claimmyland.server.ClaimSync;
import mod.gottsch.neo.claimmyland.server.Claims;
import mod.gottsch.neo.claimmyland.server.Protection;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.connection.ConnectionType;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * What the client of a player would know: it only learns what the server sends, after it went over the wire.
 *
 * @author Mark Gottschling on 12/23/2026
 */
final class Client {

    private final Stage stage;
    private final Stage.Actress player;
    ClientClaims claims = new ClientClaims();
    private int read;

    /** Joins the server. */
    Client(Stage stage, Stage.Actress player) {
        this.stage = stage;
        this.player = player;
        stage.joinServer(player);
        // an earlier test may have had a player of the same name
        ClaimSync.forget(player);
        ClaimSync.tick(player);
        catchUp();
    }

    /** Leaves, and joins again. Whatever the client knew is gone. */
    void rejoin() {
        ClaimSync.forget(player);
        claims = new ClientClaims();
        ClaimSync.tick(player);
        catchUp();
    }

    /** Takes in what was sent since the last time, and returns it. */
    List<CustomPacketPayload> catchUp() {
        List<CustomPacketPayload> news = List.copyOf(player.received.subList(read, player.received.size()));
        read = player.received.size();
        for (CustomPacketPayload packet : news) {
            switch (packet) {
                case ClaimSettingsPacket settings -> claims.accept(wire(ClaimSettingsPacket.STREAM_CODEC, settings));
                case EstateSnapshotPacket part -> claims.accept(wire(EstateSnapshotPacket.STREAM_CODEC, part));
                case EstateUpdatePacket update -> stage.check("the change fits: " + update,
                        claims.accept(wire(EstateUpdatePacket.STREAM_CODEC, update)));
                case PreviewPacket preview -> claims.accept(wire(PreviewPacket.STREAM_CODEC, preview));
                case CelebrationPacket celebration -> wire(CelebrationPacket.STREAM_CODEC, celebration);
                default -> { }
            }
        }
        return news;
    }

    /** Misses whatever was sent since the last time. */
    void miss() {
        read = player.received.size();
    }

    <T> T wire(StreamCodec<RegistryFriendlyByteBuf, T> codec, T packet) {
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), player.level().registryAccess(),
                ConnectionType.NEOFORGE);
        codec.encode(buf, packet);
        T arrived = codec.decode(buf);
        if (buf.isReadable()) {
            throw new AssertionError("some of the packet was not read: " + packet);
        }
        if (!arrived.equals(packet)) {
            throw new AssertionError("sent " + packet + " but got " + arrived);
        }
        return arrived;
    }

    /** Everything that is wrong with what this client knows by now. Empty is good. */
    List<String> mistakes() {
        catchUp();
        List<String> mistakes = new ArrayList<>(claims.verify());
        if (claims.isOutdated()) {
            mistakes.add("outdated");
        }
        String dimension = Claims.dimension(player.level());
        for (Estate estate : Claims.store().all()) {
            UUID me = player.getUUID();
            boolean isMine = me.equals(estate.ownerId());
            boolean isWanted = isMine || estate.parcels().stream().anyMatch(p -> p.dimension().equals(dimension))
                    || Claims.store().ownedBy(me).stream().anyMatch(own -> estate.id().equals(own.nationId()));
            EstateInfo known = claims.estate(estate.id()).orElse(null);
            if (isWanted != (known != null)) {
                mistakes.add((isWanted ? "does not know " : "should not know ") + estate);
                continue;
            }
            if (known == null) {
                continue;
            }
            List<String> floors = floors(estate.borderMarksFor(me));
            if (known.estate().revision() != estate.revision() || !known.estate().parcels().equals(estate.parcels())
                    || !known.estate().name().equals(estate.name()) || known.estate().type() != estate.type()
                    || !Objects.equals(known.estate().ownerId(), estate.ownerId())
                    || !Objects.equals(known.estate().nationId(), estate.nationId())
                    || known.estate().relinquished() != estate.relinquished()
                    || known.estate().access().nationAccess() != estate.access().nationAccess()
                    || !known.ownerName().equals(Claims.playerName(estate.ownerId()))
                    || known.mayBuild() != Protection.mayBuild(estate, me) || !floors(known.estate().borderMarks()).equals(floors)) {
                mistakes.add("knows " + known + " but it is " + estate);
            }
            if (!known.estate().access().players().isEmpty()) {
                mistakes.add("knows the friends of " + estate);
            }
            if (estate.nationId() != null && claims.nationName(known.estate()).isEmpty()) {
                mistakes.add("does not know the nation of " + estate);
            }
        }
        long extra = claims.estates().stream().filter(info -> Claims.store().get(info.estate().id()).isEmpty()).count();
        if (extra > 0) {
            mistakes.add("knows " + extra + " estates that are gone");
        }
        return mistakes;
    }

    void agrees(String when) {
        List<String> mistakes = mistakes();
        stage.check(player.getGameProfile().getName() + " knows everything " + when + ": " + mistakes,
                mistakes.isEmpty());
    }

    /** What the HUD would show at a block, such as "CITIZEN carol", or "none". */
    String at(int x, int y, int z) {
        catchUp();
        return claims.find(Claims.dimension(player.level()), x, y, z).map(Holding::estate)
                .map(estate -> estate.type() + " " + claims.estate(estate.id()).orElseThrow().ownerName()).orElse("none");
    }

    /** Whether client and server say the same about breaking a block. */
    boolean agreesOnBreaking(BlockPos pos) {
        catchUp();
        return claims.isBreakRefused(Claims.dimension(player.level()), pos.getX(), pos.getY(), pos.getZ())
                != Protection.allows(Protection.Action.BREAK, player, player.level(), pos);
    }

    private static List<String> floors(List<BorderMark> marks) {
        return marks.stream().map(mark -> mark.parcelId() + " at " + mark.y()).toList();
    }

    /** The heights at which the border of an estate is shown on the ground. */
    List<Integer> floors(Estate estate) {
        catchUp();
        return claims.estate(estate.id()).map(EstateInfo::estate).map(known -> Floor.of(known.parcels(),
                known.borderMarks()).stream().map(Floor::y).toList()).orElse(List.of());
    }

    boolean showsBorder(Estate estate) {
        catchUp();
        return claims.estate(estate.id()).map(EstateInfo::showsBorder).orElse(false);
    }

    /** The only preview, such as "PERSONAL free" or "ZONE refused". */
    String preview() {
        catchUp();
        List<ClientPreview> previews = claims.previews();
        return previews.isEmpty() ? "none" : previews.size() > 1 ? previews.size() + " previews"
                : previews.get(0).type() + (previews.get(0).isRefused() ? " refused" : " free");
    }
}
