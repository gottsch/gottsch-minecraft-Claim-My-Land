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

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.ANN;
import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.BOB;
import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.NETHER;
import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.OVERWORLD;
import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.box;
import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.circle;
import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.estate;
import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.in;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Lookup, and changes that are made completely or not at all.
 *
 * @author Mark Gottschling on 12/21/2026
 */
class EstateStoreTest {

    private final TestWorld world = new TestWorld();
    private final EstateStore store = world.store;

    private EstateType typeAt(int x, int y, int z) {
        return store.find(OVERWORLD, x, y, z).map(found -> found.estate().type()).orElse(null);
    }

    @Test
    void aStoreThatFollowsAnotherKeepsItsRevisions() {
        EstateStore follower = new EstateStore();
        Estate estate = estate(EstateType.PERSONAL, ANN, null, box(0, 0, 10, 10));
        for (int i = 1; i <= 3; i++) {
            Estate stored = store.apply(EstateChange.put(estate.withName("name " + i))).get(0);
            assertEquals(i, stored.revision());
            if (i != 2) {
                follower.replay(EstateChange.put(stored));
                assertEquals(stored, follower.get(estate.id()).orElseThrow());
            }
        }
        assertEquals(List.of(), follower.verify());
    }

    @Test
    void theDeepestTypeWins() {
        Estate nation = world.claim(EstateType.NATION, ANN, null, box(0, 0, 100, 100));
        // a tall thin zone and a wide shallow citizen: 2.x picked the zone here, since it is smaller
        world.claim(EstateType.ZONE, ANN, nation, box(10, 10, 60, 60));
        world.claim(EstateType.CITIZEN, BOB, nation, box(12, 12, 50, 50, 60, 200));
        assertEquals(EstateType.CITIZEN, typeAt(20, 64, 20));
        assertEquals(EstateType.ZONE, typeAt(20, 59, 20));
        assertEquals(EstateType.ZONE, typeAt(11, 64, 11));
        assertEquals(EstateType.NATION, typeAt(5, 64, 5));
        assertEquals(null, typeAt(100, 64, 5));
        assertEquals(List.of(EstateType.CITIZEN, EstateType.ZONE, EstateType.NATION),
                store.findAll(OVERWORLD, 20, 64, 20).stream().map(found -> found.estate().type()).toList());
    }

    @Test
    void aCircleHasNoCorners() {
        world.claim(EstateType.PERSONAL, ANN, null, circle(-20, -20, 41));
        assertEquals(EstateType.PERSONAL, typeAt(0, 64, 0));
        assertEquals(EstateType.PERSONAL, typeAt(-20, 64, 0));
        assertEquals(null, typeAt(-20, 64, -20));
        assertEquals(null, typeAt(20, 64, 20));
    }

    @Test
    void parcelsNearEachOtherAreAllFound() {
        // 2.x lost parcels that shared a corner with another one
        Parcel first = box(0, 0, 10, 10, 0, 9);
        Parcel above = box(0, 0, 10, 10, 10, 19);
        Estate a = world.claim(EstateType.PERSONAL, ANN, null, first);
        Estate b = world.claim(EstateType.PERSONAL, ANN, null, above);
        assertEquals(a.id(), store.find(OVERWORLD, 0, 0, 0).orElseThrow().estate().id());
        assertEquals(b.id(), store.find(OVERWORLD, 0, 10, 0).orElseThrow().estate().id());
        world.change(EstateChange.demolish(store, a.id()));
        assertTrue(store.find(OVERWORLD, 0, 0, 0).isEmpty());
        assertEquals(b.id(), store.find(OVERWORLD, 0, 10, 0).orElseThrow().estate().id());
    }

    @Test
    void dimensionsAreSeparate() {
        world.claim(EstateType.PERSONAL, ANN, null, box(0, 0, 10, 10));
        assertTrue(store.find(NETHER, 5, 64, 5).isEmpty());
        assertTrue(store.isChunkClaimed(OVERWORLD, 0, 0));
        assertFalse(store.isChunkClaimed(NETHER, 0, 0));
    }

