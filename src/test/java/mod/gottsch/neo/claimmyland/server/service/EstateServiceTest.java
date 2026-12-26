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
package mod.gottsch.neo.claimmyland.server.service;

import mod.gottsch.neo.claimmyland.core.claim.AccessGroup;
import mod.gottsch.neo.claimmyland.core.claim.AccessKind;
import mod.gottsch.neo.claimmyland.core.claim.AccessPolicy;
import mod.gottsch.neo.claimmyland.core.claim.BlockException;
import mod.gottsch.neo.claimmyland.core.claim.BlockSpot;
import mod.gottsch.neo.claimmyland.core.claim.BorderMark;
import mod.gottsch.neo.claimmyland.core.claim.ClaimRequest;
import mod.gottsch.neo.claimmyland.core.claim.ClaimRequest.Tool;
import mod.gottsch.neo.claimmyland.core.claim.ClaimRules;
import mod.gottsch.neo.claimmyland.core.claim.ClaimSettings;
import mod.gottsch.neo.claimmyland.core.claim.DeedBudget;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.EstateStore;
import mod.gottsch.neo.claimmyland.core.claim.EstateType;
import mod.gottsch.neo.claimmyland.core.claim.NationAccess;
import mod.gottsch.neo.claimmyland.core.claim.Parcel;
import mod.gottsch.neo.claimmyland.core.claim.Problem;
import mod.gottsch.neo.claimmyland.core.claim.Reason;
import mod.gottsch.neo.claimmyland.core.claim.RectFootprint;
import mod.gottsch.neo.claimmyland.core.claim.Visitors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Each request to the service: who may make it, what it does, and that a refusal changes nothing.
 *
 * @author Mark Gottschling on 12/22/2026
 */
class EstateServiceTest implements ServerRules {

    private static final String OVERWORLD = "minecraft:overworld";
    private static final UUID GAR = new UUID(0, 1);
    private static final UUID ANN = new UUID(0, 2);
    private static final UUID BOB = new UUID(0, 3);
    private static final Actor OPS = new Actor(null, true);

    private final EstateStore store = new EstateStore();
    private final Map<UUID, Estate> client = new HashMap<>();
    private final EstateService service = new EstateService(store, this, this::changed);
    private Ground ground = Ground.FREE;
    private int estatesPerPlayer = 5;
    private long areaPerPlayer = 1_000_000;
    private int names;
    private int changes;

    // ------------------------------------------------------------------ the server around the service

    @Override
    public ClaimRules claimRules() {
        Map<EstateType, ClaimSettings.Limits> limits = new EnumMap<>(EstateType.class);
        for (EstateType type : EstateType.values()) {
            limits.put(type, new ClaimSettings.Limits(512, 8, 300_000));
        }
        return new ClaimRules(new ClaimSettings(3, 10, 0, true, limits, Map.of()));
    }

    @Override
    public Ground ground(EstateType type, Parcel parcel) {
        return ground;
    }

    @Override
    public int estatesPerPlayer() {
        return estatesPerPlayer;
    }

    @Override
    public long areaPerPlayer() {
        return areaPerPlayer;
    }

    @Override
    public String newEstateName(UUID ownerId) {
        return playerName(ownerId) + "-estate-" + ++names;
    }

    @Override
    public String playerName(UUID playerId) {
        return GAR.equals(playerId) ? "Gar" : ANN.equals(playerId) ? "Ann" : "Bob";
    }

    /** Follows the changes the way a client would. */
    private void changed(Map<UUID, Estate> before, Map<UUID, Estate> after) {
        changes++;
        before.forEach((id, estate) -> assertEquals(estate, client.remove(id)));
        client.putAll(after);
    }

    @AfterEach
    void whoeverFollowsTheChangesKnowsEverything() {
        Map<UUID, Estate> all = new HashMap<>();
        store.all().forEach(estate -> all.put(estate.id(), estate));
        assertEquals(all, client);
        assertEquals(List.of(), store.verify());
    }

    // ------------------------------------------------------------------ helpers

    private static Parcel box(int x, int z, int width, int length) {
        return new Parcel(UUID.randomUUID(), null, OVERWORLD, new RectFootprint(x, z, width, length), 0, 99,
                DeedBudget.fixed(width, 100, length));
    }

    private static ClaimRequest request(UUID player, Tool tool, Estate nation, Parcel parcel) {
        return new ClaimRequest(player, tool, nation == null ? null : nation.id(), false, parcel);
    }

    private Estate claim(UUID player, Tool tool, Estate nation, Parcel parcel) {
        return ok(service.claim(request(player, tool, nation, parcel)));
    }

    private static Estate ok(Outcome outcome) {
        assertTrue(outcome.isOk(), () -> "refused: " + outcome);
        return outcome.estate();
    }

