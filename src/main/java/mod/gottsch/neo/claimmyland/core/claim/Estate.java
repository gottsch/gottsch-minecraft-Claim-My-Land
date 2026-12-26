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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * A named claim, holding one or more parcels. Never changes once made: an edit makes a new estate
 * with the same ID and hands it to {@link EstateStore#apply}.
 *
 * @param ownerId       null only for parks, which belong to the server
 * @param nationId      the nation a zone or citizen sits in, and null for every other type
 * @param borderMarks   the border stones on it, the last one placed at the end. Whoever placed one sees the
 *                      border
 * @param relinquished  given up by its owner and waiting for a deed to reclaim it
 * @param revision      goes up on every change
 * @param formerIds     the nations that were joined to this one. Citizen deeds may still name them
 *
 * @author Mark Gottschling on 12/21/2026
 */
public record Estate(UUID id, EstateType type, UUID ownerId, String name, UUID nationId, AccessPolicy access,
                     List<Parcel> parcels, List<BorderMark> borderMarks, boolean relinquished, int revision,
                     Set<UUID> formerIds) {

    public Estate {
        if (id == null || type == null || name == null || access == null) {
            throw new IllegalArgumentException("an estate needs an ID, a type, a name and an access policy");
        }
        if (ownerId == null && type != EstateType.PARK) {
            throw new IllegalArgumentException("only a park may have no owner");
        }
        if (type.isTenant() != (nationId != null)) {
            throw new IllegalArgumentException("zones and citizens, and only they, belong to a nation");
        }
        parcels = List.copyOf(parcels);
        if (parcels.isEmpty()) {
            throw new IllegalArgumentException("an estate needs at least one parcel");
        }
        Set<UUID> ids = new HashSet<>();
        for (Parcel parcel : parcels) {
            if (!ids.add(parcel.id())) {
                throw new IllegalArgumentException("parcel " + parcel.id() + " is listed twice");
            }
        }
        // what was said about a block that is no longer on the land must not come back later
        access = access.within(parcels);
        // a parcel that leaves takes its stones along
        borderMarks = borderMarks.stream().filter(mark -> ids.contains(mark.parcelId())).toList();
        formerIds = Set.copyOf(formerIds);
    }

    /** A new estate that nobody has edited yet. */
    public static Estate create(UUID id, EstateType type, UUID ownerId, String name, UUID nationId,
                                AccessPolicy access, List<Parcel> parcels) {
        return new Estate(id, type, ownerId, name, nationId, access, parcels, List.of(), false, 0, Set.of());
    }

    /** In columns. Land where two parcels of the estate overlap counts once. */
    public long area() {
        if (parcels.size() == 1) {
            return parcels.get(0).footprint().area();
        }
        Map<String, ColumnSet.Builder> columns = new HashMap<>();
        for (Parcel parcel : parcels) {
            columns.computeIfAbsent(parcel.dimension(), d -> new ColumnSet.Builder())
                    .add(ColumnSet.of(parcel.footprint()));
        }
        long area = 0;
        for (ColumnSet.Builder builder : columns.values()) {
            area += builder.build().count();
        }
        return area;
    }

    public Set<String> dimensions() {
        Set<String> dimensions = new HashSet<>();
        for (Parcel parcel : parcels) {
            dimensions.add(parcel.dimension());
        }
        return dimensions;
    }

    public Estate withName(String newName) {
        return new Estate(id, type, ownerId, newName, nationId, access, parcels, borderMarks, relinquished,
                revision, formerIds);
    }

    public Estate withOwner(UUID newOwnerId) {
        return new Estate(id, type, newOwnerId, name, nationId, access, parcels, borderMarks, relinquished,
                revision, formerIds);
    }

    public Estate withNation(UUID newNationId) {
        return new Estate(id, type, ownerId, name, newNationId, access, parcels, borderMarks, relinquished,
                revision, formerIds);
    }

    public Estate withAccess(AccessPolicy newAccess) {
        return new Estate(id, type, ownerId, name, nationId, newAccess, parcels, borderMarks, relinquished,
                revision, formerIds);
    }

    public Estate withParcels(List<Parcel> newParcels) {
        return new Estate(id, type, ownerId, name, nationId, access, newParcels, borderMarks, relinquished,
                revision, formerIds);
    }

    public Estate withBorderMarks(List<BorderMark> newMarks) {
        return new Estate(id, type, ownerId, name, nationId, access, parcels, newMarks, relinquished,
                revision, formerIds);
    }

    /**
     * Only one stone per viewer counts on each parcel.
     *
     * @param isNewest whether it was placed just now, which decides the height of the floor
     */
    public Estate withBorderMark(BorderMark mark, boolean isNewest) {
        List<BorderMark> marks = new ArrayList<>(borderMarks);
        int known = 0;
        while (known < marks.size() && !marks.get(known).isSamePlaceAs(mark)) {
            known++;
        }
        boolean isKnown = known < marks.size();
        if (isKnown) {
            marks.remove(known);
        }
        marks.add(isNewest ? marks.size() : isKnown ? known : 0, mark);
        return withBorderMarks(marks);
    }

    public Estate withoutBorderMark(UUID viewerId, UUID parcelId) {
        BorderMark gone = new BorderMark(viewerId, parcelId, 0);
        return withBorderMarks(borderMarks.stream().filter(mark -> !mark.isSamePlaceAs(gone)).toList());
    }

    /** The stones whose border a player sees: their own, or on their own estate those of others too. */
    public List<BorderMark> borderMarksFor(UUID playerId) {
        List<BorderMark> own = borderMarks.stream().filter(mark -> mark.viewerId().equals(playerId)).toList();
        return own.isEmpty() && playerId.equals(ownerId) ? borderMarks : own;
    }

    public Estate withRelinquished(boolean newRelinquished) {
        return new Estate(id, type, ownerId, name, nationId, access, parcels, borderMarks, newRelinquished,
                revision, formerIds);
    }

    public Estate withRevision(int newRevision) {
        return new Estate(id, type, ownerId, name, nationId, access, parcels, borderMarks, relinquished,
                newRevision, formerIds);
    }

    public Estate withFormerIds(Collection<UUID> newFormerIds) {
        return new Estate(id, type, ownerId, name, nationId, access, parcels, borderMarks, relinquished, revision,
                Set.copyOf(newFormerIds));
    }

    /** True for the estate's own ID, and for those of the nations that were joined to it. */
    public boolean isKnownAs(UUID estateId) {
        return id.equals(estateId) || estateId != null && formerIds.contains(estateId);
    }
}