    @Test
    void anOldEstateMaySpanTwoDimensions() {
        Estate both = world.force(estate(EstateType.PERSONAL, ANN, null,
                box(0, 0, 10, 10), in(NETHER, new RectFootprint(0, 0, 5, 5), 30, 60)));
        assertEquals(both.id(), store.find(OVERWORLD, 9, 64, 9).orElseThrow().estate().id());
        assertEquals(both.id(), store.find(NETHER, 4, 40, 4).orElseThrow().estate().id());
        assertTrue(store.find(NETHER, 9, 40, 9).isEmpty());
        assertEquals(125, both.area());
        // it can still be renamed, and grow where it already is
        world.change(both.withName("two places"));
        Parcel more = in(NETHER, new RectFootprint(5, 0, 5, 5), 30, 60);
        world.change(world.now(both).withParcels(List.of(both.parcels().get(0), both.parcels().get(1), more)));
    }

    @Test
    void everyChangeRaisesTheRevision() {
        Estate estate = world.claim(EstateType.PERSONAL, ANN, null, box(0, 0, 10, 10));
        assertEquals(1, estate.revision());
        assertEquals(2, world.change(estate.withName("home")).revision());
        // the revision an estate carries is not trusted
        assertEquals(3, world.change(estate.withName("house")).revision());
    }

    @Test
    void lookupsFollowTheOwner() {
        Estate estate = world.claim(EstateType.PERSONAL, ANN, null, box(0, 0, 10, 10));
        assertEquals(List.of(estate), store.ownedBy(ANN));
        world.change(EstateChange.transfer(store, estate.id(), BOB, AccessPolicy::startingFor));
        assertEquals(List.of(), store.ownedBy(ANN));
        assertEquals(BOB, store.ownedBy(BOB).get(0).ownerId());
        assertEquals(BOB, store.parcel(estate.parcels().get(0).id()).orElseThrow().estate().ownerId());
        assertTrue(store.parcel(UUID.randomUUID()).isEmpty());
    }

    @Test
    void aRefusedChangeLeavesNothingBehind() {
        Estate nation = world.claim(EstateType.NATION, ANN, null, box(0, 0, 100, 100));
        Estate zone = world.claim(EstateType.ZONE, ANN, nation, box(0, 0, 50, 50));
        Estate home = world.claim(EstateType.PERSONAL, BOB, null, box(200, 0, 10, 10));
        List<Estate> all = List.copyOf(store.all());

        Estate fine = estate(EstateType.PERSONAL, BOB, null, box(300, 0, 10, 10));
        List<EstateChange> contradictions = List.of(
                // the nation goes, but its zone stays
                new EstateChange(List.of(fine), Set.of(nation.id())),
                // a zone of something that is no nation
                EstateChange.put(fine, estate(EstateType.ZONE, ANN, home, box(1, 1, 5, 5))),
                // removes an estate that is not there
                new EstateChange(List.of(fine), Set.of(UUID.randomUUID())),
                // takes a parcel away from an estate that keeps it
                EstateChange.put(fine, estate(EstateType.PERSONAL, ANN, null, home.parcels().get(0))),
                // one new parcel in two estates
                EstateChange.put(fine, estate(EstateType.PERSONAL, ANN, null, fine.parcels().get(0))),
                // changes what an estate is
                EstateChange.put(fine, new Estate(home.id(), EstateType.PARK, BOB, "park", null,
                        AccessPolicy.NONE, home.parcels(), List.of(), false, 1, Set.of())));
        for (EstateChange change : contradictions) {
            assertThrows(IllegalArgumentException.class, () -> store.apply(change));
            assertEquals(Set.copyOf(all), Set.copyOf(store.all()));
            assertEquals(List.of(), store.verify());
            assertTrue(store.find(OVERWORLD, 305, 64, 5).isEmpty());
        }
        assertEquals(zone.id(), store.tenants(nation.id()).get(0).id());
    }

    @Test
    void aCitizenNeverBecomesPersonal() {
        Estate nation = world.claim(EstateType.NATION, ANN, null, box(0, 0, 100, 100));
        Estate citizen = world.claim(EstateType.CITIZEN, BOB, nation, box(10, 10, 20, 20));
        Estate personal = estate(EstateType.PERSONAL, BOB, null, citizen.parcels().get(0));
        // not even together with the end of the nation
        EstateChange convert = new EstateChange(List.of(personal), Set.of(nation.id(), citizen.id()));
        assertThrows(IllegalArgumentException.class, () -> store.apply(convert));
        assertEquals(3, store.all().size() + 1);
    }

