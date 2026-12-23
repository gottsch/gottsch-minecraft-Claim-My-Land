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
import mod.gottsch.neo.claimmyland.core.claim.EstateType;
import mod.gottsch.neo.claimmyland.core.command.helper.WhitelistFormatter;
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
public class NationBlacklistSubCommand implements SubCommand {

    private static final String BLACKLIST = "blacklist";

    @Override
    public LiteralArgumentBuilder<CommandSourceStack> build(Whose whose) {
        return Commands.literal(BLACKLIST)
                .then(Commands.literal(ADD).then(whose.then(SubCommand.text(ESTATE_NAME, whose.nations())
                        .then(SubCommand.text(PLAYER_NAME, PLAYER_NAMES)
                                .executes(whose.run((context, ownerId) -> add(context.getSource(), ownerId,
                                        SubCommand.get(context, ESTATE_NAME),
                                        SubCommand.get(context, PLAYER_NAME))))))))
                .then(Commands.literal(REMOVE).then(whose.then(SubCommand.text(ESTATE_NAME, whose.nations())
                        .then(SubCommand.text(PLAYER_NAME, whose.listed(estate -> estate.access().blacklist().stream()
                                        .flatMap(id -> Claims.knownName(id).stream())))
                                .executes(whose.run((context, ownerId) -> remove(context.getSource(), ownerId,
                                        SubCommand.get(context, ESTATE_NAME),
                                        SubCommand.get(context, PLAYER_NAME))))))))
                .then(Commands.literal(LIST).then(whose.then(SubCommand.text(ESTATE_NAME, whose.nations())
                        .executes(whose.run((context, ownerId) -> list(context.getSource(), ownerId,
                                SubCommand.get(context, ESTATE_NAME)))))));
    }

    private static int add(CommandSourceStack source, UUID ownerId, String nationName, String playerName) {
        return withPlayer(source, playerName, playerId -> {
            if (playerId.equals(ownerId)) {
                failure(source, "estate.blacklist.add.same_name.failure");
                return FAILED;
            }
            return change(source, ownerId, nationName, "estate.blacklist.add.failure",
                    players -> players.add(playerId), "estate.blacklist.add.success");
        });
    }

    private static int remove(CommandSourceStack source, UUID ownerId, String nationName, String playerName) {
        return withPlayer(source, playerName, playerId ->
                withEstate(source, ownerId, nationName, "estate.blacklist.remove.failure", nation -> {
                    if (!nation.access().blacklist().contains(playerId)) {
                        sendFailure(source, "estate.blacklist.remove.failure", "estate.whitelist.not_listed",
                                playerName);
                        return FAILED;
                    }
                    return change(source, ownerId, nationName, "estate.blacklist.remove.failure",
                            players -> players.remove(playerId), "estate.blacklist.remove.success");
                }));
    }

    private static int list(CommandSourceStack source, UUID ownerId, String nationName) {
        return withEstate(source, ownerId, nationName, "estate.unable_to_locate", nation -> {
            if (nation.type() != EstateType.NATION) {
                failure(source, "estate.blacklist.unable_to_locate");
                return FAILED;
            }
            sendLines(source, WhitelistFormatter.formatBlacklist(source.getLevel(), nation));
            return DONE;
        });
    }

    private static int change(CommandSourceStack source, UUID ownerId, String nationName, String failureKey,
                              Consumer<Set<UUID>> edit, String successKey) {
        return withEstate(source, ownerId, nationName, failureKey, nation -> finish(source,
                Claims.service().editAccess(Actor.player(ownerId), nation.id(), access -> {
                    Set<UUID> players = new HashSet<>(access.blacklist());
                    edit.accept(players);
                    return access.withBlacklist(players);
                }), failureKey, successKey));
    }
}
