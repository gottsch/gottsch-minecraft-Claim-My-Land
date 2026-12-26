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

import com.google.gson.JsonParseException;
import mod.gottsch.neo.claimmyland.core.claim.AccessGroup;
import mod.gottsch.neo.claimmyland.core.claim.AccessKind;
import mod.gottsch.neo.claimmyland.core.claim.AccessPolicy;
import mod.gottsch.neo.claimmyland.core.claim.BlockException;
import mod.gottsch.neo.claimmyland.core.claim.BlockSpot;
import mod.gottsch.neo.claimmyland.core.claim.BorderMark;
import mod.gottsch.neo.claimmyland.core.claim.CircleFootprint;
import mod.gottsch.neo.claimmyland.core.claim.DeedBudget;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.EstateFlag;
import mod.gottsch.neo.claimmyland.core.claim.EstateType;
import mod.gottsch.neo.claimmyland.core.claim.NationAccess;
import mod.gottsch.neo.claimmyland.core.claim.Parcel;
import mod.gottsch.neo.claimmyland.core.claim.RectFootprint;
import mod.gottsch.neo.claimmyland.core.claim.Visitors;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What is saved must come back the same, in the save file and in the backups.
 *
 * @author Mark Gottschling on 12/22/2026
 */
class WorldClaimsTest {

    private static final String OVERWORLD = "minecraft:overworld";

    static Map<UUID, Estate> byId(WorldClaims claims) {
        Map<UUID, Estate> estates = new HashMap<>();
        claims.store().all().forEach(estate -> estates.put(estate.id(), estate));
        return estates;
    }

    static Map<UUID, Estate> byId(List<Estate> list) {
        Map<UUID, Estate> estates = new HashMap<>();
        list.forEach(estate -> estates.put(estate.id(), estate));
        return estates;
    }

    /** Every kind of value that an estate can have. */
    private static WorldClaims full() {
        UUID nationId = UUID.randomUUID();
        AccessPolicy access = new AccessPolicy(Set.of(UUID.randomUUID(), UUID.randomUUID()), Set.of(UUID.randomUUID()),
                Map.of(AccessGroup.DOORS, Visitors.EVERYONE, AccessGroup.STORAGE, Visitors.CITIZENS),
                Map.of(AccessKind.BLOCK, Map.of("minecraft:chest", Visitors.NOBODY, "#c:barrels", Visitors.CITIZENS),
                        AccessKind.CREATURE, Map.of("minecraft:bat", Visitors.NOBODY)),
                Map.of(new BlockSpot(OVERWORLD, -90, 70, -1), new BlockException("minecraft:oak_door",
                                AccessGroup.DOORS, Visitors.NOBODY),
                        new BlockSpot("minecraft:the_nether", 8, 0, 24), new BlockException("minecraft:barrel",
                                AccessGroup.STORAGE, Visitors.EVERYONE)),
                Map.of(EstateFlag.PREVENT_FIRE_SPREAD, false, EstateFlag.AUTO_WHITELIST, true), NationAccess.OPEN);
        UUID west = UUID.randomUUID();
        Estate nation = new Estate(nationId, EstateType.NATION, UUID.randomUUID(), "Nation of Gar", null, access,
                List.of(new Parcel(west, "West", OVERWORLD, new RectFootprint(-100, -50, 100, 60), -64, 319,
                                DeedBudget.columns(6000, 200)),
                        new Parcel(UUID.randomUUID(), null, "minecraft:the_nether", new CircleFootprint(-7, 9, 31), 0, 90,
                                DeedBudget.blocks(90_000, 64))),
                List.of(new BorderMark(UUID.randomUUID(), west, -12)), false, 7, Set.of(UUID.randomUUID()));
        Estate citizen = new Estate(UUID.randomUUID(), EstateType.CITIZEN, UUID.randomUUID(), "Home \"1\"", nationId,
                AccessPolicy.NONE, List.of(new Parcel(UUID.randomUUID(), "", OVERWORLD, new RectFootprint(-90, -40, 5, 9),
                -64, -64, DeedBudget.fixed(5, 1, 9))), List.of(), true, 1, Set.of());
        Estate park = Estate.create(UUID.randomUUID(), EstateType.PARK, null, "Spawn", null, AccessPolicy.NONE,
                List.of(new Parcel(UUID.randomUUID(), null, OVERWORLD, new CircleFootprint(500, 500, 40), 50, 80,
                        DeedBudget.blocks(100_000, 100))));
        WorldClaims claims = new WorldClaims();
        claims.store().load(List.of(citizen, nation, park));
        return claims;
    }

