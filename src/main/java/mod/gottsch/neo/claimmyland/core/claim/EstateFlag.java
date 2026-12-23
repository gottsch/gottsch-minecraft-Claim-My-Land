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
 * The switches of an estate. A flag that is not set follows the server's default.
 *
 * @author Mark Gottschling on 12/21/2026
 */
public enum EstateFlag {
    PREVENT_FIRE_SPREAD,
    AUTO_WHITELIST,
    ALLOW_WATER_IN,
    ALLOW_LAVA_IN,
    ALLOW_TELEPORT_IN,
    ALLOW_PVP
}
