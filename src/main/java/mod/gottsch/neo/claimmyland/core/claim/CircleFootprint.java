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
 * A circle, saved as the lowest corner of the square around it and its width. A width instead of a
 * radius allows even widths too, whose centre lies between blocks.
 * <p>
 * A column belongs to the circle if the middle of the column does. Only whole numbers are used, so
 * the server and every client always agree.
 *
 * @author Mark Gottschling on 12/21/2026
 */
public record CircleFootprint(int minX, int minZ, int width) implements Footprint {

    public CircleFootprint {
        if (width < 1) {
            throw new IllegalArgumentException("a footprint needs at least one column");
        }
    }

    @Override
    public Bounds bounds() {
        return new Bounds(minX, minZ, Math.addExact(minX, width - 1), Math.addExact(minZ, width - 1));
    }

    @Override
    public int rowStart(int z) {
        return hasRow(z) ? minX + (width - 1 - reach(z)) / 2 : 1;
    }

    @Override
    public int rowEnd(int z) {
        return hasRow(z) ? minX + (width - 1 + reach(z)) / 2 : 0;
    }

    private boolean hasRow(int z) {
        return z >= minZ && z - minZ < width;
    }

    /**
     * How far a row reaches from the centre line, in half blocks. The middles of the columns lie an
     * even number of half blocks from it if the width is odd, and an odd number if it is even.
     */
    private int reach(int z) {
        long dz = 2L * (z - minZ) + 1 - width;
        long left = (long) width * width - dz * dz;
        long root = (long) Math.sqrt(left);
        while (root * root > left) {
            root--;
        }
        while ((root + 1) * (root + 1) <= left) {
            root++;
        }
        return (int) ((root - (width - 1) & 1) == 0 ? root : root - 1);
    }

    @Override
    public Footprint inflate(int blocks) {
        return blocks == 0 ? this : new GrownCircle(this, blocks);
    }

    /**
     * Every column within reach of a circle: the circle, stretched by a square.
     *
     * @author Mark Gottschling on 12/21/2026
     */
    private record GrownCircle(CircleFootprint circle, int blocks) implements Footprint {

        @Override
        public Bounds bounds() {
            return circle.bounds().grow(blocks);
        }

        @Override
        public int rowStart(int z) {
            return hasRow(z) ? circle.rowStart(widestRow(z)) - blocks : 1;
        }

        @Override
        public int rowEnd(int z) {
            return hasRow(z) ? circle.rowEnd(widestRow(z)) + blocks : 0;
        }

        private boolean hasRow(int z) {
            return z >= circle.minZ - blocks && z <= circle.minZ + circle.width - 1 + blocks;
        }

        /** Of the circle's rows within reach, the one nearest its middle. All others fit inside it. */
        private int widestRow(int z) {
            int middle = circle.minZ + (circle.width - 1) / 2;
            return Math.max(z - blocks, Math.min(z + blocks, middle));
        }

        @Override
        public Footprint inflate(int more) {
            return new GrownCircle(circle, blocks + more);
        }
    }
}
