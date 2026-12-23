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
 * What a deed lets a player claim. A parcel keeps the budget of its deed, so that demolishing it
 * gives the same deed back.
 *
 * @param amount     blocks, or columns for {@link Kind#COLUMNS}
 * @param widestSide the most a parcel may measure along X or Z
 * @param width      only for {@link Kind#FIXED}, as are height and length
 *
 * @author Mark Gottschling on 12/21/2026
 */
public record DeedBudget(Kind kind, long amount, int widestSide, int width, int height, int length) {

    /**
     * How a deed is measured.
     *
     * @author Mark Gottschling on 12/21/2026
     */
    public enum Kind {
        /** The player spends blocks as they like. */
        BLOCKS,
        /** A full-height deed. Only the area counts. */
        COLUMNS,
        /** One set size, as in 2.x. */
        FIXED
    }

    public DeedBudget {
        if (kind == null || amount < 1 || widestSide < 1) {
            throw new IllegalArgumentException("a budget must allow at least one block");
        }
    }

    public static DeedBudget blocks(long amount, int widestSide) {
        return new DeedBudget(Kind.BLOCKS, amount, widestSide, 0, 0, 0);
    }

    public static DeedBudget columns(long amount, int widestSide) {
        return new DeedBudget(Kind.COLUMNS, amount, widestSide, 0, 0, 0);
    }

    public static DeedBudget fixed(int width, int height, int length) {
        return new DeedBudget(Kind.FIXED, (long) width * height * length, Math.max(width, length),
                width, height, length);
    }

    /** How much of the budget a shape uses, in the same unit as {@link #amount}. */
    public long used(Footprint footprint, int minY, int maxY) {
        return kind == Kind.COLUMNS ? footprint.area() : footprint.area() * (maxY - minY + 1L);
    }

    public boolean isTooWide(Footprint footprint) {
        Bounds bounds = footprint.bounds();
        return bounds.width() > widestSide || bounds.length() > widestSide;
    }

    /** A fixed deed fits only its own size. The others fit anything they can pay for. */
    public boolean fits(Footprint footprint, int minY, int maxY) {
        if (isTooWide(footprint)) {
            return false;
        }
        long used = used(footprint, minY, maxY);
        if (kind != Kind.FIXED) {
            return used <= amount;
        }
        Bounds bounds = footprint.bounds();
        return used == amount && bounds.width() == width && bounds.length() == length
                && maxY - minY + 1L == height;
    }

    /** Whether the deed is large enough to reclaim a parcel. The land keeps its own shape. */
    public boolean canReclaim(Parcel parcel) {
        return used(parcel.footprint(), parcel.minY(), parcel.maxY()) <= amount;
    }
}
