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
 * A border stone, which shows someone the border of the estate around it.
 *
 * @param viewerId who sees the border
 * @param parcelId where the stone stands
 * @param y        the height of the stone, and so of the floor that is drawn
 *
 * @author Mark Gottschling on 12/23/2026
 */
public record BorderMark(UUID viewerId, UUID parcelId, int y) {

    public BorderMark {
        if (viewerId == null || parcelId == null) {
            throw new IllegalArgumentException("a border stone belongs to someone and stands on a parcel");
        }
    }

    boolean isSamePlaceAs(BorderMark other) {
        return viewerId.equals(other.viewerId) && parcelId.equals(other.parcelId);
    }
}
