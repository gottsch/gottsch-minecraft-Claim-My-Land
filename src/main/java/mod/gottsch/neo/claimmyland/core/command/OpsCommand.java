/*
 * This file is part of  Claim My Land.
 * Copyright (c) 2024 Mark Gottschling (gottsch)
 *
 * All rights reserved.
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
 */
package mod.gottsch.neo.claimmyland.core.command;

import com.mojang.brigadier.CommandDispatcher;
import mod.gottsch.neo.claimmyland.core.config.Config;
import mod.gottsch.neo.claimmyland.server.Claims;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.world.entity.player.Player;

/**
 *
 * @author Mark Gottschling on Mar 19, 2024
 *
 */
public class OpsCommand {
    private static final String CML_OPS = "cml-ops";

    /** For server ops, and for the players on the ops list of the config. */
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(CML_OPS)
                .requires(source -> source.hasPermission(Config.SERVER.general.opsPermissionLevel.get())
                        || source.getEntity() instanceof Player player && Claims.isOperator(player))
                .then(new BackupSubCommand().build(Whose.NAMED))
                .then(new ImportSubCommand().build(Whose.NAMED))
                .then(new OpsListSubCommand().build(Whose.NAMED))
                .then(new DeedsSubCommand().build(Whose.NAMED))
                .then(PlayersCommand.parcels(Whose.NAMED)
                        .then(new ClearSubCommand().build(Whose.NAMED)))
                .then(PlayersCommand.estates(Whose.NAMED)
                        .then(new ClearSubCommand().build(Whose.NAMED))
                        .then(new ClaimedBySubCommand().build(Whose.NAMED))));
    }
}
