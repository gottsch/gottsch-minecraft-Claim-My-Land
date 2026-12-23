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

import mod.gottsch.neo.claimmyland.core.claim.ClaimRequest.Tool;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.ANN;
import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.BOB;
import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.CAT;
import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.NETHER;
import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.OVERWORLD;
import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.box;
import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.circle;
import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.estate;
import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.in;
import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.only;
import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.settings;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Every rule in sections 6 and 7 of the design plan.
 *
 * @author Mark Gottschling on 12/21/2026
 */
class ClaimRulesTest {

    private final TestWorld world = new TestWorld();
    private final EstateStore store = world.store;

    private Placing place(UUID player, Tool tool, Estate deedNation, Parcel parcel) {
        return world.rules().place(store,
                new ClaimRequest(player, tool, deedNation == null ? null : deedNation.id(), false, parcel));
    }

    private static List<Parcel> plus(Estate estate, Parcel... more) {
        List<Parcel> parcels = new ArrayList<>(estate.parcels());
        parcels.addAll(List.of(more));
        return parcels;
    }

    private static Estate open(Estate nation) {
        return nation.withAccess(nation.access().withNationAccess(NationAccess.OPEN));
    }

    // ------------------------------------------------------------------ which type may sit where

    @Test
    void deedsInTheWilderness() {
        assertEquals(EstateType.PERSONAL, place(ANN, Tool.PERSONAL_DEED, null, box(0, 0, 10, 10)).type());
        assertEquals(EstateType.NATION, place(ANN, Tool.NATION_DEED, null, box(0, 0, 100, 100)).type());
        for (Tool tool : List.of(Tool.CITIZEN_DEED, Tool.ZONE_MARKER, Tool.CITIZEN_MARKER)) {
            assertEquals(Reason.NOT_IN_NATION, place(ANN, tool, null, box(0, 0, 10, 10)).problem().reason());
        }
    }

    @Test
    void onlyOpsMakeParks() {
        Parcel land = box(0, 0, 10, 10);
        assertEquals(Reason.OPS_ONLY, place(ANN, Tool.PARK_DEED, null, land).problem().reason());
        assertEquals(EstateType.PARK, world.rules()
                .place(store, new ClaimRequest(ANN, Tool.PARK_DEED, null, true, land)).type());
    }

    @Test
    void aClosedNationTakesOnlyItsOwnCitizenDeeds() {
        Estate nation = world.claim(EstateType.NATION, ANN, null, box(0, 0, 100, 100));
        Estate other = world.claim(EstateType.NATION, CAT, null, box(300, 0, 100, 100));
        world.claim(EstateType.ZONE, ANN, nation, box(10, 10, 50, 50));
        Parcel land = box(20, 20, 10, 10);
        Placing own = place(BOB, Tool.CITIZEN_DEED, nation, land);
        assertEquals(EstateType.CITIZEN, own.type());
        assertEquals(nation.id(), own.nationId());
        assertEquals(Reason.NATION_CLOSED, place(BOB, Tool.CITIZEN_DEED, other, land).problem().reason());
        assertEquals(Reason.NATION_CLOSED, place(BOB, Tool.CITIZEN_DEED, null, land).problem().reason());
        assertEquals(Reason.NATION_CLOSED, place(BOB, Tool.PERSONAL_DEED, null, land).problem().reason());
        assertEquals(Reason.NATION_CLOSED, place(ANN, Tool.PERSONAL_DEED, null, land).problem().reason());
    }

    @Test
    void anOpenNationTakesEveryCitizenAndPersonalDeed() {
        Estate nation = world.change(open(world.claim(EstateType.NATION, ANN, null, box(0, 0, 100, 100))));
        Estate other = world.claim(EstateType.NATION, CAT, null, box(300, 0, 100, 100));
        world.claim(EstateType.ZONE, ANN, nation, box(10, 10, 50, 50));
        Parcel land = box(20, 20, 10, 10);
        for (Placing placing : List.of(place(BOB, Tool.CITIZEN_DEED, other, land),
                place(BOB, Tool.PERSONAL_DEED, null, land))) {
            assertEquals(EstateType.CITIZEN, placing.type());
            assertEquals(nation.id(), placing.nationId());
        }
    }

    @Test
    void deedsInANationNeedAZone() {
        Estate nation = world.change(open(world.claim(EstateType.NATION, ANN, null, box(0, 0, 100, 100))));
        world.claim(EstateType.ZONE, ANN, nation, box(10, 10, 20, 20));
        Parcel land = box(50, 50, 10, 10);
        assertEquals(Reason.OUTSIDE_ZONE, place(BOB, Tool.CITIZEN_DEED, nation, land).problem().reason());
        assertEquals(Reason.OUTSIDE_ZONE, place(BOB, Tool.PERSONAL_DEED, null, land).problem().reason());
        assertEquals(Reason.OUTSIDE_ZONE, place(ANN, Tool.CITIZEN_DEED, nation, land).problem().reason());
    }

    @Test
    void onlyTheNationsOwnerUsesTheMarker() {
        Estate nation = world.claim(EstateType.NATION, ANN, null, box(0, 0, 100, 100));
        Parcel land = box(50, 50, 10, 10);
        assertEquals(EstateType.ZONE, place(ANN, Tool.ZONE_MARKER, null, land).type());
        // a citizen straight in the nation, without a zone
        assertEquals(EstateType.CITIZEN, place(ANN, Tool.CITIZEN_MARKER, null, land).type());
        assertTrue(world.check(estate(EstateType.CITIZEN, ANN, nation, land)).isOk());
        assertEquals(Reason.NOT_NATION_OWNER, place(BOB, Tool.ZONE_MARKER, null, land).problem().reason());
        assertEquals(Reason.NOT_NATION_OWNER, place(BOB, Tool.CITIZEN_MARKER, null, land).problem().reason());
    }

