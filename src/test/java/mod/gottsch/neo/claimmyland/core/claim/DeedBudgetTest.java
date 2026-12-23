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

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The sizes promised in section 8 of the design plan.
 *
 * @author Mark Gottschling on 12/21/2026
 */
class DeedBudgetTest {

    private static final DeedBudget SMALL = DeedBudget.blocks(24 * 24 * 48, 48);
    private static final DeedBudget NATION = DeedBudget.columns(256 * 256, 512);

    private static boolean fits(DeedBudget budget, int width, int length, int height) {
        return budget.fits(new RectFootprint(-7, 90, width, length), -20, -20 + height - 1);
    }

    @Test
    void aSmallDeedCanTakeTheShapesInThePlan() {
        assertEquals(27_648, SMALL.amount());
        assertTrue(fits(SMALL, 24, 24, 48));
        assertTrue(fits(SMALL, 48, 36, 16));
        assertTrue(fits(SMALL, 16, 16, 108));
        assertFalse(fits(SMALL, 24, 24, 49), "one layer too many");
        assertFalse(fits(SMALL, 49, 10, 10), "too wide, though it could pay for it");
        assertFalse(fits(SMALL, 10, 49, 10), "too long, though it could pay for it");
    }

    @Test
    void aNationDeedCountsColumnsOnly() {
        assertTrue(fits(NATION, 256, 256, 384));
        assertTrue(fits(NATION, 512, 128, 384));
        assertFalse(fits(NATION, 257, 256, 1));
        assertFalse(fits(NATION, 513, 1, 1));
    }

    @Test
    void aCirclePaysOnlyForItsOwnColumns() {
        CircleFootprint circle = new CircleFootprint(0, 0, 26);
        assertTrue(26 * 26 * 48 > SMALL.amount());
        assertEquals(circle.area() * 48, SMALL.used(circle, 0, 47));
        assertTrue(SMALL.fits(circle, 0, 47));
    }

    @Test
    void aFixedDeedFitsOnlyItsOwnSize() {
        DeedBudget fixed = DeedBudget.fixed(16, 32, 20);
        assertTrue(fits(fixed, 16, 20, 32));
        assertFalse(fits(fixed, 20, 16, 32));
        assertFalse(fits(fixed, 16, 20, 31));
        assertFalse(fits(fixed, 8, 40, 32));
        assertFalse(fixed.fits(new CircleFootprint(0, 0, 16), 0, 31));
    }

    @Test
    void reclaimingNeedsTheVolumeButNotTheShape() {
        Parcel land = new Parcel(UUID.randomUUID(), null, "a", new RectFootprint(0, 0, 20, 20), 0, 19,
                DeedBudget.fixed(20, 20, 20));
        assertTrue(DeedBudget.fixed(20, 20, 20).canReclaim(land));
        assertTrue(DeedBudget.fixed(10, 20, 40).canReclaim(land));
        assertTrue(DeedBudget.blocks(8000, 5).canReclaim(land));
        assertFalse(DeedBudget.fixed(20, 19, 20).canReclaim(land));
        assertFalse(DeedBudget.fixed(3, 3, 3).canReclaim(land));
        assertTrue(DeedBudget.columns(400, 5).canReclaim(land));
        assertFalse(DeedBudget.columns(399, 5).canReclaim(land));
    }

    @Test
    void largeParcelsDoNotOverflow() {
        Parcel land = new Parcel(UUID.randomUUID(), null, "a", new RectFootprint(0, 0, 5000, 5000), -64, 319,
                DeedBudget.columns(25_000_000, 5000));
        assertEquals(9_600_000_000L, land.volume());
        assertEquals(9_600_000_000L, DeedBudget.fixed(5000, 384, 5000).amount());
    }
}