    private Estate now(Estate estate) {
        return store.get(estate.id()).orElseThrow();
    }

    private void refuses(Refusal refusal, Outcome outcome) {
        assertEquals(refusal, outcome.refusal());
    }

    private void refuses(Reason reason, Outcome outcome) {
        assertEquals(Refusal.RULES, outcome.refusal());
        assertEquals(reason, outcome.reason().orElseThrow());
    }

    private Estate openNation() {
        Estate nation = claim(GAR, Tool.NATION_DEED, null, box(0, 0, 100, 100));
        return ok(service.editAccess(Actor.player(GAR), nation.id(), a -> a.withNationAccess(NationAccess.OPEN)));
    }

    // ------------------------------------------------------------------ claiming

    @Test
    void aDeedMakesAnEstateWithANameAndTheDefaults() {
        Estate home = claim(ANN, Tool.PERSONAL_DEED, null, box(0, 0, 20, 20));
        assertEquals(EstateType.PERSONAL, home.type());
        assertEquals(ANN, home.ownerId());
        assertEquals("Ann-estate-1", home.name());
        assertEquals("Ann-parcel-1", home.parcels().get(0).name());
        assertEquals(AccessPolicy.startingFor(EstateType.PERSONAL), home.access());
        assertEquals(Visitors.EVERYONE, home.access().group(AccessGroup.ANIMALS));
        assertEquals(Visitors.NOBODY, home.access().group(AccessGroup.MONSTERS));
        assertEquals(1, home.revision());
    }

    @Test
    void askingFirstChangesNothingAndUsesNoName() {
        assertTrue(service.tryClaim(request(ANN, Tool.PERSONAL_DEED, null, box(0, 0, 20, 20))).isOk());
        assertEquals(0, store.all().size());
        assertEquals(0, names);
        assertEquals(0, changes);
    }

    @Test
    void theOwnerOfTheNationOwnsWhatAMarkerMakes() {
        Estate nation = openNation();
        Estate zone = claim(GAR, Tool.ZONE_MARKER, null, box(10, 10, 40, 40));
        assertEquals(GAR, zone.ownerId());
        assertEquals(nation.id(), zone.nationId());
        ClaimRequest byOps = new ClaimRequest(BOB, Tool.CITIZEN_MARKER, null, true, box(12, 12, 5, 5));
        assertEquals(GAR, ok(service.claim(byOps)).ownerId());
        refuses(Reason.NOT_NATION_OWNER, service.claim(request(ANN, Tool.CITIZEN_MARKER, null, box(30, 30, 5, 5))));
    }

    @Test
    void whatAMarkerMakesStartsWithTheListsOfTheNation() {
        Estate nation = claim(GAR, Tool.NATION_DEED, null, box(0, 0, 100, 100));
        ok(service.editAccess(Actor.player(GAR), nation.id(), a -> a.withPlayers(Set.of(BOB))
                .withGroup(AccessGroup.DOORS, Visitors.EVERYONE).withGroup(AccessGroup.STORAGE, Visitors.CITIZENS)
                .withException(AccessKind.BLOCK, "a:b", Visitors.CITIZENS)
                .withBlock(new BlockSpot(OVERWORLD, 1, 1, 1), new BlockException("a:b", AccessGroup.OTHER,
                        Visitors.NOBODY))
                .withBlacklist(Set.of(ANN)).withNationAccess(NationAccess.OPEN)));
        Estate zone = claim(GAR, Tool.ZONE_MARKER, null, box(10, 10, 60, 60));
        AccessPolicy copied = AccessPolicy.startingFor(EstateType.NATION).withPlayers(Set.of(BOB))
                .withGroup(AccessGroup.DOORS, Visitors.EVERYONE).withGroup(AccessGroup.STORAGE, Visitors.CITIZENS)
                .withException(AccessKind.BLOCK, "a:b", Visitors.CITIZENS);
        assertEquals(copied, zone.access(), "not the blacklist, single blocks, or whether the nation is open");
        // on a citizen's own land, the others are no more than visitors
        assertEquals(copied.withGroup(AccessGroup.STORAGE, Visitors.NOBODY)
                        .withException(AccessKind.BLOCK, "a:b", Visitors.NOBODY),
                claim(GAR, Tool.CITIZEN_MARKER, null, box(12, 12, 10, 10)).access());
        // what a player claims with a deed is theirs alone
        assertEquals(AccessPolicy.startingFor(EstateType.CITIZEN), claim(new UUID(0, 9), Tool.CITIZEN_DEED, nation,
                box(40, 40, 10, 10)).access());
        // and the lists are changed apart from then on
        ok(service.editAccess(Actor.player(GAR), zone.id(), a -> a.withPlayers(Set.of())));
        assertEquals(Set.of(BOB), service.nation(nation.id()).orElseThrow().access().players());
    }

