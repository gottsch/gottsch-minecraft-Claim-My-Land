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

import mod.gottsch.neo.claimmyland.core.claim.Outline.Point;
import mod.gottsch.neo.claimmyland.core.claim.Wireframe.Edge;
import mod.gottsch.neo.claimmyland.core.claim.Wireframe.Underside;
import mod.gottsch.neo.claimmyland.core.claim.Wireframe.Layer;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.box;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author Mark Gottschling on 12/23/2026
 */
class WireframeTest {

    /** Every piece of one block that a frame has a line at, such as "3 40 0 x". */
    private static List<String> blocks(Wireframe frame) {
        List<String> blocks = new ArrayList<>();
        for (Edge edge : frame.edges()) {
            for (int x = edge.from().x(); x < edge.to().x(); x++) {
                blocks.add(x + " " + edge.y() + " " + edge.from().z() + " x");
            }
            for (int z = edge.from().z(); z < edge.to().z(); z++) {
                blocks.add(edge.from().x() + " " + edge.y() + " " + z + " z");
            }
        }
        for (Layer layer : frame.layers()) {
            for (Point post : layer.posts()) {
                for (int y = layer.bottom(); y < layer.top(); y++) {
                    blocks.add(post.x() + " " + y + " " + post.z() + " y");
                }
            }
        }
        return blocks;
    }

    private static Set<String> line(String axis, int x, int y, int z, int length) {
        Set<String> blocks = new HashSet<>();
        for (int i = 0; i < length; i++) {
            blocks.add((axis.equals("x") ? x + i : x) + " " + (axis.equals("y") ? y + i : y) + " "
                    + (axis.equals("z") ? z + i : z) + " " + axis);
        }
        return blocks;
    }

    @SafeVarargs
    private static void assertLines(Wireframe frame, Set<String>... lines) {
        Set<String> wanted = new TreeSet<>();
        for (Set<String> line : lines) {
            wanted.addAll(line);
        }
        List<String> blocks = blocks(frame);
        assertEquals(wanted, new TreeSet<>(blocks));
        assertEquals(blocks.size(), new HashSet<>(blocks).size(), "a line twice");
    }

    @Test
    void oneParcelHasTwelveLines() {
        Wireframe frame = Wireframe.of(List.of(box(0, 0, 10, 20, 40, 59)));
        assertLines(frame, line("x", 0, 40, 0, 10), line("x", 0, 40, 20, 10), line("z", 0, 40, 0, 20),
                line("z", 10, 40, 0, 20), line("x", 0, 60, 0, 10), line("x", 0, 60, 20, 10), line("z", 0, 60, 0, 20),
                line("z", 10, 60, 0, 20), line("y", 0, 40, 0, 20), line("y", 10, 40, 0, 20), line("y", 0, 40, 20, 20),
                line("y", 10, 40, 20, 20));
        assertEquals(12, frame.edges().size() + frame.layers().get(0).posts().size());
        assertEquals(Wireframe.EMPTY, Wireframe.of(List.of()));
    }

    @Test
    void touchingParcelsOfTheSameHeightAreOneBox() {
        Wireframe frame = Wireframe.of(List.of(box(0, 0, 10, 10), box(10, 0, 10, 10)));
        assertEquals(Wireframe.of(List.of(box(0, 0, 20, 10))), frame);
    }

