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
 * A rectangle, saved as its lowest corner, width (X) and length (Z).
 *
 * @author Mark Gottschling on 12/21/2026
 */
public record RectFootprint(int minX, int minZ, int width, int length) implements Footprint {

    public RectFootprint {
        if (width < 1 || length < 1) {
            throw new IllegalArgumentException("a footprint needs at least one column");
        }
    }

    @Override
    public Bounds bounds() {
        return new Bounds(minX, minZ, Math.addExact(minX, width - 1), Math.addExact(minZ, length - 1));
    }

    @Override
    public int rowStart(int z) {
        return hasRow(z) ? minX : 1;
    }

    @Override
    public int rowEnd(int z) {
        return hasRow(z) ? minX + width - 1 : 0;
    }

    private boolean hasRow(int z) {
        return z >= minZ && z - minZ < length;
    }

    @Override
    public long area() {
        return (long) width * length;
    }

    @Override
    public Footprint inflate(int blocks) {
        return new RectFootprint(minX - blocks, minZ - blocks, width + 2 * blocks, length + 2 * blocks);
    }
}
