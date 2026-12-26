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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * The edge of a set of block columns, traced along the sides of the blocks. Whatever lies between two
 * columns of the set has no edge, so touching parcels get one outline. Columns that touch only at a
 * corner are apart.
 *
 * @author Mark Gottschling on 12/23/2026
 */
public record Outline(List<Area> areas) {

    /**
     * One connected piece, and the gaps in it.
     *
     * @author Mark Gottschling on 12/23/2026
     */
    public record Area(Loop hull, List<Loop> holes) {
        public Area {
            holes = List.copyOf(holes);
        }
    }

    /**
     * Where the outline turns. Block (0, 0) lies between the points (0, 0) and (1, 1).
     *
     * @author Mark Gottschling on 12/23/2026
     */
    public record Point(int x, int z) {
    }

    /** A corner with sides of at least this length is one that a player would call a corner. */
    private static final int REAL_CORNER = 3;
    /** The most blocks of edge between two posts on a curve. */
    private static final int POST_SPACING = 16;

    // in turning order, seen from above with z pointing down
    private static final int EAST = 0;
    private static final int SOUTH = 1;
    private static final int WEST = 2;
    private static final int NORTH = 3;
    private static final int[] STEP_X = {1, 0, -1, 0};
    private static final int[] STEP_Z = {0, 1, 0, -1};

    public Outline {
        areas = List.copyOf(areas);
    }

    public static Outline of(ColumnSet columns) {
        TreeMap<Point, Integer> edges = new TreeMap<>(Comparator.comparingInt(Point::z).thenComparingInt(Point::x));
        columns.chunks().forEach((key, mask) -> collectEdges(columns, ColumnSet.chunkX(key), ColumnSet.chunkZ(key),
                mask, edges));
        List<Loop> hulls = new ArrayList<>();
        List<Loop> holes = new ArrayList<>();
        while (!edges.isEmpty()) {
            Loop loop = trace(edges);
            (loop.signedArea() > 0 ? hulls : holes).add(loop);
        }
        return new Outline(assign(hulls, holes));
    }

    /** All loops, the holes too. */
    public List<Loop> loops() {
        List<Loop> loops = new ArrayList<>();
        for (Area area : areas) {
            loops.add(area.hull());
            loops.addAll(area.holes());
        }
        return loops;
    }

    public boolean isEmpty() {
        return areas.isEmpty();
    }

    // ------------------------------------------------------------------ tracing

