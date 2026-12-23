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
import java.util.TreeSet;

/**
 * Questions about several parcels taken together. The seams between them make no difference.
 *
 * @author Mark Gottschling on 12/21/2026
 */
public final class Coverage {

    private Coverage() {
    }

    /** The columns of a parcel that the others leave uncovered at any height the parcel reaches. */
    public static ColumnSet uncovered(Parcel parcel, Collection<Parcel> by) {
        List<Parcel> covers = new ArrayList<>();
        // cut the height range wherever a cover starts or ends, so that each slice is all or nothing
        TreeSet<Integer> starts = new TreeSet<>();
        starts.add(parcel.minY());
        for (Parcel cover : by) {
            if (cover.overlaps(parcel)) {
                if (parcel.isWithin(cover)) {
                    return ColumnSet.EMPTY;
                }
                covers.add(cover);
                if (cover.minY() > parcel.minY()) {
                    starts.add(cover.minY());
                }
                if (cover.maxY() < parcel.maxY()) {
                    starts.add(cover.maxY() + 1);
                }
            }
        }
        ColumnSet all = ColumnSet.of(parcel.footprint());
        if (covers.isEmpty()) {
            return all;
        }
        ColumnSet.Builder uncovered = new ColumnSet.Builder();
        for (int sliceY : starts) {
            List<Parcel> inSlice = covers.stream().filter(cover -> cover.sharesHeight(sliceY, sliceY)).toList();
            all.chunks().forEach((key, mask) -> {
                ChunkMask left = mask;
                for (Parcel cover : inSlice) {
                    if (left.isEmpty()) {
                        return;
                    }
                    left = left.minus(cover.footprint().mask(ColumnSet.chunkX(key), ColumnSet.chunkZ(key)));
                }
                uncovered.add(key, left);
            });
        }
        return uncovered.build();
    }

    /**
     * Sorts parcels into areas you can walk through without leaving them. Parcels in different
     * dimensions are never in the same area.
     */
    static List<List<Parcel>> areas(Collection<Parcel> parcels) {
        List<List<Parcel>> areas = new ArrayList<>();
        for (Parcel parcel : parcels) {
            List<Parcel> joined = new ArrayList<>();
            joined.add(parcel);
            areas.removeIf(area -> {
                boolean connects = area.stream().anyMatch(parcel::connectsTo);
                if (connects) {
                    joined.addAll(area);
                }
                return connects;
            });
            areas.add(joined);
        }
        return areas;
    }

    /** True if, in each dimension, all parcels lie in the same area of the others. */
    static boolean isInOneArea(Collection<Parcel> parcels, Collection<Parcel> of) {
        List<List<Parcel>> areas = areas(of);
        for (String dimension : parcels.stream().map(Parcel::dimension).distinct().toList()) {
            long touched = areas.stream()
                    .filter(area -> area.stream().anyMatch(cover -> cover.dimension().equals(dimension)
                            && parcels.stream().anyMatch(cover::overlaps)))
                    .count();
            if (touched > 1) {
                return false;
            }
        }
        return true;
    }
}
