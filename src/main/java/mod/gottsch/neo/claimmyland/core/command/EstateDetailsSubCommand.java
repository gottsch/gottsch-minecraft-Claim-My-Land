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
import mod.gottsch.neo.claimmyland.core.command.helper.EstateDisplayFormatter;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

import java.util.UUID;

import static mod.gottsch.neo.claimmyland.core.command.helper.CommandHelper.*;

/**
 * @author by Mark Gottschling on 2/18/2026
 */
public class EstateDetailsSubCommand implements SubCommand {

    @Override
    public LiteralArgumentBuilder<CommandSourceStack> build(Whose whose) {
        return Commands.literal(DETAILS).then(whose.then(SubCommand.text(ESTATE_NAME, whose.estates())
                .executes(whose.run((context, ownerId) -> details(context.getSource(), ownerId,
                        SubCommand.get(context, ESTATE_NAME))))));
    }

    private static int details(CommandSourceStack source, UUID ownerId, String estateName) {
        return withEstate(source, ownerId, estateName, "estate.details.failure", estate -> {
            sendLines(source, EstateDisplayFormatter.formatEstateDetails(source.getLevel(), estate));
            return DONE;
        });
    }
}