    @Test
    void aClaimAcrossTheBorderIsRefusedWithTheFittingReason() {
        Estate nation = world.claim(EstateType.NATION, ANN, null, box(0, 0, 100, 100));
        // exactly half inside still counts as outside
        assertEquals(EstateType.PERSONAL, place(BOB, Tool.PERSONAL_DEED, null, box(-5, 0, 10, 10)).type());
        assertEquals(Reason.NATION_CLOSED,
                place(BOB, Tool.PERSONAL_DEED, null, box(-4, 0, 10, 10)).problem().reason());
        // brushing the border is an overlap, and the shared columns are to blame
        Problem problem = only(Reason.OVERLAPS, world.check(estate(EstateType.PERSONAL, BOB, null, box(-8, 0, 10, 10))));
        assertEquals(nation.id(), problem.otherId());
        assertEquals(ColumnSet.of(new RectFootprint(0, 0, 2, 10)), problem.columns());
    }

    @Test
    void noClaimIsEverPartlyInANation() {
        // without buffers, so that nothing but the border can stand in the way
        world.settings = settings(0, 0, 0, true);
        Estate nation = world.claim(EstateType.NATION, ANN, null, box(0, 0, 40, 40, 0, 100));
        world.claim(EstateType.ZONE, ANN, nation, box(0, 0, 40, 40, 0, 100));
        Set<Tool> outside = Set.of(Tool.PERSONAL_DEED, Tool.NATION_DEED, Tool.PARK_DEED);
        for (boolean isOpen : new boolean[]{false, true}) {
            if (isOpen) {
                world.change(open(nation));
            }
            int partly = 0;
            int allowed = 0;
            for (Tool tool : Tool.values()) {
                // a zone needs no zone around it, but may not lie on the one that is there
                boolean fitsInside = tool == Tool.CITIZEN_DEED || tool == Tool.CITIZEN_MARKER
                        || tool == Tool.PERSONAL_DEED && isOpen;
                for (int minY : new int[]{0, 91, 92, 100, 101}) {
                    for (int x = -11; x <= 41; x++) {
                        for (int z = -11; z <= 41; z++) {
                            boolean isInside = x >= 0 && x <= 30 && z >= 0 && z <= 30 && minY <= 91;
                            boolean isOutside = x <= -10 || x >= 40 || z <= -10 || z >= 40 || minY > 100;
                            Parcel land = box(x, z, 10, 10, minY, minY + 9);
                            Placing placing = world.rules().place(store, new ClaimRequest(ANN, tool, nation.id(), true, land));
                            boolean isAllowed = placing.problem() == null && world.check(estate(placing.type(), ANN,
                                    placing.nationId() == null ? null : nation, land)).isOk();
                            boolean expected = isInside ? fitsInside : isOutside && outside.contains(tool);
                            assertEquals(expected, isAllowed, tool + " at " + x + ", " + minY + ", " + z + ", open " + isOpen);
                            partly += isInside || isOutside ? 0 : 1;
                            allowed += isAllowed ? 1 : 0;
                        }
                    }
                }
            }
            assertTrue(partly > 10_000 && allowed > 10_000, partly + " partly, " + allowed + " allowed");
        }
    }

    @Test
    void aSeamDoesNotHideTheNation() {
        // each nation parcel holds only half of the claim, but together they hold all of it
        world.claim(EstateType.NATION, ANN, null, box(0, 0, 50, 50), box(50, 0, 50, 50));
        assertEquals(EstateType.ZONE, place(ANN, Tool.ZONE_MARKER, null, box(45, 0, 10, 10)).type());
    }

    @Test
    void oversizedRequestsAreRefusedBeforeMeasuring() {
        Parcel endless = new Parcel(UUID.randomUUID(), null, OVERWORLD,
                new CircleFootprint(-29_000_000, -29_000_000, 58_000_000), 0, 10, DeedBudget.blocks(27_648, 48));
        assertEquals(Reason.TOO_WIDE, place(ANN, Tool.PERSONAL_DEED, null, endless).problem().reason());
        Parcel outside = new Parcel(UUID.randomUUID(), null, OVERWORLD,
                new RectFootprint(Integer.MAX_VALUE - 5, 0, 5, 5), 0, 10, DeedBudget.blocks(27_648, 48));
        assertEquals(Reason.OUTSIDE_WORLD, place(ANN, Tool.PERSONAL_DEED, null, outside).problem().reason());
        assertTrue(world.check(estate(EstateType.PERSONAL, ANN, null, endless)).has(Reason.TOO_WIDE));
        assertTrue(world.check(estate(EstateType.PERSONAL, ANN, null, outside)).has(Reason.OUTSIDE_WORLD));
    }

    // ------------------------------------------------------------------ reclaiming

