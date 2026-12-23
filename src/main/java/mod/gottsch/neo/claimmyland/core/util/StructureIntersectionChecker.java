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
package mod.gottsch.neo.claimmyland.core.util;

import it.unimi.dsi.fastutil.longs.LongSet;
import mod.gottsch.neo.claimmyland.core.claim.ColumnSet;
import mod.gottsch.neo.claimmyland.core.claim.Footprint;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.StructureTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.levelgen.structure.Structure;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Checks whether a proposed parcel overlaps any Minecraft structure
 * that other players need to complete the game (or that should remain shared).
 *
 * ── HOW MINECRAFT STRUCTURE DATA WORKS ────────────────────────────────────
 *
 * Structures in 1.20 are stored per-chunk once a chunk reaches STRUCTURE_STARTS
 * generation status. The StructureManager (accessed via ServerLevel) can answer:
 *
 *   hasAnyStructureAt(pos)                  – any structure at all here?
 *   getStructureWithPieceAt(pos, TagKey)    – any piece of a tagged structure category?
 *   getStructureAt(pos, Structure)          – is a specific structure's start here?
 *   getAllStructuresAt(pos)                 – map of all structure starts at pos
 *
 * "Piece" matters: a Stronghold start chunk radius can be ~20 blocks wide, but
 * the actual rooms and portal chamber are tracked as individual bounding-box
 * pieces. getStructureWithPieceAt checks pieces, giving precise footprints.
 *
 * ── HOW WE WALK THE REGION ────────────────────────────────────────────────
 *
 * We look at every chunk that the parcel's footprint has a column in. Structures
 * are indexed by chunk, so one look per chunk is enough, and the corners of a
 * round parcel do not count.
 *
 * @author Mark Gottschling on <date>
 */
public class StructureIntersectionChecker {

    // =========================================================================
    // ResourceKeys for structures that have no StructureTags constant
    // These IDs are stable across all 1.20.x releases
    // =========================================================================

    public static final ResourceKey<Structure> FORTRESS =
            resourceKey("fortress");
    public static final ResourceKey<Structure> END_CITY =
            resourceKey("end_city");
    public static final ResourceKey<Structure> BASTION_REMNANT =
            resourceKey("bastion_remnant");
    public static final ResourceKey<Structure> MONUMENT =
            resourceKey("monument");

    private static ResourceKey<Structure> resourceKey(String path) {
        return ResourceKey.create(Registries.STRUCTURE,
                ResourceLocation.withDefaultNamespace(path));
    }

    // =========================================================================
    // Built-in reference policies
    // These are retained as reference constants. The active policy used at
    // claim time is built from config via StructurePolicyFactory.
    // =========================================================================

    /**
     * HARD DENY — structures critical to game completion or globally unique.
     */
    public static final StructurePolicy HARD_DENY_POLICY = StructurePolicy.builder()
            .deny(StructureTags.EYE_OF_ENDER_LOCATED,  "Stronghold (End Portal)")
            .deny(FORTRESS,                              "Nether Fortress")
            .deny(BASTION_REMNANT,                       "Bastion Remnant")
            .deny(END_CITY,                              "End City")
            .build();

    /**
     * WARN — important shared structures. Claiming over them is allowed but
     * the player is informed and the event is logged for admins.
     */
    public static final StructurePolicy WARN_POLICY = StructurePolicy.builder()
            .warn(StructureTags.VILLAGE,                   "Village")
            .warn(StructureTags.ON_WOODLAND_EXPLORER_MAPS, "Woodland Mansion")
            .warn(StructureTags.ON_OCEAN_EXPLORER_MAPS,    "Ocean Monument")
            .build();

    /**
     * Opinionated default combining both. Use this if you don't want to
     * configure your own.
     */
    public static final StructurePolicy DEFAULT_POLICY = StructurePolicy.builder()
            .addAll(HARD_DENY_POLICY)
            .addAll(WARN_POLICY)
            .build();

    // private constructor — static utility class
    private StructureIntersectionChecker() {}

    // =========================================================================
    // Main API
    // =========================================================================

