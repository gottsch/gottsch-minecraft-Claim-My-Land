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

/**
 * What an estate is for, which decides where its parcels may sit.
 *
 * @author Mark Gottschling on 12/21/2026
 */
public enum EstateType {
    PERSONAL,
    NATION,
    ZONE,
    CITIZEN,
    PARK;

    /** Zones and citizens sit inside a nation. All others sit in the wilderness. */
    public boolean isTenant() {
        return this == ZONE || this == CITIZEN;
    }

    /** Whether the citizens of the nation are more than visitors there. */
    public boolean hasCitizens() {
        return this == NATION || this == ZONE;
    }

    /** The deeper type wins where estates lie on top of each other. */
    public int depth() {
        return switch (this) {
            case CITIZEN -> 2;
            case ZONE -> 1;
            default -> 0;
        };
    }

    /** True if one of the two types is made to sit inside the other. */
    public boolean nestsWith(EstateType other) {
        return this == NATION && other.isTenant()
                || other == NATION && isTenant()
                || this == ZONE && other == CITIZEN
                || this == CITIZEN && other == ZONE;
    }
}
