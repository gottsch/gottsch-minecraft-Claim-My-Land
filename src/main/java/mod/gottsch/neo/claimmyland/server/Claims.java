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

import com.google.gson.JsonElement;
import mod.gottsch.neo.claimmyland.ClaimMyLand;
import mod.gottsch.neo.claimmyland.core.claim.ClaimSettings;
import mod.gottsch.neo.claimmyland.core.claim.EstateStore;
import mod.gottsch.neo.claimmyland.core.claim.Holding;
import mod.gottsch.neo.claimmyland.core.config.Config;
import mod.gottsch.neo.claimmyland.core.registry.PlayerRegistry;
import mod.gottsch.neo.claimmyland.server.persist.WorldClaims;
import mod.gottsch.neo.claimmyland.server.service.EstateService;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The claims of the running server. They are opened when the Overworld loads, which is before any
 * chunk is, and closed when the server has stopped. Reading goes through {@link #store()}, and every
 * change through {@link #service()}.
 *
 * @author Mark Gottschling on 12/22/2026
 */
public final class Claims {

    /** Where backups and copies of old files are kept, below the world folder. */
    public static final String BACKUP_FOLDER = "data/claimmyland";

    private static volatile Claims open;

    private final MinecraftServer server;
    private final WorldClaims world;
    private final EstateService service;
    private final MinecraftRules rules;
    /** Players that no one could name. Asking again would ask Mojang again. */
    private final Set<UUID> nameless = new HashSet<>();

    private Claims(MinecraftServer server, WorldClaims world, MinecraftRules rules) {
        this.server = server;
        this.world = world;
        this.rules = rules;
        this.service = new EstateService(world.store(), rules, (before, after) -> {
            world.setDirty();
            ClaimSync.changed(server, before, after);
        });
    }

    public static void open(ServerLevel overworld) {
        MinecraftServer server = overworld.getServer();
        PlayerRegistry.clear();
        Path root = server.getWorldPath(LevelResource.ROOT);
        MinecraftRules rules = new MinecraftRules(server);
        WorldClaims world = WorldClaims.open(overworld.getDataStorage(), root.resolve("data"),
                root.resolve(BACKUP_FOLDER), rules.claimRules());
        open = new Claims(server, world, rules);
        ClaimMyLand.LOGGER.info("Claim My Land has {} estates in this world", world.store().all().size());
    }

    public static void close() {
        open = null;
        ClaimSync.clear();
    }

    /** False on a client, and before the Overworld has loaded. */
    public static boolean isOpen() {
        return open != null;
    }

    private static Claims get() {
        Claims claims = open;
        if (claims == null) {
            throw new IllegalStateException("no world is loaded");
        }
        return claims;
    }

    public static MinecraftServer server() {
        return get().server;
    }

    public static WorldClaims world() {
        return get().world;
    }

    public static EstateStore store() {
        return get().world.store();
    }

    public static EstateService service() {
        return get().service;
    }

    static ClaimSettings settings() {
        return get().rules.claimSettings();
    }

    /**
     * Replaces everything with what a backup holds. Reads all of it before changing anything.
     *
     * @return how many parcels there are now
     */
    public static int restore(JsonElement backup, String fileName) {
        Claims claims = get();
        claims.world.replace(WorldClaims.readBackup(backup, fileName, claims.rules.claimRules()));
        for (ServerPlayer player : claims.server.getPlayerList().getPlayers()) {
            ClaimSync.sendAll(player);
        }
        return claims.world.store().all().stream().mapToInt(estate -> estate.parcels().size()).sum();
    }

    // ------------------------------------------------------------------ looking things up

    public static String dimension(Level level) {
        return level.dimension().location().toString();
    }

    /** What a block belongs to. Inside a nation, that is the citizen or zone if there is one. */
    public static Optional<Holding> at(Level level, BlockPos pos) {
        return isOpen() ? store().find(dimension(level), pos.getX(), pos.getY(), pos.getZ()) : Optional.empty();
    }

    /** Dimensions in which nothing can be claimed, and nothing is protected. */
    public static boolean isExcluded(String dimension) {
        return Config.SERVER.dimensions.excludedDimensions.get().stream().anyMatch(dimension::equals);
    }

    /** Whether a player may use the ops commands, and is not stopped by protection. */
    public static boolean isOperator(Player player) {
        return player.hasPermissions(Config.SERVER.general.opsPermissionLevel.get())
                || Config.SERVER.general.opsList.get().contains(player.getUUID().toString());
    }

    /** A player who is online, or was in this world before. */
    public static Optional<UUID> knownPlayer(String name) {
        ServerPlayer online = get().server.getPlayerList().getPlayerByName(name);
        return online != null ? Optional.of(online.getUUID()) : PlayerRegistry.get(name);
    }

    /** The name of a player who is online, or was in this world before. */
    public static Optional<String> knownName(UUID playerId) {
        ServerPlayer online = get().server.getPlayerList().getPlayer(playerId);
        return online != null ? Optional.of(online.getScoreboardName()) : PlayerRegistry.get(playerId);
    }

    /** The name of a player who may be offline, or an empty string. */
    public static String playerName(UUID playerId) {
        if (playerId == null) {
            return "";
        }
        Claims claims = get();
        Optional<String> known = knownName(playerId);
        if (known.isEmpty() && !claims.nameless.contains(playerId)) {
            known = PlayerRegistry.getPlayerName(claims.server.overworld(), playerId);
            if (known.isEmpty()) {
                claims.nameless.add(playerId);
            }
        }
        return known.orElse("");
    }

    /** The name of the nation that a zone or citizen lies in, or null. */
    public static String nationName(Holding holding) {
        UUID nationId = holding.estate().nationId();
        return nationId == null ? null : store().get(nationId).map(nation -> nation.name()).orElse(null);
    }
}
