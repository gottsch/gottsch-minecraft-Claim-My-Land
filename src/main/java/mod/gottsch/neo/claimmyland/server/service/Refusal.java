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

/**
 * Why {@link EstateService} did not make a change.
 *
 * @author Mark Gottschling on 12/22/2026
 */
public enum Refusal {
    /** The land itself is the trouble. {@link Outcome#problems()} says what and where. */
    RULES,

    NO_SUCH_ESTATE,
    NO_SUCH_PARCEL,
    NOT_OWNER,

    /** Deliberately vague. A player is not told that they are on a blacklist. */
    NOT_WELCOME,
    EXCLUDED_DIMENSION,
    STRUCTURE,
    TOO_MANY_ESTATES,
    TOO_MUCH_LAND,

    NAME_EMPTY,
    NAME_TAKEN,

    SAME_ESTATE,
    DIFFERENT_OWNERS,
    DIFFERENT_TYPES,
    DIFFERENT_NATIONS,
    DIFFERENT_DIMENSIONS,
    RELINQUISHED,
    ONLY_PARCEL,
    NOT_A_CITIZEN,
    NOT_A_NATION,

    /** Only the land of nations and zones has citizens, and creatures are never any. */
    NO_CITIZENS_HERE,
    /** An exception for a block that is somewhere else. */
    NOT_ON_THE_LAND
}