    @Test
    void reclaimingFollowsTheNationsAccessAndTheDeedsSize() {
        Estate nation = world.claim(EstateType.NATION, ANN, null, box(0, 0, 100, 100));
        Estate other = world.claim(EstateType.NATION, CAT, null, box(300, 0, 100, 100));
        Estate land = world.claim(EstateType.CITIZEN, BOB, nation, box(20, 20, 20, 20, 60, 79));
        DeedBudget same = DeedBudget.fixed(20, 20, 20);
        ClaimRules rules = world.rules();
        only(Reason.CANNOT_RECLAIM, rules.reclaim(store, land, Tool.CITIZEN_DEED, nation.id(), same));

        land = world.change(land.withRelinquished(true));
        assertTrue(rules.reclaim(store, land, Tool.CITIZEN_DEED, nation.id(), same).isOk());
        assertTrue(rules.reclaim(store, land, Tool.CITIZEN_DEED, nation.id(), DeedBudget.fixed(10, 20, 40)).isOk());
        only(Reason.DEED_TOO_SMALL,
                rules.reclaim(store, land, Tool.CITIZEN_DEED, nation.id(), DeedBudget.fixed(3, 3, 3)));
        only(Reason.NATION_CLOSED, rules.reclaim(store, land, Tool.CITIZEN_DEED, other.id(), same));
        only(Reason.NATION_CLOSED, rules.reclaim(store, land, Tool.PERSONAL_DEED, null, same));
        only(Reason.CANNOT_RECLAIM, rules.reclaim(store, land, Tool.NATION_DEED, null, same));

        world.change(open(nation));
        assertTrue(rules.reclaim(store, land, Tool.CITIZEN_DEED, other.id(), same).isOk());
        assertTrue(rules.reclaim(store, land, Tool.PERSONAL_DEED, null, same).isOk());
        only(Reason.DEED_TOO_SMALL, rules.reclaim(store, land, Tool.PERSONAL_DEED, null, DeedBudget.fixed(3, 3, 3)));
    }

    // ------------------------------------------------------------------ 1. limits

    @Test
    void theDeedMustPayForTheLand() {
        Parcel land = new Parcel(UUID.randomUUID(), null, OVERWORLD, new RectFootprint(0, 0, 24, 24), 0, 48,
                DeedBudget.blocks(27_648, 48));
        only(Reason.OVER_BUDGET, world.check(estate(EstateType.PERSONAL, ANN, null, land)));
        only(Reason.TOO_WIDE, world.check(estate(EstateType.PERSONAL, ANN, null,
                land.withLand(new RectFootprint(0, 0, 49, 2), 0, 10))));
        assertTrue(world.check(estate(EstateType.PERSONAL, ANN, null, land.withLand(land.footprint(), 0, 47))).isOk());
    }

    @Test
    void anOverdrawnClaimStillShowsItsNeighbours() {
        world.claim(EstateType.PERSONAL, BOB, null, box(20, 0, 10, 10));
        Parcel land = new Parcel(UUID.randomUUID(), null, OVERWORLD, new RectFootprint(0, 0, 24, 24), 0, 48,
                DeedBudget.blocks(27_648, 48));
        Verdict verdict = world.check(estate(EstateType.PERSONAL, ANN, null, land));
        assertEquals(List.of(Reason.OVER_BUDGET, Reason.OVERLAPS),
                verdict.problems().stream().map(Problem::reason).toList());
    }

    @Test
    void theServersLimits() {
        Map<EstateType, ClaimSettings.Limits> limits = new EnumMap<>(world.settings.limits());
        limits.put(EstateType.PERSONAL, new ClaimSettings.Limits(50, 2, 450));
        world.settings = new ClaimSettings(3, 10, 0, true, limits, world.settings.buildLimits());
        only(Reason.TOO_WIDE, world.check(estate(EstateType.PERSONAL, ANN, null, box(0, 0, 51, 1))));
        only(Reason.OUTSIDE_WORLD, world.check(estate(EstateType.PERSONAL, ANN, null, box(0, 0, 5, 5, -65, 0))));
        only(Reason.OUTSIDE_WORLD, world.check(estate(EstateType.PERSONAL, ANN, null, box(0, 0, 5, 5, 0, 320))));
        only(Reason.TOO_MUCH_AREA, world.check(estate(EstateType.PERSONAL, ANN, null, box(0, 0, 21, 22))));

        Estate home = world.claim(EstateType.PERSONAL, ANN, null, box(0, 0, 20, 20));
        only(Reason.TOO_MUCH_AREA, world.check(home.withParcels(plus(home, box(20, 0, 10, 10)))));
        // overlap within one estate counts once: 20 x 20 and 50 more
        Estate two = world.change(home.withParcels(plus(home, box(15, 0, 10, 10))));
        assertEquals(450, two.area());
        only(Reason.TOO_MANY_PARCELS, world.check(two.withParcels(plus(two, box(0, 0, 5, 5)))));
    }

    @Test
    void landThatIsAlreadyThereMayBreakTheLimits() {
        Estate huge = world.force(estate(EstateType.PERSONAL, ANN, null, box(0, 0, 900, 900)));
        world.change(huge.withName("castle"));
        Parcel land = huge.parcels().get(0);
        only(Reason.TOO_WIDE, world.check(huge.withParcels(List.of(land.withLand(new RectFootprint(0, 0, 901, 900), -64, 319)))));
        world.change(huge.withParcels(List.of(land.withLand(new RectFootprint(0, 0, 800, 800), -64, 319))));
    }

    @Test
    void anOversizedEstateMayMoveItsLandWhileItShrinks() {
        // 500,000 columns, where 300,000 are allowed
        Estate huge = world.force(estate(EstateType.PERSONAL, ANN, null, box(0, 0, 500, 500), box(500, 0, 500, 500)));
        Parcel left = huge.parcels().get(0);
        Parcel right = huge.parcels().get(1);
        world.change(huge.withParcels(List.of(left, right.withLand(new RectFootprint(505, 5, 490, 500), -64, 319))));
        Estate now = world.now(huge);
        only(Reason.TOO_MUCH_AREA, world.check(now.withParcels(
                List.of(left, right.withLand(new RectFootprint(505, 5, 491, 500), -64, 319)))));
    }

