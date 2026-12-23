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
package mod.gottsch.neo.claimmyland.server.persist;

import mod.gottsch.neo.claimmyland.core.claim.AccessKind;
import mod.gottsch.neo.claimmyland.core.claim.ClaimRules;
import mod.gottsch.neo.claimmyland.core.claim.ClaimSettings;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.EstateFlag;
import mod.gottsch.neo.claimmyland.core.claim.EstateStore;
import mod.gottsch.neo.claimmyland.core.claim.EstateType;
import mod.gottsch.neo.claimmyland.core.claim.NationAccess;
import mod.gottsch.neo.claimmyland.core.claim.Parcel;
import mod.gottsch.neo.claimmyland.core.claim.RectFootprint;
import mod.gottsch.neo.claimmyland.core.claim.Visitors;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Imports 2.x save files that are put together here. None of the old code is used, since a test
 * should not change its mind when that code goes.
 *
 * @author Mark Gottschling on 12/22/2026
 */
class OldWorldImporterTest {

    static final ClaimRules RULES = new ClaimRules(settings());

    private static final UUID GAR = UUID.randomUUID();
    private static final UUID ANN = UUID.randomUUID();
    private static final UUID BOB = UUID.randomUUID();

    private final ListTag parcels = new ListTag();

    private static ClaimSettings settings() {
        Map<EstateType, ClaimSettings.Limits> limits = new EnumMap<>(EstateType.class);
        for (EstateType type : EstateType.values()) {
            limits.put(type, new ClaimSettings.Limits(512, 16, 1_000_000));
        }
        return new ClaimSettings(3, 10, 0, true, limits, Map.of(
                "minecraft:overworld", new ClaimSettings.HeightRange(-64, 319),
                "minecraft:the_nether", new ClaimSettings.HeightRange(0, 255)));
    }

    // ------------------------------------------------------------------ writing 2.x data

    private static CompoundTag estate(UUID id, UUID owner, String name) {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("id", id);
        tag.putUUID("owner", owner);
        tag.putString("name", name);
        return tag;
    }