    /**
     * Checks every chunk that a parcel covers. A structure counts for the whole chunk it reaches into,
     * at any height.
     */
    public static CheckResult check(ServerLevel level, Footprint footprint, StructurePolicy policy) {
        List<String> denied = new ArrayList<>();
        List<String> warned = new ArrayList<>();
        for (long chunk : ColumnSet.of(footprint).chunks().keySet()) {
            // the height does not matter to getAllStructuresAt
            BlockPos sample = new BlockPos(ColumnSet.chunkX(chunk) << 4, 64, ColumnSet.chunkZ(chunk) << 4);
            Map<Structure, LongSet> structures = level.structureManager().getAllStructuresAt(sample);
            if (structures.isEmpty()) {
                continue;
            }
            addMatches(level, structures, policy.denyEntries, denied);
            addMatches(level, structures, policy.warnEntries, warned);
        }
        return new CheckResult(denied, warned);
    }

    private static void addMatches(ServerLevel level, Map<Structure, LongSet> structures,
                                   List<StructurePolicy.Entry> entries, List<String> found) {
        for (StructurePolicy.Entry entry : entries) {
            if (!found.contains(entry.displayName) && matches(structures, level, entry)) {
                found.add(entry.displayName);
            }
        }
    }

    // =========================================================================
    // Internal helpers
    // =========================================================================

    private static boolean matches(Map<Structure, LongSet> found, ServerLevel level, StructurePolicy.Entry entry) {
        Registry<Structure> registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        return found.keySet().stream().map(registry::wrapAsHolder)
                .anyMatch(structure -> entry.tagKey != null
                        ? structure.is(entry.tagKey) : structure.is(entry.resourceKey));
    }

    // =========================================================================
    // CheckResult
    // =========================================================================

    /**
     * The outcome of a structure intersection check.
     */
    public static class CheckResult {

        /** Names of deny-level structures found. Non-empty → claim must be rejected. */
        public final List<String> deniedBy;

        /** Names of warn-level structures found. Non-empty → inform player and log. */
        public final List<String> warnedBy;

        CheckResult(List<String> deniedBy, List<String> warnedBy) {
            this.deniedBy = List.copyOf(deniedBy);
            this.warnedBy = List.copyOf(warnedBy);
        }

        public boolean isDenied()    { return !deniedBy.isEmpty(); }
        public boolean hasWarnings() { return !warnedBy.isEmpty(); }
        public boolean isClean()     { return deniedBy.isEmpty() && warnedBy.isEmpty(); }
    }

    // =========================================================================
    // StructurePolicy
    // =========================================================================

    /**
     * Defines which structures to check at which severity level.
     * Construct with {@link StructurePolicy#builder()}.
     */
    public static class StructurePolicy {

        final List<Entry> denyEntries;
        final List<Entry> warnEntries;

        private StructurePolicy(List<Entry> deny, List<Entry> warn) {
            this.denyEntries = List.copyOf(deny);
            this.warnEntries = List.copyOf(warn);
        }

        public static Builder builder() { return new Builder(); }

        static class Entry {
            final TagKey<Structure>      tagKey;
            final ResourceKey<Structure> resourceKey;
            final String                 displayName;

            Entry(TagKey<Structure> tagKey, String displayName) {
                this.tagKey      = tagKey;
                this.resourceKey = null;
                this.displayName = displayName;
            }

            Entry(ResourceKey<Structure> resourceKey, String displayName) {
                this.tagKey      = null;
                this.resourceKey = resourceKey;
                this.displayName = displayName;
            }
        }

        public static class Builder {
            private final List<Entry> denyEntries = new ArrayList<>();
            private final List<Entry> warnEntries = new ArrayList<>();

            /** Deny claims overlapping any structure matched by this tag. */
            public Builder deny(TagKey<Structure> tag, String displayName) {
                denyEntries.add(new Entry(tag, displayName));
                return this;
            }

            /** Deny claims overlapping this specific structure (by registry key). */
            public Builder deny(ResourceKey<Structure> key, String displayName) {
                denyEntries.add(new Entry(key, displayName));
                return this;
            }

            /** Warn (but allow) claims overlapping any structure matched by this tag. */
            public Builder warn(TagKey<Structure> tag, String displayName) {
                warnEntries.add(new Entry(tag, displayName));
                return this;
            }

            /** Warn (but allow) claims overlapping this specific structure. */
            public Builder warn(ResourceKey<Structure> key, String displayName) {
                warnEntries.add(new Entry(key, displayName));
                return this;
            }

            /** Copy all entries from another policy (for composing policies). */
            public Builder addAll(StructurePolicy other) {
                denyEntries.addAll(other.denyEntries);
                warnEntries.addAll(other.warnEntries);
                return this;
            }

            public StructurePolicy build() {
                return new StructurePolicy(denyEntries, warnEntries);
            }
        }
    }
}