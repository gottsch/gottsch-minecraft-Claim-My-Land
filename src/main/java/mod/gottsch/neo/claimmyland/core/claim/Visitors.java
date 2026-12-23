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
 * Which visitors may do something on an estate's land. The owner and their friends are not visitors: they
 * always may.
 *
 * @author Mark Gottschling on 12/23/2026
 */
public enum Visitors {
    // from the strictest to the most open
    NOBODY,
    /** Whoever owns a citizen parcel in the nation. Only on the land of nations and zones. */
    CITIZENS,
    EVERYONE;

    public boolean include(boolean isCitizen) {
        return this == EVERYONE || this == CITIZENS && isCitizen;
    }

    public Visitors orStricter(Visitors other) {
        return other.ordinal() < ordinal() ? other : this;
    }
}
