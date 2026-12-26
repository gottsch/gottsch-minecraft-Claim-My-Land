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

import mod.gottsch.neo.claimmyland.core.claim.Outline.Area;
import mod.gottsch.neo.claimmyland.core.claim.Outline.Loop;
import mod.gottsch.neo.claimmyland.core.claim.Outline.Point;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author Mark Gottschling on 12/23/2026
 */
class OutlineTest {

    private static Outline of(Footprint... footprints) {
        ColumnSet.Builder columns = new ColumnSet.Builder();
        for (Footprint footprint : footprints) {
            columns.add(ColumnSet.of(footprint));
        }
        return Outline.of(columns.build());
    }

    private static Footprint rect(int x, int z, int width, int length) {
        return new RectFootprint(x, z, width, length);
    }

    /** The only loop of an outline that should have just one. */
    private static Loop loop(Outline outline) {
        assertEquals(1, outline.loops().size(), "loops");
        return outline.loops().get(0);
    }

    @Test
    void aRectangleHasFourCornersAndAPostAtEach() {
        List<Point> corners = List.of(new Point(-5, 7), new Point(25, 7), new Point(25, 17), new Point(-5, 17));
        Loop loop = loop(of(rect(-5, 7, 30, 10)));
        assertEquals(corners, loop.corners());
        assertEquals(corners, loop.posts());
        assertEquals(80, loop.length());
        assertEquals(300, loop.signedArea());
        assertEquals(4, loop(of(rect(0, 0, 1, 1))).posts().size(), "however small it is");
        assertEquals(4, loop(of(rect(0, 0, 512, 512))).posts().size(), "however large it is");
    }

    @Test
    void theSeamBetweenTouchingParcelsDisappears() {
        assertEquals(loop(of(rect(0, 0, 40, 20))), loop(of(rect(0, 0, 17, 20), rect(17, 0, 23, 20))));
        // one that sticks out on both sides
        Loop loop = loop(of(rect(0, 0, 20, 20), rect(20, 5, 20, 40)));
        assertEquals(8, loop.corners().size());
        assertEquals(8, loop.posts().size(), "the inner corners too");
        assertEquals(20 * 20 + 20 * 40, loop.signedArea());
    }

    @Test
    void parcelsApartOrAtACornerHaveTheirOwn() {
        assertEquals(2, of(rect(0, 0, 10, 10), rect(11, 0, 10, 10)).areas().size());
        for (Outline outline : List.of(of(rect(0, 0, 10, 10), rect(10, 10, 10, 10)),
                of(rect(10, 0, 10, 10), rect(0, 10, 10, 10)))) {
            assertEquals(2, outline.areas().size());
            outline.loops().forEach(loop -> assertEquals(4, loop.corners().size()));
        }
        assertTrue(of().isEmpty());
    }

    @Test
    void aRingOfParcelsHasAHole() {
        Outline ring = of(rect(0, 0, 60, 10), rect(0, 50, 60, 10), rect(0, 10, 10, 40), rect(50, 10, 10, 40),
                rect(100, 0, 10, 10));
        assertEquals(2, ring.areas().size());
        Area area = ring.areas().stream().filter(a -> !a.holes().isEmpty()).findFirst().orElseThrow();
        assertEquals(3600, area.hull().signedArea());
        assertEquals(List.of(-1600L), area.holes().stream().map(Loop::signedArea).toList());
        assertEquals(4, area.holes().get(0).posts().size());
        // an island in the lake is not the lake's
        Outline island = of(rect(0, 0, 60, 10), rect(0, 50, 60, 10), rect(0, 10, 10, 40), rect(50, 10, 10, 40),
                rect(20, 20, 20, 20), new CircleFootprint(100, 0, 9));
        assertEquals(3, island.areas().size());
        assertEquals(1, island.areas().stream().mapToInt(a -> a.holes().size()).sum());
        assertEquals(1, island.areas().stream().filter(a -> a.hull().signedArea() == 3600).findFirst().orElseThrow()
                .holes().size());
    }

    @Test
    void aStepOfOneBlockKeepsTheCorner() {
        Loop loop = loop(of(rect(0, 0, 20, 20), rect(20, 0, 20, 19)));
        Set<Point> corners = Set.of(new Point(0, 0), new Point(20, 0), new Point(0, 20), new Point(20, 20),
                new Point(40, 0), new Point(40, 19), new Point(20, 19));
        assertEquals(Set.of(new Point(0, 0), new Point(40, 0), new Point(40, 19), new Point(20, 20), new Point(0, 20)),
                Set.copyOf(loop.posts(corners)), "one line at the step, and none in the middle of a wall");
        assertEquals(5, loop.posts(corners).size());
        // with a step of 3 both corners have one
        loop = loop(of(rect(0, 0, 20, 20), rect(20, 0, 20, 17)));
        assertEquals(6, loop.posts(Set.of()).size());
    }

    @Test
    void circlesGetEvenlySpacedPosts() {
        assertEquals(60, loop(of(new CircleFootprint(-13, -13, 26))).corners().size());
        assertEquals(8, loop(of(new CircleFootprint(-13, -13, 26))).posts().size());
        assertEquals(24, loop(of(new CircleFootprint(5, 5, 96))).posts().size());
        for (int width = 4; width <= 128; width++) {
            Loop circle = loop(of(new CircleFootprint(0, 0, width)));
            List<Point> posts = circle.posts();
            assertEquals(4 * width, circle.length());
            assertEquals(posts.size(), Set.copyOf(posts).size(), "a post twice in a circle " + width + " wide");
            assertTrue(posts.size() >= 4 && posts.size() % 4 == 0, "posts of a circle " + width + " wide");
            assertTrue(gaps(circle).stream().allMatch(gap -> gap <= 17), "gaps of a circle " + width + " wide");
        }
    }

