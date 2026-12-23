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
 * Things that an owner allows or forbids with a single switch.
 *
 * @author Mark Gottschling on 12/23/2026
 */
public enum AccessGroup {
    /** Doors, trapdoors and gates. */
    DOORS(AccessKind.BLOCK),
    /** Buttons and levers. */
    BUTTONS(AccessKind.BLOCK),
    /** Everything with an inventory, unless it is in {@link #CRAFTING}. */
    STORAGE(AccessKind.BLOCK),
    CRAFTING(AccessKind.BLOCK),
    /** Beds and seats. */
    SEATS(AccessKind.BLOCK),
    /** Every other block. */
    OTHER(AccessKind.BLOCK),

    /** Boats and minecarts. Items without a group are off, unless there is an exception for them. */
    VEHICLES(AccessKind.ITEM),

    ANIMALS(AccessKind.CREATURE),
    /** Villagers and golems. */
    VILLAGERS(AccessKind.CREATURE),
    MONSTERS(AccessKind.CREATURE);

    private final AccessKind kind;

    AccessGroup(AccessKind kind) {
        this.kind = kind;
    }

    public AccessKind kind() {
        return kind;
    }
}
