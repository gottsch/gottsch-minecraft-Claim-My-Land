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

import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Who and what an estate lets in. Never changes once made, so two estates can never end up editing
 * the same list.
 *
 * @param blacklist    nations only
 * @param nationAccess nations only
 *
 * @author Mark Gottschling on 12/21/2026
 */
public record AccessPolicy(Set<UUID> players, Set<UUID> blacklist, Map<AccessList, Set<String>> lists,
                           Map<EstateFlag, Boolean> flags, NationAccess nationAccess) {

    public static final AccessPolicy NONE =
            new AccessPolicy(Set.of(), Set.of(), Map.of(), Map.of(), NationAccess.CLOSED);

    /** What a new estate starts with. Animals and villagers may spawn, and monsters may not. */
    public static final AccessPolicy DEFAULT =
            NONE.withList(AccessList.ENTITY_SPAWN_TAGS, Set.of("claimmyland:entity_spawn_whitelist"));

    public AccessPolicy {
        players = Set.copyOf(players);
        blacklist = Set.copyOf(blacklist);
        Map<AccessList, Set<String>> filled = new EnumMap<>(AccessList.class);
        lists.forEach((list, ids) -> {
            if (!ids.isEmpty()) {
                filled.put(list, Set.copyOf(ids));
            }
        });
        lists = Collections.unmodifiableMap(filled);
        flags = Map.copyOf(flags);
        if (nationAccess == null) {
            throw new IllegalArgumentException("nation access is missing");
        }
    }

    public Set<String> list(AccessList list) {
        return lists.getOrDefault(list, Set.of());
    }

    /** Empty if the estate follows the server's default. */
    public Optional<Boolean> flag(EstateFlag flag) {
        return Optional.ofNullable(flags.get(flag));
    }

    /** For what a nation's owner makes inside it: the same friends and lists, which can then be changed apart. */
    public AccessPolicy forNewTenant() {
        return new AccessPolicy(players, Set.of(), lists, Map.of(), NationAccess.CLOSED);
    }

    public AccessPolicy withPlayers(Collection<UUID> newPlayers) {
        return new AccessPolicy(Set.copyOf(newPlayers), blacklist, lists, flags, nationAccess);
    }

    public AccessPolicy withBlacklist(Collection<UUID> newBlacklist) {
        return new AccessPolicy(players, Set.copyOf(newBlacklist), lists, flags, nationAccess);
    }

    public AccessPolicy withList(AccessList list, Collection<String> ids) {
        Map<AccessList, Set<String>> changed = new EnumMap<>(AccessList.class);
        changed.putAll(lists);
        changed.put(list, Set.copyOf(ids));
        return new AccessPolicy(players, blacklist, changed, flags, nationAccess);
    }

    /** Pass null to go back to the server's default. */
    public AccessPolicy withFlag(EstateFlag flag, Boolean value) {
        Map<EstateFlag, Boolean> changed = new EnumMap<>(EstateFlag.class);
        changed.putAll(flags);
        if (value == null) {
            changed.remove(flag);
        } else {
            changed.put(flag, value);
        }
        return new AccessPolicy(players, blacklist, lists, changed, nationAccess);
    }

    public AccessPolicy withNationAccess(NationAccess access) {
        return new AccessPolicy(players, blacklist, lists, flags, access);
    }
}
