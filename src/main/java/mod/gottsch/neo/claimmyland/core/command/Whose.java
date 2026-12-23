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

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.EstateType;
import mod.gottsch.neo.claimmyland.core.claim.Parcel;
import mod.gottsch.neo.claimmyland.core.command.helper.CommandHelper;
import mod.gottsch.neo.claimmyland.server.Claims;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.server.level.ServerPlayer;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Whose estates a command is about. The commands of players and of ops are the same, except that ops
 * name the owner first.
 *
 * @author Mark Gottschling on 12/22/2026
 */
public enum Whose {
    /** The player's own: /cml. */
    OWN,
    /** Those of the player who is named first: /cml-ops. */
    NAMED;

    /**
     * What a command does once the owner is known.
     *
     * @author Mark Gottschling on 12/22/2026
     */
    @FunctionalInterface
    public interface Action {
        int run(CommandContext<CommandSourceStack> context, UUID ownerId) throws CommandSyntaxException;
    }

    /** Puts the owner in front of the other arguments, if one has to be named. */
    public ArgumentBuilder<CommandSourceStack, ?> then(ArgumentBuilder<CommandSourceStack, ?> arguments) {
        return this == OWN ? arguments : SubCommand.text(SubCommand.OWNER_NAME, SubCommand.OWNERS).then(arguments);
    }

    public Command<CommandSourceStack> run(Action action) {
        return context -> {
            if (this == OWN) {
                return action.run(context, context.getSource().getPlayerOrException().getUUID());
            }
            String name = SubCommand.get(context, SubCommand.OWNER_NAME);
            Optional<UUID> ownerId = CommandHelper.getPlayerUuid(context.getSource(), name);
            if (ownerId.isEmpty()) {
                CommandHelper.sendUnableToLocatePlayerMessage(context.getSource(), name);
                return CommandHelper.FAILED;
            }
            return action.run(context, ownerId.get());
        };
    }

    // ------------------------------------------------------------------ suggestions

    public SuggestionProvider<CommandSourceStack> estates() {
        return estates((context, estate) -> true);
    }

    public SuggestionProvider<CommandSourceStack> nations() {
        return estates((context, estate) -> estate.type() == EstateType.NATION);
    }

    /** The zones or citizens in the nation that the argument before this one names. */
    public SuggestionProvider<CommandSourceStack> tenants(EstateType type) {
        return estates((context, estate) -> estate.type() == type
                && nationOf(estate).equalsIgnoreCase(SubCommand.get(context, SubCommand.NATION_NAME)));
    }

    public SuggestionProvider<CommandSourceStack> estates(
            BiPredicate<CommandContext<CommandSourceStack>, Estate> filter) {
        return (context, builder) -> suggest(builder, owned(context)
                .filter(estate -> filter.test(context, estate)).map(Estate::name));
    }

    /** The nations in which the owner has zones or citizens. */
    public SuggestionProvider<CommandSourceStack> nationsOfTenants(EstateType type) {
        return (context, builder) -> suggest(builder, owned(context)
                .filter(estate -> estate.type() == type).map(Whose::nationOf));
    }

    public SuggestionProvider<CommandSourceStack> parcels(String estateArgument) {
        return (context, builder) -> suggest(builder, owned(context)
                .filter(estate -> estate.name().equalsIgnoreCase(SubCommand.get(context, estateArgument)))
                .flatMap(estate -> estate.parcels().stream()).map(Parcel::name));
    }

    /** What an estate has on one of its lists, such as whitelisted blocks. */
    public SuggestionProvider<CommandSourceStack> listed(Function<Estate, Stream<String>> entries) {
        return (context, builder) -> SharedSuggestionProvider.suggest(owned(context)
                .filter(estate -> estate.name().equalsIgnoreCase(SubCommand.get(context, SubCommand.ESTATE_NAME)))
                .flatMap(entries), builder);
    }

    private Stream<Estate> owned(CommandContext<CommandSourceStack> context) {
        // suggestions are asked for with every key, so nobody is looked up at Mojang here
        Optional<UUID> ownerId = this == OWN
                ? Optional.ofNullable(context.getSource().getPlayer()).map(ServerPlayer::getUUID)
                : Claims.knownPlayer(SubCommand.get(context, SubCommand.OWNER_NAME));
        return ownerId.stream().flatMap(id -> Claims.store().ownedBy(id).stream());
    }

    static CompletableFuture<Suggestions> suggest(SuggestionsBuilder builder, Stream<String> names) {
        return SharedSuggestionProvider.suggest(names.map(StringArgumentType::escapeIfRequired).distinct().sorted(),
                builder);
    }

    private static String nationOf(Estate estate) {
        return Claims.store().get(estate.nationId()).map(Estate::name).orElse("");
    }
}
