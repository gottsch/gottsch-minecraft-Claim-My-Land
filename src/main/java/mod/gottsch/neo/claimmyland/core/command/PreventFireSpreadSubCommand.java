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

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import mod.gottsch.neo.claimmyland.core.claim.EstateFlag;
import mod.gottsch.neo.claimmyland.server.Claims;
import mod.gottsch.neo.claimmyland.server.service.Actor;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

import java.util.UUID;

import static mod.gottsch.neo.claimmyland.core.command.helper.CommandHelper.*;

/**
 * @author Mark Gottschling on <date>
 */
public class PreventFireSpreadSubCommand implements SubCommand {

    private static final String PREVENT_FIRE_SPREAD = "preventFireSpread";

    @Override
    public LiteralArgumentBuilder<CommandSourceStack> build(Whose whose) {
        return Commands.literal(PREVENT_FIRE_SPREAD).then(whose.then(SubCommand.text(ESTATE_NAME, whose.estates())
                .then(Commands.argument(PREVENT_FIRE_SPREAD, BoolArgumentType.bool())
                        .executes(whose.run((context, ownerId) -> preventFireSpread(context.getSource(), ownerId,
                                SubCommand.get(context, ESTATE_NAME),
                                BoolArgumentType.getBool(context, PREVENT_FIRE_SPREAD)))))));
    }

    private static int preventFireSpread(CommandSourceStack source, UUID ownerId, String estateName,
                                         boolean isPrevented) {
        return withEstate(source, ownerId, estateName, "estate.unable_to_locate", estate ->
                finish(source, Claims.service().editAccess(Actor.player(ownerId), estate.id(),
                                access -> access.withFlag(EstateFlag.PREVENT_FIRE_SPREAD, isPrevented)),
                        "estate.unable_to_locate", "estate.prevent_fire_spread.success"));
    }
}