    // ------------------------------------------------------------------ 2. coverage

    @Test
    void zonesAndCitizensStayInsideTheNation() {
        Estate nation = world.claim(EstateType.NATION, ANN, null, box(0, 0, 100, 100, 0, 100));
        for (EstateType type : List.of(EstateType.ZONE, EstateType.CITIZEN)) {
            Problem problem = only(Reason.NOT_COVERED, world.check(estate(type, ANN, nation, box(95, 0, 10, 10, 0, 9))));
            assertEquals(ColumnSet.of(new RectFootprint(100, 0, 5, 10)), problem.columns());
            // too high: every column is to blame
            problem = only(Reason.NOT_COVERED, world.check(estate(type, ANN, nation, box(0, 0, 10, 10, 95, 101))));
            assertEquals(100, problem.columns().count());
            assertTrue(world.check(estate(type, ANN, nation, box(90, 90, 10, 10, 91, 100))).isOk());
        }
    }

    @Test
    void zonesAndCitizensMayStraddleASeam() {
        Estate nation = world.claim(EstateType.NATION, ANN, null, box(0, 0, 50, 50), box(50, 10, 80, 80));
        Estate zone = world.claim(EstateType.ZONE, ANN, nation, box(40, 15, 30, 20));
        world.claim(EstateType.CITIZEN, BOB, nation, box(45, 18, 10, 10));
        // above the seam there is no land: exactly those columns are uncovered
        Problem problem = only(Reason.NOT_COVERED, world.check(zone.withParcels(
                List.of(zone.parcels().get(0).withLand(new RectFootprint(40, 5, 30, 30), -64, 319)))));
        assertEquals(ColumnSet.of(new RectFootprint(50, 5, 20, 5)), problem.columns());
    }

    @Test
    void coverageLooksAtEveryHeight() {
        // the left half reaches from 0 to 60, the right half from 40 to 100
        Estate nation = world.claim(EstateType.NATION, ANN, null, box(0, 0, 50, 50, 0, 60), box(50, 0, 50, 50, 40, 100));
        assertTrue(world.check(estate(EstateType.ZONE, ANN, nation, box(40, 0, 20, 20, 40, 60))).isOk());
        Problem low = only(Reason.NOT_COVERED, world.check(estate(EstateType.ZONE, ANN, nation, box(40, 0, 20, 20, 39, 60))));
        assertEquals(ColumnSet.of(new RectFootprint(50, 0, 10, 20)), low.columns());
        Problem high = only(Reason.NOT_COVERED, world.check(estate(EstateType.ZONE, ANN, nation, box(40, 0, 20, 20, 40, 61))));
        assertEquals(ColumnSet.of(new RectFootprint(40, 0, 10, 20)), high.columns());
    }

    @Test
    void aZoneMayStandAcrossStackedParcels() {
        Estate nation = world.claim(EstateType.NATION, ANN, null, box(0, 0, 50, 50, 0, 60), box(0, 0, 50, 50, 61, 100));
        assertTrue(world.check(estate(EstateType.ZONE, ANN, nation, box(10, 10, 20, 20, 30, 90))).isOk());
    }

    @Test
    void aCitizenIsInOneZoneOrInNone() {
        Estate nation = world.claim(EstateType.NATION, ANN, null, box(0, 0, 100, 100));
        Estate west = world.claim(EstateType.ZONE, ANN, nation, box(0, 0, 30, 30));
        Estate east = world.claim(EstateType.ZONE, ANN, nation, box(30, 0, 30, 30));
        Problem half = only(Reason.HALF_IN_ZONE, world.check(estate(EstateType.CITIZEN, BOB, nation, box(20, 20, 10, 15))));
        assertEquals(west.id(), half.otherId());
        assertEquals(ColumnSet.of(new RectFootprint(20, 30, 10, 5)), half.columns());
        // two zones that touch, but have different names
        only(Reason.HALF_IN_ZONE, world.check(estate(EstateType.CITIZEN, BOB, nation, box(25, 0, 10, 10))));
        // the same place, once both parcels belong to one zone
        world.change(EstateChange.join(store, west, east));
        world.claim(EstateType.CITIZEN, BOB, nation, box(25, 0, 10, 10));
        world.claim(EstateType.CITIZEN, BOB, nation, box(70, 70, 10, 10));
    }

    @Test
    void aZoneLiesInOneConnectedPartOfTheNation() {
        Estate nation = world.claim(EstateType.NATION, ANN, null, box(0, 0, 50, 50), box(200, 0, 50, 50));
        Estate zone = estate(EstateType.ZONE, ANN, nation, box(0, 0, 10, 10), box(200, 0, 10, 10));
        only(Reason.ZONE_SPLIT, world.check(zone));
        // each outpost with a zone of its own is fine
        Estate here = world.claim(EstateType.ZONE, ANN, nation, box(0, 0, 10, 10));
        Estate there = world.claim(EstateType.ZONE, ANN, nation, box(200, 0, 10, 10));
        only(Reason.ZONE_SPLIT, world.rules().check(store, EstateChange.join(store, here, there)));
        // meeting at a corner is not connected
        Estate corner = world.claim(EstateType.NATION, BOB, null, box(0, 200, 20, 20), box(20, 220, 20, 20));
        only(Reason.ZONE_SPLIT, world.check(estate(EstateType.ZONE, BOB, corner, box(10, 210, 10, 10), box(20, 220, 10, 10))));
        // once a bridge is built it is
        world.change(nation.withParcels(plus(nation, box(50, 0, 150, 5))));
        world.change(EstateChange.join(store, here, there));
    }

