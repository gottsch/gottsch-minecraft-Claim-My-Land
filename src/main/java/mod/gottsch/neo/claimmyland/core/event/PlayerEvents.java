/*
 * This file is part of  Claim My Land.
 * Copyright (c) 2024 Mark Gottschling (gottsch)
 *
 * All rights reserved.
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
 */
package mod.gottsch.neo.claimmyland.core.event;

import mod.gottsch.neo.claimmyland.ClaimMyLand;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.EstateFlag;
import mod.gottsch.neo.claimmyland.core.registry.PlayerRegistry;
import mod.gottsch.neo.claimmyland.server.ClaimSync;
import mod.gottsch.neo.claimmyland.server.Claims;
import mod.gottsch.neo.claimmyland.server.Protection;
import mod.gottsch.neo.claimmyland.server.service.Actor;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * @author Mark Gottschling Sep 25, 2024
 */
@EventBusSubscriber(modid = ClaimMyLand.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public class PlayerEvents {

    /** In ticks. Everything is sent again every five minutes, in case a client missed something. */
    private static final int RESYNC_INTERVAL = 6000;

    // ------------------------------------------------------------------ telling the client

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            // the client is not ready for this in the tick in which it joins
            player.getServer().tell(new TickTask(player.getServer().getTickCount() + 1, () -> ClaimSync.sendAll(player)));
            applyAutoWhitelist(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ClaimSync.forget(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            // the client forgets where it stood
            ClaimSync.forget(player);
            ClaimSync.sendAll(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ClaimSync.tick(player);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % RESYNC_INTERVAL == 0) {
            event.getServer().getPlayerList().getPlayers().forEach(ClaimSync::sendAll);
        }
    }

    @SubscribeEvent
    public static void onChunkWatch(ChunkWatchEvent.Watch event) {
        ClaimSync.chunkWatched(event.getPlayer(), event.getPos());
    }

    // ------------------------------------------------------------------ who is who

    @SubscribeEvent
    public static void onEntityJoinWorld(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof Player player) {
            PlayerRegistry.update(player.getUUID(), player.getScoreboardName());
        }
    }

    /** Whoever logs in becomes a friend of the estates that want everyone as a friend. */
    private static void applyAutoWhitelist(ServerPlayer player) {
        UUID playerId = player.getUUID();
        List<Estate> welcoming = Claims.store().all().stream()
                .filter(estate -> estate.access().flag(EstateFlag.AUTO_WHITELIST).orElse(false)
                        && estate.ownerId() != null && !Protection.mayBuild(estate, playerId))
                .toList();
        for (Estate estate : welcoming) {
            Claims.service().editAccess(Actor.player(estate.ownerId()), estate.id(), access -> {
                Set<UUID> friends = new HashSet<>(access.players());
                friends.add(playerId);
                return access.withPlayers(friends);
            });
        }
    }

    // ------------------------------------------------------------------ mobs

    /** On claimed land, neither mobs nor other players can hurt a player. */
    @SubscribeEvent
    public static void onPlayerHurt(LivingIncomingDamageEvent event) {
        Entity attacker = event.getSource().getEntity();
        if (event.getEntity() instanceof ServerPlayer player && (attacker instanceof Mob || attacker instanceof Player)
                && Protection.at(player.level(), player.blockPosition()).isPresent()) {
            event.setCanceled(true);
        }
    }

    /**
     * Nothing spawns on claimed land unless it is on a whitelist of the estate, or comes out of an egg.
     * Whoever uses an egg where they may not has been stopped before this.
     */
    @SubscribeEvent
    public static void onSpawnEntity(MobSpawnEvent.PositionCheck event) {
        if (event.getLevel() instanceof ServerLevel level && event.getSpawnType() != MobSpawnType.SPAWN_EGG
                && !Protection.allowsSpawn(event.getEntity().getType(), level, event.getEntity().blockPosition())) {
            event.setResult(MobSpawnEvent.PositionCheck.Result.FAIL);
        }
    }
}
