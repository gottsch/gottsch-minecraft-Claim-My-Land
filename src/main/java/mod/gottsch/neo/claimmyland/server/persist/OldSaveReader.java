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
import com.google.gson.JsonObject;
import mod.gottsch.neo.claimmyland.core.claim.AccessKind;
import mod.gottsch.neo.claimmyland.core.claim.AccessPolicy;
import mod.gottsch.neo.claimmyland.core.claim.EstateFlag;
import mod.gottsch.neo.claimmyland.core.claim.EstateType;
import mod.gottsch.neo.claimmyland.core.claim.NationAccess;
import mod.gottsch.neo.claimmyland.core.claim.Visitors;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Reads the parcels out of a 2.x save file or JSON backup. Both hold the same things under slightly
 * different names. A parcel that cannot be read is listed as a warning, and never stops the others.
 *
 * @author Mark Gottschling on 12/22/2026
 */
final class OldSaveReader {

    /** A parcel without this was saved before 2.4, when there was only the Overworld. */
    private static final String OVERWORLD = "minecraft:overworld";

    /** All parcels that could be read, and how many there were. */
    record Contents(int listed, List<OldParcel> parcels, List<String> warnings) {
    }

    private final List<OldParcel> parcels = new ArrayList<>();
    private final List<String> warnings = new ArrayList<>();
    private int listed;

    private OldSaveReader() {
    }

    // ------------------------------------------------------------------ the save file

    static Contents readSave(CompoundTag data) {
        OldSaveReader reader = new OldSaveReader();
        ListTag list = data.getCompound("parcel_registry_v2").getList("parcels", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag tag = list.getCompound(i);
            reader.read("parcel " + (i + 1) + " (" + tag.getString("name") + ")", () -> parcel(tag));
        }
        return reader.contents();
    }

    private static OldParcel parcel(CompoundTag tag) {
        CompoundTag at = needed(tag, "coords");
        CompoundTag size = needed(tag, "size");
        CompoundTag min = needed(size, "min");
        CompoundTag max = needed(size, "max");
        EstateType type = type(tag.getString("type"));
        return parcel(tag.hasUUID("id") ? tag.getUUID("id") : UUID.randomUUID(), tag.getString("name"), type,
                tag.getString("dimension"),
                at.getInt("x") + min.getInt("x"), at.getInt("y") + min.getInt("y"), at.getInt("z") + min.getInt("z"),
                at.getInt("x") + max.getInt("x"), at.getInt("y") + max.getInt("y"), at.getInt("z") + max.getInt("z"),
                estate(needed(tag, "estate")), type.isTenant() ? estate(needed(tag, "nation_estate")) : null);
    }

    private static OldParcel.OldEstate estate(CompoundTag tag) {
        if (!tag.hasUUID("id") || !tag.hasUUID("owner")) {
            throw new IllegalArgumentException("its estate has no ID or no owner");
        }
        AccessPolicy access = access(
                ids(tag, "whitelist"), ids(tag, "playerBlacklist"),
                key -> strings(tag, key),
                tag.contains("preventFireSpread") ? tag.getBoolean("preventFireSpread") : null,
                tag.contains("autoWhitelist") ? tag.getBoolean("autoWhitelist") : null,
                tag.getString("accessType"));
        return new OldParcel.OldEstate(tag.getUUID("id"), tag.getUUID("owner"), tag.getString("name"), access,
                tag.getBoolean("relinquished"));
    }

    private static CompoundTag needed(CompoundTag tag, String key) {
        if (!tag.contains(key, Tag.TAG_COMPOUND)) {
            throw new IllegalArgumentException("'" + key + "' is missing");
        }
        return tag.getCompound(key);
    }

    private static Set<UUID> ids(CompoundTag tag, String key) {
        Set<UUID> ids = new HashSet<>();
        for (Tag element : tag.getList(key, Tag.TAG_COMPOUND)) {
            if (element instanceof CompoundTag holder && holder.hasUUID("id")) {
                ids.add(holder.getUUID("id"));
            }
        }
        return ids;
    }

    private static Set<String> strings(CompoundTag tag, String key) {
        if (!tag.contains(key)) {
            return null;
        }
        Set<String> strings = new HashSet<>();
        tag.getList(key, Tag.TAG_STRING).forEach(element -> strings.add(element.getAsString()));
        return strings;
    }

    // ------------------------------------------------------------------ the JSON backups

    static Contents readBackup(JsonArray backup) {
        OldSaveReader reader = new OldSaveReader();
        for (JsonElement element : backup) {
            reader.read("parcel " + (reader.listed + 1), () -> parcel(element.getAsJsonObject()));
        }
        return reader.contents();
    }

    private static OldParcel parcel(JsonObject json) {
        JsonObject at = needed(json, "coords");
        JsonObject size = needed(json, "size");
        // backups from before 2.9 have the longer names
        JsonObject min = needed(size, size.has("min") ? "min" : "minCoords");
        JsonObject max = needed(size, size.has("max") ? "max" : "maxCoords");
        EstateType type = type(string(json, "type"));
        return parcel(json.has("id") ? UUID.fromString(string(json, "id")) : UUID.randomUUID(), string(json, "name"),
                type, string(json, "dimension"),
                sum(at, min, "x"), sum(at, min, "y"), sum(at, min, "z"),
                sum(at, max, "x"), sum(at, max, "y"), sum(at, max, "z"),
                estate(needed(json, "estate")), type.isTenant() ? estate(needed(json, "nationEstate")) : null);
    }