    @Test
    void outpostsCanBeTurnedOff() {
        world.settings = settings(3, 10, 0, false);
        Estate nation = world.claim(EstateType.NATION, ANN, null, box(0, 0, 50, 50));
        only(Reason.NO_OUTPOSTS, world.check(nation.withParcels(plus(nation, box(100, 0, 50, 50)))));
        only(Reason.NO_OUTPOSTS, world.check(nation.withParcels(plus(nation, box(50, 50, 50, 50)))));
        world.change(nation.withParcels(plus(nation, box(50, 49, 50, 50))));
        // those that exist may stay, and the nation may still grow
        Estate old = world.force(estate(EstateType.NATION, BOB, null, box(0, 300, 20, 20), box(100, 300, 20, 20)));
        Estate grown = world.change(old.withParcels(plus(old, box(20, 300, 10, 20))));
        only(Reason.NO_OUTPOSTS, world.check(grown.withParcels(plus(grown, box(200, 300, 10, 20)))));
        // cutting the bridge would make an outpost too
        Estate bridged = world.claim(EstateType.NATION, CAT, null, box(0, 500, 20, 20), box(20, 500, 5, 5), box(25, 500, 20, 20));
        only(Reason.NO_OUTPOSTS, world.check(bridged.withParcels(List.of(bridged.parcels().get(0), bridged.parcels().get(2)))));
    }

    // ------------------------------------------------------------------ 3. overlap

    @Test
    void estatesDoNotOverlap() {
        Estate home = world.claim(EstateType.PERSONAL, ANN, null, box(0, 0, 10, 10, 0, 20));
        Problem problem = only(Reason.OVERLAPS, world.check(estate(EstateType.PERSONAL, ANN, null, box(8, 8, 10, 10, 20, 30))));
        assertEquals(ColumnSet.of(new RectFootprint(8, 8, 2, 2)), problem.columns());
        assertEquals(home.id(), problem.otherId());
        // parcels of one estate may, and a nation may not swallow a home
        world.change(home.withParcels(plus(home, box(5, 5, 10, 10, 0, 20))));
        assertTrue(world.check(estate(EstateType.NATION, ANN, null, box(-50, -50, 100, 100))).has(Reason.OVERLAPS));
    }

    @Test
    void circlesFitWhereSquaresDoNot() {
        world.settings = settings(0, 0, 0, true);
        world.claim(EstateType.PERSONAL, ANN, null, circle(0, 0, 40));
        assertTrue(world.check(estate(EstateType.PERSONAL, BOB, null, box(0, 0, 6, 6))).isOk());
        only(Reason.OVERLAPS, world.check(estate(EstateType.PERSONAL, BOB, null, box(0, 0, 7, 7))));
    }

    @Test
    void aZoneOfOneNationHasNoPlaceInAnother() {
        Estate a = world.claim(EstateType.NATION, ANN, null, box(0, 0, 50, 50));
        Estate b = world.claim(EstateType.NATION, ANN, null, box(50, 0, 50, 50));
        Verdict verdict = world.check(estate(EstateType.ZONE, ANN, a, box(45, 0, 10, 10)));
        assertEquals(List.of(Reason.NOT_COVERED, Reason.OVERLAPS),
                verdict.problems().stream().map(Problem::reason).toList());
        assertEquals(b.id(), verdict.problems().get(1).otherId());
    }

    // ------------------------------------------------------------------ 4. buffer

    /** Claims one parcel, then looks how close to it another may come, in all six directions. */
    private void assertGap(int gap, EstateType type, UUID owner, EstateType otherType, UUID otherOwner) {
        for (int order = 0; order < 2; order++) {
            TestWorld fresh = new TestWorld();
            fresh.settings = world.settings;
            EstateType first = order == 0 ? type : otherType;
            EstateType second = order == 0 ? otherType : type;
            fresh.claim(first, order == 0 ? owner : otherOwner, null, box(0, 0, 20, 20, 100, 119));
            UUID mover = order == 0 ? otherOwner : owner;
            int near = 20 + gap;
            int[][] places = {{near, 0, 0}, {-near, 0, 0}, {0, near, 0}, {0, -near, 0}, {0, 0, near}, {0, 0, -near}, {near, near, near}};
            for (int[] p : places) {
                Parcel land = box(p[0], p[2], 20, 20, 100 + p[1], 119 + p[1]);
                String text = first + " then " + second + " at " + java.util.Arrays.toString(p);
                assertTrue(fresh.check(estate(second, mover, null, land)).isOk(), text);
                Parcel closer = box(p[0] - Integer.signum(p[0]), p[2] - Integer.signum(p[2]), 20, 20,
                        100 + p[1] - Integer.signum(p[1]), 119 + p[1] - Integer.signum(p[1]));
                assertFalse(fresh.check(estate(second, mover, null, closer)).isOk(), text + ", one closer");
            }
        }
    }

    @Test
    void whoNeedsAGap() {
        EstateType personal = EstateType.PERSONAL;
        EstateType nation = EstateType.NATION;
        assertGap(3, personal, ANN, personal, BOB);
        assertGap(0, personal, ANN, personal, ANN);
        assertGap(10, nation, ANN, nation, BOB);
        assertGap(0, nation, ANN, nation, ANN);
        assertGap(10, nation, ANN, personal, BOB);
        assertGap(10, nation, ANN, personal, ANN);
        assertGap(0, EstateType.PARK, null, EstateType.PARK, null);
        assertGap(0, EstateType.PARK, ANN, EstateType.PARK, null);
        assertGap(3, EstateType.PARK, null, personal, ANN);
        assertGap(10, EstateType.PARK, null, nation, ANN);
    }

