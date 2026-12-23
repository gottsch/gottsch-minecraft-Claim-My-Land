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
import mod.gottsch.neo.claimmyland.core.claim.NationAccess;
import mod.gottsch.neo.claimmyland.server.Claims;
import mod.gottsch.neo.claimmyland.server.service.Actor;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;

import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;

import static mod.gottsch.neo.claimmyland.core.command.helper.CommandHelper.*;

/**
 * @author by Mark Gottschling on 2/25/2026
 */
public class AccessTypeSubCommand implements SubCommand {

    private static final String ACCESS_TYPE = "access_type";

    @Override
    public LiteralArgumentBuilder<CommandSourceStack> build(Whose whose) {
        return Commands.literal(ACCESS_TYPE).then(whose.then(SubCommand.text(NATION_NAME, whose.nations())
                .then(SubCommand.text(ACCESS_TYPE, (context, builder) -> SharedSuggestionProvider.suggest(
                                Arrays.stream(NationAccess.values()).map(NationAccess::name), builder))
                        .executes(whose.run((context, ownerId) -> accessType(context.getSource(), ownerId,
                                SubCommand.get(context, NATION_NAME), SubCommand.get(context, ACCESS_TYPE)))))));
    }

    private static int accessType(CommandSourceStack source, UUID ownerId, String nationName, String typeName) {
        Optional<NationAccess> access = Arrays.stream(NationAccess.values())
                .filter(value -> value.name().equalsIgnoreCase(typeName)).findFirst();
        if (access.isEmpty()) {
            failure(source, "estate.access_type.unknown");
            return FAILED;
        }
        return withEstate(source, ownerId, nationName, "estate.access_type.failure", nation ->
                finish(source, Claims.service().editAccess(Actor.player(ownerId), nation.id(),
                                policy -> policy.withNationAccess(access.get())),
                        "estate.access_type.failure", "estate.access_type.success"));
    }
}
