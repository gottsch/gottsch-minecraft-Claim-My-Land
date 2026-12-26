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

import mod.gottsch.neo.claimmyland.core.claim.Face.Axis;
import mod.gottsch.neo.claimmyland.core.claim.Outline.Point;
import mod.gottsch.neo.claimmyland.core.claim.Wireframe.Layer;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.ANN;
import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.BOB;
import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.box;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The strips along the edges of a buffer.
 *
 * @author Mark Gottschling on 12/25/2026
 */
class BracketsTest {

    /** Every side of a block, as "axis x y z": the one between that block and the one before it on that axis. */
    private static Set<String> sides(Brackets brackets) {
        Set<String> sides = new TreeSet<>();
        Set<String> planes = new HashSet<>();
        for (Face face : brackets.faces()) {
            assertFalse(face.sides().isEmpty());
            assertTrue(planes.add(face.axis() + " " + face.at()), "one plane twice: " + face);
            face.sides().chunks().forEach((key, mask) -> {
                for (int i = 0; i < 256; i++) {
                    int first = (ColumnSet.chunkX(key) << 4) + (i & 15);
                    int second = (ColumnSet.chunkZ(key) << 4) + (i >> 4);
                    if (mask.contains(i & 15, i >> 4)) {
                        sides.add(switch (face.axis()) {
                            case X -> side(Axis.X, face.at(), second, first);
                            case Y -> side(Axis.Y, first, face.at(), second);
                            case Z -> side(Axis.Z, first, second, face.at());
                        });
                    }
                }
            });
        }
        return sides;
    }

    private static String side(Axis axis, int x, int y, int z) {
        return axis + " " + x + " " + y + " " + z;
    }

    @Test
    void everyEdgeOfABoxHasAStripOnBothOfItsSides() {
        // with the buffer it is 16 wide, 26 long and 36 high, from -3 30 -3 to 13 66 23
        Set<String> sides = sides(Brackets.around(3, List.of(box(0, 0, 10, 20, 33, 62))));
        int level = 16 * 26 - 14 * 24;
        assertEquals(2 * level + 2 * (16 * 36 - 14 * 34) + 2 * (26 * 36 - 24 * 34), sides.size());
        for (int y = 30; y < 66; y++) {
            for (int x : new int[] {-3, 12}) {
                assertTrue(sides.contains(side(Axis.Z, x, y, -3)) && sides.contains(side(Axis.Z, x, y, 23)), "at " + y);
            }
            for (int z : new int[] {-3, 22}) {
                assertTrue(sides.contains(side(Axis.X, -3, y, z)) && sides.contains(side(Axis.X, 13, y, z)), "at " + y);
            }
        }
        assertTrue(sides.contains(side(Axis.Y, 5, 66, -3)) && sides.contains(side(Axis.Z, 5, 65, -3)), "the top");
        assertTrue(sides.contains(side(Axis.Y, 5, 30, -3)) && sides.contains(side(Axis.Z, 5, 30, -3)), "the bottom");
        assertFalse(sides.contains(side(Axis.Z, 5, 50, -3)) || sides.contains(side(Axis.Y, 5, 66, 5)), "open in between");
        assertEquals(Brackets.NONE, Brackets.around(3, List.of()));
    }

    @Test
    void joinedParcelsHaveOneBuffer() {
        assertEquals(sides(Brackets.around(3, List.of(box(0, 0, 40, 20)))),
                sides(Brackets.around(3, List.of(box(0, 0, 20, 20), box(20, 0, 20, 20)))));
        // two that a player joined, of different height: the lower one is closed where it meets the higher one
        Set<String> sides = sides(Brackets.around(3, List.of(box(127, -159, 32, 32, 35, 98), box(159, -144, 16, 16, 53, 84))));
        assertTrue(sides.contains(side(Axis.Y, 162, 88, -135)) && sides.contains(side(Axis.X, 162, 87, -135)), "its roof");
        assertTrue(sides.contains(side(Axis.Y, 162, 50, -135)) && sides.contains(side(Axis.X, 162, 50, -135)), "its floor");
        assertFalse(sides.contains(side(Axis.X, 162, 88, -135)) || sides.contains(side(Axis.X, 162, 49, -135)),
                "nothing on the wall above and below");
        assertFalse(sides.contains(side(Axis.X, 162, 60, -135)), "and nothing in the middle of the wall between them");
        assertTrue(sides.contains(side(Axis.X, 162, 60, -147)) && sides.contains(side(Axis.Z, 162, 60, -147)), "its corner");
        assertFalse(sides.contains(side(Axis.X, 162, 60, -148)), "which does not open the other way");
        for (int x = 163; x < 177; x++) {
            assertFalse(sides.contains(side(Axis.Z, x, 60, -125)) || sides.contains(side(Axis.Z, x, 60, -147)),
                    "no strip in the middle of a side, at " + x);
        }
    }

