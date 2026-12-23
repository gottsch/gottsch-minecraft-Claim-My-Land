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
package mod.gottsch.neo.claimmyland.core.claim;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Finds the parcels at a block. Holds nothing that cannot be rebuilt from the estates.
 *
 * @author Mark Gottschling on 12/21/2026
 */
final class ChunkIndex {

    /**
     * The part of a parcel that lies in one chunk.
     *
     * @author Mark Gottschling on 12/21/2026
     */
    record Entry(UUID estateId, EstateType type, Parcel parcel, ChunkMask mask) {
    }

    /** Deepest type first. The ID only keeps the order the same on every run. */
    private static final Comparator<Entry> ORDER = Comparator
            .comparingInt((Entry entry) -> -entry.type().depth())
            .thenComparing(entry -> entry.parcel().id());

    private static final Entry[] NONE = new Entry[0];

    private final Map<String, Map<Long, Entry[]>> dimensions = new HashMap<>();

    void add(UUID estateId, EstateType type, Parcel parcel) {
        Map<Long, Entry[]> chunks = dimensions.computeIfAbsent(parcel.dimension(), d -> new HashMap<>());
        ColumnSet.of(parcel.footprint()).chunks().forEach((key, mask) -> {
            Entry entry = new Entry(estateId, type, parcel, mask);
            chunks.merge(key, new Entry[] {entry}, (old, added) -> {
                Entry[] entries = Arrays.copyOf(old, old.length + 1);
                entries[old.length] = entry;
                Arrays.sort(entries, ORDER);
                return entries;
            });
        });
    }

    void remove(Parcel parcel) {
        Map<Long, Entry[]> chunks = dimensions.get(parcel.dimension());
        if (chunks == null) {
            return;
        }
        for (Long key : ColumnSet.of(parcel.footprint()).chunks().keySet()) {
            chunks.computeIfPresent(key, (k, old) -> {
                Entry[] left = Arrays.stream(old)
                        .filter(entry -> !entry.parcel().id().equals(parcel.id()))
                        .toArray(Entry[]::new);
                return left.length == 0 ? null : left;
            });
        }
        if (chunks.isEmpty()) {
            dimensions.remove(parcel.dimension());
        }
    }

    /** The deepest parcel at a block, or null in the wilderness. */
    Entry find(String dimension, int x, int y, int z) {
        for (Entry entry : inChunk(dimension, x >> 4, z >> 4)) {
            if (y >= entry.parcel.minY() && y <= entry.parcel.maxY() && entry.mask.contains(x, z)) {
                return entry;
            }
        }
        return null;
    }

    /** Every parcel at a block, deepest first. */
    List<Entry> findAll(String dimension, int x, int y, int z) {
        List<Entry> found = new ArrayList<>();
        for (Entry entry : inChunk(dimension, x >> 4, z >> 4)) {
            if (y >= entry.parcel.minY() && y <= entry.parcel.maxY() && entry.mask.contains(x, z)) {
                found.add(entry);
            }
        }
        return found;
    }

    boolean isClaimed(String dimension, int chunkX, int chunkZ) {
        return inChunk(dimension, chunkX, chunkZ).length > 0;
    }

    /** Every parcel in the chunks an area reaches into, each once. */
    Collection<Entry> inArea(String dimension, Bounds area) {
        Map<UUID, Entry> found = new HashMap<>();
        for (int cz = area.minZ() >> 4; cz <= area.maxZ() >> 4; cz++) {
            for (int cx = area.minX() >> 4; cx <= area.maxX() >> 4; cx++) {
                for (Entry entry : inChunk(dimension, cx, cz)) {
                    found.putIfAbsent(entry.parcel.id(), entry);
                }
            }
        }
        return found.values();
    }

    private Entry[] inChunk(String dimension, int chunkX, int chunkZ) {
        Map<Long, Entry[]> chunks = dimensions.get(dimension);
        return chunks == null ? NONE : chunks.getOrDefault(ColumnSet.chunkKey(chunkX, chunkZ), NONE);
    }

    /** What is different in the other index, in words. Empty if the two are the same. */
    List<String> compare(ChunkIndex other) {
        List<String> differences = new ArrayList<>();
        Set<String> names = new HashSet<>(dimensions.keySet());
        names.addAll(other.dimensions.keySet());
        for (String dimension : names) {
            Map<Long, Entry[]> mine = dimensions.getOrDefault(dimension, Map.of());
            Map<Long, Entry[]> theirs = other.dimensions.getOrDefault(dimension, Map.of());
            Set<Long> keys = new HashSet<>(mine.keySet());
            keys.addAll(theirs.keySet());
            for (Long key : keys) {
                if (!Arrays.equals(mine.get(key), theirs.get(key))) {
                    differences.add("chunk " + ColumnSet.chunkX(key) + ", " + ColumnSet.chunkZ(key)
                            + " in " + dimension + " is out of date");
                }
            }
        }
        return differences;
    }
}