    /** Files every side that has nothing behind it under the point where it starts, with the set on its right. */
    private static void collectEdges(ColumnSet columns, int chunkX, int chunkZ, ChunkMask mask,
                                     Map<Point, Integer> edges) {
        Map<Long, ChunkMask> chunks = columns.chunks();
        ChunkMask north = chunks.getOrDefault(ColumnSet.chunkKey(chunkX, chunkZ - 1), ChunkMask.EMPTY);
        ChunkMask south = chunks.getOrDefault(ColumnSet.chunkKey(chunkX, chunkZ + 1), ChunkMask.EMPTY);
        ChunkMask west = chunks.getOrDefault(ColumnSet.chunkKey(chunkX - 1, chunkZ), ChunkMask.EMPTY);
        ChunkMask east = chunks.getOrDefault(ColumnSet.chunkKey(chunkX + 1, chunkZ), ChunkMask.EMPTY);
        if (mask.equals(ChunkMask.FULL) && north.equals(ChunkMask.FULL) && south.equals(ChunkMask.FULL)
                && west.equals(ChunkMask.FULL) && east.equals(ChunkMask.FULL)) {
            return;
        }
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                if (!mask.contains(x, z)) {
                    continue;
                }
                int atX = (chunkX << 4) + x;
                int atZ = (chunkZ << 4) + z;
                if (!(z > 0 ? mask : north).contains(x, z - 1)) {
                    addEdge(edges, atX, atZ, EAST);
                }
                if (!(x < 15 ? mask : east).contains(x + 1, z)) {
                    addEdge(edges, atX + 1, atZ, SOUTH);
                }
                if (!(z < 15 ? mask : south).contains(x, z + 1)) {
                    addEdge(edges, atX + 1, atZ + 1, WEST);
                }
                if (!(x > 0 ? mask : west).contains(x - 1, z)) {
                    addEdge(edges, atX, atZ + 1, NORTH);
                }
            }
        }
    }

    private static void addEdge(Map<Point, Integer> edges, int x, int z, int direction) {
        edges.merge(new Point(x, z), 1 << direction, (a, b) -> a | b);
    }

    /** Takes one loop out of the edges, starting at its northernmost, then westernmost point. */
    private static Loop trace(TreeMap<Point, Integer> edges) {
        Point start = edges.firstKey();
        List<Point> corners = new ArrayList<>();
        Point at = start;
        int direction = -1;
        do {
            int leaving = edges.get(at);
            int next = direction < 0 ? Integer.numberOfTrailingZeros(leaving) : turn(leaving, direction);
            if (leaving == 1 << next) {
                edges.remove(at);
            } else {
                edges.put(at, leaving & ~(1 << next));
            }
            if (next != direction) {
                corners.add(at);
                direction = next;
            }
            at = new Point(at.x() + STEP_X[direction], at.z() + STEP_Z[direction]);
        } while (!at.equals(start));
        return new Loop(corners);
    }

    /** Right first, which stays with the same block where two blocks touch only at a corner. */
    private static int turn(int leaving, int direction) {
        for (int turn : new int[] {1, 0, 3}) {
            int next = direction + turn & 3;
            if ((leaving & 1 << next) != 0) {
                return next;
            }
        }
        throw new IllegalStateException("the outline is broken");
    }

    private static List<Area> assign(List<Loop> hulls, List<Loop> holes) {
        Map<Loop, List<Loop>> byHull = new HashMap<>();
        for (Loop hole : holes) {
            hulls.stream().filter(hull -> hull.surrounds(hole)).min(Comparator.comparingLong(Loop::signedArea))
                    .ifPresent(hull -> byHull.computeIfAbsent(hull, key -> new ArrayList<>()).add(hole));
        }
        return hulls.stream().map(hull -> new Area(hull, byHull.getOrDefault(hull, List.of()))).toList();
    }

    // ------------------------------------------------------------------ one loop

    /**
     * A closed line, by its corners. The set lies on the right of it, so hulls run clockwise on a map
     * and holes run the other way.
     *
     * @author Mark Gottschling on 12/23/2026
     */
    public record Loop(List<Point> corners) {

        public Loop {
            corners = List.copyOf(corners);
        }

        private Point corner(int index) {
            return corners.get(Math.floorMod(index, corners.size()));
        }

        /** From a corner to the next. */
        private int side(int index) {
            Point from = corner(index);
            Point to = corner(index + 1);
            return Math.abs(to.x() - from.x()) + Math.abs(to.z() - from.z());
        }

        /** Blocks of edge. */
        public int length() {
            int length = 0;
            for (int i = 0; i < corners.size(); i++) {
                length += side(i);
            }
            return length;
        }

        /** The columns inside. Negative for a hole. */
        public long signedArea() {
            long twice = 0;
            for (int i = 0; i < corners.size(); i++) {
                Point a = corner(i);
                Point b = corner(i + 1);
                twice += (long) a.x() * b.z() - (long) b.x() * a.z();
            }
            return twice / 2;
        }

        /** Whether a hole lies in this hull. */
        private boolean surrounds(Loop hole) {
            // the block to the right of the hole's first side is part of the set, and so of the hull
            Point from = hole.corner(0);
            Point to = hole.corner(1);
            int dx = Integer.signum(to.x() - from.x());
            int dz = Integer.signum(to.z() - from.z());
            double x = from.x() + (dx - dz) / 2.0;
            double z = from.z() + (dz + dx) / 2.0;
            boolean isInside = false;
            for (int i = 0; i < corners.size(); i++) {
                Point a = corner(i);
                Point b = corner(i + 1);
                // only sides that run north or south can lie east of the block
                if (a.x() == b.x() && a.x() > x && Math.min(a.z(), b.z()) < z && Math.max(a.z(), b.z()) > z) {
                    isInside = !isInside;
                }
            }
            return isInside;
        }

        // -------------------------------------------------------------- posts

        public List<Point> posts() {
            return posts(Set.of());
        }

        /**
         * Where the border gets a vertical line. Real corners always do. The edge of a circle is a
         * staircase, and a line at every step would look like a fence, so curves get evenly spaced ones.
         *
         * @param known corners that are real even if the outline only jumps by a block there
         */
        public List<Point> posts(Set<Point> known) {
            List<Integer> real = new ArrayList<>();
            for (int i = 0; i < corners.size(); i++) {
                if (corners.size() == 4 || known.contains(corner(i))
                        || side(i - 1) >= REAL_CORNER && side(i) >= REAL_CORNER) {
                    real.add(i);
                }
            }
            if (real.isEmpty()) {
                return spaced();
            }
            List<Point> posts = new ArrayList<>();
            for (int i = 0; i < real.size(); i++) {
                int from = real.get(i);
                int to = i + 1 < real.size() ? real.get(i + 1) : real.get(0) + corners.size();
                if (!isBesideOuterCorner(from, real)) {
                    posts.add(corner(from));
                }
                if (to - from > 1) {
                    int stretch = 0;
                    for (int side = from; side < to; side++) {
                        stretch += side(side);
                    }
                    int gaps = (stretch + POST_SPACING - 1) / POST_SPACING;
                    for (int gap = 1; gap < gaps; gap++) {
                        posts.add(along(from, Math.round((float) stretch * gap / gaps)));
                    }
                }
            }
            return posts;
        }

        /** Where parcels are out of line by a block or two, one line will do for the outer and the inner corner. */
        private boolean isBesideOuterCorner(int index, List<Integer> real) {
            return !isOuter(index) && (side(index - 1) < REAL_CORNER && isOuter(index - 1)
                    && real.contains(Math.floorMod(index - 1, corners.size()))
                    || side(index) < REAL_CORNER && isOuter(index + 1)
                    && real.contains(Math.floorMod(index + 1, corners.size())));
        }

        /** Whether the outline turns right, around the set. */
        private boolean isOuter(int index) {
            Point before = corner(index - 1);
            Point at = corner(index);
            Point after = corner(index + 1);
            return (long) (at.x() - before.x()) * (after.z() - at.z())
                    - (long) (at.z() - before.z()) * (after.x() - at.x()) > 0;
        }

        /** Fourfold, so that the posts of a circle face each other. */
        private List<Point> spaced() {
            int length = length();
            int count = (length + 4 * POST_SPACING - 1) / (4 * POST_SPACING) * 4;
            // the first corner starts the northernmost side
            int middle = side(0) / 2;
            List<Point> posts = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                Point post = along(0, middle + Math.round((float) length * i / count));
                if (!posts.contains(post)) {
                    posts.add(post);
                }
            }
            return posts;
        }

        /** The point so many blocks of edge after a corner. */
        private Point along(int corner, int distance) {
            int left = Math.floorMod(distance, length());
            int index = corner;
            while (left >= side(index)) {
                left -= side(index++);
            }
            Point from = corner(index);
            Point to = corner(index + 1);
            return new Point(from.x() + Integer.signum(to.x() - from.x()) * left,
                    from.z() + Integer.signum(to.z() - from.z()) * left);
        }
    }
}
