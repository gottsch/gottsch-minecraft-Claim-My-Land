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

import java.util.EnumMap;
import java.util.Map;

/**
 * The server settings the claim rules need. The server sends them to every client, so that a preview
 * gives the same answer.
 *
 * @param parcelBuffer        the gap around Personal parcels, citizens and parks
 * @param nationBuffer        the gap around nations
 * @param nationReserve       a wider gap that nations keep from other owners' nations, or 0
 * @param nationOutposts      whether a nation may have land that does not touch the rest of it
 * @param limits              by type
 * @param buildLimits         by dimension. A dimension that is missing is not checked.
 *
 * @author Mark Gottschling on 12/21/2026
 */
public record ClaimSettings(int parcelBuffer, int nationBuffer, int nationReserve, boolean nationOutposts,
                            Map<EstateType, Limits> limits, Map<String, HeightRange> buildLimits) {

    /**
     * The most one estate may have.
     *
     * @param widestSide of one parcel, whatever its deed allows
     * @param maxArea    of the whole estate, in columns
     *
     * @author Mark Gottschling on 12/21/2026
     */
    public record Limits(int widestSide, int maxParcels, long maxArea) {
    }

    /**
     * The lowest and highest block of a dimension, both inclusive.
     *
     * @author Mark Gottschling on 12/21/2026
     */
    public record HeightRange(int minY, int maxY) {
    }

    /** Minecraft worlds end just before this many blocks from the centre. */
    static final int WORLD_EDGE = 30_000_000;

    public ClaimSettings {
        if (parcelBuffer < 0 || nationBuffer < 0 || nationReserve < 0) {
            throw new IllegalArgumentException("a buffer cannot be negative");
        }
        Map<EstateType, Limits> all = new EnumMap<>(EstateType.class);
        all.putAll(limits);
        for (EstateType type : EstateType.values()) {
            if (!all.containsKey(type)) {
                throw new IllegalArgumentException("the limits for " + type + " are missing");
            }
        }
        limits = Map.copyOf(all);
        buildLimits = Map.copyOf(buildLimits);
    }

    /** Zones have none, since they lie inside a nation that has one. */
    public int buffer(EstateType type) {
        return switch (type) {
            case NATION -> nationBuffer;
            case ZONE -> 0;
            default -> parcelBuffer;
        };
    }

    int widestBuffer() {
        return Math.max(parcelBuffer, Math.max(nationBuffer, nationReserve));
    }
}