    @Test
    void theReserveKeepsOnlyOtherNationsAway() {
        world.settings = settings(3, 10, 60, true);
        assertGap(60, EstateType.NATION, ANN, EstateType.NATION, BOB);
        assertGap(0, EstateType.NATION, ANN, EstateType.NATION, ANN);
        assertGap(10, EstateType.NATION, ANN, EstateType.PERSONAL, BOB);
    }

    @Test
    void gapsInsideANation() {
        Estate nation = world.claim(EstateType.NATION, ANN, null, box(0, 0, 100, 100));
        world.claim(EstateType.ZONE, ANN, nation, box(0, 0, 50, 50));
        // zones of one nation touch each other and the border
        world.claim(EstateType.ZONE, ANN, nation, box(50, 0, 50, 50));
        world.claim(EstateType.CITIZEN, BOB, nation, box(0, 0, 10, 10));
        world.claim(EstateType.CITIZEN, BOB, nation, box(10, 0, 10, 10));
        only(Reason.TOO_CLOSE, world.check(estate(EstateType.CITIZEN, CAT, nation, box(22, 0, 10, 10))));
        world.claim(EstateType.CITIZEN, CAT, nation, box(23, 0, 10, 10));
    }

    @Test
    void neighbouringNationsOfOneOwnerDoNotDisturbTheirCitizens() {
        Estate a = world.claim(EstateType.NATION, ANN, null, box(0, 0, 50, 50));
        Estate b = world.claim(EstateType.NATION, ANN, null, box(50, 0, 50, 50));
        world.claim(EstateType.ZONE, ANN, b, box(50, 0, 50, 50));
        world.claim(EstateType.CITIZEN, BOB, a, box(40, 0, 10, 10));
        // but the citizens of the two keep their own gap
        only(Reason.TOO_CLOSE, world.check(estate(EstateType.CITIZEN, CAT, b, box(52, 0, 10, 10))));
        world.claim(EstateType.CITIZEN, CAT, b, box(53, 0, 10, 10));
    }

    @Test
    void tooCloseNamesTheColumns() {
        world.claim(EstateType.PERSONAL, BOB, null, box(12, 4, 10, 10));
        Problem problem = only(Reason.TOO_CLOSE, world.check(estate(EstateType.PERSONAL, ANN, null, box(0, 0, 10, 10))));
        assertEquals(ColumnSet.of(new RectFootprint(9, 1, 1, 9)), problem.columns());
    }

    @Test
    void theOrderOfClaimsDoesNotMatter() {
        java.util.Random random = new java.util.Random(5);
        int refused = 0;
        for (int i = 0; i < 4000; i++) {
            Estate a = estate(EstateType.PERSONAL, ANN, null, in(OVERWORLD, FootprintTest.randomShape(random, 14, 14), 0, 5));
            int low = random.nextInt(12) - 3;
            Estate b = estate(EstateType.PERSONAL, BOB, null, in(OVERWORLD, FootprintTest.randomShape(random, 14, 14), low, low + 2));
            TestWorld first = new TestWorld();
            first.force(a);
            TestWorld second = new TestWorld();
            second.force(b);
            boolean fits = first.check(b).isOk();
            assertEquals(fits, second.check(a).isOk(), a + " and " + b);
            refused += fits ? 0 : 1;
        }
        assertTrue(refused > 1000 && refused < 3500, "refused " + refused);
    }

    // ------------------------------------------------------------------ 5. dependents

    @Test
    void aNationKeepsTheLandItsTenantsUse() {
        Estate nation = world.claim(EstateType.NATION, ANN, null, box(0, 0, 50, 50), box(50, 0, 50, 50), box(0, 50, 50, 50));
        Estate citizen = world.claim(EstateType.CITIZEN, BOB, nation, box(45, 0, 10, 10));
        Parcel left = nation.parcels().get(0);
        Parcel right = nation.parcels().get(1);
        Parcel unused = nation.parcels().get(2);
        Problem problem = only(Reason.LAND_IN_USE, world.check(nation.withParcels(List.of(left, unused))));
        assertEquals(citizen.id(), problem.otherId());
        assertEquals(ColumnSet.of(new RectFootprint(50, 0, 5, 10)), problem.columns());
        // shrinking
        only(Reason.LAND_IN_USE, world.check(nation.withParcels(List.of(left, unused, right.withLand(new RectFootprint(54, 0, 46, 50), -64, 319)))));
        only(Reason.LAND_IN_USE, world.check(nation.withParcels(List.of(left, unused, right.withLand(right.footprint(), -63, 319)))));
        // splitting it off
        Estate split = estate(EstateType.NATION, ANN, null, right);
        only(Reason.LAND_IN_USE, world.check(nation.withParcels(List.of(left, unused)), split));
        // the unused parcel can go
        world.change(nation.withParcels(List.of(left, right)));
        // so can one that another parcel stands in for
        Estate doubled = world.change(world.now(nation).withParcels(List.of(left, right, box(50, 0, 50, 50))));
        world.change(doubled.withParcels(List.of(left, doubled.parcels().get(2))));
    }

    @Test
    void aBridgeUnderAZoneStays() {
        Estate nation = world.claim(EstateType.NATION, ANN, null, box(0, 0, 20, 20), box(20, 0, 20, 20), box(40, 0, 20, 20));
        world.claim(EstateType.ZONE, ANN, nation, box(0, 0, 10, 10), box(50, 0, 10, 10));
        only(Reason.LAND_IN_USE, world.check(nation.withParcels(List.of(nation.parcels().get(0), nation.parcels().get(2)))));
    }

