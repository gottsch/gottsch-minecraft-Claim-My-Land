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

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import mod.gottsch.neo.claimmyland.core.claim.EstateFlag;
import mod.gottsch.neo.claimmyland.server.Claims;
import mod.gottsch.neo.claimmyland.server.service.Actor;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

import java.util.UUID;

import static mod.gottsch.neo.claimmyland.core.command.helper.CommandHelper.*;

/**
 * Toggle the auto-whitelist feature for an estate.
 * When enabled, any player who logs in is automatically added to this estate's
 * player whitelist.
 *
 * @author Mark Gottschling on 2026-05-02
 */
public class AutoWhitelistSubCommand implements SubCommand {

    private static final String AUTO = "auto";

    @Override
    public LiteralArgumentBuilder<CommandSourceStack> build(Whose whose) {
        return Commands.literal(AUTO).then(whose.then(SubCommand.text(ESTATE_NAME, whose.estates())
                .then(Commands.argument(AUTO, BoolArgumentType.bool())
                        .executes(whose.run((context, ownerId) -> autoWhitelist(context.getSource(), ownerId,
                                SubCommand.get(context, ESTATE_NAME),
                                BoolArgumentType.getBool(context, AUTO)))))));
    }

    /** Everyone who logs in becomes a friend of the estate. */
    private static int autoWhitelist(CommandSourceStack source, UUID ownerId, String estateName, boolean enabled) {
        return withEstate(source, ownerId, estateName, "estate.unable_to_locate", estate -> {
            boolean isEnabled = estate.access().flag(EstateFlag.AUTO_WHITELIST).orElse(false);
            String key = isEnabled == enabled ? "estate.whitelist.auto.no_change" : "estate.whitelist.auto.success";
            return finish(source, Claims.service().editAccess(Actor.player(ownerId), estate.id(),
                            access -> access.withFlag(EstateFlag.AUTO_WHITELIST, enabled)),
                    "estate.unable_to_locate", changed -> sendSuccess(source, key, key + ".body",
                            changed.name(), Boolean.toString(enabled)));
        });
    }
}