    /** Blocks of edge between neighbouring posts. */
    private static List<Integer> gaps(Loop loop) {
        List<Point> path = path(loop);
        Set<Point> posts = Set.copyOf(loop.posts());
        List<Integer> at = new ArrayList<>();
        for (int i = 0; i < path.size(); i++) {
            if (posts.contains(path.get(i))) {
                at.add(i);
            }
        }
        assertEquals(posts.size(), at.size(), "all posts stand on the outline");
        List<Integer> gaps = new ArrayList<>();
        for (int i = 0; i < at.size(); i++) {
            gaps.add(Math.floorMod(at.get((i + 1) % at.size()) - at.get(i) - 1, path.size()) + 1);
        }
        return gaps;
    }

    /** Every point that a loop passes. */
    private static List<Point> path(Loop loop) {
        List<Point> path = new ArrayList<>();
        for (int i = 0; i < loop.corners().size(); i++) {
            Point from = loop.corners().get(i);
            Point to = loop.corners().get((i + 1) % loop.corners().size());
            int dx = Integer.signum(to.x() - from.x());
            int dz = Integer.signum(to.z() - from.z());
            assertTrue(dx == 0 != (dz == 0), "sides run north, south, east or west");
            for (Point at = from; !at.equals(to); at = new Point(at.x() + dx, at.z() + dz)) {
                path.add(at);
            }
        }
        return path;
    }

    @Test
    void aCircleJoinedToARectangleKeepsTheRealCorners() {
        Loop loop = loop(of(rect(0, 0, 26, 26), new CircleFootprint(18, 0, 26)));
        List<Point> posts = loop.posts();
        assertTrue(posts.contains(new Point(0, 0)) && posts.contains(new Point(0, 26)), "the free corners");
        assertTrue(posts.stream().noneMatch(post -> post.x() == 26 && post.z() > 2 && post.z() < 24), "no seam");
        assertTrue(posts.size() >= 6 && posts.size() <= 12, "posts " + posts);
    }

    /** Any set of columns, compared with what counting blocks says. */
    @Test
    void randomShapes() {
        Random random = new Random(20261223);
        for (int round = 0; round < 400; round++) {
            Set<Point> blocks = randomBlocks(random, 6 + random.nextInt(40), random.nextInt(4));
            Outline outline = Outline.of(toColumns(blocks));
            List<Loop> loops = outline.loops();

            assertEquals(blocks.size(), loops.stream().mapToLong(Loop::signedArea).sum(), "blocks inside");
            int sides = 0;
            for (Point block : blocks) {
                sides += (int) neighbours(block).stream().filter(near -> !blocks.contains(near)).count();
            }
            assertEquals(sides, loops.stream().mapToInt(Loop::length).sum(), "sides without a neighbour");
            assertEquals(pieces(blocks), outline.areas().size(), "connected pieces");
            for (Area area : outline.areas()) {
                assertTrue(area.hull().signedArea() > 0);
                assertTrue(area.holes().stream().allMatch(hole -> hole.signedArea() < 0));
                assertTrue(area.hull().signedArea() + area.holes().stream().mapToLong(Loop::signedArea).sum() > 0);
            }
            for (Loop loop : loops) {
                path(loop);
                assertTrue(loop.posts().size() >= 4 || loop.length() > 0 && !loop.posts().isEmpty());
                assertTrue(Set.copyOf(path(loop)).containsAll(loop.posts()));
            }
        }
    }

    private static Set<Point> randomBlocks(Random random, int size, int kind) {
        Set<Point> blocks = new HashSet<>();
        int offset = random.nextInt(64) - 32;
        if (kind == 0) {
            // noise, which touches at corners all over the place
            for (int i = 0; i < size * size / 2; i++) {
                blocks.add(new Point(offset + random.nextInt(size), offset + random.nextInt(size)));
            }
        } else {
            for (int i = 0; i < 2 + kind * 3; i++) {
                int x = offset + random.nextInt(size);
                int z = offset + random.nextInt(size);
                int width = 1 + random.nextInt(size);
                Footprint piece = random.nextBoolean() ? rect(x, z, width, 1 + random.nextInt(size))
                        : new CircleFootprint(x, z, width);
                Bounds bounds = piece.bounds();
                boolean isCut = i > 1 && random.nextInt(3) == 0;
                for (int bz = bounds.minZ(); bz <= bounds.maxZ(); bz++) {
                    for (int bx = piece.rowStart(bz); bx <= piece.rowEnd(bz); bx++) {
                        if (isCut) {
                            blocks.remove(new Point(bx, bz));
                        } else {
                            blocks.add(new Point(bx, bz));
                        }
                    }
                }
            }
        }
        return blocks;
    }

    private static ColumnSet toColumns(Set<Point> blocks) {
        ColumnSet.Builder columns = new ColumnSet.Builder();
        blocks.forEach(block -> columns.add(ColumnSet.of(rect(block.x(), block.z(), 1, 1))));
        return columns.build();
    }

    private static List<Point> neighbours(Point block) {
        return List.of(new Point(block.x() + 1, block.z()), new Point(block.x() - 1, block.z()),
                new Point(block.x(), block.z() + 1), new Point(block.x(), block.z() - 1));
    }

    private static int pieces(Set<Point> blocks) {
        Set<Point> left = new HashSet<>(blocks);
        int pieces = 0;
        while (!left.isEmpty()) {
            pieces++;
            Deque<Point> next = new ArrayDeque<>(List.of(left.iterator().next()));
            left.remove(next.peek());
            while (!next.isEmpty()) {
                for (Point near : neighbours(next.poll())) {
                    if (left.remove(near)) {
                        next.add(near);
                    }
                }
            }
        }
        return pieces;
    }
}