    @Test
    void aBlacklistedPlayerIsKeptOutWithoutBeingToldWhy() {
        Estate nation = openNation();
        claim(GAR, Tool.ZONE_MARKER, null, box(10, 10, 40, 40));
        ok(service.editAccess(Actor.player(GAR), nation.id(), a -> a.withBlacklist(Set.of(ANN))));
        refuses(Refusal.NOT_WELCOME, service.claim(request(ANN, Tool.PERSONAL_DEED, null, box(12, 12, 5, 5))));
        claim(BOB, Tool.PERSONAL_DEED, null, box(12, 12, 5, 5));
    }

    @Test
    void structuresAndExcludedDimensionsStopAClaim() {
        ClaimRequest request = request(ANN, Tool.PERSONAL_DEED, null, box(0, 0, 20, 20));
        ground = Ground.STRUCTURE;
        refuses(Refusal.STRUCTURE, service.claim(request));
        ground = Ground.EXCLUDED_DIMENSION;
        refuses(Refusal.EXCLUDED_DIMENSION, service.claim(request));
        ground = Ground.WARNING;
        Outcome outcome = service.claim(request);
        assertTrue(outcome.isOk() && outcome.warning());
    }

    @Test
    void aPlayerCanOnlyClaimSoMuch() {
        estatesPerPlayer = 2;
        claim(ANN, Tool.PERSONAL_DEED, null, box(0, 0, 10, 10));
        claim(ANN, Tool.PERSONAL_DEED, null, box(100, 0, 10, 10));
        ClaimRequest third = request(ANN, Tool.PERSONAL_DEED, null, box(200, 0, 10, 10));
        refuses(Refusal.TOO_MANY_ESTATES, service.claim(third));
        ok(service.claim(new ClaimRequest(ANN, Tool.PERSONAL_DEED, null, true, box(300, 0, 10, 10))));
        estatesPerPlayer = 9;
        areaPerPlayer = 399;
        refuses(Refusal.TOO_MUCH_LAND, service.claim(third));
        areaPerPlayer = 400;
        ok(service.claim(third));
    }

    @Test
    void theOwnNationsZonesAndCitizensDoNotCount() {
        estatesPerPlayer = 2;
        openNation();
        claim(GAR, Tool.ZONE_MARKER, null, box(10, 10, 40, 40));
        claim(GAR, Tool.CITIZEN_MARKER, null, box(60, 60, 5, 5));
        claim(GAR, Tool.PERSONAL_DEED, null, box(500, 0, 10, 10));
        refuses(Refusal.TOO_MANY_ESTATES, service.claim(request(GAR, Tool.PERSONAL_DEED, null, box(600, 0, 10, 10))));
    }

    @Test
    void joinedParcelsCountAsOneEstate() {
        estatesPerPlayer = 2;
        Estate a = claim(ANN, Tool.PERSONAL_DEED, null, box(0, 0, 10, 10));
        Estate b = claim(ANN, Tool.PERSONAL_DEED, null, box(10, 0, 10, 10));
        ok(service.join(Actor.player(ANN), a.id(), b.id()));
        claim(ANN, Tool.PERSONAL_DEED, null, box(20, 0, 10, 10));
    }

    // ------------------------------------------------------------------ relinquish and reclaim

    @Test
    void aRelinquishedParcelCanBeReclaimedWithAnyLargeEnoughDeed() {
        openNation();
        claim(GAR, Tool.ZONE_MARKER, null, box(10, 10, 40, 40));
        Estate home = claim(ANN, Tool.PERSONAL_DEED, null, box(12, 12, 10, 10));
        assertEquals(EstateType.CITIZEN, home.type());
        ok(service.editAccess(Actor.player(ANN), home.id(), a -> a.withPlayers(Set.of(BOB))));
        refuses(Refusal.NOT_OWNER, service.relinquish(Actor.player(BOB), home.id()));
        Estate left = ok(service.relinquish(Actor.player(ANN), home.id()));
        assertTrue(left.relinquished());
        assertEquals(AccessPolicy.startingFor(EstateType.CITIZEN), left.access(), "friends must not keep access");

        refuses(Reason.DEED_TOO_SMALL, service.reclaim(left.id(), request(BOB, Tool.PERSONAL_DEED, null, box(0, 0, 9, 10))));
        ClaimRequest deed = request(BOB, Tool.PERSONAL_DEED, null, box(0, 0, 20, 20));
        assertTrue(service.tryReclaim(left.id(), deed).isOk());
        assertTrue(now(left).relinquished());
        Estate taken = ok(service.reclaim(left.id(), deed));
        assertFalse(taken.relinquished());
        assertEquals(BOB, taken.ownerId());
        assertEquals(new RectFootprint(12, 12, 10, 10), taken.parcels().get(0).footprint());
        assertEquals(DeedBudget.fixed(20, 100, 20), taken.parcels().get(0).budget());
        assertEquals(EstateType.CITIZEN, taken.type());
    }

