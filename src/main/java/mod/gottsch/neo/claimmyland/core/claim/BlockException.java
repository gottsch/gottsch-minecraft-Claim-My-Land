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
 * Who may use one certain block, whatever goes for others of its kind.
 *
 * @param block the ID of the block it was made for
 * @param group the group that block was in. A copper door that weathers becomes another block, but stays a door
 *
 * @author Mark Gottschling on 12/23/2026
 */
public record BlockException(String block, AccessGroup group, Visitors visitors) {

    public BlockException {
        if (block == null || group == null || visitors == null) {
            throw new IllegalArgumentException("an exception needs a block, a group and visitors");
        }
    }

    /** False if something else is there by now. The exception is not meant for that. */
    public boolean isFor(String blockNow, AccessGroup groupNow) {
        return block.equals(blockNow) || group == groupNow;
    }
}
