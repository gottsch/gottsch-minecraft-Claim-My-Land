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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Who an estate lets in, and what they may do there. Never changes once made, so two estates can never end
 * up editing the same list.
 * <p>
 * For what visitors may use, the most exact rule counts: first the one for the very block, then the one for
 * its kind, and last the switch of its group.
 *
 * @param players      the friends. They may build, so nothing below matters for them
 * @param blacklist    nations only
 * @param groups       the switches. A group that is missing is off
 * @param kinds        exceptions for the ID of a block, item or creature, or for a tag, which starts with #
 * @param blocks       exceptions for single blocks
 * @param nationAccess nations only
 *
 * @author Mark Gottschling on 12/21/2026
 */
public record AccessPolicy(Set<UUID> players, Set<UUID> blacklist, Map<AccessGroup, Visitors> groups,
                           Map<AccessKind, Map<String, Visitors>> kinds, Map<BlockSpot, BlockException> blocks,
                           Map<EstateFlag, Boolean> flags, NationAccess nationAccess) {

    public static final String TAG_PREFIX = "#";

    public static final AccessPolicy NONE = new AccessPolicy(Set.of(), Set.of(), Map.of(), Map.of(), Map.of(),
            Map.of(), NationAccess.CLOSED);

    public AccessPolicy {
        players = Set.copyOf(players);
        blacklist = Set.copyOf(blacklist);
        // always in the same order, so that the same settings are saved as the same text
        Map<AccessGroup, Visitors> switchedOn = new EnumMap<>(AccessGroup.class);
        groups.forEach((group, visitors) -> {
            if (visitors != Visitors.NOBODY) {
                switchedOn.put(group, visitors);
            }
        });
        groups = Collections.unmodifiableMap(switchedOn);
        Map<AccessKind, Map<String, Visitors>> filled = new EnumMap<>(AccessKind.class);
        kinds.forEach((kind, exceptions) -> {
            if (!exceptions.isEmpty()) {
                filled.put(kind, Collections.unmodifiableMap(new TreeMap<>(exceptions)));
            }
        });
        kinds = Collections.unmodifiableMap(filled);
        blocks = Collections.unmodifiableMap(new TreeMap<>(blocks));
        Map<EstateFlag, Boolean> set = new EnumMap<>(EstateFlag.class);
        set.putAll(flags);
        flags = Collections.unmodifiableMap(set);
        if (nationAccess == null) {
            throw new IllegalArgumentException("nation access is missing");
        }
    }

    // ------------------------------------------------------------------ what a new estate starts with

    /** The starting switches, unless the server's config has others. */
    public static AccessPolicy startingFor(EstateType type) {
        AccessPolicy policy = NONE.withGroup(AccessGroup.ANIMALS, Visitors.EVERYONE)
                .withGroup(AccessGroup.VILLAGERS, Visitors.EVERYONE);
        return type != EstateType.PARK ? policy : policy.withGroup(AccessGroup.DOORS, Visitors.EVERYONE)
                .withGroup(AccessGroup.BUTTONS, Visitors.EVERYONE).withGroup(AccessGroup.SEATS, Visitors.EVERYONE);
    }

    /** Reads switches such as "doors=everyone". Leaves out what makes no sense. */
    public static AccessPolicy startingWith(EstateType type, Collection<? extends String> settings) {
        AccessPolicy policy = NONE;
        for (String setting : settings) {
            if (isSetting(type, setting)) {
                String[] parts = setting.split("=");
                policy = policy.withGroup(find(AccessGroup.class, parts[0]).orElseThrow(),
                        find(Visitors.class, parts[1]).orElseThrow());
            }
        }
        return policy;
    }

    public static boolean isSetting(EstateType type, String setting) {
        String[] parts = setting.split("=");
        Optional<AccessGroup> group = parts.length == 2 ? find(AccessGroup.class, parts[0]) : Optional.empty();
        Optional<Visitors> visitors = parts.length == 2 ? find(Visitors.class, parts[1]) : Optional.empty();
        return group.isPresent() && visitors.isPresent()
                && NONE.withGroup(group.get(), visitors.get()).isFitFor(type);
    }

    private static <E extends Enum<E>> Optional<E> find(Class<E> type, String name) {
        try {
            return Optional.of(Enum.valueOf(type, name.strip().toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    // ------------------------------------------------------------------ looking things up

    public Visitors group(AccessGroup group) {
        return groups.getOrDefault(group, Visitors.NOBODY);
    }

    /** The exceptions for a kind of block, item or creature. */
    public Map<String, Visitors> exceptions(AccessKind kind) {
        return kinds.getOrDefault(kind, Map.of());
    }

    /**
     * Who may use a block or an item, or whether a creature may spawn, unless there is an exception for the
     * very block.
     *
     * @param isTagged whether it has a tag, which is given without the #
     * @param group    null if it is in none, and then only exceptions allow it
     */
    public Visitors visitors(AccessKind kind, String id, Predicate<String> isTagged, AccessGroup group) {
        Map<String, Visitors> exceptions = exceptions(kind);
        Visitors exact = exceptions.get(id);
        if (exact != null) {
            return exact;
        }
        // it can have several tags. Then whatever forbids it counts
        return exceptions.entrySet().stream()
                .filter(entry -> entry.getKey().startsWith(TAG_PREFIX)
                        && isTagged.test(entry.getKey().substring(TAG_PREFIX.length())))
                .map(Map.Entry::getValue).reduce(Visitors::orStricter)
                .orElseGet(() -> group == null ? Visitors.NOBODY : group(group));
    }

    /** Empty if the estate follows the server's default. */
    public Optional<Boolean> flag(EstateFlag flag) {
        return Optional.ofNullable(flags.get(flag));
    }

    /** False if it says "citizens" where there are none: outside nations and zones, and for creatures. */
    public boolean isFitFor(EstateType type) {
        return groups.entrySet().stream().allMatch(entry ->
                        isFit(type, entry.getKey().kind(), entry.getValue()))
                && kinds.entrySet().stream().allMatch(entry -> entry.getValue().values().stream()
                        .allMatch(visitors -> isFit(type, entry.getKey(), visitors)))
                && blocks.values().stream().allMatch(exception ->
                        isFit(type, AccessKind.BLOCK, exception.visitors()));
    }

    private static boolean isFit(EstateType type, AccessKind kind, Visitors visitors) {
        return visitors != Visitors.CITIZENS || type.hasCitizens() && kind != AccessKind.CREATURE;
    }

    // ------------------------------------------------------------------ changing it

    /**
     * For what a nation's owner makes inside it: the same friends, switches and exceptions, which can then be
     * changed apart. Only the exceptions for single blocks stay behind.
     */
    public AccessPolicy forNewTenant(EstateType type) {
        AccessPolicy copy = new AccessPolicy(players, Set.of(), groups, kinds, Map.of(), Map.of(),
                NationAccess.CLOSED);
        if (type.hasCitizens()) {
            return copy;
        }
        // on a citizen's land, the other citizens are visitors like all others
        Map<AccessGroup, Visitors> plainGroups = new EnumMap<>(AccessGroup.class);
        copy.groups.forEach((group, visitors) -> plainGroups.put(group, withoutCitizens(visitors)));
        Map<AccessKind, Map<String, Visitors>> plainKinds = new EnumMap<>(AccessKind.class);
        copy.kinds.forEach((kind, exceptions) -> {
            Map<String, Visitors> plain = new TreeMap<>(exceptions);
            plain.replaceAll((id, visitors) -> withoutCitizens(visitors));
            plainKinds.put(kind, plain);
        });
        return new AccessPolicy(copy.players, copy.blacklist, plainGroups, plainKinds, copy.blocks, copy.flags,
                copy.nationAccess);
    }

    private static Visitors withoutCitizens(Visitors visitors) {
        return visitors == Visitors.CITIZENS ? Visitors.NOBODY : visitors;
    }

    /** Without the exceptions for blocks that are not on this land. */
    AccessPolicy within(List<Parcel> parcels) {
        if (blocks.keySet().stream().allMatch(spot -> parcels.stream().anyMatch(spot::isIn))) {
            return this;
        }
        Map<BlockSpot, BlockException> left = new TreeMap<>(blocks);
        left.keySet().removeIf(spot -> parcels.stream().noneMatch(spot::isIn));
        return withBlocks(left);
    }

    public AccessPolicy withPlayers(Collection<UUID> newPlayers) {
        return new AccessPolicy(Set.copyOf(newPlayers), blacklist, groups, kinds, blocks, flags, nationAccess);
    }

    public AccessPolicy withBlacklist(Collection<UUID> newBlacklist) {
        return new AccessPolicy(players, Set.copyOf(newBlacklist), groups, kinds, blocks, flags, nationAccess);
    }

    public AccessPolicy withGroup(AccessGroup group, Visitors visitors) {
        Map<AccessGroup, Visitors> changed = new EnumMap<>(AccessGroup.class);
        changed.putAll(groups);
        changed.put(group, visitors);
        return new AccessPolicy(players, blacklist, changed, kinds, blocks, flags, nationAccess);
    }

    /**
     * @param name     an ID, or a tag that starts with #
     * @param visitors null to go back to the switch of its group
     */
    public AccessPolicy withException(AccessKind kind, String name, Visitors visitors) {
        Map<String, Visitors> exceptions = new TreeMap<>(exceptions(kind));
        put(exceptions, name, visitors);
        Map<AccessKind, Map<String, Visitors>> changed = new EnumMap<>(AccessKind.class);
        changed.putAll(kinds);
        changed.put(kind, exceptions);
        return new AccessPolicy(players, blacklist, groups, changed, blocks, flags, nationAccess);
    }

    /** Pass null to go back to what goes for its kind. */
    public AccessPolicy withBlock(BlockSpot spot, BlockException exception) {
        Map<BlockSpot, BlockException> changed = new TreeMap<>(blocks);
        put(changed, spot, exception);
        return withBlocks(changed);
    }

    /** Adds the exceptions for single blocks of an estate that is joined to this one. */
    AccessPolicy withBlocksOf(AccessPolicy other) {
        Map<BlockSpot, BlockException> changed = new TreeMap<>(other.blocks);
        changed.putAll(blocks);
        return withBlocks(changed);
    }

    private AccessPolicy withBlocks(Map<BlockSpot, BlockException> newBlocks) {
        return new AccessPolicy(players, blacklist, groups, kinds, newBlocks, flags, nationAccess);
    }

    /** Pass null to go back to the server's default. */
    public AccessPolicy withFlag(EstateFlag flag, Boolean value) {
        Map<EstateFlag, Boolean> changed = new EnumMap<>(EstateFlag.class);
        changed.putAll(flags);
        put(changed, flag, value);
        return new AccessPolicy(players, blacklist, groups, kinds, blocks, changed, nationAccess);
    }

    public AccessPolicy withNationAccess(NationAccess access) {
        return new AccessPolicy(players, blacklist, groups, kinds, blocks, flags, access);
    }

    private static <K, V> void put(Map<K, V> map, K key, V value) {
        if (value == null) {
            map.remove(key);
        } else {
            map.put(key, value);
        }
    }
}
