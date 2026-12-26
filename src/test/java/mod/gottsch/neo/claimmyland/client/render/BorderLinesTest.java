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

import mod.gottsch.neo.claimmyland.client.render.BorderLines.Line;
import mod.gottsch.neo.claimmyland.core.claim.CircleFootprint;
import mod.gottsch.neo.claimmyland.core.claim.DeedBudget;
import mod.gottsch.neo.claimmyland.core.claim.Footprint;
import mod.gottsch.neo.claimmyland.core.claim.Outline;
import mod.gottsch.neo.claimmyland.core.claim.Outline.Loop;
import mod.gottsch.neo.claimmyland.core.claim.Outline.Point;
import mod.gottsch.neo.claimmyland.core.claim.Parcel;
import mod.gottsch.neo.claimmyland.core.claim.RectFootprint;
import mod.gottsch.neo.claimmyland.core.claim.Wireframe;
import mod.gottsch.neo.claimmyland.core.claim.Wireframe.Underside;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Which lines are drawn for a border, seen from some place.
 *
 * @author Mark Gottschling on 12/23/2026
 */
class BorderLinesTest {

    private static final int RED = 0xFF0000;
    private static final int BLUE = 0x0000FF;

    private static Parcel parcel(Footprint footprint, int minY, int maxY) {
        return new Parcel(UUID.randomUUID(), null, "a", footprint, minY, maxY, DeedBudget.blocks(Long.MAX_VALUE, 9999));
    }

    private static Wireframe box(int x, int z, int width, int length, int minY, int maxY) {
        return Wireframe.of(List.of(parcel(new RectFootprint(x, z, width, length), minY, maxY)));
    }

    /** Every line, cut into pieces of one block. */
    private static List<String> blocks(List<Line> lines) {
        List<String> blocks = new ArrayList<>();
        for (Line line : lines) {
            int dx = Integer.signum(line.x2() - line.x1());
            int dy = Integer.signum(line.y2() - line.y1());
            int dz = Integer.signum(line.z2() - line.z1());
            assertEquals(1, dx + dy + dz, "along one axis: " + line);
            for (int i = 0; i < line.x2() - line.x1() + line.y2() - line.y1() + line.z2() - line.z1(); i++) {
                blocks.add(line.x1() + dx * i + " " + (line.y1() + dy * i) + " " + (line.z1() + dz * i) + " "
                        + (dx != 0 ? "x" : dy != 0 ? "y" : "z"));
            }
        }
        return blocks;
    }

    private static Set<Integer> rings(List<Line> lines) {
        return lines.stream().filter(line -> line.y1() == line.y2()).map(Line::y1)
                .collect(Collectors.toCollection(TreeSet::new));
    }

    @Test
    void aSmallBoxHasItsTwelveEdges() {
        List<String> blocks = blocks(new BorderLines(5, 5, 5, 256).add(box(0, 0, 10, 10, 0, 9), RED, 1));
        assertEquals(12 * 10, blocks.size());
        assertEquals(120, new HashSet<>(blocks).size());
        assertTrue(blocks.contains("0 0 0 y") && blocks.contains("10 9 10 y") && blocks.contains("9 10 10 x"), "" + blocks);
    }

    @Test
    void levelLinesStayWhereTheyAre() {
        Wireframe tall = box(0, 0, 100, 100, -64, 319);
        for (int y : new int[] {-62, 64, 71, 203}) {
            assertEquals(Set.of(-64, 320), rings(new BorderLines(50, y, 50, 500).add(tall, RED, 1)), "seen from " + y);
        }
        BorderLines lines = new BorderLines(50, 64, 50, 500);
        lines.add(tall, RED, 1);
        Outline ground = tall.layers().get(0).outline();
        assertEquals(400, blocks(lines.add(ground, 64, RED, 1)).size());
        assertEquals(List.of(), lines.add(ground, 64, BLUE, 1), "only once");
    }

    @Test
    void onlyWhatIsInRangeIsDrawnAndItFadesOut() {
        Wireframe wide = box(-1000, -1000, 2000, 2000, 0, 9);
        assertEquals(List.of(), new BorderLines(0, 5, 0, 256).add(wide, RED, 1), "far inside there is nothing to see");
        List<Line> near = new BorderLines(1000, 5, 0, 256).add(wide, RED, 0.8f);
        assertFalse(near.isEmpty());
        for (Line line : near) {
            assertTrue(Math.abs(line.z1()) <= 257 && Math.abs(line.z2()) <= 257, "" + line);
            assertTrue(line.startAlpha() >= 0 && line.startAlpha() <= 0.8f && line.endAlpha() <= 0.8f, "" + line);
            int nearest = Math.min(Math.abs(line.z1()), Math.abs(line.z2()));
            if (nearest < 150) {
                assertEquals(0.8f, Math.max(line.startAlpha(), line.endAlpha()), 0.001, "" + line);
            } else if (nearest > 250) {
                assertTrue(Math.max(line.startAlpha(), line.endAlpha()) < 0.1, "" + line);
            }
        }
    }

