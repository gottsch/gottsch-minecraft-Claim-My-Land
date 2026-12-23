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

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import mod.gottsch.neo.claimmyland.ClaimMyLand;
import mod.gottsch.neo.claimmyland.core.claim.ClaimRules;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.EstateStore;
import mod.gottsch.neo.claimmyland.core.registry.PlayerRegistry;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * All estates of a world, saved in the Overworld's data folder.
 * <p>
 * An estate that cannot be read is set aside, not dropped: it is written back exactly as it was, so
 * that a later version can still read it.
 *
 * @author Mark Gottschling on 12/22/2026
 */
public final class WorldClaims extends SavedData {

    public static final String FILE = "claimmyland_v3";

    /** The file that 2.x saves. It is only ever read. */
    static final String OLD_FILE = "claimmyland";

    /** Raise this when older versions can no longer read the file. */
    static final int FORMAT = 1;

    private static final String FORMAT_KEY = "format";
    private static final String ESTATES_KEY = "estates";
    private static final String UNREADABLE_KEY = "unreadable";
    private static final String IMPORT_KEY = "import";

    private final EstateStore store = new EstateStore();
    private final ListTag unreadable = new ListTag();
    private ImportReport importReport;

    public EstateStore store() {
        return store;
    }

    public Optional<ImportReport> importReport() {
        return Optional.ofNullable(importReport);
    }

    /** How many estates could not be read. They have no protection until they can be. */
    public int unreadable() {
        return unreadable.size();
    }

    /** Replaces everything, when a backup is restored. */
    public void replace(OldWorldImporter.Result result) {
        store.load(result.estates());
        importReport = result.report();
        setDirty();
    }

    // ------------------------------------------------------------------ opening a world

    /**
     * Opens the claims of a world. The first time v3 sees a 2.x world, it imports its parcels.
     *
     * @param dataFolder the Overworld's data folder
     * @param backups    where copies of files are put before anything replaces them
     */
    public static WorldClaims open(DimensionDataStorage storage, Path dataFolder, Path backups, ClaimRules rules) {
        SavedData.Factory<WorldClaims> factory = new SavedData.Factory<>(WorldClaims::new, WorldClaims::load);
        WorldClaims claims = storage.get(factory, FILE);
        if (claims != null) {
            return claims;
        }
        claims = new WorldClaims();
        Path file = dataFolder.resolve(FILE + ".dat");
        Path old = dataFolder.resolve(OLD_FILE + ".dat");
        if (Files.exists(file)) {
            // the game has logged why. The next save would overwrite the file, so it has to be copied first
            String copy = copy(file, backups);
            claims.importReport = new ImportReport(FILE + ".dat", 0, 0, 0, List.of(
                    "The claims of this world could not be read, so none of them are protected. " + copy
                            + " Restore a backup with /cml-ops backup load"));
        } else if (Files.exists(old)) {
            claims.importOld(old, backups, rules);
        }
        storage.set(FILE, claims);
        claims.setDirty();
        return claims;
    }

    private void importOld(Path old, Path backups, ClaimRules rules) {
        String copy = copy(old, backups);
        try {
            CompoundTag data = NbtIo.readCompressed(old, NbtAccounter.unlimitedHeap()).getCompound("data");
            PlayerRegistry.load(data);
            replace(OldWorldImporter.importSave(data, OLD_FILE + ".dat", rules));
        } catch (IOException | RuntimeException e) {
            ClaimMyLand.LOGGER.error("Unable to import {}", old, e);
            importReport = new ImportReport(OLD_FILE + ".dat", 0, 0, 0,
                    List.of("The 2.x claims of this world could not be read: " + e.getMessage() + ". " + copy));
        }
        importReport.warnings().forEach(ClaimMyLand.LOGGER::warn);
        ClaimMyLand.LOGGER.info("Imported {} of {} parcels in {} estates from {}", importReport.imported(),
                importReport.parcels(), importReport.estates(), importReport.source());
    }

    private static String copy(Path file, Path backups) {
        String name = file.getFileName().toString().replace(".dat", "")
                + LocalDateTime.now().format(DateTimeFormatter.ofPattern("'_'yyyy-MM-dd_HH-mm-ss")) + ".dat";
        try {
            Files.createDirectories(backups);
            Files.copy(file, backups.resolve(name));
            return "A copy of the file is in the backup folder, as " + name + ".";
        } catch (IOException e) {
            ClaimMyLand.LOGGER.error("Unable to copy {} to {}", file, backups, e);
            return "The file could not be copied to the backup folder either: " + e.getMessage() + ".";
        }
    }

    // ------------------------------------------------------------------ the save file

