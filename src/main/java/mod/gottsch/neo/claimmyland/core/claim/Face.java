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
 * Sides of blocks that all lie in one plane.
 *
 * @param axis  the direction in which they face
 * @param at    where the plane cuts that axis
 * @param sides by the other two coordinates. For level ones, those are X and Z like those of a column. For upright
 *              ones, the first is X or Z and the second is the height
 *
 * @author Mark Gottschling on 12/25/2026
 */
public record Face(Axis axis, int at, ColumnSet sides) {

    /**
     * @author Mark Gottschling on 12/25/2026
     */
    public enum Axis {
        X, Y, Z
    }

    public static Face level(int y, ColumnSet columns) {
        return new Face(Axis.Y, y, columns);
    }
}
