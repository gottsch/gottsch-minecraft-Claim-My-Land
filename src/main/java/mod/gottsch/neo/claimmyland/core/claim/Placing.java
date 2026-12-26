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
 * What a claim would become where it is.
 *
 * @param type     null if the claim is refused
 * @param nationId the nation it would sit in, or null
 * @param problem  why it is refused, or null
 *
 * @author Mark Gottschling on 12/21/2026
 */
public record Placing(EstateType type, UUID nationId, Problem problem) {

    static Placing as(EstateType type) {
        return new Placing(type, null, null);
    }

    static Placing in(Estate nation, EstateType type) {
        return new Placing(type, nation.id(), null);
    }

    static Placing refused(Reason reason) {
        return new Placing(null, null, Problem.of(reason));
    }

    static Placing refused(Reason reason, Estate nation) {
        return new Placing(null, null, new Problem(reason, null, null, nation.id(), ColumnSet.EMPTY));
    }

    public boolean isOk() {
        return problem == null;
    }
}
