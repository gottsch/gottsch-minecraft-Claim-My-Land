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

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.EstateType;
import mod.gottsch.neo.claimmyland.core.claim.Reason;
import mod.gottsch.neo.claimmyland.core.config.Config;
import mod.gottsch.neo.claimmyland.core.item.DeedFactory;
import mod.gottsch.neo.claimmyland.core.parcel.ParcelType;
import mod.gottsch.neo.claimmyland.server.ClaimMessages;
import mod.gottsch.neo.claimmyland.server.Claims;
import mod.gottsch.neo.gottschcore.spatial.Box;
import mod.gottsch.neo.gottschcore.spatial.Coords;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.Optional;

import static mod.gottsch.neo.claimmyland.core.command.helper.CommandHelper.*;

/**
 * Makes deeds of any size.
 *
 * @author by Mark Gottschling on 3/2/2026
 */
public class DeedsSubCommand implements SubCommand {

    public static final String DEED = "deed";
    private static final String NATION_ESTATE_NAME = "nation_estate_name";
    private static final String X_SIZE = "x_size";
    private static final String Y_SIZE_UP = "y_size_up";
    private static final String Y_SIZE_DOWN = "y_size_down";
    private static final String Z_SIZE = "z_size";

    /** Makes the deed, or an empty stack after saying why not. */
    @FunctionalInterface
    private interface Maker {
        ItemStack make(CommandContext<CommandSourceStack> context, Box size);
    }

    /** Players make citizen deeds for their own nations. Ops make any deed, for any nation. */
    @Override
    public LiteralArgumentBuilder<CommandSourceStack> build(Whose whose) {
        SuggestionProvider<CommandSourceStack> nations = whose == Whose.OWN ? whose.nations()
                : (context, builder) -> Whose.suggest(builder, Claims.store().all().stream()
                        .filter(estate -> estate.type() == EstateType.NATION).map(Estate::name));
        LiteralArgumentBuilder<CommandSourceStack> types = Commands.literal(NEW)
                .then(Commands.literal(ParcelType.CITIZEN.toString())
                        .then(sizes(SubCommand.text(NATION_ESTATE_NAME, nations), (context, size) ->
                                citizenDeed(context, size, whose))));
        if (whose == Whose.NAMED) {
            types.then(sizes(Commands.literal(ParcelType.PLAYER.toString()), (context, size) ->
                            DeedFactory.createPlayerDeed(size)))
                    .then(sizes(Commands.literal(ParcelType.NATION.toString()), (context, size) ->
                            DeedFactory.createNationDeed(context.getSource().getLevel(), size)));
        }
        return Commands.literal(DEED).then(types);
    }

    private static ArgumentBuilder<CommandSourceStack, ?> sizes(ArgumentBuilder<CommandSourceStack, ?> before,
                                                                Maker maker) {
        return before.then(size(X_SIZE).then(size(Y_SIZE_UP).then(size(Y_SIZE_DOWN)
                .then(size(Z_SIZE).executes(context -> give(context, maker))))));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Integer> size(String name) {
        return Commands.argument(name, IntegerArgumentType.integer());
    }

    private static int give(CommandContext<CommandSourceStack> context, Maker maker) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        int width = IntegerArgumentType.getInteger(context, X_SIZE);
        int up = IntegerArgumentType.getInteger(context, Y_SIZE_UP);
        int down = IntegerArgumentType.getInteger(context, Y_SIZE_DOWN);
        int length = IntegerArgumentType.getInteger(context, Z_SIZE);
        int widest = Config.SERVER.general.maxParcelSide.get();
        if (width < 2 || length < 2 || (long) up + down < 2) {
            failure(source, "deed.too_small");
            return FAILED;
        }
        if (width > widest || length > widest) {
            sendFailure(source, "deed.generate.failure", ClaimMessages.key(Reason.TOO_WIDE));
            return FAILED;
        }
        if ((long) up + down > source.getLevel().getHeight()) {
            failure(source, "deed.outside_world_boundaries");
            return FAILED;
        }
        ItemStack deed = maker.make(context,
                new Box(Coords.of(0, -down, 0), Coords.of(width - 1, up - 1, length - 1)));
        if (deed.isEmpty()) {
            return FAILED;
        }
        ItemHandlerHelper.giveItemToPlayer(player, deed);
        return DONE;
    }

    private static ItemStack citizenDeed(CommandContext<CommandSourceStack> context, Box size, Whose whose) {
        String name = SubCommand.get(context, NATION_ESTATE_NAME);
        ServerPlayer player = context.getSource().getPlayer();
        Optional<Estate> nation = Claims.store().all().stream()
                .filter(estate -> estate.type() == EstateType.NATION && estate.name().equalsIgnoreCase(name))
                .findFirst();
        if (nation.isEmpty()) {
            failure(context.getSource(), "deed.citizen.nation_not_found");
            return ItemStack.EMPTY;
        }
        if (whose == Whose.OWN && (player == null || !player.getUUID().equals(nation.get().ownerId()))) {
            failure(context.getSource(), "estate.nation.not_owner");
            return ItemStack.EMPTY;
        }
        return DeedFactory.createCitizenDeed(size, nation.get().id(), nation.get().name());
    }
}
