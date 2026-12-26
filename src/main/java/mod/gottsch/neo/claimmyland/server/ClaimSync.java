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
import mod.gottsch.neo.claimmyland.core.claim.EstateType;
import mod.gottsch.neo.claimmyland.core.claim.Parcel;
import mod.gottsch.neo.claimmyland.core.config.Config;
import mod.gottsch.neo.claimmyland.network.CelebrationPacket;
import mod.gottsch.neo.claimmyland.network.ClaimSettingsPacket;
import mod.gottsch.neo.claimmyland.network.EstateInfo;
import mod.gottsch.neo.claimmyland.network.EstateSnapshotPacket;
import mod.gottsch.neo.claimmyland.network.EstateUpdatePacket;
import mod.gottsch.neo.claimmyland.network.PreviewPacket;
import mod.gottsch.neo.claimmyland.network.PreviewPacket.Preview;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Tells clients what they need to draw borders, the HUD and the map with, and to judge a claim before it is
 * made. Every client knows all estates in its dimension, all of its player's estates anywhere, and the
 * nations that those belong to. Loaded chunks have nothing to do with it.
 *
 * @author Mark Gottschling on 12/22/2026
 */
public final class ClaimSync {

    /** Far below the limit of a packet, whatever the parcels look like. */
    private static final int PARCELS_PER_PACKET = 256;
    /** In ticks. How often the settings are compared, which only costs something when one has changed. */
    private static final int SETTINGS_INTERVAL = 20;
    /** In ticks. A client that asks for everything more often than this is not answered. */
    private static final int REQUEST_INTERVAL = 100;

    /**
     * What a client was told last.
     *
     * @author Mark Gottschling on 12/23/2026
     */
    private static final class Known {
        private final String dimension;
        private final Map<UUID, Integer> revisions = new HashMap<>();
        private ClaimSettingsPacket settings;
        private long sentAt;

        private Known(String dimension) {
            this.dimension = dimension;
        }
    }

    private static final Map<UUID, Known> KNOWN = new HashMap<>();

    private ClaimSync() {
    }

    static void clear() {
        KNOWN.clear();
    }

    /** Sends everything to a player who has joined or is in another dimension than before. */
    public static void tick(ServerPlayer player) {
        Known known = KNOWN.get(player.getUUID());
        if (known == null || !known.dimension.equals(Claims.dimension(player.level()))) {
            sendAll(player);
        } else if (player.tickCount % SETTINGS_INTERVAL == 0) {
            sendSettings(player, known);
        }
    }

    public static void forget(ServerPlayer player) {
        KNOWN.remove(player.getUUID());
    }

    // ------------------------------------------------------------------ settings

    private static void sendSettings(ServerPlayer player, Known known) {
        ClaimSettingsPacket settings = new ClaimSettingsPacket(Claims.settings(),
                new HashSet<>(Config.SERVER.dimensions.excludedDimensions.get()),
                Config.SERVER.general.enableParcelEntryTitle.get(),
                Claims.isOperator(player) || !Protection.Action.BREAK.isProtectedAgainst());
        if (!settings.equals(known.settings)) {
            known.settings = settings;
            PacketDistributor.sendToPlayer(player, settings);
        }
    }

    // ------------------------------------------------------------------ estates

    public static void sendAll(ServerPlayer player) {
        Known known = new Known(Claims.dimension(player.level()));
        known.sentAt = player.server.getTickCount();
        KNOWN.put(player.getUUID(), known);
        sendSettings(player, known);

        List<List<EstateInfo>> parts = new ArrayList<>(List.of(new ArrayList<>()));
        int parcels = 0;
        for (Estate estate : Claims.store().all()) {
            if (!isInView(player, known, estate)) {
                continue;
            }
            if (parcels > 0 && parcels + estate.parcels().size() > PARCELS_PER_PACKET) {
                parts.add(new ArrayList<>());
                parcels = 0;
            }
            parcels += estate.parcels().size();
            parts.get(parts.size() - 1).add(info(player, estate));
            known.revisions.put(estate.id(), estate.revision());
        }
        for (int i = 0; i < parts.size(); i++) {
            PacketDistributor.sendToPlayer(player,
                    new EstateSnapshotPacket(i == 0, i == parts.size() - 1, List.copyOf(parts.get(i))));
        }
    }

    /** A client has noticed that something does not fit. */
    public static void snapshotRequested(ServerPlayer player) {
        Known known = KNOWN.get(player.getUUID());
        if (known != null && player.server.getTickCount() - known.sentAt >= REQUEST_INTERVAL) {
            sendAll(player);
        }
    }

    static void changed(MinecraftServer server, Map<UUID, Estate> before, Map<UUID, Estate> after) {
        Set<UUID> changed = new HashSet<>(before.keySet());
        changed.addAll(after.keySet());
        // a player who gets a zone or citizen, or loses one, may need its nation or no longer need it
        for (Map<UUID, Estate> estates : List.of(before, after)) {
            estates.values().stream().filter(estate -> estate.nationId() != null)
                    .forEach(estate -> changed.add(estate.nationId()));
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Known known = KNOWN.get(player.getUUID());
            if (known != null) {
                sendChanges(player, known, changed);
            }
        }
    }

    private static void sendChanges(ServerPlayer player, Known known, Set<UUID> changed) {
        List<EstateInfo> put = new ArrayList<>();
        List<UUID> remove = new ArrayList<>();
        for (UUID id : changed) {
            Estate estate = Claims.store().get(id).orElse(null);
            Integer revision = known.revisions.get(id);
            if (estate != null && isInView(player, known, estate)) {
                if (revision == null || revision != estate.revision()) {
                    put.add(info(player, estate));
                    known.revisions.put(id, estate.revision());
                }
            } else if (revision != null) {
                remove.add(id);
                known.revisions.remove(id);
            }
        }
        if (!put.isEmpty() || !remove.isEmpty()) {
            PacketDistributor.sendToPlayer(player, new EstateUpdatePacket(List.copyOf(put), List.copyOf(remove)));
        }
    }

    private static boolean isInView(ServerPlayer player, Known known, Estate estate) {
        return estate.parcels().stream().anyMatch(parcel -> parcel.dimension().equals(known.dimension))
                || player.getUUID().equals(estate.ownerId())
                || estate.type() == EstateType.NATION && Claims.store().tenants(estate.id()).stream()
                        .anyMatch(tenant -> player.getUUID().equals(tenant.ownerId()));
    }

    private static EstateInfo info(ServerPlayer player, Estate estate) {
        return EstateInfo.of(estate, player.getUUID(), Claims.playerName(estate.ownerId()),
                Protection.mayBuild(estate, player.getUUID()));
    }

    // ------------------------------------------------------------------ claiming

    /** Shows land to the player who is about to claim it. Null takes the preview away again. */
    public static void showPreview(ServerPlayer player, UUID previewId, Preview preview) {
        PacketDistributor.sendToPlayer(player, new PreviewPacket(previewId, preview));
    }

    /** Shows a player what their stones in a chunk would claim, now that the client has the chunk. */
    public static void chunkWatched(ServerPlayer player, LevelChunk chunk) {
        for (BlockEntity blockEntity : List.copyOf(chunk.getBlockEntities().values())) {
            if (blockEntity instanceof BorderStoneBlockEntity stone && player.getUUID().equals(stone.getViewerId())) {
                stone.showPreviewTo(player, false);
            }
        }
    }

    public static void celebrate(ServerPlayer player, Parcel parcel, BlockPos stone) {
        PacketDistributor.sendToPlayer(player, new CelebrationPacket(parcel, stone));
    }
}
