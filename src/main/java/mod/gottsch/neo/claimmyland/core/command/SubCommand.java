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

package mod.gottsch.neo.claimmyland.core.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.server.Claims;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;

import java.util.Objects;

/**
 * @author by Mark Gottschling on 2/17/2026
 */
public interface SubCommand {
    String ADD = "add";
    String BY_OWNER = "by_owner";
    String CITIZEN_ESTATE_NAME = "citizen_estate_name";
    String CLEAR = "clear";
    String CONFIRM = "confirm";
    String DEMOLISH = "demolish";
    String DETAILS = "details";
    String ESTATE_NAME = "estate_name";
    String FILENAME = "filename";
    String LIST = "list";
    String LOAD = "load";
    String NATION_NAME = "nation_name";
    String NEW = "new";
    String NEW_NAME = "new_name";
    String NEW_OWNER_NAME = "new_owner_name";
    String OTHER_ESTATE_NAME = "other_estate_name";
    String OWNER_NAME = "owner_name";
    String PARCEL_NAME = "parcel_name";
    String PLAYER_NAME = "player_name";
    String POS = "pos";
    String RELINQUISH = "relinquish";
    String REMOVE = "remove";
    String RENAME = "rename";
    String TRANSFER = "transfer";
    String VALUE = "value";
    String ZONE_ESTATE_NAME = "zone_estate_name";

    LiteralArgumentBuilder<CommandSourceStack> build(Whose whose);

    // ------------------------------------------------------------------ arguments

    static RequiredArgumentBuilder<CommandSourceStack, String> text(String name) {
        return Commands.argument(name, StringArgumentType.string());
    }

    static RequiredArgumentBuilder<CommandSourceStack, String> text(
            String name, SuggestionProvider<CommandSourceStack> suggestions) {
        return text(name).suggests(suggestions);
    }

    static String get(CommandContext<CommandSourceStack> context, String name) {
        return StringArgumentType.getString(context, name);
    }

    /** Everyone who is online. */
    SuggestionProvider<CommandSourceStack> PLAYER_NAMES = (context, builder) ->
            SharedSuggestionProvider.suggest(context.getSource().getOnlinePlayerNames(), builder);

    /** Everyone who owns something. */
    SuggestionProvider<CommandSourceStack> OWNERS = (context, builder) ->
            Whose.suggest(builder, Claims.store().all().stream().map(Estate::ownerId)
                    .filter(Objects::nonNull).distinct()
                    .flatMap(id -> Claims.knownName(id).stream()));
}
