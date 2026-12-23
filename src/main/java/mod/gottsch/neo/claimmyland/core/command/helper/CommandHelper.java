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
package mod.gottsch.neo.claimmyland.core.command.helper;

import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.Holding;
import mod.gottsch.neo.claimmyland.core.config.Config;
import mod.gottsch.neo.claimmyland.core.registry.PlayerRegistry;
import mod.gottsch.neo.claimmyland.core.util.LangUtil;
import mod.gottsch.neo.claimmyland.server.ClaimMessages;
import mod.gottsch.neo.claimmyland.server.Claims;
import mod.gottsch.neo.claimmyland.server.service.Outcome;
import mod.gottsch.neo.claimmyland.server.service.Refusal;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;

/**
 * coordination utilities for command implementations: player/estate lookup,
 * persistence, and the single gateway for sending formatted output to the player.
 *
 * <p><b>sending contract:</b> all command output must go through
 * {@link #sendLines}, {@link #sendSuccess}, {@link #sendFailure}, or
 * {@link #sendWarning}. Commands must never call
 * {@code source.sendSuccess()} / {@code source.sendFailure()} directly.</p>
 *
 * <p><b>future direction (v2.x):</b> the {@code send*} methods here will migrate
 * to a default method on the {@code SubCommand} interface, at which point
 * {@code CommandHelper} will become a pure lookup/coordination class.</p>
 *
 * @author Mark Gottschling 9/16/2024
 */
public class CommandHelper {

	public static final int DONE = 1;
	public static final int FAILED = -1;

	// ===== the estate that a command is about =====

	/** Finds an estate by its name, or says that there is none. */
	public static int withEstate(CommandSourceStack source, UUID ownerId, String estateName, String failureKey,
								 ToIntFunction<Estate> action) {
		Optional<Estate> estate = findEstate(ownerId, estateName);
		if (estate.isEmpty()) {
			sendFailure(source, failureKey, ClaimMessages.key(Refusal.NO_SUCH_ESTATE));
			return FAILED;
		}
		return action.applyAsInt(estate.get());
	}

	/** Finds a parcel by the names of its estate and its own, or says that there is none. */
	public static int withParcel(CommandSourceStack source, UUID ownerId, String estateName, String parcelName,
								 String failureKey, ToIntFunction<Holding> action) {
		Optional<Holding> holding = findEstate(ownerId, estateName).flatMap(estate -> estate.parcels().stream()
				.filter(parcel -> parcel.name().equalsIgnoreCase(parcelName))
				.findFirst().map(parcel -> new Holding(estate, parcel)));
		if (holding.isEmpty()) {
			sendFailure(source, failureKey, ClaimMessages.key(Refusal.NO_SUCH_PARCEL));
			return FAILED;
		}
		return action.applyAsInt(holding.get());
	}

	public static Optional<Estate> findEstate(UUID ownerId, String estateName) {
		return Claims.store().ownedBy(ownerId).stream()
				.filter(estate -> estate.name().equalsIgnoreCase(estateName))
				.findFirst();
	}

	/** Finds another player that a command names, or says that there is none. */
	public static int withPlayer(CommandSourceStack source, String playerName, ToIntFunction<UUID> action) {
		Optional<UUID> playerId = playerName.isBlank() ? Optional.empty() : getPlayerUuid(source, playerName);
		if (playerId.isEmpty()) {
			sendUnableToLocatePlayerMessage(source, playerName);
			return FAILED;
		}
		return action.applyAsInt(playerId.get());
	}

	// ===== what came of it =====

	/** Says that it was done, or why it was not. */
	public static int finish(CommandSourceStack source, Outcome outcome, String failureKey, String successKey) {
		return finish(source, outcome, failureKey, estate -> sendSuccess(source, successKey));
	}

	public static int finish(CommandSourceStack source, Outcome outcome, String failureKey,
							 Consumer<Estate> onSuccess) {
		if (!outcome.isOk()) {
			sendFailure(source, failureKey, ClaimMessages.key(outcome), ClaimMessages.others(outcome));
			return FAILED;
		}
		onSuccess.accept(outcome.estate());
		return DONE;
	}

	// ===== messages =====

	public static void sendLines(CommandSourceStack source, List<Component> lines) {
		for (Component line : lines) {
			source.sendSuccess(() -> line, false);
		}
	}

	/**
	 * sends error lines: the first line goes through {@code source.sendFailure()}
	 * so it is flagged in the operator feedback log; all subsequent lines go
	 * through {@code source.sendSuccess()} so they are visible to the player.
	 *
	 * <p>this is intentional — visual colouring (red bold) is already embedded
	 * in the Component styles produced by {@link CommandResponseFormatter}.</p>
	 *
	 * @param source the command source
	 * @param lines  the pre-built lines from {@link CommandResponseFormatter#formatError}
	 */
	private static void sendErrorLines(CommandSourceStack source, List<Component> lines) {
		if (lines.isEmpty()) return;
		source.sendFailure(lines.get(0));
		lines.subList(1, lines.size()).forEach(line -> source.sendSuccess(() -> line, false));
	}

