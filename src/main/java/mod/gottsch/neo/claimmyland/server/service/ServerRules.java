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
package mod.gottsch.neo.claimmyland.server.service;

import mod.gottsch.neo.claimmyland.core.claim.AccessPolicy;
import mod.gottsch.neo.claimmyland.core.claim.ClaimRules;
import mod.gottsch.neo.claimmyland.core.claim.EstateType;
import mod.gottsch.neo.claimmyland.core.claim.Parcel;

import java.util.UUID;

/**
 * What only the server knows. A client can run {@link ClaimRules} for a preview, but not these.
 *
 * @author Mark Gottschling on 12/22/2026
 */
public interface ServerRules {

    /** What is in the way of new land, apart from other claims. */
    enum Ground {
        FREE,
        WARNING,
        STRUCTURE,
        EXCLUDED_DIMENSION
    }

    /** With the settings of this moment. */
    ClaimRules claimRules();

    Ground ground(EstateType type, Parcel parcel);

    /** What a new estate starts with. */
    default AccessPolicy startingAccess(EstateType type) {
        return AccessPolicy.startingFor(type);
    }

    /** How many estates one player may claim. */
    int estatesPerPlayer();

    /** How many columns one player may claim in all estates together. */
    long areaPerPlayer();

    /** A name that no estate has had yet. */
    String newEstateName(UUID ownerId);

    String playerName(UUID playerId);
}
