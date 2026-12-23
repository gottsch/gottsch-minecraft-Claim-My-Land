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
import mod.gottsch.neo.claimmyland.core.util.LangUtil;
import mod.gottsch.neo.claimmyland.server.Claims;
import mod.gottsch.neo.claimmyland.server.persist.ImportReport;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static mod.gottsch.neo.claimmyland.core.command.helper.CommandHelper.*;

/**
 * Shows what became of the claims of an older version when the world was first opened with this one.
 *
 * @author Mark Gottschling on 12/22/2026
 */
public class ImportSubCommand implements SubCommand {

    private static final int MOST_WARNINGS = 20;

    /** Only for ops. */
    @Override
    public LiteralArgumentBuilder<CommandSourceStack> build(Whose whose) {
        return Commands.literal("import").then(Commands.literal("report")
                .executes(context -> report(context.getSource())));
    }

    private static int report(CommandSourceStack source) {
        Optional<ImportReport> found = Claims.world().importReport();
        if (found.isEmpty()) {
            sendSuccess(source, "import.none");
            return DONE;
        }
        ImportReport report = found.get();
        sendSuccess(source, "import.report", "import.report.body",
                report.imported(), report.parcels(), report.estates(), report.source());
        List<Component> lines = new ArrayList<>();
        report.warnings().stream().limit(MOST_WARNINGS).forEach(warning ->
                lines.add(Component.literal("- " + warning).withStyle(ChatFormatting.YELLOW)));
        if (report.warnings().size() > MOST_WARNINGS) {
            lines.add(Component.translatable(LangUtil.chat("import.report.more"),
                    report.warnings().size() - MOST_WARNINGS).withStyle(ChatFormatting.GRAY));
        }
        sendLines(source, lines);
        return DONE;
    }
}
