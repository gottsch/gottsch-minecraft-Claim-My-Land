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
package mod.gottsch.neo.claimmyland.server;

import mod.gottsch.neo.claimmyland.core.block.entity.BorderStoneBlockEntity;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.Holding;
import mod.gottsch.neo.claimmyland.core.claim.Parcel;
import mod.gottsch.neo.claimmyland.core.network.CacheSyncPacket;
import mod.gottsch.neo.claimmyland.core.network.RemoveParcelPacket;
import mod.gottsch.neo.claimmyland.core.network.ServerConfigSyncPacket;
import mod.gottsch.neo.claimmyland.core.network.SyncAllParcelsPacket;
import mod.gottsch.neo.claimmyland.core.network.SyncParcelPacket;
import mod.gottsch.neo.claimmyland.core.parcel.ParcelType;
import mod.gottsch.neo.claimmyland.core.registry.ActiveBorderStoneRegistry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Tells clients about the claims, with the packets that 2.x had. A client gets a box for every parcel,
 * whatever its real shape is. M3 replaces this together with the client's side of it.
 *
 * @author Mark Gottschling on 12/22/2026
 */
public final class ClaimSync {

    /** Where each player was standing when they were last told. */
    private static final Map<UUID, Holding> STANDING = new HashMap<>();

    private ClaimSync() {
    }

    static void clear() {
        STANDING.clear();
        ActiveBorderStoneRegistry.clear();
    }

    // ------------------------------------------------------------------ where a player stands

    /** Drives the HUD, and what the client itself refuses. Cheap enough for every tick. */
    public static void tick(ServerPlayer player) {
        Holding now = Protection.at(player.level(), player.blockPosition()).orElse(null);
        // estates are never edited in place, so a changed one is another object
        if (!Objects.equals(now, STANDING.get(player.getUUID()))) {
            STANDING.put(player.getUUID(), now);
            PacketDistributor.sendToPlayer(player, now == null ? CacheSyncPacket.wilderness()
                    : CacheSyncPacket.of(now, Claims.nationName(now), Claims.playerName(now.estate().ownerId())));
        }
    }

    /** The next tick tells the player again. */
    public static void forget(ServerPlayer player) {
        STANDING.remove(player.getUUID());
    }

    // ------------------------------------------------------------------ parcels

