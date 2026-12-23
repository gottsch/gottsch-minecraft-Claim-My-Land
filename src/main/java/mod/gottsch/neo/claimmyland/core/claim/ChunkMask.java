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
 * Which of a chunk's 256 block columns are taken, one bit per column. Never changes once made.
 * Column (x, z) is bit {@code (z & 15) * 16 + (x & 15)}. Each long holds four rows.
 *
 * @author Mark Gottschling on 12/21/2026
 */
public final class ChunkMask {

    public static final ChunkMask EMPTY = new ChunkMask(0, 0, 0, 0);
    public static final ChunkMask FULL = new ChunkMask(-1, -1, -1, -1);

    private final long rows0;
    private final long rows4;
    private final long rows8;
    private final long rows12;

    private ChunkMask(long rows0, long rows4, long rows8, long rows12) {
        this.rows0 = rows0;
        this.rows4 = rows4;
        this.rows8 = rows8;
        this.rows12 = rows12;
    }

    /** Empty and full masks are shared, since most chunks of a large parcel are full. */
    public static ChunkMask of(long rows0, long rows4, long rows8, long rows12) {
        if ((rows0 | rows4 | rows8 | rows12) == 0) {
            return EMPTY;
        }
        if ((rows0 & rows4 & rows8 & rows12) == -1) {
            return FULL;
        }
        return new ChunkMask(rows0, rows4, rows8, rows12);
    }

    /** Takes block coordinates, or coordinates within the chunk. */
    public boolean contains(int x, int z) {
        int bit = (z & 15) << 4 | (x & 15);
        long word = switch (bit >> 6) {
            case 0 -> rows0;
            case 1 -> rows4;
            case 2 -> rows8;
            default -> rows12;
        };
        return (word >>> bit & 1) != 0;
    }

    public ChunkMask or(ChunkMask other) {
        return of(rows0 | other.rows0, rows4 | other.rows4, rows8 | other.rows8, rows12 | other.rows12);
    }

    public ChunkMask and(ChunkMask other) {
        return of(rows0 & other.rows0, rows4 & other.rows4, rows8 & other.rows8, rows12 & other.rows12);
    }

    /** The columns of this mask that the other one does not have. */
    public ChunkMask minus(ChunkMask other) {
        return of(rows0 & ~other.rows0, rows4 & ~other.rows4, rows8 & ~other.rows8, rows12 & ~other.rows12);
    }

    public boolean isEmpty() {
        return this == EMPTY;
    }

    public int count() {
        return Long.bitCount(rows0) + Long.bitCount(rows4) + Long.bitCount(rows8) + Long.bitCount(rows12);
    }

    @Override
    public boolean equals(Object o) {
        return this == o || o instanceof ChunkMask m
                && rows0 == m.rows0 && rows4 == m.rows4 && rows8 == m.rows8 && rows12 == m.rows12;
    }

    @Override
    public int hashCode() {
        return Long.hashCode(rows0 + 31 * (rows4 + 31 * (rows8 + 31 * rows12)));
    }

    /** Draws the mask, lowest Z first and lowest X on the left. */
    @Override
    public String toString() {
        StringBuilder grid = new StringBuilder();
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                grid.append(contains(x, z) ? '#' : '.');
            }
            grid.append('\n');
        }
        return grid.toString();
    }
}