	/**
	 * sends a boxed green success response (shorthand — title line only, no body).
	 * use for simple outcomes where the title is self-explanatory.
	 *
	 * @param source   the command source
	 * @param titleKey lang key for the title (e.g. "parcel.demolish.success")
	 */
	public static void sendSuccess(CommandSourceStack source, String titleKey) {
		sendLines(source, CommandResponseFormatter.formatSuccess(titleKey));
	}

	/**
	 * sends a boxed green success response with a body line.
	 *
	 * @param source   the command source
	 * @param titleKey lang key for the bold white title
	 * @param bodyKey  lang key for the grey body message
	 * @param bodyArgs optional format arguments for the body translation
	 */
	public static void sendSuccess(CommandSourceStack source, String titleKey, String bodyKey, Object... bodyArgs) {
		sendLines(source, CommandResponseFormatter.formatSuccess(titleKey, bodyKey, bodyArgs));
	}

	/**
	 * sends a boxed red error response (shorthand — title line only, no body).
	 * Use for simple failures where the title is self-explanatory.
	 *
	 * <p>routes through {@code source.sendFailure()} for the first (header) line
	 * so it is flagged correctly in the operator feedback log, then
	 * {@code source.sendSuccess()} for the body lines so they reach the player.</p>
	 *
	 * @param source   the command source
	 * @param titleKey lang key for the title (e.g. "estate.demolish.failure")
	 */
	public static void sendFailure(CommandSourceStack source, String titleKey) {
		sendErrorLines(source, CommandResponseFormatter.formatFailure(titleKey));
	}

	/**
	 * sends a boxed red error response with a body line.
	 *
	 * @param source   the command source
	 * @param titleKey lang key for the bold white title
	 * @param bodyKey  lang key for the grey body message
	 * @param bodyArgs optional format arguments for the body translation
	 */
	public static void sendFailure(CommandSourceStack source, String titleKey, String bodyKey, Object... bodyArgs) {
		sendErrorLines(source, CommandResponseFormatter.formatFailure(titleKey, bodyKey, bodyArgs));
	}

	/**
	 * sends a boxed yellow warning response (shorthand — title line only, no body).
	 *
	 * @param source   the command source
	 * @param titleKey lang key for the title
	 */
	public static void sendWarning(CommandSourceStack source, String titleKey) {
		sendLines(source, CommandResponseFormatter.formatWarning(titleKey));
	}

	/**
	 * sends a boxed yellow warning response with a body line.
	 *
	 * @param source   the command source
	 * @param titleKey lang key for the bold white title
	 * @param bodyKey  lang key for the grey body message
	 * @param bodyArgs optional format arguments for the body translation
	 */
	public static void sendWarning(CommandSourceStack source, String titleKey, String bodyKey, Object... bodyArgs) {
		sendLines(source, CommandResponseFormatter.formatWarning(titleKey, bodyKey, bodyArgs));
	}

	// =====================================================================
	// CONVENIENCE MESSAGE WRAPPERS
	// these cover the common cases that appear across many commands. all
	// delegate to sendFailure / sendLines above — never to source directly.
	// =====================================================================

	/**
	 * sends the standard "unexpected error" failure message.
	 * Use in catch blocks where no more specific message is available.
	 */
	public static void unexpectedError(CommandSourceStack source) {
		sendFailure(source, "unexpected_error");
	}

	/**
	 * sends a boxed red error response for the given lang key.
	 * prefer the typed {@link #sendFailure(CommandSourceStack, String)} overload;
	 * this exists for backward compatibility with existing call sites.
	 *
	 * @param source the command source
	 * @param key    the lang key passed to {@link LangUtil#chat(String)}
	 */
	public static void failure(CommandSourceStack source, String key) {
		sendFailure(source, key);
	}

	/**
	 * sends the standard "unable to locate player" failure message with the
	 * player name embedded.
	 *
	 * @param source the command source
	 * @param name   the player name that could not be found
	 */
	public static void sendUnableToLocatePlayerMessage(CommandSourceStack source, String name) {
		sendFailure(source, "unable_locate_player", "unable_locate_player.body", name);
	}

	/**
	 * sends the standard "unable to locate player" failure message without a
	 * specific name (used when the name is not available at the call site).
	 *
	 * @param source the command source
	 */
	public static void sendUnableToLocatePlayerMessage(CommandSourceStack source) {
		sendFailure(source, "unable_locate_player");
	}

	/**
	 * sends the standard "deed generate failure" failure message.
	 *
	 * @param source     the command source
	 * @param nationName the nation name involved (currently unused in the message
	 *                   body but retained for future use)
	 */
	public static void sendUnableToGenerateDeedMessage(CommandSourceStack source, String nationName) {
		sendFailure(source, "deed.generate.failure");
	}

	// =====================================================================
	// LOOKUP / COORDINATION UTILITIES
	// =====================================================================

	// ===== players =====

	public static Optional<UUID> getPlayerUuid(CommandSourceStack source, String playerName) {
		return PlayerRegistry.getPlayerUuid(source.getLevel(), playerName);
	}

	public static Optional<String> getPlayerName(CommandSourceStack source, UUID playerUuid) {
		return PlayerRegistry.getPlayerName(source.getLevel(), playerUuid);
	}

	public static void saveServerConfig() {
		Config.SERVER_SPEC.save();
	}
}
