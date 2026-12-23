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
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import mod.gottsch.neo.claimmyland.core.item.DeedFactory;
import mod.gottsch.neo.claimmyland.server.Claims;
import mod.gottsch.neo.claimmyland.server.service.Actor;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.UUID;

import static mod.gottsch.neo.claimmyland.core.command.helper.CommandHelper.*;

/**
 * TODO shares a lot of code with remove - should have a common parent class
 * @author by Mark Gottschling on 2/22/2026
 */
public class DemolishParcelSubCommand implements SubCommand {

    @Override
    public LiteralArgumentBuilder<CommandSourceStack> build(Whose whose) {
        return Commands.literal(DEMOLISH).then(whose.then(SubCommand.text(ESTATE_NAME, whose.estates())
                .then(SubCommand.text(PARCEL_NAME, whose.parcels(ESTATE_NAME))
                        .executes(whose.run((context, ownerId) -> demolish(context.getSource(), ownerId,
                                SubCommand.get(context, ESTATE_NAME), SubCommand.get(context, PARCEL_NAME)))))));
    }

    /** Whoever runs the command gets the deed. The last parcel takes its estate with it. */
    private static int demolish(CommandSourceStack source, UUID ownerId, String estateName, String parcelName)
            throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        return withParcel(source, ownerId, estateName, parcelName, "parcel.demolish.failure", holding -> {
            // made first, since the deed of a citizen names the nation
            ItemStack deed = DeedFactory.createFor(holding);
            return finish(source, Claims.service().removeParcel(Actor.player(ownerId), holding.parcel().id()),
                    "parcel.demolish.failure", removed -> {
                        if (!deed.isEmpty()) {
                            ItemHandlerHelper.giveItemToPlayer(player, deed);
                        }
                        sendSuccess(source, "parcel.demolish.success");
                    });
        });
    }
}