    @Test
    void theSaveFileComesBackTheSame() {
        WorldClaims claims = full();
        WorldClaims loaded = WorldClaims.load(claims.save(new CompoundTag(), null), null);
        assertEquals(byId(claims), byId(loaded));
        assertEquals(List.of(), loaded.store().verify());
    }

    @Test
    void theExceptionsAreReallyInTheTest() {
        // an estate drops what is not on its land, and then the tests above would check less than they seem to
        Estate nation = full().store().all().stream().filter(estate -> estate.type() == EstateType.NATION)
                .findFirst().orElseThrow();
        assertEquals(2, nation.access().blocks().size());
    }

    @Test
    void aBackupComesBackTheSame() {
        WorldClaims claims = full();
        OldWorldImporter.Result result = WorldClaims.readBackup(claims.toBackup(), "test", OldWorldImporterTest.RULES);
        assertEquals(byId(claims), byId(result.estates()));
        assertEquals(4, result.report().imported());
    }

    @Test
    void anEstateThatCannotBeReadIsKeptAndTheOthersStillLoad() {
        CompoundTag saved = full().save(new CompoundTag(), null);
        CompoundTag strange = saved.getList("estates", Tag.TAG_COMPOUND).getCompound(0).copy();
        strange.putString("type", "moon_base");
        saved.getList("estates", Tag.TAG_COMPOUND).add(strange);

        WorldClaims loaded = WorldClaims.load(saved, null);
        assertEquals(3, loaded.store().all().size());
        assertEquals(1, loaded.unreadable());
        CompoundTag again = loaded.save(new CompoundTag(), null);
        assertEquals(strange, again.getList("unreadable", Tag.TAG_COMPOUND).get(0));
        assertEquals(1, WorldClaims.load(again, null).unreadable());
    }

    @Test
    void anEstateThatContradictsAnotherIsSetAside() {
        CompoundTag saved = full().save(new CompoundTag(), null);
        ListTag estates = saved.getList("estates", Tag.TAG_COMPOUND);
        for (int i = 0; i < estates.size(); i++) {
            if (estates.getCompound(i).getString("type").equals("citizen")) {
                estates.getCompound(i).putString("nation", UUID.randomUUID().toString());
            }
        }
        WorldClaims loaded = WorldClaims.load(saved, null);
        assertEquals(2, loaded.store().all().size());
        assertEquals(1, loaded.unreadable());
        assertEquals(List.of(), loaded.store().verify());
    }

    @Test
    void aFileFromALaterVersionIsRefused() {
        CompoundTag saved = full().save(new CompoundTag(), null);
        saved.putInt("format", WorldClaims.FORMAT + 1);
        assertThrows(IllegalArgumentException.class, () -> WorldClaims.load(saved, null));
    }

    @Test
    void somethingElseIsNoBackup() {
        for (String json : new String[] {"{}", "3", "null", "{\"estates\": 4}", "{\"estates\": [{\"id\": \"x\"}]}"}) {
            assertThrows(JsonParseException.class, () -> WorldClaims.readBackup(
                    com.google.gson.JsonParser.parseString(json), "test", OldWorldImporterTest.RULES), json);
        }
    }

    @Test
    void theImportReportIsSaved() {
        WorldClaims claims = new WorldClaims();
        ImportReport report = new ImportReport("claimmyland.dat", 5, 4, 3, new ArrayList<>(List.of("one", "two")));
        claims.replace(new OldWorldImporter.Result(List.of(), report));
        assertTrue(claims.isDirty());
        assertEquals(report, WorldClaims.load(claims.save(new CompoundTag(), null), null).importReport().orElseThrow());
    }
}
