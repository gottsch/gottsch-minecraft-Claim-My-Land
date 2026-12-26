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

import mod.gottsch.neo.claimmyland.core.claim.Outline.Loop;
import mod.gottsch.neo.claimmyland.core.claim.Outline.Point;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * The lines that show the border of one or more parcels, as if they were one body. Parcels may differ
 * in height, so the body is cut into layers, each with its own outline. There is no line where two
 * parcels touch, except where the roof or floor of one meets the wall of another. That one closes the
 * shape: without it, the lines of the lower parcel would end in mid-air.
 *
 * @param layers     the walls, from the bottom up
 * @param edges      of floors and roofs
 * @param undersides the floors alone, from the bottom up
 *
 * @author Mark Gottschling on 12/23/2026
 */
public record Wireframe(List<Layer> layers, List<Edge> edges, List<Underside> undersides) {

    public static final Wireframe EMPTY = new Wireframe(List.of(), List.of(), List.of());

    /**
     * Walls that look the same all the way up.
     *
     * @param bottom the height of their lower edge
     * @param top    the height of their upper edge, which is one more than that of the highest block
     * @param posts  where they have a vertical line
     *
     * @author Mark Gottschling on 12/23/2026
     */
    public record Layer(int bottom, int top, Outline outline, List<Point> posts) {
        public Layer {
            posts = List.copyOf(posts);
        }
    }

    /**
     * A straight horizontal line. The first end has the lower X or Z.
     *
     * @author Mark Gottschling on 12/23/2026
     */
    public record Edge(int y, Point from, Point to) {
    }

    /**
     * Land with nothing of the same border below it.
     *
     * @author Mark Gottschling on 12/25/2026
     */
    public record Underside(int y, Outline outline) {
    }

    public Wireframe {
        layers = List.copyOf(layers);
        edges = List.copyOf(edges);
        undersides = List.copyOf(undersides);
    }

    /** @param parcels all in the same dimension */
    public static Wireframe of(Collection<Parcel> parcels) {
        TreeSet<Integer> heights = new TreeSet<>();
        for (Parcel parcel : parcels) {
            heights.add(parcel.minY());
            heights.add(parcel.maxY() + 1);
        }
        List<Layer> layers = new ArrayList<>();
        List<Edge> edges = new ArrayList<>();
        List<Underside> undersides = new ArrayList<>();
        ColumnSet below = ColumnSet.EMPTY;
        Outline outlineBelow = Outline.of(below);
        for (int y : heights) {
            Integer top = heights.higher(y);
            ColumnSet above = top == null ? ColumnSet.EMPTY : columnsAt(parcels, y);
            Outline outlineAbove = Outline.of(above);
            // where only one side has blocks, the whole of it is open, and its outline is known
            addEdges(edges, y, above.isEmpty() ? outlineBelow : Outline.of(below.minus(above)));
            Outline underside = below.isEmpty() ? outlineAbove : Outline.of(above.minus(below));
            addEdges(edges, y, underside);
            if (!underside.loops().isEmpty()) {
                undersides.add(new Underside(y, underside));
            }
            if (!above.isEmpty()) {
                layers.add(new Layer(y, top, outlineAbove, posts(outlineAbove, parcels, y)));
            }
            below = above;
            outlineBelow = outlineAbove;
        }
        return new Wireframe(layers, edges, undersides);
    }

    static ColumnSet columnsAt(Collection<Parcel> parcels, int y) {
        ColumnSet.Builder columns = new ColumnSet.Builder();
        for (Parcel parcel : parcels) {
            if (parcel.sharesHeight(y, y)) {
                columns.add(ColumnSet.of(parcel.footprint()));
            }
        }
        return columns.build();
    }

    /**
     * Where a straight side of a parcel ends there is a corner, however small the step beside it. All other turns
     * belong to a curve.
     */
    static List<Point> posts(Outline outline, Collection<Parcel> parcels, int y) {
        List<RectFootprint> rects = parcels.stream().filter(parcel -> parcel.sharesHeight(y, y)).map(Parcel::footprint)
                .filter(RectFootprint.class::isInstance).map(RectFootprint.class::cast).toList();
        List<Point> posts = new ArrayList<>();
        for (Loop loop : outline.loops()) {
            Set<Point> corners = new HashSet<>();
            for (Point corner : loop.corners()) {
                if (rects.stream().anyMatch(rect -> isOnSide(rect, corner))) {
                    corners.add(corner);
                }
            }
            List<Point> found = loop.posts(corners);
            posts.addAll(found);
            for (Point corner : loop.corners()) {
                if (corners.contains(corner) && !found.contains(corner) && isStep(parcels, corner, y)) {
                    posts.add(corner);
                }
            }
        }
        return posts;
    }

    static boolean isOnSide(RectFootprint rect, Point point) {
        int x = point.x() - rect.minX();
        int z = point.z() - rect.minZ();
        return x >= 0 && x <= rect.width() && z >= 0 && z <= rect.length()
                && (x == 0 || x == rect.width() || z == 0 || z == rect.length());
    }

    /** Whether parcels of different height meet there, so that a roof or floor has a corner that needs its line. */
    private static boolean isStep(Collection<Parcel> parcels, Point corner, int y) {
        return parcels.stream().filter(parcel -> parcel.sharesHeight(y, y) && touches(parcel.footprint(), corner))
                .mapToLong(parcel -> ((long) parcel.minY() << 32) + parcel.maxY()).distinct().count() > 1;
    }

    private static boolean touches(Footprint footprint, Point corner) {
        for (int x = corner.x() - 1; x <= corner.x(); x++) {
            if (footprint.contains(x, corner.z() - 1) || footprint.contains(x, corner.z())) {
                return true;
            }
        }
        return false;
    }

    /** All sides of a floor or roof, also those that lie against a wall that goes on: without them its lines end there. */
    private static void addEdges(List<Edge> edges, int y, Outline surface) {
        for (Loop loop : surface.loops()) {
            List<Point> corners = loop.corners();
            for (int i = 0; i < corners.size(); i++) {
                edges.add(edge(y, corners.get(i), corners.get((i + 1) % corners.size())));
            }
        }
    }

    private static Edge edge(int y, Point a, Point b) {
        return a.x() < b.x() || a.z() < b.z() ? new Edge(y, a, b) : new Edge(y, b, a);
    }
}