    /** The lower one leans against the higher one, and its roof and floor have a line there as well. */
    @Test
    void theLowerOfTwoParcelsIsClosedWhereItMeetsTheWall() {
        Wireframe frame = Wireframe.of(List.of(box(0, 0, 10, 10, 40, 79), box(10, 0, 10, 10, 50, 59)));
        assertLines(frame,
                // the high one is complete, but for the corners that the low one covers
                line("x", 0, 40, 0, 10), line("x", 0, 40, 10, 10), line("z", 0, 40, 0, 10), line("z", 10, 40, 0, 10),
                line("x", 0, 80, 0, 10), line("x", 0, 80, 10, 10), line("z", 0, 80, 0, 10), line("z", 10, 80, 0, 10),
                line("y", 0, 40, 0, 40), line("y", 0, 40, 10, 40), line("y", 10, 40, 0, 10), line("y", 10, 40, 10, 10),
                line("y", 10, 60, 0, 20), line("y", 10, 60, 10, 20),
                // the low one has all four sides
                line("x", 10, 50, 0, 10), line("x", 10, 50, 10, 10), line("z", 20, 50, 0, 10), line("z", 10, 50, 0, 10),
                line("x", 10, 60, 0, 10), line("x", 10, 60, 10, 10), line("z", 20, 60, 0, 10), line("z", 10, 60, 0, 10),
                line("y", 20, 50, 0, 10), line("y", 20, 50, 10, 10));
        assertEquals(List.of(new Underside(40, Outline.of(ColumnSet.of(new RectFootprint(0, 0, 10, 10)))),
                new Underside(50, Outline.of(ColumnSet.of(new RectFootprint(10, 0, 10, 10))))), frame.undersides());
    }

    /** Two parcels that a player joined, one block out of line and of different height. */
    @Test
    void parcelsThatAreOutOfLineKeepTheirCorners() {
        Wireframe frame = Wireframe.of(List.of(box(127, -159, 32, 32, 35, 98), box(159, -144, 16, 16, 53, 84)));
        assertLines(frame,
                line("x", 127, 35, -159, 32), line("x", 127, 35, -127, 32), line("z", 127, 35, -159, 32),
                line("z", 159, 35, -159, 32), line("x", 127, 99, -159, 32), line("x", 127, 99, -127, 32),
                line("z", 127, 99, -159, 32), line("z", 159, 99, -159, 32),
                // all four corners go from the bottom to the top
                line("y", 127, 35, -159, 64), line("y", 127, 35, -127, 64), line("y", 159, 35, -159, 64),
                line("y", 159, 35, -127, 64),
                line("x", 159, 53, -144, 16), line("x", 159, 53, -128, 16), line("z", 175, 53, -144, 16),
                line("x", 159, 85, -144, 16), line("x", 159, 85, -128, 16), line("z", 175, 85, -144, 16),
                // the lower one is closed where it meets the wall
                line("z", 159, 53, -144, 16), line("z", 159, 85, -144, 16),
                // and so are its corners, although the one in the south is only a block away from the next
                line("y", 175, 53, -144, 32), line("y", 175, 53, -128, 32), line("y", 159, 53, -144, 32),
                line("y", 159, 53, -128, 32));
        // where both are of the same height, one line will do
        frame = Wireframe.of(List.of(box(127, -159, 32, 32, 35, 98), box(159, -144, 16, 16, 35, 98)));
        assertEquals(7, frame.layers().get(0).posts().size());
    }

    @Test
    void parcelsOnTopOfEachOtherHaveNoFloorBetweenThem() {
        Wireframe frame = Wireframe.of(List.of(box(0, 0, 10, 10, 40, 59), box(0, 0, 10, 10, 60, 79)));
        assertEquals(Set.of(40, 80), heights(frame));
        assertEquals(List.of(40), frame.undersides().stream().map(Underside::y).toList());
        // with a gap, both have a floor and a roof
        frame = Wireframe.of(List.of(box(0, 0, 10, 10, 40, 59), box(0, 0, 10, 10, 65, 79)));
        assertEquals(Set.of(40, 60, 65, 80), heights(frame));
        assertEquals(List.of(40, 65), frame.undersides().stream().map(Underside::y).toList());
        assertEquals(2, frame.layers().size());
    }

    private static Set<Integer> heights(Wireframe frame) {
        return frame.edges().stream().map(Edge::y).collect(Collectors.toSet());
    }

