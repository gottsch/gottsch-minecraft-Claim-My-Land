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

import java.util.UUID;

/**
 * One piece of land belonging to an estate: a footprint and a height range. Never changes once made.
 *
 * @param name may be null
 * @param maxY inclusive, as is minY
 *
 * @author Mark Gottschling on 12/21/2026
 */
public record Parcel(UUID id, String name, String dimension, Footprint footprint, int minY, int maxY,
                     DeedBudget budget) {

    public Parcel {
        if (id == null || dimension == null || footprint == null || budget == null) {
            throw new IllegalArgumentException("a parcel needs an ID, a dimension, a footprint and a budget");
        }
        if (maxY < minY) {
            throw new IllegalArgumentException("the top is below the bottom");
        }
    }

    public int height() {
        return maxY - minY + 1;
    }

    /** In blocks. A long, since a large full-height parcel does not fit in an int. */
    public long volume() {
        return footprint.area() * height();
    }

    public boolean contains(int x, int y, int z) {
        return y >= minY && y <= maxY && footprint.contains(x, z);
    }

    public boolean sharesHeight(int otherMinY, int otherMaxY) {
        return minY <= otherMaxY && maxY >= otherMinY;
    }

    /** True if the two have at least one block in common. */
    public boolean overlaps(Parcel other) {
        return dimension.equals(other.dimension) && sharesHeight(other.minY, other.maxY)
                && footprint.overlaps(other.footprint);
    }

    /** True if the two overlap or share a face, so that land can run from one into the other. */
    public boolean connectsTo(Parcel other) {
        if (!dimension.equals(other.dimension)) {
            return false;
        }
        if (sharesHeight(other.minY, other.maxY)) {
            return footprint.touches(other.footprint);
        }
        return (maxY + 1 == other.minY || other.maxY + 1 == minY) && footprint.overlaps(other.footprint);
    }

    /** True if every block of this parcel is also in the other one. */
    public boolean isWithin(Parcel other) {
        return dimension.equals(other.dimension) && minY >= other.minY && maxY <= other.maxY
                && footprint.isWithin(other.footprint);
    }

    /** True if both cover exactly the same blocks and were described the same way. */
    public boolean isSameLand(Parcel other) {
        return dimension.equals(other.dimension) && minY == other.minY && maxY == other.maxY
                && footprint.equals(other.footprint);
    }

    public Parcel withName(String newName) {
        return new Parcel(id, newName, dimension, footprint, minY, maxY, budget);
    }

    public Parcel withBudget(DeedBudget newBudget) {
        return new Parcel(id, name, dimension, footprint, minY, maxY, newBudget);
    }

    public Parcel withLand(Footprint newFootprint, int newMinY, int newMaxY) {
        return new Parcel(id, name, dimension, newFootprint, newMinY, newMaxY, budget);
    }
}
