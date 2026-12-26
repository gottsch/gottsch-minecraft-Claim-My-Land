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
import java.util.Collection;
import java.util.List;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * A flat cut through the land of one estate, at the height where someone stands. It shows where the border
 * runs over the ground.
 *
 * @param y the height of its blocks' lower side
 *
 * @author Mark Gottschling on 12/23/2026
 */
public record Floor(int y, ColumnSet columns) {

    /**
     * All parcels share one floor, at the height of the border stone that was placed last, so that there is
     * no step between them. A parcel that does not reach that height has one of its own if a stone stands
     * on it.
     *
     * @param parcels of one estate, all in the same dimension
     * @param marks   the stones on that estate, the last one placed at the end
     */
    public static List<Floor> of(Collection<Parcel> parcels, List<BorderMark> marks) {
        List<BorderMark> here = marks.stream()
                .filter(mark -> parcels.stream().anyMatch(parcel -> parcel.id().equals(mark.parcelId()))).toList();
        if (here.isEmpty()) {
            return List.of();
        }
        int height = here.get(here.size() - 1).y();
        return group(parcels, parcel -> parcel.sharesHeight(height, height) ? Integer.valueOf(height)
                : here.stream().filter(mark -> parcel.id().equals(mark.parcelId())
                        && parcel.sharesHeight(mark.y(), mark.y())).map(BorderMark::y).reduce((a, b) -> b).orElse(null));
    }

    /** At one height, or as close to it as each parcel reaches. */
    public static List<Floor> near(Collection<Parcel> parcels, int y) {
        return group(parcels, parcel -> Math.max(parcel.minY(), Math.min(parcel.maxY(), y)));
    }

    /** @param height null if a parcel has no floor */
    private static List<Floor> group(Collection<Parcel> parcels, Function<Parcel, Integer> height) {
        TreeMap<Integer, ColumnSet.Builder> columns = new TreeMap<>();
        for (Parcel parcel : parcels) {
            Integer y = height.apply(parcel);
            if (y != null) {
                columns.computeIfAbsent(y, key -> new ColumnSet.Builder()).add(ColumnSet.of(parcel.footprint()));
            }
        }
        List<Floor> floors = new ArrayList<>();
        columns.forEach((y, builder) -> floors.add(new Floor(y, builder.build())));
        return floors;
    }
}
