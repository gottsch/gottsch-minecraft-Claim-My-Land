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

import mod.gottsch.neo.claimmyland.core.claim.Outline.Loop;
import mod.gottsch.neo.claimmyland.core.claim.Outline.Point;
import mod.gottsch.neo.claimmyland.core.claim.Outline;
import mod.gottsch.neo.claimmyland.core.claim.Wireframe.Edge;
import mod.gottsch.neo.claimmyland.core.claim.Wireframe.Layer;
import mod.gottsch.neo.claimmyland.core.claim.Wireframe.Underside;
import mod.gottsch.neo.claimmyland.core.claim.Wireframe;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Works out the lines to draw around one point of view: only what is in range, fading towards the edge of
 * it, and no line twice. Where two borders share a line, it gets the colour of whichever came first, since
 * two colours in one place would flicker.
 *
 * @author Mark Gottschling on 12/23/2026
 */
public final class BorderLines {

    /** In blocks. A line only fades from one end to the other, so long ones are cut. */
    private static final int PIECE = 16;
    /** The share of the range in which borders fade. */
    private static final double FADE = 0.25;

    /**
     * A line along one axis, between two corners of blocks.
     *
     * @param startAlpha from 0 to 1
     *
     * @author Mark Gottschling on 12/23/2026
     */
    public record Line(int x1, int y1, int z1, int x2, int y2, int z2, int rgb, float startAlpha, float endAlpha) {
    }

    private enum Axis {
        X, Y, Z
    }

    /**
     * An endless line. The two numbers are its place on the other two axes.
     *
     * @author Mark Gottschling on 12/23/2026
     */
    private record Track(Axis axis, int a, int b) {
    }

    private final double x;
    private final double y;
    private final double z;
    private final double range;
    /** The parts of each track that have a line already. */
    private final Map<Track, List<int[]>> drawn = new HashMap<>();

