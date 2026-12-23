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

/**
 * A parcel's outline seen from above, exact to the block and never tied to chunk borders.
 * <p>
 * A footprint is described row by row, a row being all columns with the same Z. Each row is one
 * unbroken run, and rows next to each other touch, so a footprint is always a single piece.
 * Anything else, such as an L, is two parcels in one estate.
 *
 * @author Mark Gottschling on 12/21/2026
 */
public interface Footprint {

    Bounds bounds();

    /** The lowest X in a row. */
    int rowStart(int z);

    /** The highest X in a row. Lower than {@link #rowStart} if the row has no columns. */
    int rowEnd(int z);

    /**
     * Every column within reach in X and Z. All shapes must grow this same square way. If a circle
     * grew into a larger circle, whether it fits beside a rectangle would depend on which came first.
     */
    Footprint inflate(int blocks);

    /** In columns. */
    default long area() {
        long area = 0;
        Bounds bounds = bounds();
        for (int z = bounds.minZ(); z <= bounds.maxZ(); z++) {
            area += Math.max(0, rowEnd(z) - rowStart(z) + 1);
        }
        return area;
    }

    default boolean contains(int x, int z) {
        return x >= rowStart(z) && x <= rowEnd(z);
    }

    default ChunkMask mask(int chunkX, int chunkZ) {
        long[] words = new long[4];
        int left = chunkX << 4;
        int top = chunkZ << 4;
        for (int row = 0; row < 16; row++) {
            int start = Math.max(rowStart(top + row) - left, 0);
            int end = Math.min(rowEnd(top + row) - left, 15);
            if (start <= end) {
                long run = (1L << end - start + 1) - 1 << start;
                words[row >> 2] |= run << ((row & 3) << 4);
            }
        }
        return ChunkMask.of(words[0], words[1], words[2], words[3]);
    }

    default boolean overlaps(Footprint other) {
        Bounds a = bounds();
        Bounds b = other.bounds();
        if (!a.intersects(b)) {
            return false;
        }
        for (int z = Math.max(a.minZ(), b.minZ()); z <= Math.min(a.maxZ(), b.maxZ()); z++) {
            if (Math.max(rowStart(z), other.rowStart(z)) <= Math.min(rowEnd(z), other.rowEnd(z))) {
                return true;
            }
        }
        return false;
    }

    /** True if the two share a column or an edge. Meeting at a corner is not enough. */
    default boolean touches(Footprint other) {
        Bounds a = bounds();
        Bounds b = other.bounds();
        if (!a.grow(1).intersects(b)) {
            return false;
        }
        for (int z = a.minZ(); z <= a.maxZ(); z++) {
            int start = rowStart(z);
            int end = rowEnd(z);
            if (start > end) {
                continue;
            }
            for (int near = Math.max(z - 1, b.minZ()); near <= Math.min(z + 1, b.maxZ()); near++) {
                int reach = near == z ? 1 : 0;
                int otherStart = other.rowStart(near);
                int otherEnd = other.rowEnd(near);
                if (otherStart <= otherEnd
                        && Math.max(start, otherStart) <= Math.min(end, otherEnd) + reach) {
                    return true;
                }
            }
        }
        return false;
    }

    /** True if every column of this footprint is also in the other one. */
    default boolean isWithin(Footprint other) {
        Bounds bounds = bounds();
        for (int z = bounds.minZ(); z <= bounds.maxZ(); z++) {
            if (rowStart(z) <= rowEnd(z)
                    && (rowStart(z) < other.rowStart(z) || rowEnd(z) > other.rowEnd(z))) {
                return false;
            }
        }
        return true;
    }
}
