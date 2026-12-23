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
import mod.gottsch.neo.claimmyland.server.Claims;
import mod.gottsch.neo.claimmyland.server.service.Actor;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

import java.util.UUID;

import static mod.gottsch.neo.claimmyland.core.command.helper.CommandHelper.*;

/**
 * @author by Mark Gottschling on 2/23/2026
 */
public class JoinSubCommand implements SubCommand {

    static final String JOIN = "join";

    @Override
    public LiteralArgumentBuilder<CommandSourceStack> build(Whose whose) {
        return Commands.literal(JOIN).then(whose.then(SubCommand.text(ESTATE_NAME, whose.estates())
                .then(SubCommand.text(OTHER_ESTATE_NAME, whose.estates((context, estate) ->
                                !estate.name().equalsIgnoreCase(SubCommand.get(context, ESTATE_NAME))))
                        .executes(whose.run((context, ownerId) -> join(context.getSource(), ownerId,
                                SubCommand.get(context, ESTATE_NAME),
                                SubCommand.get(context, OTHER_ESTATE_NAME)))))));
    }

    /** The first estate keeps its name and settings, and gets the parcels of the other. */
    private static int join(CommandSourceStack source, UUID ownerId, String estateName, String otherName) {
        return withEstate(source, ownerId, estateName, "estate.join.failure", into ->
                withEstate(source, ownerId, otherName, "estate.join.failure", from ->
                        finish(source, Claims.service().join(Actor.player(ownerId), into.id(), from.id()),
                                "estate.join.failure", "estate.join.success")));
    }
}