    /** Each looks like a box of its own, and the smaller one ends at the wall of the larger one. */
    @Test
    void aLowerParcelIsAClosedBoxBesideAHigherOne() {
        Random random = new Random(4);
        for (int round = 0; round < 300; round++) {
            int reach = 1 + random.nextInt(4);
            int length = 8 + random.nextInt(40);
            Parcel high = box(0, 0, 20, length, 20, 80);
            int minZ = 1 + random.nextInt(length - 4);
            int maxZ = minZ + random.nextInt(length - 2 - minZ);
            int minY = 21 + random.nextInt(40);
            int maxY = minY + random.nextInt(79 - minY);
            int width = 1 + random.nextInt(40);
            // as far away as their buffers allow while they still meet
            int away = random.nextInt(2 * reach);
            Parcel low = box(20 + away, minZ, width, maxZ - minZ + 1, minY, maxY);
            Parcel end = box(20 + reach, minZ - reach, width + away, maxZ - minZ + 1 + 2 * reach, minY - reach, maxY + reach);
            Set<String> wanted = sides(Brackets.around(reach, List.of(high)));
            wanted.addAll(sides(Brackets.around(0, List.of(end))));
            assertEquals(wanted, sides(Brackets.around(reach, List.of(low, high))), reach + " around " + low + " " + high);
        }
    }

    /** The buffer that a player sees ends exactly where the rules let someone else claim. */
    @Test
    void whatIsWithinTheBufferIsWhatTheRulesRefuse() {
        Random random = new Random(5);
        int free = 0;
        for (int round = 0; round < 60; round++) {
            TestWorld world = new TestWorld();
            Parcel circle = TestWorld.in(TestWorld.OVERWORLD, new CircleFootprint(12, 2, 3 + random.nextInt(9)), 50, 60);
            Estate anns = world.force(TestWorld.estate(EstateType.PERSONAL, ANN, null,
                    box(0, 0, 4 + random.nextInt(8), 5, 40 + random.nextInt(20), 60 + random.nextInt(9)), circle));
            for (int i = 0; i < 150; i++) {
                int x = random.nextInt(36) - 6;
                int y = 34 + random.nextInt(40);
                int z = random.nextInt(26) - 6;
                boolean isFree = world.check(TestWorld.estate(EstateType.PERSONAL, BOB, null, box(x, z, 1, 1, y, y))).isOk();
                assertEquals(!isFree, Brackets.grow(3, anns.parcels()).stream().anyMatch(parcel -> parcel.sharesHeight(y, y)
                        && parcel.footprint().contains(x, z)), x + " " + y + " " + z + " " + anns);
                free += isFree ? 1 : 0;
            }
        }
        assertTrue(free > 1000 && free < 8000, "both happen often: " + free);
    }

    /** The curve gets some in between, but the straight walls beside it do not. */
    @Test
    void aSquareBesideACircleHasNoStripInTheMiddleOfItsWall() {
        Set<String> sides = sides(Brackets.around(3, List.of(box(0, 0, 40, 24, 40, 80),
                TestWorld.in(TestWorld.OVERWORLD, new CircleFootprint(40, -8, 40), 40, 80))));
        for (int x = 0; x < 38; x++) {
            assertFalse(sides.contains(side(Axis.Z, x, 60, -3)) || sides.contains(side(Axis.Z, x, 60, 27)), "at " + x);
        }
        assertTrue(sides.stream().filter(side -> side.contains(" 60 ")).count() > 20, "corners and curve");
    }

