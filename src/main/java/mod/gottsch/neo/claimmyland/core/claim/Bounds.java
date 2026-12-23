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
 * A rectangle of block columns seen from above. All edges are inclusive.
 *
 * @author Mark Gottschling on 12/21/2026
 */
public record Bounds(int minX, int minZ, int maxX, int maxZ) {

    public Bounds {
        if (maxX < minX || maxZ < minZ) {
            throw new IllegalArgumentException("bounds are inside out");
        }
    }

    public int width() {
        return maxX - minX + 1;
    }

    public int length() {
        return maxZ - minZ + 1;
    }

    public boolean intersects(Bounds other) {
        return minX <= other.maxX && maxX >= other.minX && minZ <= other.maxZ && maxZ >= other.minZ;
    }

    public Bounds grow(int blocks) {
        return new Bounds(
                Math.subtractExact(minX, blocks), Math.subtractExact(minZ, blocks),
                Math.addExact(maxX, blocks), Math.addExact(maxZ, blocks));
    }

    /** How many chunks the rectangle reaches into. */
    public long chunkCount() {
        return (long) ((maxX >> 4) - (minX >> 4) + 1) * ((maxZ >> 4) - (minZ >> 4) + 1);
    }
}
