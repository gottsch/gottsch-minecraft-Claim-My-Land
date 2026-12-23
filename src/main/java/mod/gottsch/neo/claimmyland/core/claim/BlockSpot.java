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

/**
 * Where a block is.
 *
 * @author Mark Gottschling on 12/23/2026
 */
public record BlockSpot(String dimension, int x, int y, int z) implements Comparable<BlockSpot> {

    public BlockSpot {
        if (dimension == null) {
            throw new IllegalArgumentException("the dimension is missing");
        }
    }

    public boolean isIn(Parcel parcel) {
        return dimension.equals(parcel.dimension()) && parcel.contains(x, y, z);
    }

    @Override
    public int compareTo(BlockSpot other) {
        int order = dimension.compareTo(other.dimension);
        order = order != 0 ? order : Integer.compare(x, other.x);
        order = order != 0 ? order : Integer.compare(z, other.z);
        return order != 0 ? order : Integer.compare(y, other.y);
    }
}