    @Test
    void eachRelinquishedParcelIsAnEstateOfItsOwn() {
        openNation();
        claim(GAR, Tool.ZONE_MARKER, null, box(10, 10, 40, 40));
        Estate a = claim(ANN, Tool.PERSONAL_DEED, null, box(12, 12, 5, 5));
        Estate b = claim(ANN, Tool.PERSONAL_DEED, null, box(17, 12, 5, 5));
        Estate c = claim(ANN, Tool.PERSONAL_DEED, null, box(22, 12, 5, 5));
        ok(service.join(Actor.player(ANN), a.id(), b.id()));
        Estate all = ok(service.join(Actor.player(ANN), a.id(), c.id()));
        ok(service.relinquishParcel(Actor.player(ANN), all.parcels().get(1).id()));
        assertFalse(now(a).relinquished());
        assertEquals(2, now(a).parcels().size());
        ok(service.relinquish(Actor.player(ANN), a.id()));
        List<Estate> left = store.all().stream().filter(Estate::relinquished).toList();
        assertEquals(3, left.size());
        assertEquals(3, left.stream().map(Estate::name).distinct().count());
        assertTrue(left.stream().allMatch(estate -> estate.parcels().size() == 1));
        refuses(Refusal.RELINQUISHED, service.relinquish(Actor.player(ANN), a.id()));
    }

    @Test
    void onlyCitizensCanBeRelinquished() {
        Estate home = claim(ANN, Tool.PERSONAL_DEED, null, box(0, 0, 10, 10));
        refuses(Refusal.NOT_A_CITIZEN, service.relinquish(Actor.player(ANN), home.id()));
    }

    // ------------------------------------------------------------------ demolish

    @Test
    void demolishingANationTakesItsZonesAndCitizens() {
        Estate nation = openNation();
        claim(GAR, Tool.ZONE_MARKER, null, box(10, 10, 40, 40));
        claim(ANN, Tool.PERSONAL_DEED, null, box(12, 12, 10, 10));
        Estate far = claim(BOB, Tool.PERSONAL_DEED, null, box(300, 0, 10, 10));
        refuses(Refusal.NOT_OWNER, service.demolish(Actor.player(ANN), nation.id()));
        assertEquals("Gar-estate-1", ok(service.demolish(Actor.player(GAR), nation.id())).name());
        assertEquals(List.of(far), List.copyOf(store.all()));
    }

    @Test
    void demolishingTheLastParcelOfANationDoesTheSame() {
        Estate nation = openNation();
        claim(GAR, Tool.ZONE_MARKER, null, box(10, 10, 40, 40));
        ok(service.removeParcel(Actor.player(GAR), nation.parcels().get(0).id()));
        assertEquals(0, store.all().size());
    }

    @Test
    void oneOfSeveralParcelsCanGo() {
        Estate a = claim(ANN, Tool.PERSONAL_DEED, null, box(0, 0, 10, 10));
        Estate b = claim(ANN, Tool.PERSONAL_DEED, null, box(10, 0, 10, 10));
        ok(service.join(Actor.player(ANN), a.id(), b.id()));
        ok(service.removeParcel(Actor.player(ANN), a.parcels().get(0).id()));
        assertEquals(List.of(b.parcels().get(0).id()), now(a).parcels().stream().map(Parcel::id).toList());
    }

    @Test
    void deedsOfANationThatWasJoinedStayGood() {
        Estate a = claim(GAR, Tool.NATION_DEED, null, box(0, 0, 100, 100));
        Estate b = claim(GAR, Tool.NATION_DEED, null, box(100, 0, 100, 100));
        Estate c = claim(GAR, Tool.NATION_DEED, null, box(200, 0, 100, 100));
        claim(GAR, Tool.ZONE_MARKER, null, box(110, 10, 60, 60));
        ok(service.join(Actor.player(GAR), b.id(), c.id()));
        ok(service.join(Actor.player(GAR), a.id(), b.id()));
        for (Estate nation : List.of(a, b, c)) {
            assertEquals(a.id(), service.nation(nation.id()).orElseThrow().id());
        }
        // the nation is closed, so only its own deeds are good
        Estate home = claim(ANN, Tool.CITIZEN_DEED, c, box(120, 20, 10, 10));
        assertEquals(a.id(), home.nationId());
        assertTrue(service.nation(UUID.randomUUID()).isEmpty());
    }

