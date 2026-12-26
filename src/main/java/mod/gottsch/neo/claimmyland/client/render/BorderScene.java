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

import mod.gottsch.neo.claimmyland.client.claim.ClientClaims;
import mod.gottsch.neo.claimmyland.client.claim.ClientPreview;
import mod.gottsch.neo.claimmyland.core.claim.Brackets;
import mod.gottsch.neo.claimmyland.core.claim.ColumnSet;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.EstateType;
import mod.gottsch.neo.claimmyland.core.claim.Face;
import mod.gottsch.neo.claimmyland.core.claim.Floor;
import mod.gottsch.neo.claimmyland.core.claim.Outline;
import mod.gottsch.neo.claimmyland.core.claim.Parcel;
import mod.gottsch.neo.claimmyland.core.claim.Wireframe;
import mod.gottsch.neo.claimmyland.network.EstateInfo;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Every border that a player sees in one dimension, however far away.
 *
 * @param borders of estates, the smallest first: where a zone ends at the edge of its nation, the line is the
 *                zone's
 * @param claims  what the player is about to claim, and which estates are in the way of that
 * @param fills   the floors of all of them, and strips along the edges of the gap around each. No two cover the
 *                same side of a block
 *
 * @author Mark Gottschling on 12/23/2026
 */
public record BorderScene(List<Border> borders, List<Border> claims, List<Fill> fills) {

    public static final BorderScene EMPTY = new BorderScene(List.of(), List.of(), List.of());

    /**
     * @param rims where the border runs over the ground
     *
     * @author Mark Gottschling on 12/23/2026
     */
    public record Border(Wireframe wireframe, List<Rim> rims, int rgb) {
    }

    /**
     * The edge of a floor.
     *
     * @author Mark Gottschling on 12/23/2026
     */
    public record Rim(Outline outline, int y, int rgb) {
    }

    /**
     * @author Mark Gottschling on 12/23/2026
     */
    public record Fill(Face face, int rgb) {
    }

    /**
     * Keeps the borders of estates that did not change, since a large one takes a moment to trace.
     *
     * @author Mark Gottschling on 12/23/2026
     */
    public static final class Tracer {

        /**
         * @author Mark Gottschling on 12/23/2026
         */
        private record Key(UUID estateId, String dimension) {
        }

        /**
         * @author Mark Gottschling on 12/23/2026
         */
        private record Traced(int revision, int gap, Wireframe wireframe, Brackets brackets) {
        }

        private Map<Key, Traced> traced = new HashMap<>();

        public BorderScene trace(ClientClaims claims, String dimension, UUID playerId) {
            if (!claims.isKnown()) {
                return EMPTY;
            }
            Map<Key, Traced> used = new HashMap<>();
            Builder scene = new Builder();
            // the height at which each estate meets the preview that it is in the way of
            Map<UUID, Integer> inTheWay = new HashMap<>();
            for (ClientPreview preview : claims.previews()) {
                Parcel land = preview.land();
                if (!land.dimension().equals(dimension)) {
                    continue;
                }
                int y = preview.preview().stone().getY();
                int rgb = preview.isRefused() ? BorderColors.REFUSED : BorderColors.of(preview.type());
                scene.add(scene.claims, Wireframe.of(List.of(land)), Floor.near(List.of(land), y), rgb);
                int gap = claims.settings().buffer(preview.type());
                scene.addBrackets(brackets(gap, List.of(land)), BorderColors.GAP);
                preview.inTheWay().forEach(id -> inTheWay.putIfAbsent(id, y));
            }
            List<Estate> estates = claims.estates().stream().map(EstateInfo::estate)
                    .sorted(Comparator.comparing((Estate estate) -> !inTheWay.containsKey(estate.id()))
                            .thenComparing(estate -> layer(estate.type())).thenComparing(Estate::id)).toList();
            int layer = -1;
            for (Estate estate : estates) {
                Integer y = inTheWay.get(estate.id());
                if (y == null && layer != layer(estate.type())) {
                    layer = layer(estate.type());
                    scene.placeBrackets();
                }
                List<Parcel> land = estate.parcels().stream()
                        .filter(parcel -> parcel.dimension().equals(dimension)).toList();
                if (land.isEmpty() || y == null && estate.borderMarks().isEmpty()) {
                    continue;
                }
                int gap = claims.settings().buffer(estate.type());
                Key key = new Key(estate.id(), dimension);
                Traced known = traced.get(key);
                Traced now = known != null && known.revision == estate.revision() && known.gap == gap ? known
                        : new Traced(estate.revision(), gap, Wireframe.of(land), brackets(gap, land));
                used.put(key, now);
                List<Floor> floors = y != null ? Floor.near(land, y) : Floor.of(land, estate.borderMarks());
                if (y != null) {
                    scene.add(scene.claims, now.wireframe, floors, BorderColors.IN_THE_WAY);
                    scene.addBrackets(now.brackets, BorderColors.IN_THE_WAY);
                } else {
                    scene.add(scene.borders, now.wireframe, floors,
                            BorderColors.of(estate.type(), playerId.equals(estate.ownerId())));
                    scene.addBrackets(now.brackets, BorderColors.GAP);
                }
            }
            scene.placeBrackets();
            traced = used;
            return new BorderScene(scene.borders, scene.claims, scene.fills);
        }

        private static Brackets brackets(int gap, List<Parcel> land) {
            return gap > 0 ? Brackets.around(gap, land) : Brackets.NONE;
        }

        private static int layer(EstateType type) {
            return switch (type) {
                case NATION -> 2;
                case ZONE -> 1;
                default -> 0;
            };
        }
    }

    /**
     * @author Mark Gottschling on 12/23/2026
     */
    private static final class Builder {

        /**
         * @author Mark Gottschling on 12/25/2026
         */
        private record Plane(Face.Axis axis, int at) {
        }

        private final List<Border> borders = new ArrayList<>();
        private final List<Border> claims = new ArrayList<>();
        private final List<Fill> fills = new ArrayList<>();
        private final List<Fill> brackets = new ArrayList<>();
        /** The sides of blocks that are filled already. */
        private final Map<Plane, ColumnSet> covered = new HashMap<>();

        private void add(List<Border> to, Wireframe wireframe, List<Floor> floors, int rgb) {
            List<Rim> rims = new ArrayList<>();
            for (Floor floor : floors) {
                rims.add(new Rim(Outline.of(floor.columns()), floor.y(), rgb));
                add(new Fill(Face.level(floor.y(), floor.columns()), rgb));
            }
            to.add(new Border(wireframe, rims, rgb));
        }

        private void add(Fill fill) {
            Plane plane = new Plane(fill.face.axis(), fill.face.at());
            ColumnSet before = covered.getOrDefault(plane, ColumnSet.EMPTY);
            ColumnSet free = fill.face.sides().minus(before);
            if (!free.isEmpty()) {
                fills.add(new Fill(new Face(plane.axis, plane.at, free), fill.rgb));
                covered.put(plane, new ColumnSet.Builder().add(before).add(free).build());
            }
        }

        private void addBrackets(Brackets around, int rgb) {
            around.faces().forEach(face -> brackets.add(new Fill(face, rgb)));
        }

        /** They give way to the floors so far, but not to those that follow: a citizen's go over the nation's. */
        private void placeBrackets() {
            brackets.forEach(this::add);
            brackets.clear();
        }
    }
}