    @Test
    void demolishingANationTakesItsTenantsAlong() {
        Estate nation = world.claim(EstateType.NATION, ANN, null, box(0, 0, 100, 100));
        world.claim(EstateType.ZONE, ANN, nation, box(0, 0, 50, 50));
        world.claim(EstateType.CITIZEN, BOB, nation, box(0, 0, 10, 10));
        Estate elsewhere = world.claim(EstateType.PERSONAL, BOB, null, box(200, 0, 10, 10));
        Verdict verdict = world.rules().check(store, new EstateChange(List.of(), Set.of(nation.id())));
        assertEquals(List.of(Reason.LAND_IN_USE, Reason.LAND_IN_USE), verdict.problems().stream().map(Problem::reason).toList());
        world.change(EstateChange.demolish(store, nation.id()));
        assertEquals(List.of(elsewhere), List.copyOf(store.all()));
    }

    @Test
    void removingAZoneKeepsItsCitizens() {
        Estate nation = world.claim(EstateType.NATION, ANN, null, box(0, 0, 100, 100));
        Estate zone = world.claim(EstateType.ZONE, ANN, nation, box(0, 0, 50, 50));
        Estate citizen = world.claim(EstateType.CITIZEN, BOB, nation, box(10, 10, 20, 20));
        Parcel land = zone.parcels().get(0);
        Problem problem = only(Reason.HALF_IN_ZONE, world.check(zone.withParcels(List.of(land.withLand(new RectFootprint(0, 0, 50, 25), -64, 319)))));
        assertEquals(citizen.id(), problem.estateId());
        // shrinking until the citizen is completely outside is as good as removing it
        assertTrue(world.check(zone.withParcels(List.of(land.withLand(new RectFootprint(0, 0, 50, 10), -64, 319)))).isOk());
        world.change(EstateChange.demolish(store, zone.id()));
        assertEquals(EstateType.CITIZEN, store.find(OVERWORLD, 15, 64, 15).orElseThrow().estate().type());
        // a new zone must take in the whole citizen or none of it
        only(Reason.HALF_IN_ZONE, world.check(estate(EstateType.ZONE, ANN, nation, box(0, 0, 15, 50))));
        world.claim(EstateType.ZONE, ANN, nation, box(5, 5, 30, 30));
    }

    @Test
    void aZoneThatMovesToAnotherNationKeepsNoHalfCitizens() {
        // two nations that share land, as only an old world can have them, so that the zone fits in both
        Estate a = world.force(estate(EstateType.NATION, ANN, null, box(0, 0, 100, 100)));
        Estate b = world.force(estate(EstateType.NATION, ANN, null, box(0, 0, 100, 100)));
        Estate large = world.force(estate(EstateType.ZONE, ANN, a, box(0, 0, 50, 50)));
        world.force(estate(EstateType.ZONE, ANN, a, box(0, 0, 15, 50)));
        Estate citizen = world.force(estate(EstateType.CITIZEN, BOB, a, box(10, 10, 10, 10)));
        // the citizen was wholly in the large zone. Without it, only the narrow one is left, and that holds half
        Problem problem = world.check(large.withNation(b.id())).problems().stream()
                .filter(p -> p.reason() == Reason.HALF_IN_ZONE).findFirst().orElseThrow();
        assertEquals(citizen.id(), problem.estateId());
        assertEquals(ColumnSet.of(new RectFootprint(15, 10, 5, 10)), problem.columns());
    }

    // ------------------------------------------------------------------ several parcels, one estate

    @Test
    void anEstateStaysInItsDimension() {
        Estate home = world.claim(EstateType.PERSONAL, ANN, null, box(0, 0, 10, 10));
        Estate cave = world.claim(EstateType.PERSONAL, ANN, null, in(NETHER, new RectFootprint(0, 0, 10, 10), 30, 60));
        only(Reason.OTHER_DIMENSION, world.rules().check(store, EstateChange.join(store, home, cave)));
        only(Reason.OTHER_DIMENSION, world.check(home.withParcels(plus(home, in(NETHER, new RectFootprint(50, 0, 5, 5), 30, 60)))));
        only(Reason.OTHER_DIMENSION, world.check(estate(EstateType.PERSONAL, BOB, null, box(90, 0, 5, 5), in(NETHER, new RectFootprint(90, 0, 5, 5), 30, 60))));
    }

    @Test
    void anOldEstateInTwoDimensionsKeepsWorking() {
        Estate nation = world.force(estate(EstateType.NATION, ANN, null, box(0, 0, 50, 50), in(NETHER, new RectFootprint(0, 0, 50, 50), 0, 120)));
        Estate zone = world.claim(EstateType.ZONE, ANN, nation, in(NETHER, new RectFootprint(0, 0, 50, 50), 0, 120));
        world.claim(EstateType.CITIZEN, BOB, nation, in(NETHER, new RectFootprint(5, 5, 9, 9), 40, 50));
        world.change(EstateChange.transfer(store, nation.id(), CAT, AccessPolicy::startingFor));
        // a zone that spans both came from 2.x too, and each side lies in one area
        Estate both = world.force(world.now(zone).withParcels(plus(world.now(zone), box(0, 0, 5, 5))));
        world.change(both.withParcels(List.of(both.parcels().get(0), both.parcels().get(1), box(5, 0, 5, 5))));
        // the half in the Nether is still in use, by the zone and by the citizen
        Estate now = world.now(nation);
        assertEquals(List.of(Reason.LAND_IN_USE, Reason.LAND_IN_USE), world.check(now.withParcels(List.of(now.parcels().get(0))))
                .problems().stream().map(Problem::reason).toList());
    }

