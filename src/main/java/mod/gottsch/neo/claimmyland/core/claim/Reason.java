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
 * Why a claim or a change is refused.
 *
 * @author Mark Gottschling on 12/21/2026
 */
public enum Reason {
    // who may claim, and with what
    /** Citizen deeds, zones and citizens belong inside a nation. */
    NOT_IN_NATION,
    /** The nation is closed, and the deed was not made for it. */
    NATION_CLOSED,
    /** Inside a nation, a deed works only in a zone. */
    OUTSIDE_ZONE,
    /** Only a nation's owner may place zones and citizens in it with the marker. */
    NOT_NATION_OWNER,
    /** Only ops may make parks. */
    OPS_ONLY,
    /** The land is not relinquished, or the deed is not of a kind that can reclaim it. */
    CANNOT_RECLAIM,
    /** The deed's budget is smaller than the land to reclaim. */
    DEED_TOO_SMALL,

    // limits
    TOO_WIDE,
    OVER_BUDGET,
    OUTSIDE_WORLD,
    TOO_MANY_PARCELS,
    TOO_MUCH_AREA,
    /** An estate may not grow into another dimension. */
    OTHER_DIMENSION,
    /** The server does not allow nations to have land apart from the rest. */
    NO_OUTPOSTS,

    // coverage
    /** Part of a zone or citizen lies outside its nation. */
    NOT_COVERED,
    /** A citizen lies partly inside a zone, or in two different ones. */
    HALF_IN_ZONE,
    /** The parcels of one zone lie in parts of the nation that do not touch. */
    ZONE_SPLIT,

    // neighbours
    OVERLAPS,
    TOO_CLOSE,

    // dependents
    /** A zone or citizen still needs the land. */
    LAND_IN_USE
}