    private static OldParcel.OldEstate estate(JsonObject json) {
        if (string(json, "id").isEmpty() || string(json, "ownerId").isEmpty()) {
            throw new IllegalArgumentException("its estate has no ID or no owner");
        }
        AccessPolicy access = access(
                ids(json, "playerWhitelist"), ids(json, "playerBlacklist"),
                key -> strings(json, key),
                json.has("preventFireSpread") ? json.get("preventFireSpread").getAsBoolean() : null,
                json.has("autoWhitelist") ? json.get("autoWhitelist").getAsBoolean() : null,
                string(json, "accessType"));
        return new OldParcel.OldEstate(UUID.fromString(string(json, "id")), UUID.fromString(string(json, "ownerId")),
                string(json, "name"), access, json.has("relinquished") && json.get("relinquished").getAsBoolean());
    }

    private static JsonObject needed(JsonObject json, String key) {
        if (!json.has(key) || !json.get(key).isJsonObject()) {
            throw new IllegalArgumentException("'" + key + "' is missing");
        }
        return json.getAsJsonObject(key);
    }

    private static String string(JsonObject json, String key) {
        return json.has(key) && !json.get(key).isJsonNull() ? json.get(key).getAsString() : "";
    }

    private static int sum(JsonObject a, JsonObject b, String key) {
        return a.get(key).getAsInt() + b.get(key).getAsInt();
    }

    private static Set<UUID> ids(JsonObject json, String key) {
        Set<String> strings = strings(json, key);
        Set<UUID> ids = new HashSet<>();
        if (strings != null) {
            strings.forEach(id -> ids.add(UUID.fromString(id)));
        }
        return ids;
    }

    private static Set<String> strings(JsonObject json, String key) {
        if (!json.has(key) || !json.get(key).isJsonArray()) {
            return null;
        }
        Set<String> strings = new HashSet<>();
        json.getAsJsonArray(key).forEach(element -> strings.add(element.getAsString()));
        return strings;
    }

    // ------------------------------------------------------------------ both

    private void read(String what, Supplier<OldParcel> reading) {
        listed++;
        try {
            parcels.add(reading.get());
        } catch (RuntimeException e) {
            warnings.add("Not imported: " + what + ", because " + e.getMessage());
        }
    }

    private Contents contents() {
        return new Contents(listed, parcels, warnings);
    }

    private static OldParcel parcel(UUID id, String name, EstateType type, String dimension, int minX, int minY,
                                    int minZ, int maxX, int maxY, int maxZ, OldParcel.OldEstate estate,
                                    OldParcel.OldEstate nation) {
        if (minX > maxX || minY > maxY || minZ > maxZ) {
            throw new IllegalArgumentException("its size is not valid");
        }
        return new OldParcel(id, name.isBlank() ? null : name, type, dimension.isBlank() ? OVERWORLD : dimension,
                minX, minY, minZ, maxX, maxY, maxZ, estate, nation);
    }

    private static EstateType type(String name) {
        return switch (name) {
            case "PLAYER" -> EstateType.PERSONAL;
            case "NATION" -> EstateType.NATION;
            case "ZONE" -> EstateType.ZONE;
            case "CITIZEN" -> EstateType.CITIZEN;
            default -> throw new IllegalArgumentException("its type '" + name + "' is unknown");
        };
    }

    private static AccessPolicy access(Set<UUID> players, Set<UUID> blacklist, Function<String, Set<String>> lists,
                                       Boolean preventFireSpread, Boolean autoWhitelist, String nationAccess) {
        // what was on a list was open to everyone, and nothing else was. So these become exceptions, not switches
        Map<AccessKind, Map<String, Visitors>> open = new EnumMap<>(AccessKind.class);
        open(open, AccessKind.BLOCK, lists.apply("blockWhitelist"), lists.apply("blockTagWhitelist"));
        open(open, AccessKind.ITEM, lists.apply("itemWhitelist"), lists.apply("itemTagWhitelist"));
        // an estate from before this list existed has the default one. An empty list was emptied on purpose
        Set<String> spawnTags = lists.apply("entitySpawnTagWhitelist");
        open(open, AccessKind.CREATURE, lists.apply("entitySpawnWhitelist"),
                spawnTags == null ? DEFAULT_SPAWN_TAGS : spawnTags);
        Map<EstateFlag, Boolean> flags = new EnumMap<>(EstateFlag.class);
        flags.put(EstateFlag.PREVENT_FIRE_SPREAD, preventFireSpread == null || preventFireSpread);
        flags.put(EstateFlag.AUTO_WHITELIST, autoWhitelist != null && autoWhitelist);
        return new AccessPolicy(players, blacklist, Map.of(), open, Map.of(), flags,
                nationAccess.equals("OPEN") ? NationAccess.OPEN : NationAccess.CLOSED);
    }

    private static final Set<String> DEFAULT_SPAWN_TAGS = Set.of("claimmyland:entity_spawn_whitelist");

    private static void open(Map<AccessKind, Map<String, Visitors>> open, AccessKind kind, Set<String> ids,
                             Set<String> tags) {
        Map<String, Visitors> exceptions = new HashMap<>();
        if (ids != null) {
            ids.forEach(id -> exceptions.put(id, Visitors.EVERYONE));
        }
        if (tags != null) {
            tags.forEach(tag -> exceptions.put(AccessPolicy.TAG_PREFIX + tag, Visitors.EVERYONE));
        }
        open.put(kind, exceptions);
    }
}
