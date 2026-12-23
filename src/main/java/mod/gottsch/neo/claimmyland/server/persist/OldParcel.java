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

import mod.gottsch.neo.claimmyland.core.claim.AccessPolicy;
import mod.gottsch.neo.claimmyland.core.claim.DeedBudget;
import mod.gottsch.neo.claimmyland.core.claim.EstateType;
import mod.gottsch.neo.claimmyland.core.claim.Parcel;
import mod.gottsch.neo.claimmyland.core.claim.RectFootprint;

import java.util.UUID;

/**
 * One parcel as 2.x saved it, with a copy of its estate and, for a zone or citizen, of its nation's
 * estate. All coordinates are absolute and inclusive.
 *
 * @param nation null for a personal or nation parcel
 *
 * @author Mark Gottschling on 12/22/2026
 */
record OldParcel(UUID id, String name, EstateType type, String dimension, int minX, int minY, int minZ,
                 int maxX, int maxY, int maxZ, OldEstate estate, OldEstate nation) {

    /**
     * An estate as 2.x saved it, once in each of its parcels.
     *
     * @author Mark Gottschling on 12/22/2026
     */
    record OldEstate(UUID id, UUID ownerId, String name, AccessPolicy access, boolean relinquished) {
    }

    /** The same land. The deed that is given back for it must have its size too. */
    Parcel toParcel(UUID newId) {
        int width = maxX - minX + 1;
        int length = maxZ - minZ + 1;
        return new Parcel(newId, name, dimension, new RectFootprint(minX, minZ, width, length), minY, maxY,
                DeedBudget.fixed(width, maxY - minY + 1, length));
    }
}
