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

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Shapes and bit masks, compared column by column with the plain definition.
 *
 * @author Mark Gottschling on 12/21/2026
 */
class FootprintTest {

    record Column(int x, int z) {
    }

    /** The definition from the design plan, without any shortcut. */
    static boolean isIn(Footprint shape, int x, int z) {
        if (shape instanceof RectFootprint r) {
            return x >= r.minX() && x < r.minX() + r.width() && z >= r.minZ() && z < r.minZ() + r.length();
        }
        CircleFootprint c = (CircleFootprint) shape;
        long dx = 2L * (x - c.minX()) + 1 - c.width();
        long dz = 2L * (z - c.minZ()) + 1 - c.width();
        return dx * dx + dz * dz <= (long) c.width() * c.width();
    }

    static Set<Column> columns(Footprint shape) {
        Set<Column> columns = new HashSet<>();
        Bounds b = shape.bounds();
        for (int z = b.minZ() - 2; z <= b.maxZ() + 2; z++) {
            for (int x = b.minX() - 2; x <= b.maxX() + 2; x++) {
                if (isIn(shape, x, z)) {
                    columns.add(new Column(x, z));
                }
            }
        }
        return columns;
    }

    static Footprint randomShape(Random random, int reach, int size) {
        int x = random.nextInt(2 * reach) - reach;
        int z = random.nextInt(2 * reach) - reach;
        return random.nextInt(3) == 0
                ? new CircleFootprint(x, z, 1 + random.nextInt(size))
                : new RectFootprint(x, z, 1 + random.nextInt(size), 1 + random.nextInt(size));
    }

    @Test
    void circlesOfEveryWidthMatchTheDefinition() {
        for (int width = 1; width <= 130; width++) {
            Footprint circle = new CircleFootprint(-37, 21, width);
            Set<Column> expected = columns(circle);
            assertEquals(expected.size(), circle.area(), "area of width " + width);
            assertEquals(expected.size(), ColumnSet.of(circle).count(), "mask of width " + width);
            for (int z = 19; z < 23 + width; z++) {
                for (int x = -39; x < -35 + width; x++) {
                    assertEquals(expected.contains(new Column(x, z)), circle.contains(x, z));
                }
            }
        }
    }

    @Test
    void circlesReachTheirFullWidthAndAreSymmetrical() {
        for (int width = 1; width <= 600; width++) {
            Footprint circle = new CircleFootprint(0, 0, width);
            assertEquals(0, circle.rowStart((width - 1) / 2));
            assertEquals(width - 1, circle.rowEnd((width - 1) / 2));
            for (int z = 0; z < width; z++) {
                assertEquals(width - 1, circle.rowStart(z) + circle.rowEnd(z), "left and right");
                assertEquals(circle.rowStart(z), circle.rowStart(width - 1 - z), "front and back");
            }
        }
    }

    @Test
    void aHugeCircleIsStillExact() {
        int width = 40_000_001;
        CircleFootprint circle = new CircleFootprint(-20_000_000, -20_000_000, width);
        for (int z : new int[] {-20_000_000, -19_999_999, -12_345_678, 0, 7, 19_999_999, 20_000_000}) {
            assertTrue(isIn(circle, circle.rowStart(z), z));
            assertFalse(isIn(circle, circle.rowStart(z) - 1, z));
            assertTrue(isIn(circle, circle.rowEnd(z), z));
            assertFalse(isIn(circle, circle.rowEnd(z) + 1, z));
        }
    }

    @Test
    void masksMatchTheShapeInEveryChunk() {
        Random random = new Random(1);
        for (int i = 0; i < 400; i++) {
            Footprint shape = randomShape(random, 40, 50);
            ColumnSet set = ColumnSet.of(shape);
            for (int z = -60; z < 100; z++) {
                for (int x = -60; x < 100; x++) {
                    assertEquals(isIn(shape, x, z), set.contains(x, z), shape + " at " + x + ", " + z);
                }
            }
        }
    }