    @Test
    void aSharedLineBelongsToTheFirstBorder() {
        BorderLines lines = new BorderLines(50, 10, 50, 500);
        List<Line> zone = lines.add(box(0, 0, 40, 40, 0, 20), RED, 1);
        List<Line> nation = lines.add(box(0, 0, 100, 100, 0, 20), BLUE, 1);
        Set<String> both = new HashSet<>(blocks(zone));
        assertEquals(blocks(zone).size(), both.size());
        both.addAll(blocks(nation));
        assertEquals(blocks(zone).size() + blocks(nation).size(), both.size(), "no line twice");
        assertTrue(zone.stream().allMatch(line -> line.rgb() == RED) && nation.stream().allMatch(line -> line.rgb() == BLUE));
        Set<String> alone = new HashSet<>(blocks(new BorderLines(50, 10, 50, 500).add(box(0, 0, 100, 100, 0, 20), BLUE, 1)));
        assertTrue(both.containsAll(alone), "and none is missing");
        assertEquals(List.of(), lines.add(box(0, 0, 40, 40, 0, 20), BLUE, 1));
    }

    /** Every other block, on the way up and on the way around the bottom, so that nothing hangs loose in a corner. */
    @Test
    void cornersAndTheBottomBecomeDashes() {
        List<Line> dashes = new BorderLines(0, 64, 0, 256).addDashes(box(0, 0, 10, 7, 41, 80), RED, 0.5f);
        assertTrue(dashes.stream().allMatch(line -> line.rgb() == RED && line.startAlpha() == 0.5f && line.endAlpha() == 0.5f));
        Set<String> blocks = new HashSet<>(blocks(dashes));
        assertEquals(dashes.size(), blocks.size(), "one block each, and none twice");
        Set<String> upright = new HashSet<>();
        for (int y = 41; y <= 79; y += 2) {
            for (String corner : List.of("0 %d 0 y", "10 %d 0 y", "0 %d 7 y", "10 %d 7 y")) {
                upright.add(corner.formatted(y));
            }
        }
        assertTrue(blocks.containsAll(upright), "counted from the bottom");
        blocks.removeAll(upright);
        assertEquals(17, blocks.size(), "half of the way around, and none at the top: " + blocks);
        assertEveryOtherBlock(box(0, 0, 10, 7, 41, 80), blocks);
    }

    @Test
    void anyBottomHasADashAtEveryCorner() {
        Random random = new Random(11);
        for (int round = 0; round < 300; round++) {
            List<Parcel> parcels = new ArrayList<>();
            for (int i = 0; i < 1 + random.nextInt(3); i++) {
                int width = 1 + random.nextInt(24);
                parcels.add(parcel(random.nextInt(2) == 0
                        ? new CircleFootprint(random.nextInt(30) - 15, random.nextInt(30) - 15, width)
                        : new RectFootprint(random.nextInt(30) - 15, random.nextInt(30) - 15, width, 1 + random.nextInt(24)),
                        20 + random.nextInt(2) * 5, 40));
            }
            Wireframe wireframe = Wireframe.of(parcels);
            Set<String> level = blocks(new BorderLines(0, 30, 0, 999).addDashes(wireframe, RED, 1)).stream()
                    .filter(block -> !block.endsWith("y")).collect(Collectors.toSet());
            assertEveryOtherBlock(wireframe, level);
        }
    }

    private static void assertEveryOtherBlock(Wireframe wireframe, Set<String> dashes) {
        int found = 0;
        for (Underside underside : wireframe.undersides()) {
            for (Loop loop : underside.outline().loops()) {
                List<Boolean> way = new ArrayList<>();
                for (int i = 0; i < loop.corners().size(); i++) {
                    Point from = loop.corners().get(i);
                    Point to = loop.corners().get((i + 1) % loop.corners().size());
                    int dx = Integer.signum(to.x() - from.x());
                    int dz = Integer.signum(to.z() - from.z());
                    for (int x = from.x(), z = from.z(); x != to.x() || z != to.z(); x += dx, z += dz) {
                        way.add(dashes.contains(Math.min(x, x + dx) + " " + underside.y() + " " + Math.min(z, z + dz)
                                + (dx != 0 ? " x" : " z")));
                    }
                }
                for (int i = 0; i < way.size(); i++) {
                    assertTrue(way.get(i) != way.get((i + 1) % way.size()), "two alike at " + i + " of " + loop);
                }
                found += way.size() / 2;
            }
        }
        assertEquals(found, dashes.size(), "nowhere else");
    }