    @Test
    void aNationParcelInUseStays() {
        Estate a = claim(GAR, Tool.NATION_DEED, null, box(0, 0, 100, 100));
        Estate b = claim(GAR, Tool.NATION_DEED, null, box(100, 0, 100, 100));
        ok(service.join(Actor.player(GAR), a.id(), b.id()));
        claim(GAR, Tool.ZONE_MARKER, null, box(90, 10, 20, 20));
        refuses(Reason.LAND_IN_USE, service.removeParcel(Actor.player(GAR), b.parcels().get(0).id()));
        refuses(Reason.LAND_IN_USE, service.split(Actor.player(GAR), b.parcels().get(0).id()));
        refuses(Reason.LAND_IN_USE, service.transferParcel(Actor.player(GAR), b.parcels().get(0).id(), ANN));
        assertEquals(2, now(a).parcels().size());
    }

    @Test
    void clearingTakesOneOwnersEstatesAndTheirTenants() {
        openNation();
        claim(GAR, Tool.ZONE_MARKER, null, box(10, 10, 40, 40));
        claim(ANN, Tool.PERSONAL_DEED, null, box(12, 12, 10, 10));
        Estate far = claim(ANN, Tool.PERSONAL_DEED, null, box(300, 0, 10, 10));
        assertEquals(3, service.clear(GAR));
        assertEquals(List.of(far), List.copyOf(store.all()));
        assertEquals(1, service.clear(null));
        int before = changes;
        assertEquals(0, service.clear(null));
        assertEquals(before, changes);
    }

    // ------------------------------------------------------------------ names

    @Test
    void namesAreUnique() {
        Estate a = claim(ANN, Tool.PERSONAL_DEED, null, box(0, 0, 10, 10));
        Estate b = claim(BOB, Tool.PERSONAL_DEED, null, box(100, 0, 10, 10));
        assertEquals("Home", ok(service.rename(Actor.player(ANN), a.id(), " Home ")).name());
        refuses(Refusal.NAME_TAKEN, service.rename(Actor.player(BOB), b.id(), "home"));
        refuses(Refusal.NAME_EMPTY, service.rename(Actor.player(BOB), b.id(), "  "));
        refuses(Refusal.NOT_OWNER, service.rename(Actor.player(BOB), a.id(), "Mine"));
        assertEquals("HOME", ok(service.rename(OPS, a.id(), "HOME")).name(), "changing only the case is fine");
        refuses(Refusal.NO_SUCH_ESTATE, service.rename(OPS, UUID.randomUUID(), "x"));
    }

    @Test
    void parcelsOfOneEstateHaveDifferentNames() {
        Estate a = claim(ANN, Tool.PERSONAL_DEED, null, box(0, 0, 10, 10));
        Estate b = claim(ANN, Tool.PERSONAL_DEED, null, box(10, 0, 10, 10));
        assertEquals("Ann-parcel-1", b.parcels().get(0).name());
        Estate joined = ok(service.join(Actor.player(ANN), a.id(), b.id()));
        assertEquals(List.of("Ann-parcel-1", "Ann-parcel-2"), joined.parcels().stream().map(Parcel::name).toList());
        UUID second = joined.parcels().get(1).id();
        refuses(Refusal.NAME_TAKEN, service.renameParcel(Actor.player(ANN), second, "ANN-parcel-1"));
        ok(service.renameParcel(Actor.player(ANN), second, "Barn"));
        assertEquals("Barn", now(a).parcels().get(1).name());
        refuses(Refusal.NO_SUCH_PARCEL, service.renameParcel(OPS, UUID.randomUUID(), "x"));
    }

    // ------------------------------------------------------------------ transfer, join, split

    @Test
    void theNewOwnerGetsNoneOfTheOldOwnersFriends() {
        Estate nation = openNation();
        ok(service.rename(Actor.player(GAR), nation.id(), "Gar"));
        ok(service.editAccess(Actor.player(GAR), nation.id(),
                a -> a.withPlayers(Set.of(BOB)).withBlacklist(Set.of(ANN))));
        Estate zone = claim(GAR, Tool.ZONE_MARKER, null, box(10, 10, 40, 40));
        Estate citizen = claim(BOB, Tool.PERSONAL_DEED, null, box(12, 12, 10, 10));
        Estate now = ok(service.transfer(Actor.player(GAR), nation.id(), ANN));
        assertEquals(nation.id(), now.id());
        assertEquals("Gar", now.name());
        assertEquals(ANN, now.ownerId());
        assertEquals(AccessPolicy.startingFor(EstateType.NATION).withNationAccess(NationAccess.OPEN), now.access());
        assertEquals(ANN, now(zone).ownerId());
        assertEquals(BOB, now(citizen).ownerId());
        refuses(Refusal.NOT_OWNER, service.transfer(Actor.player(GAR), nation.id(), GAR));
    }

