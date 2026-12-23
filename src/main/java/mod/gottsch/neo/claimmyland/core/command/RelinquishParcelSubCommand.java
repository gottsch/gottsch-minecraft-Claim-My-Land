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
import mod.gottsch.neo.claimmyland.server.Claims;
import mod.gottsch.neo.claimmyland.server.service.Actor;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

import java.util.UUID;

import static mod.gottsch.neo.claimmyland.core.command.helper.CommandHelper.*;

/**
 * relinquish a Citizen parcel.
 * citizen parcels are contained within Nation estates.
 * @author by Mark Gottschling on 2/17/2026
 */
public class RelinquishParcelSubCommand implements SubCommand {

    @Override
    public LiteralArgumentBuilder<CommandSourceStack> build(Whose whose) {
        return Commands.literal(RELINQUISH).then(whose.then(
                SubCommand.text(NATION_NAME, whose.nationsOfTenants(EstateType.CITIZEN))
                .then(SubCommand.text(CITIZEN_ESTATE_NAME, whose.tenants(EstateType.CITIZEN))
                        .then(SubCommand.text(PARCEL_NAME, whose.parcels(CITIZEN_ESTATE_NAME))
                                .executes(whose.run((context, ownerId) -> relinquish(context.getSource(), ownerId,
                                        SubCommand.get(context, CITIZEN_ESTATE_NAME),
                                        SubCommand.get(context, PARCEL_NAME))))))));
    }

    private static int relinquish(CommandSourceStack source, UUID ownerId, String estateName, String parcelName) {
        return withParcel(source, ownerId, estateName, parcelName, "parcel.relinquish.failure", holding ->
                finish(source, Claims.service().relinquishParcel(Actor.player(ownerId), holding.parcel().id()),
                        "parcel.relinquish.failure", "parcel.relinquish.success"));
    }
}
