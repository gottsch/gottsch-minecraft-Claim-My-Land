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

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import mod.gottsch.neo.claimmyland.core.item.MarkerItem;
import mod.gottsch.neo.claimmyland.core.item.ModItems;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.List;
import java.util.Locale;

import static mod.gottsch.neo.claimmyland.core.command.helper.CommandHelper.*;

/**
 * @author by Mark Gottschling on 3/4/2026
 */
public class GiveSubCommand implements SubCommand {

    public static final String GIVE = "give";
    public static final String GIVE_ITEM = "give_item";

    private static final List<String> ITEMS =
            List.of("border_stone", "marker", "citizen_tool", "zoning_tool", "iron_name_tag", "gold_name_tag");

    @Override
    public LiteralArgumentBuilder<CommandSourceStack> build(Whose whose) {
        return Commands.literal(GIVE)
                .then(Commands.argument(GIVE_ITEM, StringArgumentType.greedyString())
                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(ITEMS, builder))
                        .executes(context -> give(context.getSource(), SubCommand.get(context, GIVE_ITEM))));
    }

    private static int give(CommandSourceStack source, String name) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ItemStack item = switch (name.toLowerCase(Locale.ROOT)) {
            case "border_stone" -> new ItemStack(ModItems.BORDER_STONE.get());
            // the two tools of 2.x are one marker now, which starts out set to what was asked for
            case "marker", "zoning_tool" -> MarkerItem.create(MarkerItem.Mode.ZONE);
            case "citizen_tool" -> MarkerItem.create(MarkerItem.Mode.CITIZEN);
            case "iron_name_tag" -> new ItemStack(ModItems.IRON_NAME_TAG.get());
            case "gold_name_tag" -> new ItemStack(ModItems.GOLD_NAME_TAG.get());
            default -> ItemStack.EMPTY;
        };
        if (item.isEmpty()) {
            failure(source, "give.unknown_item");
            return FAILED;
        }
        ItemHandlerHelper.giveItemToPlayer(player, item);
        return DONE;
    }
}