    /**
     * With any parcels: there is a strip on every roof and floor along its edge, and on the block of wall right
     * under or on it. Upright ones are at the posts, and where the outline turns inwards, they belong to the
     * smaller parcel.
     */
    @Test
    void randomBuffersHaveStripsOnlyAlongTheirEdges() {
        Random random = new Random(9);
        for (int round = 0; round < 150; round++) {
            int reach = 1 + random.nextInt(3);
            List<Parcel> parcels = new ArrayList<>();
            for (int i = 0; i < 1 + random.nextInt(3); i++) {
                int width = 1 + random.nextInt(9);
                Footprint footprint = random.nextInt(3) == 0
                        ? new CircleFootprint(random.nextInt(14), random.nextInt(14), width)
                        : new RectFootprint(random.nextInt(14), random.nextInt(14), width, 1 + random.nextInt(9));
                int minY = random.nextInt(12);
                parcels.add(TestWorld.in(TestWorld.OVERWORLD, footprint, minY, minY + random.nextInt(8)));
            }
            boolean[][][] solid = new boolean[36][32][36];
            for (int x = 0; x < 36; x++) {
                for (int y = 0; y < 32; y++) {
                    for (int z = 0; z < 36; z++) {
                        solid[x][y][z] = isWithin(parcels, reach, x - 6, y - 6, z - 6);
                    }
                }
            }
            Set<String> wanted = new TreeSet<>();
            for (int x = 1; x < 35; x++) {
                for (int y = 1; y < 31; y++) {
                    for (int z = 1; z < 35; z++) {
                        if (solid[x][y][z] != solid[x][y - 1][z] && isAtLevelEdge(solid, x, y, z)) {
                            wanted.add(side(Axis.Y, x - 6, y - 6, z - 6));
                        }
                        if (isBelowOrOnEdge(solid, x, y, z, x - 1, z)) {
                            wanted.add(side(Axis.X, x - 6, y - 6, z - 6));
                        }
                        if (isBelowOrOnEdge(solid, x, y, z, x, z - 1)) {
                            wanted.add(side(Axis.Z, x - 6, y - 6, z - 6));
                        }
                    }
                }
            }
            List<Parcel> grown = parcels.stream().map(parcel -> parcel.withLand(parcel.footprint().inflate(reach),
                    parcel.minY() - reach, parcel.maxY() + reach)).toList();
            boolean hasCurves = parcels.stream().anyMatch(parcel -> parcel.footprint() instanceof CircleFootprint);
            for (Layer layer : Wireframe.of(grown).layers()) {
                Set<Point> corners = new HashSet<>();
                layer.outline().loops().forEach(loop -> corners.addAll(loop.corners()));
                for (Point post : layer.posts()) {
                    assertTrue(hasCurves || corners.contains(post), "in the middle of a wall: " + post + " of " + parcels);
                    for (int y = layer.bottom() + 6; y < layer.top() + 6; y++) {
                        int x = post.x() + 6;
                        int z = post.z() + 6;
                        if (addInnerCorner(wanted, grown, post, layer.bottom(), y - 6)) {
                            continue;
                        }
                        for (int i = -1; i <= 0; i++) {
                            if (solid[x][y][z + i] != solid[x - 1][y][z + i]) {
                                wanted.add(side(Axis.X, x - 6, y - 6, z + i - 6));
                            }
                            if (solid[x + i][y][z] != solid[x + i][y][z - 1]) {
                                wanted.add(side(Axis.Z, x + i - 6, y - 6, z - 6));
                            }
                        }
                    }
                }
            }
            assertEquals(wanted, sides(Brackets.around(reach, parcels)), reach + " around " + parcels);
        }
    }

    private static boolean isWithin(List<Parcel> parcels, int reach, int x, int y, int z) {
        for (Parcel parcel : parcels) {
            if (y < parcel.minY() - reach || y > parcel.maxY() + reach) {
                continue;
            }
            for (int dx = -reach; dx <= reach; dx++) {
                for (int dz = -reach; dz <= reach; dz++) {
                    if (parcel.footprint().contains(x + dx, z + dz)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Whether the roof or floor under y ends at one of the eight columns around. */
    private static boolean isAtLevelEdge(boolean[][][] solid, int x, int y, int z) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (solid[x + dx][y][z + dz] != solid[x][y][z] || solid[x + dx][y - 1][z + dz] != solid[x][y - 1][z]) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Whether only one of two columns ends right above or below this height. */
    private static boolean isBelowOrOnEdge(boolean[][][] solid, int x, int y, int z, int otherX, int otherZ) {
        return (solid[x][y][z] && !solid[x][y + 1][z]) != (solid[otherX][y][otherZ] && !solid[otherX][y + 1][otherZ])
                || (solid[x][y][z] && !solid[x][y - 1][z]) != (solid[otherX][y][otherZ] && !solid[otherX][y - 1][otherZ]);
    }

    /** What is wanted where three of the four columns around are there, and not all the work of one parcel. */
    private static boolean addInnerCorner(Set<String> wanted, List<Parcel> grown, Point post, int layer, int y) {
        for (int dx = 0; dx < 2; dx++) {
            for (int dz = 0; dz < 2; dz++) {
                int x = post.x() - dx;
                int z = post.z() - dz;
                int acrossX = post.x() - 1 + dx;
                int acrossZ = post.z() - 1 + dz;
                Parcel north = largest(grown, acrossX, z, layer);
                Parcel west = largest(grown, x, acrossZ, layer);
                if (largest(grown, x, z, layer) == null && north != null && west != null
                        && largest(grown, acrossX, acrossZ, layer) != null && north != west) {
                    boolean isNorthSmaller = largest(grown.stream().filter(one -> one == north || one == west).toList()) == west;
                    wanted.add(side(Axis.X, post.x(), y, isNorthSmaller ? z : acrossZ));
                    wanted.add(side(Axis.Z, isNorthSmaller ? acrossX : x, y, post.z()));
                    return true;
                }
            }
        }
        return false;
    }

    private static Parcel largest(List<Parcel> parcels, int x, int z, int y) {
        return largest(parcels.stream().filter(parcel -> parcel.sharesHeight(y, y) && parcel.footprint().contains(x, z)).toList());
    }

    /** The highest, then the one with the most land, then the first. */
    private static Parcel largest(List<Parcel> parcels) {
        Parcel largest = null;
        for (Parcel parcel : parcels) {
            int more = largest == null ? 1 : parcel.maxY() - parcel.minY() - largest.maxY() + largest.minY();
            if (more > 0 || more == 0 && parcel.footprint().area() > largest.footprint().area()) {
                largest = parcel;
            }
        }
        return largest;
    }
}