    public static WorldClaims load(CompoundTag tag, HolderLookup.Provider provider) {
        int format = tag.getInt(FORMAT_KEY);
        if (format < 1 || format > FORMAT) {
            throw new IllegalArgumentException("this version of Claim My Land cannot read format " + format);
        }
        WorldClaims claims = new WorldClaims();
        List<Estate> estates = new ArrayList<>();
        // what an earlier version could not read may be readable now
        for (String key : List.of(ESTATES_KEY, UNREADABLE_KEY)) {
            for (Tag element : tag.getList(key, Tag.TAG_COMPOUND)) {
                DataResult<Estate> result = EstateCodecs.ESTATE.parse(NbtOps.INSTANCE, element);
                result.ifSuccess(estates::add).ifError(error -> {
                    ClaimMyLand.LOGGER.error("Unable to read an estate, so it is set aside: {}", error.message());
                    claims.unreadable.add(element);
                });
            }
        }
        claims.loadSound(estates);
        if (tag.contains(IMPORT_KEY)) {
            ImportReport.CODEC.parse(NbtOps.INSTANCE, tag.get(IMPORT_KEY)).ifSuccess(r -> claims.importReport = r);
        }
        PlayerRegistry.load(tag);
        return claims;
    }

    /** One estate that contradicts the others must not cost the world all of them. */
    private void loadSound(List<Estate> estates) {
        // nations first, so that the others can be checked against theirs
        List<Estate> ordered = new ArrayList<>(estates);
        ordered.sort(Comparator.comparing((Estate estate) -> estate.nationId() != null));
        try {
            store.load(ordered);
        } catch (IllegalArgumentException e) {
            List<Estate> sound = new ArrayList<>();
            EstateStore trial = new EstateStore();
            for (Estate estate : ordered) {
                List<Estate> next = new ArrayList<>(sound);
                next.add(estate);
                try {
                    trial.load(next);
                    sound = next;
                } catch (IllegalArgumentException contradiction) {
                    ClaimMyLand.LOGGER.error("The estate '{}' is set aside: {}", estate.name(),
                            contradiction.getMessage());
                    unreadable.add(encode(estate));
                }
            }
            store.load(sound);
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putInt(FORMAT_KEY, FORMAT);
        ListTag list = new ListTag();
        store.all().stream().sorted(Comparator.comparing(Estate::id)).forEach(estate -> list.add(encode(estate)));
        tag.put(ESTATES_KEY, list);
        if (!unreadable.isEmpty()) {
            tag.put(UNREADABLE_KEY, unreadable.copy());
        }
        if (importReport != null) {
            tag.put(IMPORT_KEY, ImportReport.CODEC.encodeStart(NbtOps.INSTANCE, importReport).getOrThrow());
        }
        PlayerRegistry.save(tag);
        return tag;
    }

    private static Tag encode(Estate estate) {
        return EstateCodecs.ESTATE.encodeStart(NbtOps.INSTANCE, estate).getOrThrow();
    }

    // ------------------------------------------------------------------ the JSON backups

    /** Everything that a backup holds. */
    public JsonElement toBackup() {
        JsonObject backup = new JsonObject();
        backup.addProperty(FORMAT_KEY, FORMAT);
        List<Estate> estates = store.all().stream().sorted(Comparator.comparing(Estate::id)).toList();
        backup.add(ESTATES_KEY, EstateCodecs.ESTATE.listOf().encodeStart(JsonOps.INSTANCE, estates).getOrThrow());
        return backup;
    }

    /**
     * Reads a backup of v3, or one that 2.x made.
     *
     * @throws JsonParseException if it is neither. Nothing has changed then
     */
    public static OldWorldImporter.Result readBackup(JsonElement backup, String source, ClaimRules rules) {
        if (backup != null && backup.isJsonArray()) {
            return OldWorldImporter.importBackup(backup.getAsJsonArray(), source, rules);
        }
        if (backup == null || !backup.isJsonObject() || !backup.getAsJsonObject().has(ESTATES_KEY)) {
            throw new JsonParseException("this is not a backup of Claim My Land");
        }
        List<Estate> estates = EstateCodecs.ESTATE.listOf()
                .parse(JsonOps.INSTANCE, backup.getAsJsonObject().get(ESTATES_KEY))
                .getOrThrow(JsonParseException::new);
        try {
            new EstateStore().load(estates);
        } catch (IllegalArgumentException e) {
            throw new JsonParseException(e.getMessage(), e);
        }
        int parcels = estates.stream().mapToInt(estate -> estate.parcels().size()).sum();
        return new OldWorldImporter.Result(estates, new ImportReport(source, parcels, parcels, estates.size(), List.of()));
    }
}
