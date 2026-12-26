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
import mod.gottsch.neo.claimmyland.core.claim.Outline.Loop;
import mod.gottsch.neo.claimmyland.core.claim.Outline.Point;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Strips along the edges of the space around some parcels, one block wide and on each of the faces that meet
 * there, like angle brackets. They show that space without hiding what is behind its walls. Parcels that are
 * close together have one space between them. Where a smaller one ends at a larger one, it is closed as if it were
 * a box of its own, so that all brackets open towards the land they belong to.
 *
 * @param faces no two in the same plane
 *
 * @author Mark Gottschling on 12/25/2026
 */
public record Brackets(List<Face> faces) {

    public static final Brackets NONE = new Brackets(List.of());

    /** The lower one ends at the wall of the higher one, since that wall goes on above it. */
    private static final Comparator<Parcel> LARGEST_FIRST = Comparator
            .comparing((Parcel parcel) -> parcel.minY() - parcel.maxY())
            .thenComparing(parcel -> -parcel.footprint().area());

    public Brackets {
        faces = List.copyOf(faces);
    }

    /**
     * @param reach   how far the space goes beyond the parcels in every direction, up and down included
     * @param parcels all in the same dimension
     */
    public static Brackets around(int reach, Collection<Parcel> parcels) {
        List<Parcel> grown = grow(reach, parcels);
        TreeSet<Integer> heights = new TreeSet<>();
        for (Parcel parcel : grown) {
            heights.add(parcel.minY());
            heights.add(parcel.maxY() + 1);
        }
        Builder strips = new Builder();
        ColumnSet below = ColumnSet.EMPTY;
        for (int y : heights) {
            Integer top = heights.higher(y);
            ColumnSet above = top == null ? ColumnSet.EMPTY : Wireframe.columnsAt(grown, y);
            strips.addLevel(y, below.minus(above), y - 1);
            strips.addLevel(y, above.minus(below), y);
            if (!above.isEmpty()) {
                List<Parcel> here = grown.stream().filter(parcel -> parcel.sharesHeight(y, y)).toList();
                for (Point post : Wireframe.posts(Outline.of(above), here, y)) {
                    strips.addPost(post, y, top - y, here);
                }
            }
            below = above;
        }
        return new Brackets(strips.build());
    }

    static List<Parcel> grow(int reach, Collection<Parcel> parcels) {
        return parcels.stream().map(parcel -> parcel.withLand(parcel.footprint().inflate(reach),
                parcel.minY() - reach, parcel.maxY() + reach)).sorted(LARGEST_FIRST).toList();
    }

    /**
     * @author Mark Gottschling on 12/25/2026
     */
    private static final class Builder {

        /**
         * @author Mark Gottschling on 12/25/2026
         */
        private record Plane(Axis axis, int at) {
        }

        private static final int NOBODY = -1;

        private final Map<Plane, ColumnSet.Builder> planes = new LinkedHashMap<>();

        /**
         * The strips around one roof or floor, and those on the walls below or above it. Where a higher parcel goes
         * on beside it, that wall is the one between the two.
         *
         * @param wallY the height of the blocks right under the roof or on the floor
         */
        private void addLevel(int y, ColumnSet surface, int wallY) {
            for (Loop loop : Outline.of(surface).loops()) {
                List<Point> corners = loop.corners();
                for (int i = 0; i < corners.size(); i++) {
                    Point from = corners.get(i);
                    addSide(y, from, corners.get((i + 1) % corners.size()), wallY);
                    // where the outline turns inwards, both strips end a block short of each other
                    for (int x = from.x() - 1; x <= from.x(); x++) {
                        for (int z = from.z() - 1; z <= from.z(); z++) {
                            if (surface.contains(x, z)) {
                                add(Axis.Y, y, x, z, 1, 1);
                            }
                        }
                    }
                }
            }
        }

        /** The surface lies to the right of the way from one corner to the other. */
        private void addSide(int y, Point from, Point to, int wallY) {
            int x = Math.min(from.x(), to.x());
            int z = Math.min(from.z(), to.z());
            if (from.z() == to.z()) {
                int length = Math.abs(to.x() - from.x());
                add(Axis.Y, y, x, to.x() > from.x() ? z : z - 1, length, 1);
                add(Axis.Z, z, x, wallY, length, 1);
            } else {
                int length = Math.abs(to.z() - from.z());
                add(Axis.Y, y, to.z() > from.z() ? x - 1 : x, z, 1, length);
                add(Axis.X, x, z, wallY, length, 1);
            }
        }

        /** An upright strip on each wall that meets there. */
        private void addPost(Point post, int bottom, int height, List<Parcel> parcels) {
            for (int x = post.x() - 1; x <= post.x(); x++) {
                for (int z = post.z() - 1; z <= post.z(); z++) {
                    int otherX = 2 * post.x() - 1 - x;
                    int otherZ = 2 * post.z() - 1 - z;
                    int besideX = owner(parcels, otherX, z);
                    int besideZ = owner(parcels, x, otherZ);
                    if (owner(parcels, x, z) == NOBODY && besideX != NOBODY && besideZ != NOBODY
                            && owner(parcels, otherX, otherZ) != NOBODY && besideX != besideZ) {
                        // the outline turns inwards where one parcel ends at another: this is the end of the smaller one
                        add(Axis.X, post.x(), besideX > besideZ ? z : otherZ, bottom, 1, height);
                        add(Axis.Z, post.z(), besideX > besideZ ? otherX : x, bottom, 1, height);
                        return;
                    }
                }
            }
            for (int before = 1; before >= 0; before--) {
                int x = post.x() - before;
                int z = post.z() - before;
                if ((owner(parcels, x, post.z() - 1) == NOBODY) != (owner(parcels, x, post.z()) == NOBODY)) {
                    add(Axis.Z, post.z(), x, bottom, 1, height);
                }
                if ((owner(parcels, post.x() - 1, z) == NOBODY) != (owner(parcels, post.x(), z) == NOBODY)) {
                    add(Axis.X, post.x(), z, bottom, 1, height);
                }
            }
        }

        /** The place in the list of the largest parcel that has this column, or NOBODY. */
        private static int owner(List<Parcel> parcels, int x, int z) {
            for (int i = 0; i < parcels.size(); i++) {
                if (parcels.get(i).footprint().contains(x, z)) {
                    return i;
                }
            }
            return NOBODY;
        }

        private void add(Axis axis, int at, int first, int second, int width, int height) {
            planes.computeIfAbsent(new Plane(axis, at), key -> new ColumnSet.Builder())
                    .add(ColumnSet.of(new RectFootprint(first, second, width, height)));
        }

        private List<Face> build() {
            List<Face> faces = new ArrayList<>();
            planes.forEach((plane, sides) -> faces.add(new Face(plane.axis, plane.at, sides.build())));
            return faces;
        }
    }
}
