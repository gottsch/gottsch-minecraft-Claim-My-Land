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

import mod.gottsch.neo.claimmyland.client.render.FloorTiles.Tile;
import mod.gottsch.neo.claimmyland.core.claim.CircleFootprint;
import mod.gottsch.neo.claimmyland.core.claim.ColumnSet;
import mod.gottsch.neo.claimmyland.core.claim.RectFootprint;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author Mark Gottschling on 12/23/2026
 */
class FloorTilesTest {

    @Test
    void everyColumnIsCoveredOnce() {
        Random random = new Random(5);
        for (int round = 0; round < 200; round++) {
            ColumnSet.Builder builder = new ColumnSet.Builder();
            for (int i = 0; i < 3; i++) {
                int x = random.nextInt(80) - 40;
                int z = random.nextInt(80) - 40;
                int width = 1 + random.nextInt(50);
                builder.add(ColumnSet.of(random.nextBoolean() ? new CircleFootprint(x, z, width)
                        : new RectFootprint(x, z, width, 1 + random.nextInt(50))));
            }
            ColumnSet columns = builder.build();
            Set<Long> covered = new HashSet<>();
            for (Tile tile : FloorTiles.of(columns, 0, 0, 1000)) {
                assertTrue(tile.x2() - tile.x1() <= 16 && tile.z2() - tile.z1() <= 16, "" + tile);
                for (int z = tile.z1(); z < tile.z2(); z++) {
                    for (int x = tile.x1(); x < tile.x2(); x++) {
                        assertTrue(columns.contains(x, z), "too much at " + x + " " + z);
                        assertTrue(covered.add(((long) x << 32) + z), "twice at " + x + " " + z);
                    }
                }
            }
            assertEquals(columns.count(), covered.size());
        }
    }

    @Test
    void aFullChunkIsOneTile() {
        assertEquals(List.of(new Tile(-16, 16, 0, 32)),
                FloorTiles.of(ColumnSet.of(new RectFootprint(-16, 16, 16, 16)), 0, 0, 100));
        ColumnSet nation = ColumnSet.of(new RectFootprint(0, 0, 512, 512));
        assertEquals(1024, FloorTiles.of(nation, 256, 256, 1000).size());
        int close = FloorTiles.of(nation, 256, 256, 64).size();
        assertTrue(close >= 60 && close <= 80, "only what is in range, but " + close);
    }
}