    @Test
    void oneParcelCanBeTransferredAwayFromItsEstate() {
        Estate a = claim(ANN, Tool.PERSONAL_DEED, null, box(0, 0, 10, 10));
        Estate b = claim(ANN, Tool.PERSONAL_DEED, null, box(50, 0, 10, 10));
        ok(service.join(Actor.player(ANN), a.id(), b.id()));
        Estate given = ok(service.transferParcel(Actor.player(ANN), b.parcels().get(0).id(), BOB));
        assertEquals(BOB, given.ownerId());
        assertNotEquals(a.id(), given.id());
        assertEquals(ANN, now(a).ownerId());
        assertEquals(1, now(a).parcels().size());
        // the last one keeps its estate, and so its name
        assertEquals(a.id(), ok(service.transferParcel(Actor.player(ANN), a.parcels().get(0).id(), BOB)).id());
    }

    @Test
    void twoNationsJoinAndTheirCitizensComeAlong() {
        Estate a = openNation();
        Estate b = claim(GAR, Tool.NATION_DEED, null, box(100, 0, 100, 100));
        Estate zone = claim(GAR, Tool.ZONE_MARKER, null, box(110, 10, 20, 20));
        Estate joined = ok(service.join(Actor.player(GAR), a.id(), b.id()));
        assertEquals(2, joined.parcels().size());
        assertEquals(a.id(), now(zone).nationId());
        assertTrue(store.get(b.id()).isEmpty());
        claim(GAR, Tool.ZONE_MARKER, null, box(90, 50, 20, 20));
    }

    @Test
    void whatCannotBeJoined() {
        Estate a = claim(ANN, Tool.PERSONAL_DEED, null, box(300, 0, 10, 10));
        Estate b = claim(BOB, Tool.PERSONAL_DEED, null, box(400, 0, 10, 10));
        Estate nation = claim(GAR, Tool.NATION_DEED, null, box(0, 0, 100, 100));
        Estate own = claim(GAR, Tool.PERSONAL_DEED, null, box(500, 0, 10, 10));
        Parcel there = box(300, 0, 10, 10);
        Estate nether = claim(ANN, Tool.PERSONAL_DEED, null, new Parcel(there.id(), null, "minecraft:the_nether",
                there.footprint(), 0, 99, there.budget()));
        refuses(Refusal.SAME_ESTATE, service.join(OPS, a.id(), a.id()));
        refuses(Refusal.DIFFERENT_OWNERS, service.join(OPS, a.id(), b.id()));
        refuses(Refusal.NOT_OWNER, service.join(Actor.player(ANN), a.id(), b.id()));
        refuses(Refusal.DIFFERENT_TYPES, service.join(Actor.player(GAR), nation.id(), own.id()));
        refuses(Refusal.DIFFERENT_DIMENSIONS, service.join(Actor.player(ANN), a.id(), nether.id()));
        refuses(Refusal.NO_SUCH_ESTATE, service.join(OPS, a.id(), UUID.randomUUID()));
    }

    @Test
    void aSplitParcelKeepsTheWhitelists() {
        Estate a = claim(ANN, Tool.PERSONAL_DEED, null, box(0, 0, 10, 10));
        refuses(Refusal.ONLY_PARCEL, service.split(Actor.player(ANN), a.parcels().get(0).id()));
        Estate b = claim(ANN, Tool.PERSONAL_DEED, null, box(10, 0, 10, 10));
        ok(service.join(Actor.player(ANN), a.id(), b.id()));
        ok(service.editAccess(Actor.player(ANN), a.id(), p -> p.withPlayers(Set.of(BOB))));
        Estate split = ok(service.split(Actor.player(ANN), b.parcels().get(0).id()));
        assertEquals(Set.of(BOB), split.access().players());
        assertEquals(ANN, split.ownerId());
        assertEquals(1, now(a).parcels().size());
        assertNotEquals(now(a).name(), split.name());
    }

    @Test
    void anExceptionForABlockStaysWithItsLand() {
        BlockException shut = new BlockException("a:door", AccessGroup.DOORS, Visitors.NOBODY);
        BlockSpot first = new BlockSpot(OVERWORLD, 3, 5, 3);
        BlockSpot second = new BlockSpot(OVERWORLD, 13, 5, 3);
        Estate a = claim(ANN, Tool.PERSONAL_DEED, null, box(0, 0, 10, 10));
        Estate b = claim(ANN, Tool.PERSONAL_DEED, null, box(10, 0, 10, 10));
        refuses(Refusal.NOT_ON_THE_LAND, service.editAccess(Actor.player(ANN), a.id(), p -> p.withBlock(second, shut)));
        ok(service.editAccess(Actor.player(ANN), a.id(), p -> p.withBlock(first, shut)));
        ok(service.editAccess(Actor.player(ANN), b.id(), p -> p.withBlock(second, shut)));
        Estate joined = ok(service.join(Actor.player(ANN), a.id(), b.id()));
        assertEquals(Set.of(first, second), joined.access().blocks().keySet());
        Estate split = ok(service.split(Actor.player(ANN), b.parcels().get(0).id()));
        assertEquals(Set.of(second), split.access().blocks().keySet());
        assertEquals(Set.of(first), now(a).access().blocks().keySet());
    }

