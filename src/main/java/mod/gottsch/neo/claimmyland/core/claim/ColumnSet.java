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

import java.util.HashMap;
import java.util.Map;

/**
 * Any set of block columns, filed by chunk. Never changes once made.
 *
 * @author Mark Gottschling on 12/21/2026
 */
public final class ColumnSet {

    public static final ColumnSet EMPTY = new ColumnSet(Map.of());

    // two halves of a long hash to x ^ z, which most chunks of a square share. An odd factor spreads them
    // out, and multiplying by its inverse gives the halves back.
    private static final long SPREAD = 0x9E3779B97F4A7C15L;
    private static final long GATHER = 0xF1DE83E19937733DL;

    private final Map<Long, ChunkMask> chunks;

    private ColumnSet(Map<Long, ChunkMask> chunks) {
        this.chunks = chunks;
    }

    public static ColumnSet of(Footprint footprint) {
        Builder builder = new Builder();
        Bounds bounds = footprint.bounds();
        for (int cz = bounds.minZ() >> 4; cz <= bounds.maxZ() >> 4; cz++) {
            for (int cx = bounds.minX() >> 4; cx <= bounds.maxX() >> 4; cx++) {
                builder.add(chunkKey(cx, cz), footprint.mask(cx, cz));
            }
        }
        return builder.build();
    }

    /** The columns two footprints share. */
    public static ColumnSet shared(Footprint a, Footprint b) {
        Bounds p = a.bounds();
        Bounds q = b.bounds();
        if (!p.intersects(q)) {
            return EMPTY;
        }
        Builder builder = new Builder();
        for (int cz = Math.max(p.minZ(), q.minZ()) >> 4; cz <= Math.min(p.maxZ(), q.maxZ()) >> 4; cz++) {
            for (int cx = Math.max(p.minX(), q.minX()) >> 4; cx <= Math.min(p.maxX(), q.maxX()) >> 4; cx++) {
                builder.add(chunkKey(cx, cz), a.mask(cx, cz).and(b.mask(cx, cz)));
            }
        }
        return builder.build();
    }

    public static long chunkKey(int chunkX, int chunkZ) {
        return (chunkX & 0xFFFFFFFFL | (long) chunkZ << 32) * SPREAD;
    }

    public static int chunkX(long key) {
        return (int) (key * GATHER);
    }

    public static int chunkZ(long key) {
        return (int) (key * GATHER >>> 32);
    }

    /** Chunk key to mask. Chunks without a column are left out. */
    public Map<Long, ChunkMask> chunks() {
        return chunks;
    }

    public boolean contains(int x, int z) {
        ChunkMask mask = chunks.get(chunkKey(x >> 4, z >> 4));
        return mask != null && mask.contains(x, z);
    }

    public ColumnSet minus(ColumnSet other) {
        Builder builder = new Builder();
        chunks.forEach((key, mask) ->
                builder.add(key, mask.minus(other.chunks.getOrDefault(key, ChunkMask.EMPTY))));
        return builder.build();
    }

    public boolean isEmpty() {
        return chunks.isEmpty();
    }

    public long count() {
        long count = 0;
        for (ChunkMask mask : chunks.values()) {
            count += mask.count();
        }
        return count;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof ColumnSet other && chunks.equals(other.chunks);
    }

    @Override
    public int hashCode() {
        return chunks.hashCode();
    }

    @Override
    public String toString() {
        return "ColumnSet{" + count() + " columns in " + chunks.size() + " chunks}";
    }

    /**
     * Collects masks. Adding to the same chunk twice combines them.
     *
     * @author Mark Gottschling on 12/21/2026
     */
    public static final class Builder {

        private final Map<Long, ChunkMask> chunks = new HashMap<>();

        public Builder add(long chunkKey, ChunkMask mask) {
            if (!mask.isEmpty()) {
                chunks.merge(chunkKey, mask, ChunkMask::or);
            }
            return this;
        }

        public Builder add(ColumnSet columns) {
            columns.chunks.forEach(this::add);
            return this;
        }

        public ColumnSet build() {
            return chunks.isEmpty() ? EMPTY : new ColumnSet(Map.copyOf(chunks));
        }
    }
}
