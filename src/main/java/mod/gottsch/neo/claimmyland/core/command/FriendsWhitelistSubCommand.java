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

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.command.helper.WhitelistFormatter;
import mod.gottsch.neo.claimmyland.core.command.helper.WhitelistType;
import mod.gottsch.neo.claimmyland.server.Claims;
import mod.gottsch.neo.claimmyland.server.service.Actor;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import static mod.gottsch.neo.claimmyland.core.command.helper.CommandHelper.*;

/**
 * @author by Mark Gottschling on 2/20/2026
 */
public class FriendsWhitelistSubCommand implements SubCommand {

    private static final WhitelistType TYPE = WhitelistType.FRIENDS;

    @Override
    public LiteralArgumentBuilder<CommandSourceStack> build(Whose whose) {
        return Commands.literal(TYPE.getCommand())
                .then(Commands.literal(ADD).then(whose.then(SubCommand.text(ESTATE_NAME, whose.estates())
                        .then(SubCommand.text(PLAYER_NAME, PLAYER_NAMES)
                                .executes(whose.run((context, ownerId) -> add(context.getSource(), ownerId,
                                        SubCommand.get(context, ESTATE_NAME),
                                        SubCommand.get(context, PLAYER_NAME))))))))
                .then(Commands.literal(REMOVE).then(whose.then(SubCommand.text(ESTATE_NAME, whose.estates())
                        .then(SubCommand.text(PLAYER_NAME, whose.listed(estate -> estate.access().players().stream()
                                        .flatMap(id -> Claims.knownName(id).stream())))
                                .executes(whose.run((context, ownerId) -> remove(context.getSource(), ownerId,
                                        SubCommand.get(context, ESTATE_NAME),
                                        SubCommand.get(context, PLAYER_NAME))))))))
                .then(Commands.literal(LIST).then(whose.then(SubCommand.text(ESTATE_NAME, whose.estates())
                        .executes(whose.run((context, ownerId) -> list(context.getSource(), ownerId,
                                SubCommand.get(context, ESTATE_NAME), whose))))))
                .then(Commands.literal(CLEAR).then(whose.then(SubCommand.text(ESTATE_NAME, whose.estates())
                        .executes(whose.run((context, ownerId) -> askToClear(context.getSource(), ownerId,
                                SubCommand.get(context, ESTATE_NAME), whose)))
                        .then(Commands.literal(CONFIRM)
                                .executes(whose.run((context, ownerId) -> clear(context.getSource(), ownerId,
                                        SubCommand.get(context, ESTATE_NAME))))))));
    }

    private static int add(CommandSourceStack source, UUID ownerId, String estateName, String friendName) {
        return withPlayer(source, friendName, friendId -> {
            if (friendId.equals(ownerId)) {
                failure(source, "estate.whitelist.add.same_name.failure");
                return FAILED;
            }
            return change(source, ownerId, estateName, "estate.whitelist.add.failure",
                    friends -> friends.add(friendId), changed -> sendSuccess(source, "estate.whitelist.add.success"));
        });
    }

    private static int remove(CommandSourceStack source, UUID ownerId, String estateName, String friendName) {
        return withPlayer(source, friendName, friendId ->
                withEstate(source, ownerId, estateName, "estate.whitelist.remove.failure", estate -> {
                    if (!estate.access().players().contains(friendId)) {
                        sendFailure(source, "estate.whitelist.remove.failure", "estate.whitelist.not_listed",
                                friendName);
                        return FAILED;
                    }
                    return change(source, ownerId, estateName, "estate.whitelist.remove.failure",
                            friends -> friends.remove(friendId),
                            changed -> sendSuccess(source, "estate.whitelist.remove.success"));
                }));
    }

    private static int list(CommandSourceStack source, UUID ownerId, String estateName, Whose whose) {
        return withEstate(source, ownerId, estateName, "estate.unable_to_locate", estate -> {
            sendLines(source, WhitelistFormatter.formatStandAlonePlayerWhitelist(source.getLevel(),
                    estate.access().players(), "PLAYER WHITELIST - " + estate.name(), estate.name(),
                    whose == Whose.NAMED ? Claims.playerName(ownerId) : null));
            return DONE;
        });
    }

    private static int askToClear(CommandSourceStack source, UUID ownerId, String estateName, Whose whose) {
        return withEstate(source, ownerId, estateName, "estate.unable_to_locate", estate -> {
            sendLines(source, WhitelistFormatter.formatClearConfirmation(estate.name(), TYPE,
                    estate.access().players().size(),
                    whose == Whose.NAMED ? Claims.playerName(ownerId) : null));
            return DONE;
        });
    }

    private static int clear(CommandSourceStack source, UUID ownerId, String estateName) {
        return withEstate(source, ownerId, estateName, "estate.unable_to_locate", estate -> {
            if (estate.access().players().isEmpty()) {
                sendSuccess(source, "estate.whitelist.clear.no_change", "estate.whitelist.clear.no_change.body",
                        estate.name());
                return DONE;
            }
            return change(source, ownerId, estateName, "estate.unable_to_locate", Set::clear, changed ->
                    sendSuccess(source, "estate.friends.clear.success", "estate.friends.clear.success.body",
                            changed.name()));
        });
    }

    private static int change(CommandSourceStack source, UUID ownerId, String estateName, String failureKey,
                              Consumer<Set<UUID>> edit, Consumer<Estate> onSuccess) {
        return withEstate(source, ownerId, estateName, failureKey, estate -> finish(source,
                Claims.service().editAccess(Actor.player(ownerId), estate.id(), access -> {
                    Set<UUID> friends = new HashSet<>(access.players());
                    edit.accept(friends);
                    return access.withPlayers(friends);
                }), failureKey, onSuccess));
    }
}