    @Test
    void onlyNationsAndZonesHaveCitizensToChoose() {
        Estate home = claim(ANN, Tool.PERSONAL_DEED, null, box(300, 0, 10, 10));
        Estate nation = openNation();
        Estate zone = claim(GAR, Tool.ZONE_MARKER, null, box(10, 10, 40, 40));
        Estate citizen = claim(BOB, Tool.PERSONAL_DEED, null, box(12, 12, 10, 10));
        for (Estate estate : List.of(home, citizen)) {
            Actor owner = Actor.player(estate.ownerId());
            refuses(Refusal.NO_CITIZENS_HERE, service.editAccess(owner, estate.id(),
                    p -> p.withGroup(AccessGroup.DOORS, Visitors.CITIZENS)));
            refuses(Refusal.NO_CITIZENS_HERE, service.editAccess(owner, estate.id(),
                    p -> p.withException(AccessKind.ITEM, "a:b", Visitors.CITIZENS)));
        }
        for (Estate estate : List.of(nation, zone)) {
            ok(service.editAccess(Actor.player(GAR), estate.id(),
                    p -> p.withGroup(AccessGroup.DOORS, Visitors.CITIZENS)));
            refuses(Refusal.NO_CITIZENS_HERE, service.editAccess(Actor.player(GAR), estate.id(),
                    p -> p.withGroup(AccessGroup.ANIMALS, Visitors.CITIZENS)));
        }
    }

    // ------------------------------------------------------------------ land and access

    @Test
    void parcelsCanBeAddedAndEnlarged() {
        Estate a = claim(ANN, Tool.PERSONAL_DEED, null, box(0, 0, 10, 10));
        claim(BOB, Tool.PERSONAL_DEED, null, box(40, 0, 10, 10));
        Estate two = ok(service.addParcel(Actor.player(ANN), a.id(), box(10, 0, 10, 10)));
        assertEquals("Ann-parcel-2", two.parcels().get(1).name());
        refuses(Reason.TOO_CLOSE, service.addParcel(Actor.player(ANN), a.id(), box(20, 0, 18, 10)));
        Parcel old = a.parcels().get(0);
        Parcel larger = old.withBudget(DeedBudget.fixed(10, 100, 30)).withLand(new RectFootprint(0, 0, 10, 30), 0, 99);
        assertEquals(old.name(), ok(service.resizeParcel(Actor.player(ANN), larger.withName(null))).parcels().get(0).name());
        assertEquals(400, now(a).area());
    }

    @Test
    void onlyNationsAreOpenOrHaveABlacklist() {
        Estate a = claim(ANN, Tool.PERSONAL_DEED, null, box(0, 0, 10, 10));
        refuses(Refusal.NOT_A_NATION, service.editAccess(OPS, a.id(), p -> p.withNationAccess(NationAccess.OPEN)));
        refuses(Refusal.NOT_A_NATION, service.editAccess(OPS, a.id(), p -> p.withBlacklist(Set.of(BOB))));
        refuses(Refusal.NOT_OWNER, service.editAccess(Actor.player(BOB), a.id(), p -> p.withPlayers(Set.of(BOB))));
        int before = changes;
        ok(service.editAccess(Actor.player(ANN), a.id(), p -> p.withPlayers(Set.of())));
        assertEquals(before, changes, "nothing changed, so nobody needs to be told");
    }

    @Test
    void anyoneMayLookAtABorder() {
        Estate a = claim(ANN, Tool.PERSONAL_DEED, null, box(0, 0, 10, 10));
        UUID parcel = a.parcels().get(0).id();
        BorderMark stone = new BorderMark(BOB, parcel, 64);
        assertEquals(List.of(stone), ok(service.showBorder(stone, true)).borderMarks());
        int before = changes;
        ok(service.showBorder(stone, true));
        ok(service.hideBorder(parcel, ANN));
        assertEquals(before, changes, "nothing changed, so nobody needs to be told");
        assertEquals(List.of(), ok(service.hideBorder(parcel, BOB)).borderMarks());
        refuses(Refusal.NO_SUCH_PARCEL, service.hideBorder(UUID.randomUUID(), BOB));
    }

