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
import mod.gottsch.neo.claimmyland.core.claim.EstateType;
import mod.gottsch.neo.claimmyland.core.claim.Holding;
import mod.gottsch.neo.claimmyland.core.item.DeedFactory;
import mod.gottsch.neo.claimmyland.server.Claims;
import mod.gottsch.neo.claimmyland.server.service.Actor;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.List;
import java.util.UUID;

import static mod.gottsch.neo.claimmyland.core.command.helper.CommandHelper.*;

/**
 * TODO shares a lot of code with remove - should have a common parent class
 *
 * @author by Mark Gottschling on 2/27/2026
 */
public class DemolishEstateSubCommand implements SubCommand {

    @Override
    public LiteralArgumentBuilder<CommandSourceStack> build(Whose whose) {
        return Commands.literal(DEMOLISH).then(whose.then(SubCommand.text(ESTATE_NAME, whose.estates())
                .executes(whose.run((context, ownerId) -> demolish(context.getSource(), ownerId,
                        SubCommand.get(context, ESTATE_NAME))))));
    }

    /**
     * Whoever runs the command gets a deed for every parcel. The zones and citizens of a nation go
     * with it, and nobody gets a deed for those.
     */
    private static int demolish(CommandSourceStack source, UUID ownerId, String estateName)
            throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        return withEstate(source, ownerId, estateName, "estate.demolish.failure", estate -> {
            if (estate.type() == EstateType.ZONE) {
                failure(source, "estate.demolish.zone_cannot_demolish");
                return FAILED;
            }
            List<ItemStack> deeds = estate.parcels().stream()
                    .map(parcel -> DeedFactory.createFor(new Holding(estate, parcel)))
                    .filter(deed -> !deed.isEmpty()).toList();
            return finish(source, Claims.service().demolish(Actor.player(ownerId), estate.id()),
                    "estate.demolish.failure", demolished -> {
                        deeds.forEach(deed -> ItemHandlerHelper.giveItemToPlayer(player, deed));
                        sendSuccess(source, "estate.demolish.success");
                    });
        });
    }
}