    @Test
    void dashesStayInPlaceAndFadeOut() {
        Wireframe tall = box(0, 0, 200, 10, -64, 319);
        Set<String> all = new HashSet<>(blocks(new BorderLines(0, 60, 0, 9999).addDashes(tall, RED, 1)));
        Set<String> seen = new HashSet<>();
        for (int step = 0; step < 60; step++) {
            double y = 60 - step * 1.45;
            List<Line> dashes = new BorderLines(step * 0.7, y, 3, 96).addDashes(tall, RED, 1);
            for (Line dash : dashes) {
                assertTrue(Math.abs(dash.y1() - y) < 98 && dash.x1() < step * 0.7 + 98, "" + dash);
                assertTrue(dash.startAlpha() < 1 || Math.hypot(dash.y1() - y, dash.x1() - step * 0.7) < 73, "" + dash);
            }
            seen.addAll(blocks(dashes));
            assertTrue(all.containsAll(blocks(dashes)), "always in the same places, seen from " + y);
        }
        assertTrue(seen.contains("0 -64 0 y") && seen.stream().anyMatch(block -> block.startsWith("20 -64 0 x")
                || block.startsWith("21 -64 0 x")) && seen.stream().noneMatch(block -> block.startsWith("199 ")), "" + seen);
    }

    @Test
    void aSharedDashBelongsToTheFirstBorder() {
        BorderLines lines = new BorderLines(50, 10, 50, 500);
        List<Line> zone = lines.addDashes(box(0, 0, 41, 40, 0, 20), RED, 1);
        List<Line> nation = lines.addDashes(box(0, 0, 100, 100, 0, 20), BLUE, 1);
        Set<String> both = new HashSet<>(blocks(zone));
        both.addAll(blocks(nation));
        assertEquals(zone.size() + nation.size(), both.size(), "no dash twice");
        assertEquals(new HashSet<>(blocks(new BorderLines(50, 10, 50, 500).addDashes(box(0, 0, 41, 40, 0, 20), RED, 1))),
                new HashSet<>(blocks(zone)));
        assertEquals(List.of(), lines.addDashes(box(0, 0, 41, 40, 0, 20), BLUE, 1));
    }

    /** With any borders, from anywhere: all that is close, nothing that is far, and nothing twice. */
    @Test
    void randomBordersAreCompleteAndDrawnOnce() {
        Random random = new Random(7);
        for (int round = 0; round < 300; round++) {
            double x = random.nextDouble() * 120 - 60;
            double y = random.nextDouble() * 80 - 20;
            double z = random.nextDouble() * 120 - 60;
            int range = 20 + random.nextInt(60);
            BorderLines lines = new BorderLines(x, y, z, range);
            Set<String> drawn = new HashSet<>();
            Set<String> wanted = new HashSet<>();
            for (int i = 0; i < 4; i++) {
                int width = 1 + random.nextInt(40);
                Footprint footprint = random.nextInt(3) == 0
                        ? new CircleFootprint(random.nextInt(60) - 30, random.nextInt(60) - 30, width)
                        : new RectFootprint(random.nextInt(60) - 30, random.nextInt(60) - 30, width, 1 + random.nextInt(40));
                int minY = random.nextInt(20);
                Wireframe wireframe = Wireframe.of(List.of(parcel(footprint, minY, minY + random.nextInt(60))));
                for (String block : blocks(lines.add(wireframe, i, 1))) {
                    assertTrue(drawn.add(block), "twice: " + block);
                }
                wanted.addAll(blocks(new BorderLines(x, y, z, 1000).add(wireframe, i, 1)));
            }
            for (String block : wanted) {
                if (distance(block, x, y, z) < range - 2) {
                    assertTrue(drawn.contains(block), "missing: " + block);
                }
            }
            for (String block : drawn) {
                assertTrue(wanted.contains(block) && distance(block, x, y, z) < range + 2, "too much: " + block);
            }
        }
    }

    private static double distance(String block, double x, double y, double z) {
        int[] at = Arrays.stream(block.split(" ")).limit(3).mapToInt(Integer::parseInt).toArray();
        return Math.sqrt((at[0] - x) * (at[0] - x) + (at[1] - y) * (at[1] - y) + (at[2] - z) * (at[2] - z));
    }
}