    @Test
    void everyShapeGrowsByASquare() {
        Random random = new Random(2);
        for (int i = 0; i < 300; i++) {
            Footprint shape = randomShape(random, 20, 18);
            int reach = random.nextInt(7);
            Set<Column> expected = new HashSet<>();
            for (Column c : columns(shape)) {
                for (int dz = -reach; dz <= reach; dz++) {
                    for (int dx = -reach; dx <= reach; dx++) {
                        expected.add(new Column(c.x() + dx, c.z() + dz));
                    }
                }
            }
            Footprint grown = shape.inflate(reach);
            assertEquals(expected.size(), grown.area(), shape + " grown by " + reach);
            assertTrue(expected.stream().allMatch(c -> grown.contains(c.x(), c.z())));
            assertEquals(expected.size(), ColumnSet.of(grown).count());
            // growing twice is growing once by the sum
            assertEquals(ColumnSet.of(shape.inflate(reach + 2)), ColumnSet.of(grown.inflate(2)));
        }
    }

    @Test
    void overlapTouchAndWithinMatchTheColumns() {
        Random random = new Random(3);
        int touching = 0;
        int within = 0;
        for (int i = 0; i < 30_000; i++) {
            Footprint a = randomShape(random, 9, 12);
            Footprint b = randomShape(random, 9, 12);
            Set<Column> p = columns(a);
            Set<Column> q = columns(b);
            boolean overlaps = p.stream().anyMatch(q::contains);
            boolean touches = overlaps || p.stream().anyMatch(c -> q.contains(new Column(c.x() + 1, c.z()))
                    || q.contains(new Column(c.x() - 1, c.z())) || q.contains(new Column(c.x(), c.z() + 1))
                    || q.contains(new Column(c.x(), c.z() - 1)));
            assertEquals(overlaps, a.overlaps(b), a + " and " + b);
            assertEquals(touches, a.touches(b), a + " and " + b);
            assertEquals(q.containsAll(p), a.isWithin(b), a + " in " + b);
            assertEquals(p.stream().filter(q::contains).count(), ColumnSet.shared(a, b).count());
            touching += touches && !overlaps ? 1 : 0;
            within += a.isWithin(b) ? 1 : 0;
        }
        assertTrue(touching > 100 && within > 100, "the shapes must meet often enough to prove something");
    }

    @Test
    void cornersDoNotTouch() {
        assertFalse(new RectFootprint(0, 0, 5, 5).touches(new RectFootprint(5, 5, 5, 5)));
        assertTrue(new RectFootprint(0, 0, 5, 5).touches(new RectFootprint(5, 4, 5, 5)));
    }

    @Test
    void bitsAreWhereTheyAreDocumented() {
        // block 100, 37 is column 4, 5 of chunk 6, 2: bit 84, or bit 20 of the second long
        ChunkMask mask = new RectFootprint(100, 37, 1, 1).mask(6, 2);
        assertEquals(ChunkMask.of(0, 1L << 20, 0, 0), mask);
        assertTrue(mask.contains(100, 37));
        assertEquals(1, mask.count());
        // block -1, -1 is the last column of chunk -1, -1
        assertEquals(ChunkMask.of(0, 0, 0, 1L << 63), new RectFootprint(-1, -1, 1, 1).mask(-1, -1));
    }

    @Test
    void fullAndEmptyMasksAreShared() {
        Footprint nation = new RectFootprint(0, 0, 512, 512);
        assertSame(ChunkMask.FULL, nation.mask(3, 3));
        assertSame(ChunkMask.EMPTY, nation.mask(-1, 0));
        assertSame(ChunkMask.EMPTY, ChunkMask.FULL.minus(ChunkMask.FULL));
        assertEquals(1024, ColumnSet.of(nation).chunks().size());
    }

    @Test
    void chunkKeysSurviveNegativeChunks() {
        long key = ColumnSet.chunkKey(-3, 7);
        assertEquals(-3, ColumnSet.chunkX(key));
        assertEquals(7, ColumnSet.chunkZ(key));
        assertEquals(7, ColumnSet.chunkX(ColumnSet.chunkKey(7, -3)));
        assertEquals(-3, ColumnSet.chunkZ(ColumnSet.chunkKey(7, -3)));
    }

    @Test
    void shapesNeedAtLeastOneColumn() {
        assertThrows(IllegalArgumentException.class, () -> new RectFootprint(0, 0, 0, 5));
        assertThrows(IllegalArgumentException.class, () -> new CircleFootprint(0, 0, 0));
    }
}
