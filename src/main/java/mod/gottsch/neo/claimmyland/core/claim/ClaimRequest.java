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
 * A player's wish to claim a parcel.
 *
 * @param deedNationId the nation a Citizen deed was made for, or null
 * @param operator     whether the player is an op
 *
 * @author Mark Gottschling on 12/21/2026
 */
public record ClaimRequest(UUID playerId, Tool tool, UUID deedNationId, boolean operator, Parcel parcel) {

    /**
     * What the player holds.
     *
     * @author Mark Gottschling on 12/21/2026
     */
    public enum Tool {
        PERSONAL_DEED,
        CITIZEN_DEED,
        NATION_DEED,
        PARK_DEED,
        /** The marker, set to Zone. */
        ZONE_MARKER,
        /** The marker, set to Citizen. */
        CITIZEN_MARKER
    }
}