    private static CompoundTag xyz(int x, int y, int z) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("x", x);
        tag.putInt("y", y);
        tag.putInt("z", z);
        return tag;
    }

    /** Adds a parcel of the given width and length, from Y 60 to 79. */
    private UUID add(String type, CompoundTag estate, CompoundTag nation, int x, int z, int width, int length) {
        CompoundTag tag = new CompoundTag();
        UUID id = UUID.randomUUID();
        tag.putUUID("id", id);
        tag.putString("name", "a " + type);
        tag.putString("type", type);
        tag.put("estate", estate);
        if (nation != null) {
            tag.put("nation_estate", nation);
        }
        tag.putString("dimension", "minecraft:overworld");
        // the size does not always start at the coordinates
        tag.put("coords", xyz(x + 2, 65, z));
        CompoundTag size = new CompoundTag();
        size.put("min", xyz(-2, -5, 0));
        size.put("max", xyz(width - 3, 14, length - 1));
        tag.put("size", size);
        parcels.add(tag);
        return id;
    }

    private CompoundTag last() {
        return parcels.getCompound(parcels.size() - 1);
    }

    private OldWorldImporter.Result run() {
        CompoundTag registry = new CompoundTag();
        registry.put("parcels", parcels);
        CompoundTag data = new CompoundTag();
        data.put("parcel_registry_v2", registry);
        OldWorldImporter.Result result = OldWorldImporter.importSave(data, "test", RULES);
        new EstateStore().load(result.estates());
        return result;
    }

    private static Estate find(OldWorldImporter.Result result, UUID id) {
        return result.estates().stream().filter(estate -> estate.id().equals(id)).findFirst().orElseThrow();
    }

    private static void warns(OldWorldImporter.Result result, String... words) {
        assertTrue(result.report().warnings().stream().anyMatch(warning -> {
            for (String word : words) {
                if (!warning.contains(word)) {
                    return false;
                }
            }
            return true;
        }), () -> String.join(", ", words) + " is not in " + result.report().warnings());
    }

    // ------------------------------------------------------------------ the tests

    @Test
    void anOrdinaryWorldKeepsEverything() {
        CompoundTag nation = estate(UUID.randomUUID(), GAR, "Gar");
        nation.putString("accessType", "OPEN");
        CompoundTag home = estate(UUID.randomUUID(), ANN, "Home");
        CompoundTag zone = estate(UUID.randomUUID(), GAR, "Market");
        CompoundTag stall = estate(UUID.randomUUID(), BOB, "Stall");
        UUID a = add("PLAYER", home, null, -500, 20, 16, 12);
        UUID b = add("PLAYER", home, null, -484, 20, 16, 12);
        // the citizen comes before its zone and nation, as it may in a real file
        add("CITIZEN", stall, nation, 10, 10, 5, 5);
        add("ZONE", zone, nation, 5, 5, 20, 20);
        add("NATION", nation, null, 0, 0, 100, 100);

        OldWorldImporter.Result result = run();
        assertEquals(List.of(), result.report().warnings());
        assertEquals(new ImportReport("test", 5, 5, 4, List.of()), result.report());
        Estate personal = find(result, home.getUUID("id"));
        assertEquals(EstateType.PERSONAL, personal.type());
        assertEquals(ANN, personal.ownerId());
        assertEquals("Home", personal.name());
        assertEquals(List.of(a, b), personal.parcels().stream().map(Parcel::id).toList());
        Parcel first = personal.parcels().get(0);
        assertEquals(new RectFootprint(-500, 20, 16, 12), first.footprint());
        assertEquals(60, first.minY());
        assertEquals(79, first.maxY());
        assertEquals("a PLAYER", first.name());
        assertTrue(first.budget().fits(first.footprint(), first.minY(), first.maxY()));
        assertEquals(nation.getUUID("id"), find(result, zone.getUUID("id")).nationId());
        assertEquals(nation.getUUID("id"), find(result, stall.getUUID("id")).nationId());
        assertEquals(NationAccess.OPEN, find(result, nation.getUUID("id")).access().nationAccess());
    }

    @Test
    void whitelistsAndSettingsComeOver() {
        CompoundTag home = estate(UUID.randomUUID(), ANN, "Home");
        ListTag players = new ListTag();
        CompoundTag bob = new CompoundTag();
        bob.putUUID("id", BOB);
        players.add(bob);
        home.put("whitelist", players);
        for (String key : List.of("blockWhitelist", "blockTagWhitelist", "itemWhitelist", "itemTagWhitelist",
                "entitySpawnWhitelist", "entitySpawnTagWhitelist")) {
            ListTag list = new ListTag();
            list.add(StringTag.valueOf("test:" + key.toLowerCase()));
            home.put(key, list);
        }
        home.putBoolean("preventFireSpread", false);
        home.putBoolean("autoWhitelist", true);
        add("PLAYER", home, null, 0, 0, 10, 10);
        Estate estate = run().estates().get(0);
        assertEquals(Set.of(BOB), estate.access().players());
        // open to everyone, as they were. The switches stay off, since they are wider than any list
        assertEquals(Map.of("test:blockwhitelist", Visitors.EVERYONE, "#test:blocktagwhitelist", Visitors.EVERYONE),
                estate.access().exceptions(AccessKind.BLOCK));
        assertEquals(Map.of("test:itemwhitelist", Visitors.EVERYONE, "#test:itemtagwhitelist", Visitors.EVERYONE),
                estate.access().exceptions(AccessKind.ITEM));
        assertEquals(Map.of("test:entityspawnwhitelist", Visitors.EVERYONE,
                "#test:entityspawntagwhitelist", Visitors.EVERYONE), estate.access().exceptions(AccessKind.CREATURE));
        assertEquals(Map.of(), estate.access().groups());
        assertEquals(Map.of(), estate.access().blocks());
        assertFalse(estate.access().flag(EstateFlag.PREVENT_FIRE_SPREAD).orElseThrow());
        assertTrue(estate.access().flag(EstateFlag.AUTO_WHITELIST).orElseThrow());
    }

    @Test
    void fieldsThatOlderVersionsDidNotSaveGetTheirDefault() {
        add("PLAYER", estate(UUID.randomUUID(), ANN, "Home"), null, 0, 0, 10, 10);
        last().remove("dimension");
        Estate estate = run().estates().get(0);
        assertEquals("minecraft:overworld", estate.parcels().get(0).dimension());
        assertTrue(estate.access().flag(EstateFlag.PREVENT_FIRE_SPREAD).orElseThrow());
        assertFalse(estate.access().flag(EstateFlag.AUTO_WHITELIST).orElseThrow());
        assertEquals(Map.of("#claimmyland:entity_spawn_whitelist", Visitors.EVERYONE),
                estate.access().exceptions(AccessKind.CREATURE));
        assertEquals(NationAccess.CLOSED, estate.access().nationAccess());
    }

    @Test
    void aRelinquishedCitizenStaysRelinquished() {
        CompoundTag nation = estate(UUID.randomUUID(), GAR, "Gar");
        CompoundTag home = estate(UUID.randomUUID(), GAR, "Empty");
        home.putBoolean("relinquished", true);
        add("NATION", nation, null, 0, 0, 100, 100);
        add("CITIZEN", home, nation, 10, 10, 5, 5);
        OldWorldImporter.Result result = run();
        assertTrue(find(result, home.getUUID("id")).relinquished());
        assertEquals(List.of(), result.report().warnings());
    }

    @Test
    void anEstateInTwoDimensionsStaysOneEstate() {
        CompoundTag home = estate(UUID.randomUUID(), ANN, "Home");
        add("PLAYER", home, null, 0, 0, 10, 10);
        add("PLAYER", home, null, 0, 0, 10, 10);
        last().putString("dimension", "minecraft:the_nether");
        OldWorldImporter.Result result = run();
        assertEquals(Set.of("minecraft:overworld", "minecraft:the_nether"), result.estates().get(0).dimensions());
        assertEquals(2, result.report().imported());
    }

    @Test
    void anEstateWithSeveralKindsOfParcelsIsTakenApart() {
        CompoundTag shared = estate(UUID.randomUUID(), GAR, "Gar");
        add("NATION", shared, null, 0, 0, 100, 100);
        add("PLAYER", shared, null, 300, 0, 10, 10);
        add("ZONE", shared, shared, 10, 10, 10, 10);
        OldWorldImporter.Result result = run();
        assertEquals(3, result.estates().size());
        assertEquals(3, result.report().imported());
        assertEquals(EstateType.NATION, find(result, shared.getUUID("id")).type());
        assertEquals(shared.getUUID("id"), result.estates().stream()
                .filter(estate -> estate.type() == EstateType.ZONE).findFirst().orElseThrow().nationId());
        warns(result, "Repaired", "more than one kind");
        assertEquals(run().estates().stream().map(Estate::id).toList(), result.estates().stream().map(Estate::id).toList(),
                "a second import must give the same IDs");
    }

    @Test
    void tenantsOfAJoinedNationMoveToTheOneTheyStandIn() {
        CompoundTag kept = estate(UUID.randomUUID(), GAR, "Kept");
        CompoundTag gone = estate(UUID.randomUUID(), GAR, "Gone");
        CompoundTag zone = estate(UUID.randomUUID(), GAR, "Zone");
        add("NATION", kept, null, 0, 0, 100, 100);
        add("NATION", kept, null, 100, 0, 100, 100);
        add("ZONE", zone, gone, 90, 10, 20, 20);
        OldWorldImporter.Result result = run();
        assertEquals(kept.getUUID("id"), find(result, zone.getUUID("id")).nationId());
        assertEquals(2, result.estates().size());
        warns(result, "Repaired", "'Zone'", "'Kept'");
    }

    @Test
    void aNationWithoutLandComesBackUnderItsTenants() {
        CompoundTag gone = estate(UUID.randomUUID(), GAR, "Gone");
        CompoundTag zone = estate(UUID.randomUUID(), GAR, "Zone");
        CompoundTag inside = estate(UUID.randomUUID(), ANN, "Inside");
        CompoundTag outside = estate(UUID.randomUUID(), BOB, "Outside");
        add("CITIZEN", inside, gone, 12, 12, 4, 4);
        add("ZONE", zone, gone, 10, 10, 20, 20);
        add("CITIZEN", outside, gone, 50, 50, 5, 5);
        OldWorldImporter.Result result = run();
        Estate nation = find(result, gone.getUUID("id"));
        assertEquals(EstateType.NATION, nation.type());
        assertEquals(GAR, nation.ownerId());
        assertEquals(20 * 20 + 5 * 5, nation.area());
        assertEquals(4, result.estates().size());
        warns(result, "Repaired", "'Gone'", "3 estates", "no land");
    }

    @Test
    void landThatBreaksARuleIsKeptAndReportedOnce() {
        CompoundTag a = estate(UUID.randomUUID(), ANN, "A");
        CompoundTag b = estate(UUID.randomUUID(), BOB, "B");
        CompoundTag c = estate(UUID.randomUUID(), GAR, "C");
        add("PLAYER", a, null, 0, 0, 10, 10);
        add("PLAYER", b, null, 5, 5, 10, 10);
        add("PLAYER", c, null, 16, 0, 10, 10);
        OldWorldImporter.Result result = run();
        assertEquals(3, result.report().imported());
        warns(result, "Kept as it is", "overlaps", "'A'", "'B'");
        warns(result, "Kept as it is", "buffer", "'B'", "'C'");
        assertEquals(2, result.report().warnings().size(), () -> "" + result.report().warnings());
    }

    @Test
    void aParcelThatCannotBeReadDoesNotStopTheOthers() {
        add("PLAYER", estate(UUID.randomUUID(), ANN, "A"), null, 0, 0, 10, 10);
        add("PLAYER", estate(UUID.randomUUID(), ANN, "B"), null, 100, 0, 10, 10);
        last().remove("size");
        add("WIZARD", estate(UUID.randomUUID(), ANN, "C"), null, 200, 0, 10, 10);
        add("ZONE", estate(UUID.randomUUID(), ANN, "D"), null, 300, 0, 10, 10);
        OldWorldImporter.Result result = run();
        assertEquals(4, result.report().parcels());
        assertEquals(1, result.report().imported());
        warns(result, "Not imported", "parcel 2", "size");
        warns(result, "Not imported", "parcel 3", "WIZARD");
        warns(result, "Not imported", "parcel 4", "nation_estate");
    }

    @Test
    void twoParcelsWithTheSameIdAreBothKept() {
        CompoundTag home = estate(UUID.randomUUID(), ANN, "Home");
        Consumer<UUID> sameId = id -> last().putUUID("id", id);
        UUID id = add("PLAYER", home, null, 0, 0, 10, 10);
        add("PLAYER", home, null, 100, 0, 10, 10);
        sameId.accept(id);
        OldWorldImporter.Result result = run();
        assertEquals(2, result.report().imported());
        warns(result, "same ID");
    }

    @Test
    void anEmptyWorldIsFine() {
        assertEquals(new ImportReport("test", 0, 0, 0, List.of()), run().report());
        assertEquals(0, OldWorldImporter.importSave(new CompoundTag(), "test", RULES).report().parcels());
    }
}
