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

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Every estate there is. The map from ID to estate is the only real copy. All else in here is worked
 * out from it, and {@link #verify} checks that it still agrees.
 * <p>
 * The store does not judge a change. Ask {@link ClaimRules} first. It does refuse changes that would
 * make its own data contradict itself. Not safe for use by several threads.
 *
 * @author Mark Gottschling on 12/21/2026
 */
public final class EstateStore implements EstateView {

    private final Map<UUID, Estate> estates = new HashMap<>();
    private Lookups lookups = new Lookups();

    @Override
    public Optional<Estate> get(UUID estateId) {
        return Optional.ofNullable(estates.get(estateId));
    }

    public Collection<Estate> all() {
        return Collections.unmodifiableCollection(estates.values());
    }

    public List<Estate> ownedBy(UUID ownerId) {
        return estatesOf(lookups.byOwner.get(ownerId));
    }

    @Override
    public List<Estate> tenants(UUID nationId) {
        return estatesOf(lookups.byNation.get(nationId));
    }

    public Optional<Holding> parcel(UUID parcelId) {
        UUID estateId = lookups.byParcel.get(parcelId);
        if (estateId == null) {
            return Optional.empty();
        }
        Estate estate = estates.get(estateId);
        return estate.parcels().stream()
                .filter(parcel -> parcel.id().equals(parcelId))
                .map(parcel -> new Holding(estate, parcel))
                .findFirst();
    }

    /** The parcel that decides what may happen at a block: the citizen, else the zone, else the rest. */
    public Optional<Holding> find(String dimension, int x, int y, int z) {
        ChunkIndex.Entry entry = lookups.index.find(dimension, x, y, z);
        return entry == null ? Optional.empty() : Optional.of(holding(entry));
    }

    /** Every parcel at a block, deepest first. */
    public List<Holding> findAll(String dimension, int x, int y, int z) {
        return lookups.index.findAll(dimension, x, y, z).stream().map(this::holding).toList();
    }

    public boolean isChunkClaimed(String dimension, int chunkX, int chunkZ) {
        return lookups.index.isClaimed(dimension, chunkX, chunkZ);
    }

    @Override
    public List<Holding> near(String dimension, Bounds area, int minY, int maxY) {
        List<Holding> found = new ArrayList<>();
        if (area.chunkCount() > lookups.byParcel.size()) {
            // fewer parcels in the world than chunks to look in
            for (Estate estate : estates.values()) {
                for (Parcel parcel : estate.parcels()) {
                    if (parcel.dimension().equals(dimension) && isNear(parcel, area, minY, maxY)) {
                        found.add(new Holding(estate, parcel));
                    }
                }
            }
        } else {
            for (ChunkIndex.Entry entry : lookups.index.inArea(dimension, area)) {
                if (isNear(entry.parcel(), area, minY, maxY)) {
                    found.add(holding(entry));
                }
            }
        }
        return found;
    }

    static boolean isNear(Parcel parcel, Bounds area, int minY, int maxY) {
        return parcel.sharesHeight(minY, maxY) && parcel.footprint().bounds().intersects(area);
    }

    /**
     * Makes a change, all of it or nothing.
     *
     * @return the estates as stored, with their new revisions
     * @throws IllegalArgumentException if the change contradicts itself or the store. Nothing has
     *                                  changed then.
     */
    public List<Estate> apply(EstateChange change) {
        List<Estate> stored = new ArrayList<>();
        for (Estate estate : change.put()) {
            Estate old = estates.get(estate.id());
            stored.add(estate.withRevision(old == null ? 1 : old.revision() + 1));
        }
        replay(new EstateChange(stored, change.remove()));
        return stored;
    }

    /**
     * Makes a change that another store has made already, and keeps the revisions it gave.
     *
     * @throws IllegalArgumentException if the change contradicts itself or the store. Nothing has
     *                                  changed then.
     */
    public void replay(EstateChange change) {
        refuseContradictions(change);
        List<Estate> stored = List.copyOf(change.put());
        // take everything out before putting anything in, since a parcel may move between estates
        for (UUID id : change.remove()) {
            lookups.remove(estates.remove(id), null);
        }
        for (Estate estate : stored) {
            Estate old = estates.get(estate.id());
            if (old != null) {
                lookups.remove(old, estate);
            }
        }
        for (Estate estate : stored) {
            lookups.add(estate, estates.put(estate.id(), estate));
        }
    }

    /** Replaces everything, keeping the revisions. For loading a world. */
    public void load(Collection<Estate> loaded) {
        Map<UUID, Estate> incoming = new HashMap<>();
        for (Estate estate : loaded) {
            if (incoming.put(estate.id(), estate) != null) {
                throw new IllegalArgumentException("estate " + estate.id() + " is listed twice");
            }
        }
        List<String> problems = contradictions(incoming);
        if (!problems.isEmpty()) {
            throw new IllegalArgumentException(String.join(", ", problems));
        }
        estates.clear();
        estates.putAll(incoming);
        lookups = Lookups.of(incoming.values());
    }

    /**
     * Works out all lookups again and compares them with those in use.
     *
     * @return what is wrong, in words. Empty if all is well.
     */
    public List<String> verify() {
        List<String> problems = contradictions(estates);
        problems.addAll(lookups.compare(Lookups.of(estates.values())));
        return problems;
    }

    private void refuseContradictions(EstateChange change) {
        List<String> problems = new ArrayList<>();
        for (UUID id : change.remove()) {
            if (!estates.containsKey(id)) {
                problems.add("estate " + id + " does not exist");
            }
        }
        Map<UUID, Estate> changed = new HashMap<>();
        for (Estate estate : change.put()) {
            changed.put(estate.id(), estate);
            Estate old = estates.get(estate.id());
            if (old != null && old.type() != estate.type()) {
                problems.add("estate " + estate.id() + " cannot turn from " + old.type() + " into " + estate.type());
            }
            if (estate.nationId() != null && !isNationAfter(estate.nationId(), change)) {
                problems.add("estate " + estate.id() + " has no nation");
            }
            for (Parcel parcel : estate.parcels()) {
                UUID holder = lookups.byParcel.get(parcel.id());
                if (holder != null && !holder.equals(estate.id()) && !change.remove().contains(holder)
                        && change.put().stream().noneMatch(other -> other.id().equals(holder))) {
                    problems.add("parcel " + parcel.id() + " belongs to another estate");
                }
                // a citizen that became a Personal parcel would earn its nation's owner a Personal deed
                if (holder != null && estates.get(holder).type() != estate.type()) {
                    problems.add("parcel " + parcel.id() + " cannot turn from " + estates.get(holder).type()
                            + " into " + estate.type());
                }
            }
        }
        for (UUID id : change.remove()) {
            for (Estate tenant : tenants(id)) {
                if (!change.remove().contains(tenant.id()) && !changed.containsKey(tenant.id())) {
                    problems.add("estate " + tenant.id() + " would lose its nation");
                }
            }
        }
        Set<UUID> parcelIds = new HashSet<>();
        for (Estate estate : change.put()) {
            for (Parcel parcel : estate.parcels()) {
                if (!parcelIds.add(parcel.id())) {
                    problems.add("parcel " + parcel.id() + " is in two estates");
                }
            }
        }
        if (!problems.isEmpty()) {
            throw new IllegalArgumentException(String.join(", ", problems));
        }
    }

    private boolean isNationAfter(UUID nationId, EstateChange change) {
        for (Estate estate : change.put()) {
            if (estate.id().equals(nationId)) {
                return estate.type() == EstateType.NATION;
            }
        }
        Estate nation = estates.get(nationId);
        return nation != null && nation.type() == EstateType.NATION && !change.remove().contains(nationId);
    }

    private static List<String> contradictions(Map<UUID, Estate> estates) {
        List<String> problems = new ArrayList<>();
        Set<UUID> parcelIds = new HashSet<>();
        for (Estate estate : estates.values()) {
            if (estate.nationId() != null) {
                Estate nation = estates.get(estate.nationId());
                if (nation == null || nation.type() != EstateType.NATION) {
                    problems.add("estate " + estate.id() + " has no nation");
                }
            }
            for (Parcel parcel : estate.parcels()) {
                if (!parcelIds.add(parcel.id())) {
                    problems.add("parcel " + parcel.id() + " is in two estates");
                }
            }
        }
        return problems;
    }

    private Holding holding(ChunkIndex.Entry entry) {
        return new Holding(estates.get(entry.estateId()), entry.parcel());
    }

    private List<Estate> estatesOf(Set<UUID> ids) {
        return ids == null ? List.of() : ids.stream().map(estates::get).toList();
    }

    /**
     * Everything worked out from the estates, to find them quickly.
     *
     * @author Mark Gottschling on 12/21/2026
     */
    private static final class Lookups {

        private final Map<UUID, Set<UUID>> byOwner = new HashMap<>();
        private final Map<UUID, Set<UUID>> byNation = new HashMap<>();
        private final Map<UUID, UUID> byParcel = new HashMap<>();
        private final ChunkIndex index = new ChunkIndex();

        static Lookups of(Collection<Estate> estates) {
            Lookups lookups = new Lookups();
            estates.forEach(estate -> lookups.add(estate, null));
            return lookups;
        }

        /** @param replaces the estate it replaces, whose unchanged parcels are still indexed, or null */
        void add(Estate estate, Estate replaces) {
            if (estate.ownerId() != null) {
                byOwner.computeIfAbsent(estate.ownerId(), id -> new LinkedHashSet<>()).add(estate.id());
            }
            if (estate.nationId() != null) {
                byNation.computeIfAbsent(estate.nationId(), id -> new LinkedHashSet<>()).add(estate.id());
            }
            for (Parcel parcel : estate.parcels()) {
                byParcel.put(parcel.id(), estate.id());
                if (replaces == null || !replaces.parcels().contains(parcel)) {
                    index.add(estate.id(), estate.type(), parcel);
                }
            }
        }

        /** @param replacement what takes the estate's place, whose unchanged parcels stay indexed, or null */
        void remove(Estate estate, Estate replacement) {
            dropFrom(byOwner, estate.ownerId(), estate.id());
            dropFrom(byNation, estate.nationId(), estate.id());
            for (Parcel parcel : estate.parcels()) {
                byParcel.remove(parcel.id());
                if (replacement == null || !replacement.parcels().contains(parcel)) {
                    index.remove(parcel);
                }
            }
        }

        private static void dropFrom(Map<UUID, Set<UUID>> map, UUID key, UUID id) {
            if (key != null) {
                map.computeIfPresent(key, (k, ids) -> ids.remove(id) && ids.isEmpty() ? null : ids);
            }
        }

        List<String> compare(Lookups fresh) {
            List<String> problems = new ArrayList<>();
            if (!byOwner.equals(fresh.byOwner)) {
                problems.add("the list of estates by owner is out of date");
            }
            if (!byNation.equals(fresh.byNation)) {
                problems.add("the list of estates by nation is out of date");
            }
            if (!byParcel.equals(fresh.byParcel)) {
                problems.add("the list of parcels is out of date");
            }
            problems.addAll(index.compare(fresh.index));
            return problems;
        }
    }
}
