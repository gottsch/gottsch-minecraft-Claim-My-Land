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
package mod.gottsch.neo.claimmyland.server;

import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.Reason;
import mod.gottsch.neo.claimmyland.core.command.helper.PlayerMessageHelper;
import mod.gottsch.neo.claimmyland.server.service.Outcome;
import mod.gottsch.neo.claimmyland.server.service.Refusal;
import net.minecraft.world.entity.player.Player;

import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Says why the service refused something. Every refusal and every problem with the land has a text of
 * its own, so a new one that has none shows up in a test.
 *
 * @author Mark Gottschling on 12/22/2026
 */
public final class ClaimMessages {

    private ClaimMessages() {
    }

    /** The language key of what to tell the player, without the mod's prefix. It takes {@link #others}. */
    public static String key(Outcome outcome) {
        return outcome.reason().map(ClaimMessages::key).orElseGet(() -> key(outcome.refusal()));
    }

    public static String key(Refusal refusal) {
        return "claim.refused." + refusal.name().toLowerCase(Locale.ROOT);
    }

    public static String key(Reason reason) {
        return "claim.problem." + reason.name().toLowerCase(Locale.ROOT);
    }

    /** Tells a player why something was refused, below a title. */
    public static void refuse(Player player, String titleKey, Outcome outcome) {
        PlayerMessageHelper.sendFailure(player, titleKey, key(outcome), others(outcome));
    }

    /** The names of the estates that are in the way, for the first problem only. */
    public static String others(Outcome outcome) {
        return outcome.reason().map(reason -> outcome.problems().stream()
                .filter(problem -> problem.reason() == reason && problem.otherId() != null)
                .map(problem -> Claims.store().get(problem.otherId()).map(Estate::name).orElse("?"))
                .distinct().collect(Collectors.joining(", "))).orElse("");
    }
}