    public BorderLines(double x, double y, double z, double range) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.range = range;
    }

    /** The lines of a border that are in range, without those that an earlier border has. */
    public List<Line> add(Wireframe wireframe, int rgb, float alpha) {
        List<Line> lines = new ArrayList<>();
        for (Edge edge : wireframe.edges()) {
            addLevel(lines, edge.from(), edge.to(), edge.y(), rgb, alpha);
        }
        for (Layer layer : wireframe.layers()) {
            for (Point post : layer.posts()) {
                add(lines, new Track(Axis.Y, post.x(), post.z()), layer.bottom(), layer.top(), rgb, alpha);
            }
        }
        return lines;
    }

    /** The same for the edge of a floor. */
    public List<Line> add(Outline outline, int height, int rgb, float alpha) {
        List<Line> lines = new ArrayList<>();
        for (Loop loop : outline.loops()) {
            List<Point> corners = loop.corners();
            for (int i = 0; i < corners.size(); i++) {
                addLevel(lines, corners.get(i), corners.get((i + 1) % corners.size()), height, rgb, alpha);
            }
        }
        return lines;
    }

    /**
     * The corners and the bottom of a border as dashes. Those are for the parts that are behind or under blocks, and
     * show how deep a border goes and where it ends. Each is one block long and so is each gap, so that they can be
     * counted from the bottom up.
     */
    public List<Line> addDashes(Wireframe wireframe, int rgb, float alpha) {
        List<Line> dashes = new ArrayList<>();
        for (Underside underside : wireframe.undersides()) {
            for (Loop loop : underside.outline().loops()) {
                addDashes(dashes, loop.corners(), underside.y(), rgb, alpha);
            }
        }
        Map<Point, Integer> lowest = new HashMap<>();
        for (Layer layer : wireframe.layers()) {
            for (Point post : layer.posts()) {
                addDashes(dashes, new Track(Axis.Y, post.x(), post.z()), layer.bottom(), layer.top(),
                        lowest.computeIfAbsent(post, key -> layer.bottom()), rgb, alpha);
            }
        }
        return dashes;
    }

    /** Every other block on the way around, so that a dash meets every corner, and the steps of a circle have gaps too. */
    private void addDashes(List<Line> dashes, List<Point> corners, int height, int rgb, float alpha) {
        int walked = 0;
        for (int i = 0; i < corners.size(); i++) {
            Point from = corners.get(i);
            Point to = corners.get((i + 1) % corners.size());
            boolean isAlongX = from.z() == to.z();
            int start = isAlongX ? from.x() : from.z();
            int end = isAlongX ? to.x() : to.z();
            int first = start < end ? start - walked : start - 1 + walked;
            addDashes(dashes, level(from, to, height), Math.min(start, end), Math.max(start, end), first, rgb, alpha);
            walked += Math.abs(end - start);
        }
    }

    /** @param first any block on the track that has a dash. It need not be part of the stretch */
    private void addDashes(List<Line> dashes, Track track, int from, int to, int first, int rgb, float alpha) {
        for (int[] free : take(track, from, to)) {
            for (int block = free[0] + Math.floorMod(first - free[0], 2); block < free[1]; block += 2) {
                dashes.add(line(track, block, block + 1, rgb, alpha));
            }
        }
    }

    private static Track level(Point from, Point to, int height) {
        return from.z() == to.z() ? new Track(Axis.X, height, from.z()) : new Track(Axis.Z, from.x(), height);
    }

    private void addLevel(List<Line> lines, Point from, Point to, int height, int rgb, float alpha) {
        boolean isAlongX = from.z() == to.z();
        int start = isAlongX ? from.x() : from.z();
        int end = isAlongX ? to.x() : to.z();
        add(lines, level(from, to, height), Math.min(start, end), Math.max(start, end), rgb, alpha);
    }

    private void add(List<Line> lines, Track track, int from, int to, int rgb, float alpha) {
        for (int[] free : take(track, from, to)) {
            for (int piece = free[0]; piece < free[1]; ) {
                int next = Math.min(free[1], (Math.floorDiv(piece, PIECE) + 1) * PIECE);
                lines.add(line(track, piece, next, rgb, alpha));
                piece = next;
            }
        }
    }

    /** What is in range of a stretch, without the parts that have a line already. From now on, all of it has. */
    private List<int[]> take(Track track, int from, int to) {
        double away = switch (track.axis) {
            case X -> Math.hypot(track.a - y, track.b - z);
            case Y -> Math.hypot(track.a - x, track.b - z);
            case Z -> Math.hypot(track.a - x, track.b - y);
        };
        if (away >= range) {
            return List.of();
        }
        double middle = track.axis == Axis.X ? x : track.axis == Axis.Y ? y : z;
        double reach = Math.sqrt(range * range - away * away);
        int start = Math.max(from, (int) Math.floor(middle - reach));
        int end = Math.min(to, (int) Math.ceil(middle + reach));
        if (start >= end) {
            return List.of();
        }
        List<int[]> taken = drawn.computeIfAbsent(track, key -> new ArrayList<>());
        List<int[]> free = subtract(start, end, taken);
        taken.add(new int[] {start, end});
        return free;
    }

    /** What is left of a stretch without those that are taken. */
    private static List<int[]> subtract(int start, int end, List<int[]> taken) {
        List<int[]> free = new ArrayList<>(List.of(new int[] {start, end}));
        for (int[] other : taken) {
            List<int[]> left = new ArrayList<>();
            for (int[] part : free) {
                if (other[1] <= part[0] || other[0] >= part[1]) {
                    left.add(part);
                    continue;
                }
                if (other[0] > part[0]) {
                    left.add(new int[] {part[0], other[0]});
                }
                if (other[1] < part[1]) {
                    left.add(new int[] {other[1], part[1]});
                }
            }
            free = left;
        }
        return free;
    }

    private Line line(Track track, int start, int end, int rgb, float alpha) {
        return switch (track.axis) {
            case X -> line(start, track.a, track.b, end, track.a, track.b, rgb, alpha);
            case Y -> line(track.a, start, track.b, track.a, end, track.b, rgb, alpha);
            case Z -> line(track.a, track.b, start, track.a, track.b, end, rgb, alpha);
        };
    }

    private Line line(int x1, int y1, int z1, int x2, int y2, int z2, int rgb, float alpha) {
        return new Line(x1, y1, z1, x2, y2, z2, rgb, alpha * fade(x1, y1, z1), alpha * fade(x2, y2, z2));
    }

    private float fade(int px, int py, int pz) {
        double distance = Math.sqrt((px - x) * (px - x) + (py - y) * (py - y) + (pz - z) * (pz - z));
        return (float) Math.clamp((range - distance) / (range * FADE), 0, 1);
    }
}
