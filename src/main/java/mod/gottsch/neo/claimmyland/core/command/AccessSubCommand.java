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

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import mod.gottsch.neo.claimmyland.core.claim.AccessGroup;
import mod.gottsch.neo.claimmyland.core.claim.AccessKind;
import mod.gottsch.neo.claimmyland.core.claim.AccessPolicy;
import mod.gottsch.neo.claimmyland.core.claim.Visitors;
import mod.gottsch.neo.claimmyland.core.command.helper.AccessFormatter;
import mod.gottsch.neo.claimmyland.server.Claims;
import mod.gottsch.neo.claimmyland.server.VisitorAccess;
import mod.gottsch.neo.claimmyland.server.service.Actor;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.ResourceOrTagKeyArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.Locale;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.UnaryOperator;

import static mod.gottsch.neo.claimmyland.core.command.helper.CommandHelper.*;

/**
 * Shows and sets what visitors may use on an estate: groups such as doors, one kind of block, item or
 * creature, or one certain block.
 *
 * @author Mark Gottschling on 12/23/2026
 */
public class AccessSubCommand implements SubCommand {

    /** Removes an exception, so that the switch of its group counts again. */
    public static final String DEFAULT = "default";

    private static final String FAILURE = "estate.access.failure";
    private static final DynamicCommandExceptionType WRONG_REGISTRY = new DynamicCommandExceptionType(
            name -> Component.literal(String.valueOf(name)));

    @Override
    public LiteralArgumentBuilder<CommandSourceStack> build(Whose whose) {
        ArgumentBuilder<CommandSourceStack, ?> estate = SubCommand.text(ESTATE_NAME, whose.estates())
                .executes(whose.run((context, ownerId) -> list(context.getSource(), ownerId,
                        SubCommand.get(context, ESTATE_NAME), whose)));
        for (AccessGroup group : AccessGroup.values()) {
            estate.then(withVisitors(Commands.literal(name(group)), group.kind(), false, visitors ->
                    whose.run((context, ownerId) -> setGroup(context.getSource(), ownerId,
                            SubCommand.get(context, ESTATE_NAME), group, visitors))));
        }
        estate.then(kind(whose, AccessKind.BLOCK, Registries.BLOCK, BuiltInRegistries.BLOCK));
        estate.then(kind(whose, AccessKind.ITEM, Registries.ITEM, BuiltInRegistries.ITEM));
        estate.then(kind(whose, AccessKind.CREATURE, Registries.ENTITY_TYPE, BuiltInRegistries.ENTITY_TYPE));
        estate.then(withVisitors(Commands.literal("here"), AccessKind.BLOCK, true, visitors ->
                whose.run((context, ownerId) -> setHere(context.getSource(), ownerId,
                        SubCommand.get(context, ESTATE_NAME), visitors))));
        estate.then(Commands.literal("at").then(withVisitors(argument(POS, BlockPosArgument.blockPos()),
                AccessKind.BLOCK, true, visitors -> whose.run((context, ownerId) -> setBlock(context.getSource(), ownerId,
                        SubCommand.get(context, ESTATE_NAME), BlockPosArgument.getBlockPos(context, POS),
                        visitors)))));
        return Commands.literal(AccessFormatter.COMMAND).then(whose.then(estate));
    }

    private static <T> ArgumentBuilder<CommandSourceStack, ?> kind(
            Whose whose, AccessKind kind, ResourceKey<Registry<T>> key, Registry<T> registry) {
        return Commands.literal(name(kind)).then(withVisitors(
                argument(VALUE, ResourceOrTagKeyArgument.resourceOrTagKey(key)), kind, true, visitors ->
                        whose.run((context, ownerId) -> setKind(context, ownerId, kind, key, registry, visitors))));
    }

    /** Lets a player choose between nobody, citizens, everyone and, for an exception, to remove it. */
    private static ArgumentBuilder<CommandSourceStack, ?> withVisitors(
            ArgumentBuilder<CommandSourceStack, ?> before, AccessKind kind, boolean isException,
            Function<Visitors, Command<CommandSourceStack>> action) {
        for (Visitors visitors : Visitors.values()) {
            // a creature either spawns or it does not
            if (visitors != Visitors.CITIZENS || kind != AccessKind.CREATURE) {
                before.then(Commands.literal(name(visitors)).executes(action.apply(visitors)));
            }
        }
        return isException ? before.then(Commands.literal(DEFAULT).executes(action.apply(null))) : before;
    }

    private static <T> ArgumentBuilder<CommandSourceStack, ?> argument(String name, ArgumentType<T> type) {
        return Commands.argument(name, type);
    }

