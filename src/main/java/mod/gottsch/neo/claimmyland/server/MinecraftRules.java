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

import mod.gottsch.neo.claimmyland.core.claim.AccessPolicy;
import mod.gottsch.neo.claimmyland.core.claim.ClaimRules;
import mod.gottsch.neo.claimmyland.core.claim.ClaimSettings;
import mod.gottsch.neo.claimmyland.core.claim.ClaimSettings.HeightRange;
import mod.gottsch.neo.claimmyland.core.claim.ClaimSettings.Limits;
import mod.gottsch.neo.claimmyland.core.claim.EstateType;
import mod.gottsch.neo.claimmyland.core.claim.Parcel;
import mod.gottsch.neo.claimmyland.core.config.Config;
import mod.gottsch.neo.claimmyland.core.registry.PlayerRegistry;
import mod.gottsch.neo.claimmyland.core.util.DimensionHelper;
import mod.gottsch.neo.claimmyland.core.util.StructureIntersectionChecker;
import mod.gottsch.neo.claimmyland.core.util.StructurePolicyFactory;
import mod.gottsch.neo.claimmyland.server.service.ServerRules;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The rules as this server's config and worlds set them.
 *
 * @author Mark Gottschling on 12/22/2026
 */
final class MinecraftRules implements ServerRules {

    private final MinecraftServer server;
    private final Map<String, HeightRange> buildLimits = new HashMap<>();

    MinecraftRules(MinecraftServer server) {
        this.server = server;
        // the levels themselves do not exist yet when the claims are opened
        server.registries().compositeAccess().registryOrThrow(Registries.LEVEL_STEM).entrySet().forEach(stem -> {
            DimensionType type = stem.getValue().type().value();
            buildLimits.put(stem.getKey().location().toString(),
                    new HeightRange(type.minY(), type.minY() + type.height() - 1));
        });
    }

    @Override
    public ClaimRules claimRules() {
        return new ClaimRules(claimSettings());
    }

    ClaimSettings claimSettings() {
        Config.General config = Config.SERVER.general;
        Map<EstateType, Limits> limits = new EnumMap<>(EstateType.class);
        for (EstateType type : EstateType.values()) {
            limits.put(type, new Limits(config.maxParcelSide.get(), config.maxParcelsPerEstate.get(),
                    type == EstateType.NATION ? orNoLimit(config.maxNationArea.get()) : Long.MAX_VALUE));
        }
        return new ClaimSettings(config.parcelBufferRadius.get(), config.nationParcelBufferRadius.get(),
                config.nationReserveRadius.get(), config.nationOutposts.get(), limits, buildLimits);
    }

    private static long orNoLimit(int setting) {
        return setting == 0 ? Long.MAX_VALUE : setting;
    }

    @Override
    public Ground ground(EstateType type, Parcel parcel) {
        if (Claims.isExcluded(parcel.dimension())) {
            return Ground.EXCLUDED_DIMENSION;
        }
        if (!Config.SERVER.structureProtection.enabled.get()) {
            return Ground.FREE;
        }
        ResourceKey<Level> key = DimensionHelper.dimensionKey(parcel.dimension());
        ServerLevel level = key == null ? null : server.getLevel(key);
        if (level == null) {
            return Ground.FREE;
        }
        StructureIntersectionChecker.CheckResult found = StructureIntersectionChecker.check(level, parcel.footprint(),
                StructurePolicyFactory.getPolicy());
        return found.isDenied() ? Ground.STRUCTURE : found.hasWarnings() ? Ground.WARNING : Ground.FREE;
    }

    @Override
    public AccessPolicy startingAccess(EstateType type) {
        return Config.SERVER.visitorAccess.startingFor(type);
    }

    @Override
    public int estatesPerPlayer() {
        return Config.SERVER.general.parcelsPerPlayer.get();
    }

    @Override
    public long areaPerPlayer() {
        return orNoLimit(Config.SERVER.general.maxAreaPerPlayer.get());
    }

    @Override
    public String newEstateName(UUID ownerId) {
        String prefix = playerName(ownerId) + "-estate-";
        String name;
        int number = 1;
        do {
            // players could have given the next name to another estate
            name = prefix + (ownerId == null ? number++ : PlayerRegistry.nextEstateNameIndex(ownerId));
        } while (isTaken(name));
        return name;
    }

    private static boolean isTaken(String name) {
        return Claims.store().all().stream().anyMatch(estate -> estate.name().equalsIgnoreCase(name));
    }

    @Override
    public String playerName(UUID playerId) {
        if (playerId == null) {
            return "park";
        }
        String name = Claims.playerName(playerId);
        return name.isEmpty() ? playerId.toString().substring(0, 8) : name;
    }
}
