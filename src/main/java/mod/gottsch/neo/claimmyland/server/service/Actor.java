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

import mod.gottsch.neo.claimmyland.core.claim.Estate;

import java.util.UUID;

/**
 * Who asks for a change.
 *
 * @param id       null for the server console
 * @param operator true if they may change estates that are not theirs, and are not held to player limits
 *
 * @author Mark Gottschling on 12/22/2026
 */
public record Actor(UUID id, boolean operator) {

    public static Actor player(UUID id) {
        return new Actor(id, false);
    }

    boolean mayChange(Estate estate) {
        return operator || estate.ownerId() != null && estate.ownerId().equals(id);
    }
}
