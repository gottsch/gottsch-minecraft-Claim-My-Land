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
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Read access to a set of estates. {@link ClaimRules} works on this, so that it can judge the store
 * as it is and as it would be after a change.
 *
 * @author Mark Gottschling on 12/21/2026
 */
public interface EstateView {

    Optional<Estate> get(UUID estateId);

    /** The zones and citizens of a nation. */
    Collection<Estate> tenants(UUID nationId);

    /** Whether a player owns a citizen parcel in the nation that some land belongs to. */
    default boolean isCitizen(UUID playerId, Estate land) {
        if (!land.type().hasCitizens()) {
            return false;
        }
        UUID nationId = land.type() == EstateType.NATION ? land.id() : land.nationId();
        return tenants(nationId).stream().anyMatch(tenant -> tenant.type() == EstateType.CITIZEN
                && !tenant.relinquished() && playerId.equals(tenant.ownerId()));
    }

    /**
     * Every parcel whose surrounding box reaches into the given space. A parcel that is not
     * rectangular may still miss it.
     */
    List<Holding> near(String dimension, Bounds area, int minY, int maxY);
}
