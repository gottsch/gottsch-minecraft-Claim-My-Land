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
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import mod.gottsch.neo.claimmyland.core.command.helper.WhitelistType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

import java.util.Arrays;

/**
 *
 * @author Mark Gottschling on Oct 11, 2021
 *
 */
public class PlayersCommand {
	private static final String CML = "cml";

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal(CML)
				.then(new DeedsSubCommand().build(Whose.OWN))
				.then(parcels(Whose.OWN))
				.then(estates(Whose.OWN))
				.then(new GiveSubCommand().build(Whose.OWN))
				.then(new ClaimedBySubCommand().build(Whose.OWN)));
	}

	static LiteralArgumentBuilder<CommandSourceStack> parcels(Whose whose) {
		return Commands.literal("parcel")
				.then(new ListParcelsSubCommand().build(whose))
				.then(new RelinquishParcelSubCommand().build(whose))
				.then(new DemolishParcelSubCommand().build(whose))
				.then(new RenameParcelSubCommand().build(whose))
				.then(new TransferParcelSubCommand().build(whose));
	}

	static LiteralArgumentBuilder<CommandSourceStack> estates(Whose whose) {
		LiteralArgumentBuilder<CommandSourceStack> whitelist = Commands.literal("whitelist")
				.then(new FriendsWhitelistSubCommand().build(whose))
				.then(new AutoWhitelistSubCommand().build(whose));
		Arrays.stream(WhitelistType.values()).filter(type -> type != WhitelistType.FRIENDS)
				.forEach(type -> whitelist.then(new WhitelistSubCommand(type).build(whose)));
		return Commands.literal("estate")
				.then(new AccessTypeSubCommand().build(whose))
				.then(new ListEstateSubCommand().build(whose))
				.then(new EstateDetailsSubCommand().build(whose))
				.then(new RelinquishEstateSubCommand().build(whose))
				.then(new DemolishEstateSubCommand().build(whose))
				.then(new JoinSubCommand().build(whose))
				.then(new SplitSubCommand().build(whose))
				.then(new RenameEstateSubCommand().build(whose))
				.then(new RemoveEstateSubCommand().build(whose))
				.then(new TransferEstateSubCommand().build(whose))
				.then(new PreventFireSpreadSubCommand().build(whose))
				.then(whitelist)
				.then(new NationBlacklistSubCommand().build(whose));
	}
}