    private static String name(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    // ------------------------------------------------------------------ what the commands do

    private static int list(CommandSourceStack source, UUID ownerId, String estateName, Whose whose) {
        return withEstate(source, ownerId, estateName, FAILURE, estate -> {
            sendLines(source, AccessFormatter.formatAccess(estate,
                    whose == Whose.NAMED ? Claims.playerName(ownerId) : null));
            return DONE;
        });
    }

    private static int setGroup(CommandSourceStack source, UUID ownerId, String estateName, AccessGroup group,
                                Visitors visitors) {
        return change(source, ownerId, estateName, access -> access.withGroup(group, visitors),
                AccessFormatter.name(group), visitors);
    }

    private static <T> int setKind(CommandContext<CommandSourceStack> context, UUID ownerId, AccessKind kind,
                                   ResourceKey<Registry<T>> key, Registry<T> registry, Visitors visitors)
            throws CommandSyntaxException {
        ResourceOrTagKeyArgument.Result<T> value = ResourceOrTagKeyArgument.getResourceOrTagKey(context, VALUE, key,
                WRONG_REGISTRY);
        CommandSourceStack source = context.getSource();
        String estateName = SubCommand.get(context, ESTATE_NAME);
        String name = value.asPrintable();
        if (visitors == null) {
            // what it is about can be gone by now, along with the mod it was from
            return withEstate(source, ownerId, estateName, FAILURE, estate -> {
                if (!estate.access().exceptions(kind).containsKey(name)) {
                    sendFailure(source, FAILURE, "estate.access.no_exception", name);
                    return FAILED;
                }
                return change(source, ownerId, estateName, access -> access.withException(kind, name, null),
                        Component.literal(name), null);
            });
        }
        boolean exists = value.unwrap().map(registry::containsKey, tag -> registry.getTag(tag).isPresent());
        if (!exists) {
            sendFailure(source, FAILURE, "estate.whitelist.unknown_id", name);
            return FAILED;
        }
        return change(source, ownerId, estateName, access -> access.withException(kind, name, visitors),
                Component.literal(name), visitors);
    }

    /** For the block that the player looks at. */
    private static int setHere(CommandSourceStack source, UUID ownerId, String estateName, Visitors visitors)
            throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        HitResult hit = player.pick(player.blockInteractionRange(), 1, false);
        if (hit.getType() != HitResult.Type.BLOCK) {
            sendFailure(source, FAILURE, "estate.access.no_block");
            return FAILED;
        }
        return setBlock(source, ownerId, estateName, ((BlockHitResult) hit).getBlockPos(), visitors);
    }

    private static int setBlock(CommandSourceStack source, UUID ownerId, String estateName, BlockPos pos,
                                Visitors visitors) {
        ServerLevel level = source.getLevel();
        return withEstate(source, ownerId, estateName, FAILURE, estate -> {
            // asking for a block elsewhere could make the server load any chunk
            boolean isKnown = estate.parcels().stream().anyMatch(VisitorAccess.spot(level, pos)::isIn);
            if (!isKnown) {
                sendFailure(source, FAILURE, "claim.refused.not_on_the_land");
                return FAILED;
            }
            BlockState state = level.getBlockState(pos);
            String where = pos.toShortString();
            if (visitors == null) {
                AccessPolicy without = VisitorAccess.withException(estate.access(), level, pos, state, null);
                if (without.equals(estate.access())) {
                    sendFailure(source, FAILURE, "estate.access.no_exception", where);
                    return FAILED;
                }
            } else if (state.isAir()) {
                sendFailure(source, FAILURE, "estate.access.no_block");
                return FAILED;
            }
            return change(source, ownerId, estateName,
                    access -> VisitorAccess.withException(access, level, pos, state, visitors),
                    AccessFormatter.block(state.getBlock().getName(), where), visitors);
        });
    }

    private static int change(CommandSourceStack source, UUID ownerId, String estateName,
                              UnaryOperator<AccessPolicy> edit, Component what, Visitors visitors) {
        return withEstate(source, ownerId, estateName, FAILURE, estate -> finish(source,
                Claims.service().editAccess(Actor.player(ownerId), estate.id(), edit), FAILURE, changed -> {
                    if (visitors == null) {
                        sendSuccess(source, "estate.access.success", "estate.access.reset.body", changed.name(), what);
                    } else {
                        sendSuccess(source, "estate.access.success", "estate.access.success.body", changed.name(),
                                what, AccessFormatter.name(visitors));
                    }
                }));
    }
}
