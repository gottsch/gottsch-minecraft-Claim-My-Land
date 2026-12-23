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
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.command.helper.WhitelistFormatter;
import mod.gottsch.neo.claimmyland.core.command.helper.WhitelistType;
import mod.gottsch.neo.claimmyland.core.tags.ModTags;
import mod.gottsch.neo.claimmyland.server.Claims;
import mod.gottsch.neo.claimmyland.server.service.Actor;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static mod.gottsch.neo.claimmyland.core.command.helper.CommandHelper.*;

/**
 * Changes one of the lists of blocks, items or entities that an estate allows. There is one of these
 * for every list.
 *
 * @author by Mark Gottschling on 2/20/2026
 */
public class WhitelistSubCommand implements SubCommand {

    private final WhitelistType type;

    public WhitelistSubCommand(WhitelistType type) {
        this.type = type;
    }

    @Override
    public LiteralArgumentBuilder<CommandSourceStack> build(Whose whose) {
        return Commands.literal(type.getCommand())
                .then(Commands.literal(ADD).then(whose.then(SubCommand.text(ESTATE_NAME, whose.estates())
                        .then(Commands.argument(VALUE, ResourceLocationArgument.id())
                                .suggests((context, builder) ->
                                        SharedSuggestionProvider.suggestResource(choices(), builder))
                                .executes(whose.run((context, ownerId) -> add(context.getSource(), ownerId,
                                        SubCommand.get(context, ESTATE_NAME),
                                        ResourceLocationArgument.getId(context, VALUE))))))))
                .then(Commands.literal(REMOVE).then(whose.then(SubCommand.text(ESTATE_NAME, whose.estates())
                        .then(Commands.argument(VALUE, ResourceLocationArgument.id())
                                .suggests(whose.listed(estate -> estate.access().list(type.getList()).stream()))
                                .executes(whose.run((context, ownerId) -> remove(context.getSource(), ownerId,
                                        SubCommand.get(context, ESTATE_NAME),
                                        ResourceLocationArgument.getId(context, VALUE))))))))
                .then(Commands.literal(LIST).then(whose.then(SubCommand.text(ESTATE_NAME, whose.estates())
                        .executes(whose.run((context, ownerId) -> list(context.getSource(), ownerId,
                                SubCommand.get(context, ESTATE_NAME), whose))))))
                .then(Commands.literal(CLEAR).then(whose.then(SubCommand.text(ESTATE_NAME, whose.estates())
                        .executes(whose.run((context, ownerId) -> askToClear(context.getSource(), ownerId,
                                SubCommand.get(context, ESTATE_NAME), whose)))
                        .then(Commands.literal(CONFIRM)
                                .executes(whose.run((context, ownerId) -> clear(context.getSource(), ownerId,
                                        SubCommand.get(context, ESTATE_NAME))))))));
    }

    /** What can be put on the list. */
    private Stream<ResourceLocation> choices() {
        return switch (type) {
            case BLOCK -> BuiltInRegistries.BLOCK.keySet().stream();
            case ITEM -> BuiltInRegistries.ITEM.keySet().stream();
            case ENTITY -> BuiltInRegistries.ENTITY_TYPE.keySet().stream();
            case BLOCK_TAG -> ModTags.Blocks.BLOCK_TAG_WHITELISTS.stream().map(TagKey::location);
            case ITEM_TAG -> ModTags.Items.ITEM_TAG_WHITELISTS.stream().map(TagKey::location);
            case ENTITY_TAG -> ModTags.Entities.ENTITY_SPAWN_TAG_WHITELISTS.stream().map(TagKey::location);
            case FRIENDS -> Stream.empty();
        };
    }

    /** Any tag will do, since data packs add their own. Blocks, items and entities must exist. */
    private boolean exists(ResourceLocation id) {
        return switch (type) {
            case BLOCK -> BuiltInRegistries.BLOCK.containsKey(id);
            case ITEM -> BuiltInRegistries.ITEM.containsKey(id);
            case ENTITY -> BuiltInRegistries.ENTITY_TYPE.containsKey(id);
            default -> true;
        };
    }

    private int add(CommandSourceStack source, UUID ownerId, String estateName, ResourceLocation id) {
        if (!exists(id)) {
            sendFailure(source, key("add.failure"), "estate.whitelist.unknown_id", id.toString());
            return FAILED;
        }
        return change(source, ownerId, estateName, key("add.failure"), ids -> ids.add(id.toString()),
                changed -> sendSuccess(source, key("add.success")));
    }

    private int remove(CommandSourceStack source, UUID ownerId, String estateName, ResourceLocation id) {
        return withEstate(source, ownerId, estateName, key("remove.failure"), estate -> {
            if (!estate.access().list(type.getList()).contains(id.toString())) {
                sendFailure(source, key("remove.failure"), "estate.whitelist.not_listed", id.toString());
                return FAILED;
            }
            return change(source, ownerId, estateName, key("remove.failure"), ids -> ids.remove(id.toString()),
                    changed -> sendSuccess(source, key("remove.success")));
        });
    }

    private int list(CommandSourceStack source, UUID ownerId, String estateName, Whose whose) {
        return withEstate(source, ownerId, estateName, "estate.unable_to_locate", estate -> {
            sendLines(source, WhitelistFormatter.formatStandAloneGenericWhitelist(
                    estate.access().list(type.getList()), type, type.getTitle() + " - " + estate.name(),
                    estate.name(), whose == Whose.NAMED ? Claims.playerName(ownerId) : null));
            return DONE;
        });
    }

    private int askToClear(CommandSourceStack source, UUID ownerId, String estateName, Whose whose) {
        return withEstate(source, ownerId, estateName, "estate.unable_to_locate", estate -> {
            sendLines(source, WhitelistFormatter.formatClearConfirmation(estate.name(), type,
                    estate.access().list(type.getList()).size(),
                    whose == Whose.NAMED ? Claims.playerName(ownerId) : null));
            return DONE;
        });
    }

    private int clear(CommandSourceStack source, UUID ownerId, String estateName) {
        return withEstate(source, ownerId, estateName, "estate.unable_to_locate", estate -> {
            if (estate.access().list(type.getList()).isEmpty()) {
                sendSuccess(source, "estate.whitelist.clear.no_change", "estate.whitelist.clear.no_change.body",
                        estate.name());
                return DONE;
            }
            return change(source, ownerId, estateName, "estate.unable_to_locate", Set::clear, changed ->
                    sendSuccess(source, key("clear.success"), key("clear.success.body"), changed.name()));
        });
    }

    private int change(CommandSourceStack source, UUID ownerId, String estateName, String failureKey,
                       Consumer<Set<String>> edit, Consumer<Estate> onSuccess) {
        return withEstate(source, ownerId, estateName, failureKey, estate -> finish(source,
                Claims.service().editAccess(Actor.player(ownerId), estate.id(), access -> {
                    Set<String> ids = new HashSet<>(access.list(type.getList()));
                    edit.accept(ids);
                    return access.withList(type.getList(), ids);
                }), failureKey, onSuccess));
    }

    private String key(String what) {
        return "estate." + type.name().toLowerCase(Locale.ROOT) + "." + what;
    }
}