    /**
     * With any rectangles: a level line lies along a side of blocks exactly where the surface of the body turns,
     * outwards or inwards, and an upright one where the outline turns outwards, give or take a step of a block or two.
     */
    @Test
    void randomParcelsHaveLinesWhereTheBodyEnds() {
        Random random = new Random(3);
        for (int round = 0; round < 400; round++) {
            List<Parcel> parcels = new ArrayList<>();
            for (int i = 0; i < 1 + random.nextInt(4); i++) {
                Parcel parcel = box(random.nextInt(16), random.nextInt(16), 1 + random.nextInt(12),
                        1 + random.nextInt(12), random.nextInt(8), 8 + random.nextInt(8));
                if (parcels.stream().noneMatch(other -> other.footprint().bounds().intersects(parcel.footprint().bounds()))) {
                    parcels.add(parcel);
                }
            }
            Set<String> level = new TreeSet<>();
            Set<String> upright = new HashSet<>();
            for (int y = 0; y <= 17; y++) {
                for (int z = -1; z <= 30; z++) {
                    for (int x = -1; x <= 30; x++) {
                        if (isEdge(parcels, x, y, z, 0, 1)) {
                            level.add(x + " " + y + " " + z + " x");
                        }
                        if (isEdge(parcels, x, y, z, 1, 0)) {
                            level.add(x + " " + y + " " + z + " z");
                        }
                        int around = (solid(parcels, x, y, z) ? 1 : 0) + (solid(parcels, x - 1, y, z) ? 1 : 0)
                                + (solid(parcels, x, y, z - 1) ? 1 : 0) + (solid(parcels, x - 1, y, z - 1) ? 1 : 0);
                        if (around == 1) {
                            upright.add(x + " " + y + " " + z + " y");
                        }
                    }
                }
            }
            List<String> blocks = blocks(Wireframe.of(parcels));
            Set<String> drawn = blocks.stream().filter(block -> !block.endsWith("y")).collect(Collectors.toCollection(TreeSet::new));
            assertEquals(level, drawn, "" + parcels);
            assertTrue(new HashSet<>(blocks).containsAll(upright), "an outer corner without a line in " + parcels);
        }
    }

    /**
     * Of the four blocks around a level line: whether there is one alone, two that face each other, or three, with
     * the line in the corner between a wall and a floor or roof. With two side by side it lies on a flat side.
     */
    private static boolean isEdge(List<Parcel> parcels, int x, int y, int z, int dx, int dz) {
        boolean a = solid(parcels, x, y, z);
        boolean b = solid(parcels, x - dx, y, z - dz);
        boolean c = solid(parcels, x, y - 1, z);
        boolean d = solid(parcels, x - dx, y - 1, z - dz);
        int count = (a ? 1 : 0) + (b ? 1 : 0) + (c ? 1 : 0) + (d ? 1 : 0);
        return count == 1 || count == 3 || count == 2 && a == d;
    }

    private static boolean solid(List<Parcel> parcels, int x, int y, int z) {
        return parcels.stream().anyMatch(parcel -> parcel.sharesHeight(y, y)
                && parcel.footprint().bounds().minX() <= x && parcel.footprint().bounds().maxX() >= x
                && parcel.footprint().bounds().minZ() <= z && parcel.footprint().bounds().maxZ() >= z);
    }

    @Test
    void aLargeNationIsTracedQuickly() {
        List<Parcel> nation = List.of(TestWorld.circle(0, 0, 1024), box(1024, 0, 1024, 1024));
        Wireframe.of(nation);
        long start = System.nanoTime();
        Wireframe frame = Wireframe.of(nation);
        long millis = (System.nanoTime() - start) / 1_000_000;
        assertTrue(millis < 500, millis + " ms");
        assertEquals(1, frame.layers().get(0).outline().areas().size());
        System.out.println("traced 2 parcels of 1024 in " + millis + " ms, "
                + frame.layers().get(0).outline().loops().stream().mapToInt(l -> l.corners().size()).sum() + " corners");
    }
}