    static void changed(MinecraftServer server, Map<UUID, Estate> before, Map<UUID, Estate> after) {
        List<Holding> now = new ArrayList<>();
        Set<UUID> kept = new HashSet<>();
        for (Estate estate : after.values()) {
            for (Parcel parcel : estate.parcels()) {
                now.add(new Holding(estate, parcel));
                kept.add(parcel.id());
            }
            Estate old = before.get(estate.id());
            if (old != null && !old.name().equals(estate.name())) {
                // zones and citizens show the name of their nation
                Claims.store().tenants(estate.id()).forEach(tenant ->
                        tenant.parcels().forEach(parcel -> now.add(new Holding(tenant, parcel))));
            }
        }
        List<UUID> gone = before.values().stream().flatMap(estate -> estate.parcels().stream())
                .map(Parcel::id).filter(id -> !kept.contains(id)).toList();
        Map<UUID, BorderStoneBlockEntity> stones = activeStones();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            gone.forEach(id -> PacketDistributor.sendToPlayer(player, new RemoveParcelPacket(id)));
            now.forEach(holding -> PacketDistributor.sendToPlayer(player, packet(player, holding, stones)));
        }
    }

    /** Everything, for a player who joins or changes dimension. */
    public static void sendAll(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, ServerConfigSyncPacket.fromServerConfig());
        Map<UUID, BorderStoneBlockEntity> stones = activeStones();
        List<SyncParcelPacket> packets = Claims.store().all().stream()
                .flatMap(estate -> estate.parcels().stream().map(parcel -> new Holding(estate, parcel)))
                .map(holding -> packet(player, holding, stones)).toList();
        PacketDistributor.sendToPlayer(player, new SyncAllParcelsPacket(packets));
    }

    private static SyncParcelPacket packet(ServerPlayer player, Holding holding,
                                           Map<UUID, BorderStoneBlockEntity> stones) {
        BorderStoneBlockEntity stone = stones.get(holding.parcel().id());
        UUID placerId = stone == null ? null : stone.getPlacingPlayerId();
        boolean isVisible = stone != null
                && (player.getUUID().equals(holding.estate().ownerId()) || player.getUUID().equals(placerId));
        return packet(holding, isVisible ? stone : null, placerId);
    }

    /** @param stone the one that shows the border, or null if none does */
    private static SyncParcelPacket packet(Holding holding, BorderStoneBlockEntity stone, UUID placerId) {
        return SyncParcelPacket.of(holding, Claims.nationName(holding),
                Claims.playerName(holding.estate().ownerId()), stone != null,
                stone == null ? 0 : stone.getBlockPos().getY(), stone == null ? null : placerId);
    }

    // ------------------------------------------------------------------ borders

    private static Map<UUID, BorderStoneBlockEntity> activeStones() {
        Map<UUID, BorderStoneBlockEntity> stones = new HashMap<>();
        for (BorderStoneBlockEntity stone : List.copyOf(ActiveBorderStoneRegistry.getAll())) {
            if (stone.isRemoved() || stone.getLevel() == null || stone.getParcelId() == null) {
                ActiveBorderStoneRegistry.remove(stone);
            } else {
                stones.put(stone.getParcelId(), stone);
            }
        }
        return stones;
    }

    /** Shows the border of a parcel to everyone near the stone. */
    public static void showBorder(ServerLevel level, BorderStoneBlockEntity stone, Holding holding) {
        ActiveBorderStoneRegistry.add(stone);
        SyncParcelPacket packet = packet(holding, stone, stone.getPlacingPlayerId());
        PacketDistributor.sendToPlayersTrackingChunk(level, new ChunkPos(stone.getBlockPos()), packet);
    }

    /** Shows the border again when its chunk has loaded, but only to the owner and to who placed the stone. */
    public static void restoreBorder(ServerLevel level, BorderStoneBlockEntity stone, Holding holding) {
        ActiveBorderStoneRegistry.add(stone);
        SyncParcelPacket packet = packet(holding, stone, stone.getPlacingPlayerId());
        sendTo(level, holding.estate().ownerId(), packet);
        if (!Objects.equals(stone.getPlacingPlayerId(), holding.estate().ownerId())) {
            sendTo(level, stone.getPlacingPlayerId(), packet);
        }
    }

    /** Sends the border of every stone in a chunk to a player who comes near it. */
    public static void chunkWatched(ServerPlayer player, ChunkPos chunk) {
        for (BorderStoneBlockEntity stone : List.copyOf(ActiveBorderStoneRegistry.getInChunk(chunk))) {
            if (stone.getLevel() == player.level() && stone.getParcelId() != null) {
                Claims.store().parcel(stone.getParcelId()).ifPresent(holding ->
                        PacketDistributor.sendToPlayer(player, packet(holding, stone, stone.getPlacingPlayerId())));
            }
        }
    }

    /** The stone is gone, so its parcel's border or preview goes too. */
    public static void hideBorder(ServerLevel level, BorderStoneBlockEntity stone) {
        ActiveBorderStoneRegistry.remove(stone);
        if (stone.getParcelId() == null || !Claims.isOpen()) {
            return;
        }
        Optional<Holding> holding = Claims.store().parcel(stone.getParcelId());
        if (holding.isEmpty()) {
            PacketDistributor.sendToPlayersInDimension(level, new RemoveParcelPacket(stone.getParcelId()));
        } else if (!activeStones().containsKey(stone.getParcelId())) {
            PacketDistributor.sendToPlayersInDimension(level, packet(holding.get(), null, null));
        }
    }

    /** Shows land that is not claimed yet to the player who is about to claim it. */
    public static void showPreview(ServerLevel level, UUID playerId, UUID previewId, ParcelType type, Parcel land,
                                   int stoneY, boolean isConflict) {
        sendTo(level, playerId, SyncParcelPacket.forPreview(previewId, playerId, Claims.playerName(playerId), type,
                land, stoneY, isConflict));
    }

    private static void sendTo(ServerLevel level, UUID playerId, SyncParcelPacket packet) {
        ServerPlayer player = playerId == null ? null : level.getServer().getPlayerList().getPlayer(playerId);
        if (player != null) {
            PacketDistributor.sendToPlayer(player, packet);
        }
    }
}