    @Test
    void borderStonesStayWithTheirParcel() {
        Estate a = claim(ANN, Tool.PERSONAL_DEED, null, box(0, 0, 10, 10));
        Estate b = claim(ANN, Tool.PERSONAL_DEED, null, box(10, 0, 10, 10));
        BorderMark onA = new BorderMark(ANN, a.parcels().get(0).id(), 64);
        BorderMark onB = new BorderMark(ANN, b.parcels().get(0).id(), 65);
        ok(service.showBorder(onA, true));
        ok(service.showBorder(onB, true));
        Estate joined = ok(service.join(Actor.player(ANN), a.id(), b.id()));
        assertEquals(List.of(onB, onA), joined.borderMarks(), "the estate that goes on decides about the floor");
        Estate split = ok(service.split(Actor.player(ANN), onB.parcelId()));
        assertEquals(List.of(onA), store.get(a.id()).orElseThrow().borderMarks());
        assertEquals(List.of(onB), store.parcel(onB.parcelId()).orElseThrow().estate().borderMarks(), "" + split);
    }

    // ------------------------------------------------------------------ the loophole

    /** A client judges its preview without the server, and has to come to the same conclusion. */
    private void previewAgrees(ClaimRequest request) {
        Outcome outcome = service.tryClaim(request);
        if (!outcome.isServerOnly()) {
            assertEquals(outcome.problems().stream().map(this::describe).toList(),
                    claimRules().preview(store, request).problems().stream().map(this::describe).toList());
        }
    }

    /** Without the ID of the new estate, which is made up each time. */
    private String describe(Problem problem) {
        boolean isKnown = problem.otherId() != null && store.get(problem.otherId()).isPresent();
        return problem.reason() + " " + (isKnown ? problem.otherId() : "new") + " " + problem.columns();
    }

    /** Section 7 of the plan: however requests are combined, citizen land never becomes Personal. */
    @Test
    void noSequenceOfRequestsTurnsACitizenIntoAPersonalParcel() {
        for (int seed = 0; seed < 60; seed++) {
            Random random = new Random(seed);
            service.clear(null);
            Map<UUID, EstateType> born = new HashMap<>();
            for (int step = 0; step < 150; step++) {
                List<Estate> all = new ArrayList<>(store.all());
                Estate a = all.isEmpty() ? null : all.get(random.nextInt(all.size()));
                Estate b = all.isEmpty() ? null : all.get(random.nextInt(all.size()));
                UUID player = List.of(GAR, ANN, BOB).get(random.nextInt(3));
                Parcel land = box(random.nextInt(120), random.nextInt(60), 5 + random.nextInt(8), 5 + random.nextInt(8));
                Tool tool = Tool.values()[random.nextInt(Tool.values().length)];
                if (tool == Tool.NATION_DEED) {
                    land = box(random.nextInt(3) * 60, 0, 60, 60);
                }
                ClaimRequest request = new ClaimRequest(player, tool, a == null ? null : a.id(), true, land);
                previewAgrees(request);
                if (a == null || random.nextInt(3) == 0) {
                    service.claim(request);
                } else {
                    UUID parcel = a.parcels().get(random.nextInt(a.parcels().size())).id();
                    switch (random.nextInt(13)) {
                        case 0 -> service.transfer(OPS, a.id(), player);
                        case 1 -> service.transferParcel(OPS, parcel, player);
                        case 2, 3 -> service.join(OPS, a.id(), b.id());
                        case 4 -> service.split(OPS, parcel);
                        case 5 -> service.relinquish(OPS, a.id());
                        case 6 -> service.relinquishParcel(OPS, parcel);
                        case 7 -> service.reclaim(a.id(), request);
                        case 8 -> service.removeParcel(OPS, parcel);
                        case 9 -> service.demolish(OPS, a.id());
                        case 10 -> service.addParcel(OPS, a.id(), land);
                        case 11 -> service.editAccess(OPS, a.id(), p -> p.withNationAccess(NationAccess.OPEN));
                        default -> service.renameParcel(OPS, parcel, "P" + random.nextInt(5));
                    }
                }
                Set<UUID> nations = new HashSet<>();
                for (Estate estate : store.all()) {
                    if (estate.type() == EstateType.NATION) {
                        nations.add(estate.id());
                    }
                    assertEquals(estate.parcels().size(), estate.parcels().stream()
                            .map(p -> p.name().toLowerCase()).distinct().count(), "names in " + estate);
                    for (Parcel p : estate.parcels()) {
                        EstateType was = born.putIfAbsent(p.id(), estate.type());
                        assertTrue(was == null || was == estate.type(), () -> "seed " + random + " " + was + " became " + estate);
                    }
                }
                store.all().forEach(e -> assertTrue(e.nationId() == null || nations.contains(e.nationId())));
            }
        }
    }
}
