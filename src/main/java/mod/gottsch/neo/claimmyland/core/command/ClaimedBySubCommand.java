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
import mod.gottsch.neo.claimmyland.core.claim.Holding;
import mod.gottsch.neo.claimmyland.core.command.helper.CommandResponseFormatter;
import mod.gottsch.neo.claimmyland.core.command.helper.ParcelDisplayFormatter;
import mod.gottsch.neo.claimmyland.server.Claims;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

import static mod.gottsch.neo.claimmyland.core.command.helper.CommandHelper.*;

/**
 * Displays the ownership and parcel details for a given position.
 *
 * @author Mark Gottschling on 3/4/2026
 */
public class ClaimedBySubCommand implements SubCommand {

    public static final String CLAIMED_BY = "claimed_by";

    @Override
    public LiteralArgumentBuilder<CommandSourceStack> build(Whose whose) {
        return Commands.literal(CLAIMED_BY)
                .executes(context -> claimedBy(context.getSource(), BlockPos.containing(context.getSource().getPosition())))
                .then(Commands.argument(POS, BlockPosArgument.blockPos())
                        .executes(context -> claimedBy(context.getSource(), BlockPosArgument.getBlockPos(context, POS))));
    }

    /** Lists the citizen, or whatever else is claimed there, and the nation around it. */
    private static int claimedBy(CommandSourceStack source, BlockPos pos) {
        List<Holding> holdings = Claims.store()
                .findAll(Claims.dimension(source.getLevel()), pos.getX(), pos.getY(), pos.getZ()).stream()
                .filter(holding -> holding.estate().type() != EstateType.ZONE).toList();
        if (holdings.isEmpty()) {
            sendLines(source, CommandResponseFormatter.formatInfo("parcel.claimed_by.not_claimed", pos.toShortString()));
            return DONE;
        }
        List<Component> lines = new ArrayList<>();
        holdings.forEach(holding -> lines.addAll(ParcelDisplayFormatter.formatClaimedBy(holding)));
        sendLines(source, lines);
        return DONE;
    }
}