    @Test
    void parcelsCanMoveBetweenEstates() {
        Estate a = world.claim(EstateType.PERSONAL, ANN, null, box(0, 0, 10, 10));
        Estate b = world.claim(EstateType.PERSONAL, ANN, null, box(10, 0, 10, 10));
        world.change(EstateChange.join(store, a, b));
        assertEquals(1, store.all().size());
        assertEquals(a.id(), store.find(OVERWORLD, 15, 64, 5).orElseThrow().estate().id());
        // and split it again
        Estate joined = world.now(a);
        Estate split = estate(EstateType.PERSONAL, ANN, null, joined.parcels().get(1));
        world.change(EstateChange.put(joined.withParcels(List.of(joined.parcels().get(0))), split));
        assertEquals(split.id(), store.find(OVERWORLD, 15, 64, 5).orElseThrow().estate().id());
        assertEquals(a.id(), store.find(OVERWORLD, 5, 64, 5).orElseThrow().estate().id());
    }

    @Test
    void loadingKeepsRevisionsAndRefusesNonsense() {
        Estate nation = world.claim(EstateType.NATION, ANN, null, box(0, 0, 100, 100));
        world.claim(EstateType.ZONE, ANN, nation, box(0, 0, 50, 50));
        world.change(nation.withName("Gar"));
        EstateStore copy = new EstateStore();
        copy.load(store.all());
        assertEquals(Set.copyOf(store.all()), Set.copyOf(copy.all()));
        assertEquals(2, copy.get(nation.id()).orElseThrow().revision());
        assertEquals(List.of(), copy.verify());

        List<Estate> zoneOnly = store.tenants(nation.id());
        assertThrows(IllegalArgumentException.class, () -> copy.load(zoneOnly));
        assertEquals(2, copy.all().size(), "a failed load changes nothing");
    }

    @Test
    void verifyNoticesDamage() throws Exception {
        Estate estate = world.claim(EstateType.PERSONAL, ANN, null, box(0, 0, 40, 40));
        Object lookups = field(store, "lookups");
        ChunkIndex index = (ChunkIndex) field(lookups, "index");

        index.remove(estate.parcels().get(0));
        assertEquals(9, store.verify().size(), "all nine chunks are missing");
        index.add(estate.id(), estate.type(), estate.parcels().get(0));
        assertEquals(List.of(), store.verify());

        for (String name : List.of("byOwner", "byParcel")) {
            Map<?, ?> map = (Map<?, ?>) field(lookups, name);
            Map<?, ?> saved = Map.copyOf(map);
            map.clear();
            assertEquals(1, store.verify().size(), name);
            restore(map, saved);
            assertEquals(List.of(), store.verify());
        }
    }

    private static Object field(Object owner, String name) throws Exception {
        Field field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner);
    }

    @SuppressWarnings("unchecked")
    private static void restore(Map<?, ?> map, Map<?, ?> saved) {
        ((Map<Object, Object>) map).putAll(saved);
    }

    @Test
    void listsAreNeverShared() {
        java.util.HashSet<UUID> friends = new java.util.HashSet<>(Set.of(BOB));
        AccessPolicy policy = AccessPolicy.NONE.withPlayers(friends)
                .withException(AccessKind.BLOCK, "a:b", Visitors.EVERYONE);
        friends.add(ANN);
        assertEquals(Set.of(BOB), policy.players());
        assertThrows(UnsupportedOperationException.class, () -> policy.players().add(ANN));
        assertThrows(UnsupportedOperationException.class, 
                () -> policy.exceptions(AccessKind.BLOCK).put("c:d", Visitors.EVERYONE));
        assertThrows(UnsupportedOperationException.class, () -> policy.groups().clear());
        assertThrows(UnsupportedOperationException.class, () -> policy.blocks().clear());
        assertEquals(Map.of(), policy.exceptions(AccessKind.ITEM));
        assertEquals(policy, policy.withFlag(EstateFlag.ALLOW_PVP, true).withFlag(EstateFlag.ALLOW_PVP, null));
        assertTrue(policy.flag(EstateFlag.ALLOW_PVP).isEmpty());
    }
}
