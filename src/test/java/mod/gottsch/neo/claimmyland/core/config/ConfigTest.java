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
package mod.gottsch.neo.claimmyland.core.config;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import mod.gottsch.neo.claimmyland.core.claim.AccessGroup;
import mod.gottsch.neo.claimmyland.core.claim.AccessPolicy;
import mod.gottsch.neo.claimmyland.core.claim.EstateType;
import mod.gottsch.neo.claimmyland.core.claim.Visitors;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.ModConfigSpec.ConfigValue;
import net.neoforged.neoforge.common.ModConfigSpec.ValueSpec;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The settings, and what the settings screen says about them.
 *
 * @author Mark Gottschling on 12/26/2026
 */
class ConfigTest {
    private static final String TEXT = "claimmyland.configuration.";
    private static final ModConfigSpec SERVER = Config.SERVER_SPEC;

    @Test
    void everySettingHasANameAndADescription() throws IOException {
        JsonObject texts;
        try (InputStreamReader reader = new InputStreamReader(Objects.requireNonNull(
                ConfigTest.class.getResourceAsStream("/assets/claimmyland/lang/en_us.json")), StandardCharsets.UTF_8)) {
            texts = JsonParser.parseReader(reader).getAsJsonObject();
        }
        Map<String, List<String>> settings = new TreeMap<>();
        for (ModConfigSpec spec : List.of(Config.COMMON_SPEC, Config.CLIENT_SPEC, SERVER)) {
            collect(spec, spec.getSpec().valueMap(), List.of(), settings);
        }
        Set<String> expected = new TreeSet<>(Set.of(TEXT + "title"));
        for (String type : List.of("client", "server", "common")) {
            expected.add(TEXT + "section.claimmyland." + type + ".toml");
            expected.add(TEXT + "section.claimmyland." + type + ".toml.title");
        }
        settings.forEach((key, paths) -> {
            expected.add(key);
            expected.add(key + ".tooltip");
            // only the groups of visitor access mean the same everywhere
            assertTrue(paths.size() == 1 || paths.stream().allMatch(path -> path.startsWith("visitorAccess.")),
                    key + " is the text of " + paths);
        });
        Set<String> actual = new TreeSet<>(texts.keySet());
        actual.removeIf(key -> !key.startsWith(TEXT));
        assertEquals(expected, actual);
    }

    /** Fills in where each text is used. The screen looks for them in the same way. */
    private static void collect(ModConfigSpec spec, Map<String, Object> entries, List<String> parent,
                                Map<String, List<String>> settings) {
        entries.forEach((name, entry) -> {
            List<String> path = new ArrayList<>(parent);
            path.add(name);
            String key = entry instanceof ValueSpec value ? value.getTranslationKey() : spec.getLevelTranslationKey(path);
            settings.computeIfAbsent(key == null ? TEXT + name : key, k -> new ArrayList<>()).add(String.join(".", path));
            if (entry instanceof UnmodifiableConfig section) {
                collect(spec, section.valueMap(), path, settings);
            }
        });
    }

    @Test
    void listsOnlyTakeWhatTheModCanRead() {
        List<ConfigValue<List<? extends String>>> structures = List.of(Config.SERVER.structureProtection.denyStructures,
                Config.SERVER.structureProtection.warnStructures);
        for (ConfigValue<List<? extends String>> setting : structures) {
            check(setting, List.of("minecraft:fortress", "#minecraft:village", "mansion"),
                    List.of("", " ", "#", "Village", "#Minecraft:village", "a:b:c", "end city"));
        }
        check(Config.SERVER.dimensions.excludedDimensions, List.of("minecraft:the_end", "the_nether"),
                List.of("", "#minecraft:the_end", "The End"));
        check(Config.SERVER.general.opsList, List.of("550e8400-e29b-41d4-a716-446655440000"),
                List.of("", "Dev", "550E8400-E29B-41D4-A716-446655440000", "1-1-1-1-1"));
    }

    private static void check(ConfigValue<List<? extends String>> setting, List<String> right, List<String> wrong) {
        ValueSpec spec = SERVER.getSpec().get(setting.getPath());
        assertTrue(spec.test(List.of()), setting.getPath() + " cannot be empty");
        assertTrue(spec.test(setting.getDefault()), setting.getPath() + " does not take what it starts with");
        assertTrue(spec.test(List.of(((ModConfigSpec.ListValueSpec) spec).getNewElementSupplier().get())));
        right.forEach(text -> assertTrue(spec.test(List.of(text)), text));
        wrong.forEach(text -> assertFalse(spec.test(List.of(text)), "\"" + text + "\" in " + setting.getPath()));
    }

    @Test
    void visitorAccessOffersWhatMakesSense() {
        for (EstateType type : EstateType.values()) {
            Config.SERVER.visitorAccess.starting.get(type).forEach((group, setting) -> {
                String name = String.join(".", setting.getPath());
                assertEquals(AccessPolicy.startingFor(type).group(group), setting.getDefault(), name);
                ValueSpec spec = SERVER.getSpec().get(setting.getPath());
                assertTrue(spec.test(Visitors.NOBODY) && spec.test(Visitors.EVERYONE), name);
                assertEquals(type.hasCitizens() && group != AccessGroup.ANIMALS && group != AccessGroup.VILLAGERS
                        && group != AccessGroup.MONSTERS, spec.test(Visitors.CITIZENS), name);
            });
            assertEquals(AccessGroup.values().length, Config.SERVER.visitorAccess.starting.get(type).size());
        }
    }
}
