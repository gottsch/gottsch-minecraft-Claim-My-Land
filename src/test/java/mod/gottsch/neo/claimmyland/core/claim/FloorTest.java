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

import java.util.List;

import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.ANN;
import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.BOB;
import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.box;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * At which height the border of an estate is shown on the ground, and which border stones count.
 *
 * @author Mark Gottschling on 12/23/2026
 */
class FloorTest {

    private final Parcel low = box(0, 0, 10, 10, 40, 69);
    private final Parcel high = box(10, 0, 10, 10, 60, 89);
    private final Parcel peak = box(20, 0, 10, 10, 80, 109);

    private static BorderMark stone(Parcel parcel, int y) {
        return new BorderMark(ANN, parcel.id(), y);
    }

    private static ColumnSet columns(Parcel... parcels) {
        ColumnSet.Builder columns = new ColumnSet.Builder();
        for (Parcel parcel : parcels) {
            columns.add(ColumnSet.of(parcel.footprint()));
        }
        return columns.build();
    }

    @Test
    void oneStoneGivesEveryParcelTheSameFloor() {
        assertEquals(List.of(), Floor.of(List.of(low, high), List.of()));
        assertEquals(List.of(new Floor(65, columns(low, high))),
                Floor.of(List.of(low, high), List.of(stone(low, 65))), "one floor without a seam");
        assertEquals(List.of(new Floor(50, columns(low))),
                Floor.of(List.of(low, high), List.of(stone(low, 50))), "the other parcel starts above it");
        assertEquals(List.of(), Floor.of(List.of(low), List.of(stone(peak, 90))), "a stone in another dimension");
    }

    @Test
    void theLastStoneDecides() {
        assertEquals(List.of(new Floor(62, columns(low, high))),
                Floor.of(List.of(low, high), List.of(stone(low, 65), stone(high, 62))));
        assertEquals(List.of(new Floor(65, columns(low, high))),
                Floor.of(List.of(low, high), List.of(stone(high, 62), stone(low, 65))));
        assertEquals(List.of(new Floor(65, columns(low, high)), new Floor(90, columns(peak))),
                Floor.of(List.of(low, high, peak), List.of(stone(peak, 90), stone(low, 65))), "too high for it");
    }

    @Test
    void whatIsInTheWayIsShownAtTheHeightOfThePreview() {
        assertEquals(List.of(new Floor(65, columns(low, high)), new Floor(80, columns(peak))),
                Floor.near(List.of(low, high, peak), 65));
        assertEquals(List.of(new Floor(69, columns(low))), Floor.near(List.of(low), 300));
    }

    @Test
    void anEstateRemembersOneStoneForEachViewerAndParcel() {
        Estate estate = TestWorld.estate(EstateType.PERSONAL, ANN, null, low, high);
        BorderMark bobs = new BorderMark(BOB, low.id(), 44);
        estate = estate.withBorderMark(stone(low, 50), true).withBorderMark(bobs, true)
                .withBorderMark(stone(high, 70), true);
        assertEquals(List.of(stone(low, 50), bobs, stone(high, 70)), estate.borderMarks());
        assertEquals(List.of(bobs, stone(high, 70), stone(low, 55)),
                estate.withBorderMark(stone(low, 55), true).borderMarks(), "a new one is the last one");
        assertEquals(List.of(stone(low, 55), bobs, stone(high, 70)),
                estate.withBorderMark(stone(low, 55), false).borderMarks(), "another one takes its place");
        assertEquals(List.of(stone(low, 50), bobs), estate.withParcels(List.of(low)).borderMarks());
        assertEquals(List.of(bobs), estate.withoutBorderMark(ANN, low.id()).withoutBorderMark(ANN, high.id()).borderMarks());
        assertEquals(List.of(stone(low, 50), stone(high, 70)), estate.borderMarksFor(ANN));
        assertEquals(List.of(bobs), estate.borderMarksFor(BOB));
        assertEquals(List.of(), estate.borderMarksFor(TestWorld.CAT));
        assertEquals(List.of(bobs), estate.withBorderMarks(List.of(bobs)).borderMarksFor(ANN), "the owner sees all");
    }
}
