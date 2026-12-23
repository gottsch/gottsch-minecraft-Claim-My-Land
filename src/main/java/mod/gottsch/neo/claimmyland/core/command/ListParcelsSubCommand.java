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
import mod.gottsch.neo.claimmyland.core.command.helper.ParcelDisplayFormatter;
import mod.gottsch.neo.claimmyland.server.Claims;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static mod.gottsch.neo.claimmyland.core.command.helper.CommandHelper.*;

/**
 * @author by Mark Gottschling on 2/19/2026
 */
public class ListParcelsSubCommand implements SubCommand {

    @Override
    public LiteralArgumentBuilder<CommandSourceStack> build(Whose whose) {
        if (whose == Whose.OWN) {
            return Commands.literal(LIST).executes(whose.run((context, ownerId) ->
                    list(context.getSource(), ownerId, false)));
        }
        return Commands.literal(LIST).then(Commands.literal(BY_OWNER).then(SubCommand.text(OWNER_NAME, OWNERS)
                .executes(whose.run((context, ownerId) -> list(context.getSource(), ownerId, true)))));
    }

    private static int list(CommandSourceStack source, UUID ownerId, boolean isOps) {
        List<Component> lines = new ArrayList<>();
        ParcelDisplayFormatter.formatParcelList(source.getLevel(), lines, Claims.store().ownedBy(ownerId), isOps);
        sendLines(source, lines);
        return DONE;
    }
}
