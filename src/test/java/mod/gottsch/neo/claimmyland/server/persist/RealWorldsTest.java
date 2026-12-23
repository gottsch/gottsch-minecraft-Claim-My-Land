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

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Imports every 2.x save file and backup in a folder: gradlew test -Pclaim.oldWorlds=folder. The folder
 * should hold copies.
 *
 * @author Mark Gottschling on 12/22/2026
 */
@EnabledIfSystemProperty(named = "claim.oldWorlds", matches = ".+")
class RealWorldsTest {

    @Test
    void everyParcelIsImported() throws IOException {
        List<Path> files;
        try (Stream<Path> found = Files.list(Path.of(System.getProperty("claim.oldWorlds")))) {
            files = found.sorted().toList();
        }
        for (Path file : files) {
            String name = file.getFileName().toString();
            int listed;
            OldWorldImporter.Result result;
            if (name.endsWith(".dat")) {
                CompoundTag data = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).getCompound("data");
                listed = data.getCompound("parcel_registry_v2").getList("parcels", Tag.TAG_COMPOUND).size();
                result = OldWorldImporter.importSave(data, name, OldWorldImporterTest.RULES);
            } else {
                JsonElement backup = JsonParser.parseString(Files.readString(file));
                listed = ((JsonArray) backup).size();
                result = WorldClaims.readBackup(backup, name, OldWorldImporterTest.RULES);
            }
            System.out.println(name + ": " + listed + " parcels, " + result.report().estates() + " estates");
            result.report().warnings().forEach(warning -> System.out.println("    " + warning));
            assertEquals(listed, result.report().imported(), name);
            WorldClaims claims = new WorldClaims();
            claims.replace(result);
            WorldClaims loaded = WorldClaims.load(claims.save(new CompoundTag(), null), null);
            assertEquals(WorldClaimsTest.byId(claims), WorldClaimsTest.byId(loaded), name);
            assertEquals(List.of(), loaded.store().verify(), name);
            assertEquals(listed, loaded.store().all().stream().mapToInt((Estate e) -> e.parcels().size()).sum(), name);
        }
    }
}