    @Test
    void transferringMovesTheZonesButNotTheCitizens() {
        Estate nation = world.claim(EstateType.NATION, ANN, null, box(0, 0, 100, 100));
        nation = world.change(open(nation).withAccess(open(nation).access().withPlayers(Set.of(BOB)).withBlacklist(Set.of(CAT))));
        Estate zone = world.claim(EstateType.ZONE, ANN, nation, box(0, 0, 50, 50));
        Estate citizen = world.claim(EstateType.CITIZEN, BOB, nation, box(0, 0, 10, 10));
        // CAT has a home right beside a nation that is about to be CAT's: nothing to object to
        world.force(estate(EstateType.PERSONAL, CAT, null, box(101, 0, 10, 10)));
        world.change(EstateChange.transfer(store, nation.id(), CAT, AccessPolicy::startingFor));
        assertEquals(CAT, world.now(nation).ownerId());
        assertEquals(CAT, world.now(zone).ownerId());
        assertEquals(BOB, world.now(citizen).ownerId());
        assertEquals(nation.id(), world.now(citizen).nationId());
        assertEquals("nation", world.now(nation).name());
        assertEquals(AccessPolicy.startingFor(EstateType.NATION).withNationAccess(NationAccess.OPEN), world.now(nation).access());
    }

    @Test
    void joiningNationsTakesTheirTenantsAlong() {
        Estate a = world.claim(EstateType.NATION, ANN, null, box(0, 0, 50, 50));
        Estate b = world.claim(EstateType.NATION, ANN, null, box(50, 0, 50, 50));
        Estate zone = world.claim(EstateType.ZONE, ANN, b, box(50, 0, 30, 30));
        Estate citizen = world.claim(EstateType.CITIZEN, BOB, b, box(55, 5, 10, 10));
        world.change(EstateChange.join(store, a, b));
        assertEquals(a.id(), world.now(zone).nationId());
        assertEquals(a.id(), world.now(citizen).nationId());
        // the zone can now grow across the old border
        world.change(world.now(zone).withParcels(List.of(zone.parcels().get(0).withLand(new RectFootprint(30, 0, 50, 30), -64, 319))));
    }

    @Test
    void relinquishingGivesEachParcelItsOwnEstate() {
        Estate nation = world.claim(EstateType.NATION, ANN, null, box(0, 0, 100, 100));
        Estate citizen = world.claim(EstateType.CITIZEN, BOB, nation, box(0, 0, 10, 10), box(10, 0, 10, 10));
        world.change(new EstateChange(List.of(
                estate(EstateType.CITIZEN, BOB, nation, citizen.parcels().get(0)).withRelinquished(true),
                estate(EstateType.CITIZEN, BOB, nation, citizen.parcels().get(1)).withRelinquished(true)), Set.of(citizen.id())));
        assertEquals(2, store.tenants(nation.id()).size());
    }

    @Test
    void upgradingChecksTheNewLand() {
        Estate home = world.claim(EstateType.PERSONAL, ANN, null, box(0, 0, 10, 10));
        Estate neighbour = world.claim(EstateType.PERSONAL, BOB, null, box(20, 0, 10, 10));
        Parcel land = home.parcels().get(0);
        Problem problem = only(Reason.TOO_CLOSE, world.check(home.withParcels(List.of(land.withLand(new RectFootprint(0, 0, 18, 10), -64, 319)))));
        assertEquals(neighbour.id(), problem.otherId());
        assertEquals(ColumnSet.of(new RectFootprint(17, 0, 1, 10)), problem.columns());
        world.change(home.withParcels(List.of(land.withLand(new RectFootprint(-10, 0, 27, 10), -64, 319))));
    }

    @Test
    void onlyNewLandIsJudged() {
        // two homes that stand closer than the buffer allows, as an old world may have them
        Estate a = world.force(estate(EstateType.PERSONAL, ANN, null, box(0, 0, 10, 10)));
        world.force(estate(EstateType.PERSONAL, BOB, null, box(11, 0, 10, 10)));
        Estate citizen;
        Estate nation = world.force(estate(EstateType.NATION, CAT, null, box(100, 0, 20, 20), box(130, 0, 20, 20)));
        // and a citizen that sticks out of its nation
        citizen = world.force(estate(EstateType.CITIZEN, BOB, nation, box(115, 0, 10, 10)));
        world.change(a.withName("home"));
        world.change(a.withParcels(List.of(a.parcels().get(0).withLand(new RectFootprint(0, 0, 10, 8), -64, 319))));
        world.change(citizen.withName("shed"));
        world.change(nation.withParcels(List.of(nation.parcels().get(0))));
        // moving the citizen's border outwards is new land
        assertTrue(world.check(citizen.withParcels(List.of(citizen.parcels().get(0).withLand(new RectFootprint(115, 0, 11, 10), -64, 319))))
                .has(Reason.NOT_COVERED));
    }

    @Test
    void checkingChangesNothing() {
        Estate home = world.claim(EstateType.PERSONAL, ANN, null, box(0, 0, 10, 10));
        world.rules().check(store, EstateChange.demolish(store, home.id()));
        world.check(estate(EstateType.PERSONAL, BOB, null, box(100, 0, 10, 10)));
        assertEquals(List.of(home), List.copyOf(store.all()));
        assertEquals(List.of(), store.verify());
    }
}
