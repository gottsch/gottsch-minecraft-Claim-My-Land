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
 * @author by Mark Gottschling on 2/27/2026
 */
public class SplitSubCommand implements SubCommand {

    static final String SPLIT = "split";

    @Override
    public LiteralArgumentBuilder<CommandSourceStack> build(Whose whose) {
        return Commands.literal(SPLIT).then(whose.then(SubCommand.text(ESTATE_NAME,
                        whose.estates((context, estate) -> estate.parcels().size() > 1))
                .then(SubCommand.text(PARCEL_NAME, whose.parcels(ESTATE_NAME))
                        .executes(whose.run((context, ownerId) -> split(context.getSource(), ownerId,
                                SubCommand.get(context, ESTATE_NAME), SubCommand.get(context, PARCEL_NAME)))))));
    }

    /** The parcel becomes an estate of its own, with the same settings. */
    private static int split(CommandSourceStack source, UUID ownerId, String estateName, String parcelName) {
        return withParcel(source, ownerId, estateName, parcelName, "estate.split.failure", holding ->
                finish(source, Claims.service().split(Actor.player(ownerId), holding.parcel().id()),
                        "estate.split.failure", "estate.split.success"));
    }
}
