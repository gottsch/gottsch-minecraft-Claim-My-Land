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
import mod.gottsch.neo.claimmyland.core.command.helper.CommandResponseFormatter;
import mod.gottsch.neo.claimmyland.server.Claims;
import mod.gottsch.neo.claimmyland.server.service.Actor;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

import java.util.UUID;

import static mod.gottsch.neo.claimmyland.core.command.helper.CommandHelper.*;

/**
 * @author by Mark Gottschling on 2/22/2026
 */
public class RemoveEstateSubCommand implements SubCommand {

    /** Players remove the zones of their nations. Ops remove anything, and nobody gets a deed for it. */
    @Override
    public LiteralArgumentBuilder<CommandSourceStack> build(Whose whose) {
        return Commands.literal(REMOVE).then(whose.then(whose == Whose.OWN
                ? SubCommand.text(NATION_NAME, whose.nations())
                        .then(SubCommand.text(ZONE_ESTATE_NAME, whose.tenants(EstateType.ZONE))
                                .executes(whose.run((context, ownerId) -> removeZone(context.getSource(), ownerId,
                                        SubCommand.get(context, ZONE_ESTATE_NAME)))))
                : SubCommand.text(ESTATE_NAME, whose.estates())
                        .executes(whose.run((context, ownerId) -> remove(context.getSource(), ownerId,
                                SubCommand.get(context, ESTATE_NAME))))));
    }

    private static int removeZone(CommandSourceStack source, UUID ownerId, String estateName) {
        return withEstate(source, ownerId, estateName, "estate.remove.failure", estate -> {
            if (estate.type() != EstateType.ZONE) {
                failure(source, "estate.remove.not_zone.failure");
                return FAILED;
            }
            return remove(source, ownerId, estateName);
        });
    }

    private static int remove(CommandSourceStack source, UUID ownerId, String estateName) {
        return withEstate(source, ownerId, estateName, "estate.remove.failure", estate ->
                finish(source, Claims.service().demolish(Actor.player(ownerId), estate.id()),
                        "estate.remove.failure", removed -> sendLines(source, CommandResponseFormatter
                                .formatEstateDeleted(removed.name(), removed.id(), removed.parcels().size()))));
    }
}
