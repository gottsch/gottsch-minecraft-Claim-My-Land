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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/**
 * One complete change: estates to add or replace, and estates to delete. It is judged as a whole by
 * {@link ClaimRules#check} and applied as a whole by {@link EstateStore#apply}.
 *
 * @author Mark Gottschling on 12/21/2026
 */
public record EstateChange(List<Estate> put, Set<UUID> remove) {

    public EstateChange {
        put = List.copyOf(put);
        remove = Set.copyOf(remove);
        Set<UUID> ids = new HashSet<>(remove);
        for (Estate estate : put) {
            if (!ids.add(estate.id())) {
                throw new IllegalArgumentException("estate " + estate.id() + " is in the change twice");
            }
        }
    }

    public static EstateChange put(Estate... estates) {
        return new EstateChange(List.of(estates), Set.of());
    }

    /** Deletes an estate. A nation takes its zones and citizens with it. */
    public static EstateChange demolish(EstateView view, UUID estateId) {
        Set<UUID> remove = new HashSet<>();
        remove.add(estateId);
        view.tenants(estateId).forEach(tenant -> remove.add(tenant.id()));
        return new EstateChange(List.of(), remove);
    }

    /**
     * Hands an estate to a new owner, who starts without the old one's friends and settings. A nation's zones
     * go with it, while its citizens keep their own land.
     *
     * @param starting what a new estate of a type starts with
     */
    public static EstateChange transfer(EstateView view, UUID estateId, UUID newOwnerId,
                                        Function<EstateType, AccessPolicy> starting) {
        List<Estate> put = new ArrayList<>();
        Estate estate = view.get(estateId).orElseThrow(() -> new IllegalArgumentException("no such estate"));
        put.add(handOver(estate, newOwnerId, starting));
        for (Estate tenant : view.tenants(estateId)) {
            if (tenant.type() == EstateType.ZONE) {
                put.add(handOver(tenant, newOwnerId, starting));
            }
        }
        return new EstateChange(put, Set.of());
    }

    private static Estate handOver(Estate estate, UUID newOwnerId, Function<EstateType, AccessPolicy> starting) {
        return estate.withOwner(newOwnerId)
                .withAccess(starting.apply(estate.type()).withNationAccess(estate.access().nationAccess()))
                .withBorderMarks(List.of())
                .withRelinquished(false);
    }

    /**
     * Moves the parcels of one estate into another, whose settings then go for them too. Only the exceptions
     * for single blocks come along. A nation's zones and citizens move along, and its unused
     * citizen deeds stay good.
     */
    public static EstateChange join(EstateView view, Estate into, Estate from) {
        List<Parcel> parcels = new ArrayList<>(into.parcels());
        parcels.addAll(from.parcels());
        List<Estate> put = new ArrayList<>();
        Set<UUID> formerIds = new HashSet<>(into.formerIds());
        if (from.type() == EstateType.NATION) {
            formerIds.add(from.id());
            formerIds.addAll(from.formerIds());
        }
        // the stones keep standing, and those of the estate that goes on decide where its floor is
        List<BorderMark> marks = new ArrayList<>(from.borderMarks());
        marks.addAll(into.borderMarks());
        put.add(into.withParcels(parcels).withAccess(into.access().withBlocksOf(from.access()))
                .withBorderMarks(marks).withFormerIds(formerIds));
        Collection<Estate> tenants = view.tenants(from.id());
        tenants.forEach(tenant -> put.add(tenant.withNation(into.id())));
        return new EstateChange(put, Set.of(from.id()));
    }
}
