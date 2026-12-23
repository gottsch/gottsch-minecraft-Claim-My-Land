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

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A store with rules, and short ways to build and claim things in a test.
 *
 * @author Mark Gottschling on 12/21/2026
 */
class TestWorld {

    static final String OVERWORLD = "minecraft:overworld";
    static final String NETHER = "minecraft:the_nether";

    static final UUID ANN = new UUID(0, 1);
    static final UUID BOB = new UUID(0, 2);
    static final UUID CAT = new UUID(0, 3);

    /** Large enough never to matter, except where a test is about the budget. */
    static final DeedBudget ANY = DeedBudget.blocks(Long.MAX_VALUE, Integer.MAX_VALUE);

    final EstateStore store = new EstateStore();
    ClaimSettings settings = settings(3, 10, 0, true);

    static ClaimSettings settings(int parcelBuffer, int nationBuffer, int nationReserve, boolean outposts) {
        Map<EstateType, ClaimSettings.Limits> limits = new EnumMap<>(EstateType.class);
        for (EstateType type : EstateType.values()) {
            limits.put(type, new ClaimSettings.Limits(512, 8, 300_000));
        }
        return new ClaimSettings(parcelBuffer, nationBuffer, nationReserve, outposts, limits,
                Map.of(OVERWORLD, new ClaimSettings.HeightRange(-64, 319)));
    }

    ClaimRules rules() {
        return new ClaimRules(settings);
    }

    static Parcel box(int x, int z, int width, int length, int minY, int maxY) {
        return in(OVERWORLD, new RectFootprint(x, z, width, length), minY, maxY);
    }

    /** Full height. */
    static Parcel box(int x, int z, int width, int length) {
        return box(x, z, width, length, -64, 319);
    }

    static Parcel circle(int x, int z, int width) {
        return in(OVERWORLD, new CircleFootprint(x, z, width), -64, 319);
    }

    static Parcel in(String dimension, Footprint footprint, int minY, int maxY) {
        return new Parcel(UUID.randomUUID(), null, dimension, footprint, minY, maxY, ANY);
    }

    static Estate estate(EstateType type, UUID owner, Estate nation, Parcel... parcels) {
        return Estate.create(UUID.randomUUID(), type, owner, type.name().toLowerCase(),
                nation == null ? null : nation.id(), AccessPolicy.NONE, List.of(parcels));
    }

    Verdict check(Estate... estates) {
        return rules().check(store, EstateChange.put(estates));
    }

    /** Claims it, and fails the test if the rules refuse. */
    Estate claim(EstateType type, UUID owner, Estate nation, Parcel... parcels) {
        return change(estate(type, owner, nation, parcels));
    }

    Estate change(Estate estate) {
        Verdict verdict = check(estate);
        assertTrue(verdict.isOk(), () -> "refused: " + verdict);
        return force(estate);
    }

    /** Puts it in the store without asking the rules, like land from an old world. */
    Estate force(Estate estate) {
        Estate stored = store.apply(EstateChange.put(estate)).get(0);
        assertEquals(List.of(), store.verify());
        return stored;
    }

    void change(EstateChange change) {
        Verdict verdict = rules().check(store, change);
        assertTrue(verdict.isOk(), () -> "refused: " + verdict);
        store.apply(change);
        assertEquals(List.of(), store.verify());
    }

    Estate now(Estate estate) {
        return store.get(estate.id()).orElseThrow();
    }

    /** Expects exactly one problem, and returns it. */
    static Problem only(Reason reason, Verdict verdict) {
        assertEquals(List.of(reason), verdict.problems().stream().map(Problem::reason).toList());
        return verdict.problems().get(0);
    }
}
