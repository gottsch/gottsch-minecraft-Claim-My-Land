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
import mod.gottsch.neo.claimmyland.core.claim.Problem;
import mod.gottsch.neo.claimmyland.core.claim.Reason;

import java.util.List;
import java.util.Optional;

/**
 * What became of a request to {@link EstateService}.
 *
 * @param refusal  why nothing was changed, or null if it was
 * @param problems what is wrong with the land, if that is why
 * @param estate   the estate as it is now, or as it was if it is gone. Null if there never was one
 * @param warning  true if the claim touches a structure that should only be warned about
 *
 * @author Mark Gottschling on 12/22/2026
 */
public record Outcome(Refusal refusal, List<Problem> problems, Estate estate, boolean warning) {

    public Outcome {
        problems = List.copyOf(problems);
    }

    static Outcome done(Estate estate) {
        return new Outcome(null, List.of(), estate, false);
    }

    /** Also for whoever finds out, before asking the service, that something cannot be done. */
    public static Outcome refused(Refusal refusal) {
        return new Outcome(refusal, List.of(), null, false);
    }

    static Outcome refused(List<Problem> problems) {
        return new Outcome(Refusal.RULES, problems, null, false);
    }

    Outcome withWarning(boolean warn) {
        return new Outcome(refusal, problems, estate, warn);
    }

    public boolean isOk() {
        return refusal == null;
    }

    /** Refused for a reason that a client cannot find out by itself. */
    public boolean isServerOnly() {
        return refusal != null && refusal != Refusal.RULES;
    }

    /** The first thing that is wrong with the land, which is the one to tell the player. */
    public Optional<Reason> reason() {
        return problems.stream().map(Problem::reason).findFirst();
    }
}
