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

import java.util.UUID;

/**
 * One thing that is wrong with a claim or a change.
 *
 * @param estateId the estate the problem is about. Null while a claim has no estate yet.
 * @param parcelId its parcel. Null if the problem is about the estate as a whole.
 * @param otherId  the other estate involved, or null
 * @param columns  the columns to paint red. Empty if no columns are to blame.
 *
 * @author Mark Gottschling on 12/21/2026
 */
public record Problem(Reason reason, UUID estateId, UUID parcelId, UUID otherId, ColumnSet columns) {

    static Problem of(Reason reason) {
        return new Problem(reason, null, null, null, ColumnSet.EMPTY);
    }

    static Problem of(Reason reason, Estate estate) {
        return new Problem(reason, estate.id(), null, null, ColumnSet.EMPTY);
    }

    static Problem of(Reason reason, Estate estate, Parcel parcel) {
        return new Problem(reason, estate.id(), parcel.id(), null, ColumnSet.EMPTY);
    }
}
