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
package mod.gottsch.neo.claimmyland.client.render;

import mod.gottsch.neo.claimmyland.core.claim.ChunkMask;
import mod.gottsch.neo.claimmyland.core.claim.ColumnSet;

import java.util.ArrayList;
import java.util.List;

/**
 * Covers a set of columns with as few rectangles as is easy. None is wider than a chunk, so that a large floor
 * can fade out towards the distance. Walls are covered in the same way, with the height in place of Z.
 *
 * @author Mark Gottschling on 12/23/2026
 */
public final class FloorTiles {

    /**
     * From one corner of a block to another.
     *
     * @author Mark Gottschling on 12/23/2026
     */
    public record Tile(int x1, int z1, int x2, int z2) {
    }

    private FloorTiles() {
    }

    /** Leaves out the chunks that are completely out of range. */
    public static List<Tile> of(ColumnSet columns, double x, double z, double range) {
        List<Tile> tiles = new ArrayList<>();
        columns.chunks().forEach((key, mask) -> {
            int minX = ColumnSet.chunkX(key) << 4;
            int minZ = ColumnSet.chunkZ(key) << 4;
            double awayX = Math.max(0, Math.max(minX - x, x - minX - 16));
            double awayZ = Math.max(0, Math.max(minZ - z, z - minZ - 16));
            if (awayX * awayX + awayZ * awayZ < range * range) {
                addTiles(tiles, minX, minZ, mask);
            }
        });
        return tiles;
    }

    /** Stretches of a row that are the same in the next rows become one tile. */
    private static void addTiles(List<Tile> tiles, int minX, int minZ, ChunkMask mask) {
        int[] rows = new int[16];
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                rows[z] |= mask.contains(x, z) ? 1 << x : 0;
            }
        }
        for (int z = 0; z < 16; z++) {
            while (rows[z] != 0) {
                int start = Integer.numberOfTrailingZeros(rows[z]);
                int end = start + Integer.numberOfTrailingZeros(~(rows[z] >> start));
                int stretch = (1 << end) - (1 << start);
                int last = z;
                while (last < 16 && (rows[last] & stretch) == stretch) {
                    rows[last++] &= ~stretch;
                }
                tiles.add(new Tile(minX + start, minZ + z, minX + end, minZ + last));
            }
        }
    }
}
