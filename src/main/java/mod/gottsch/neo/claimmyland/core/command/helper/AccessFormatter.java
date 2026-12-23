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
package mod.gottsch.neo.claimmyland.core.command.helper;

import com.mojang.brigadier.arguments.StringArgumentType;
import mod.gottsch.neo.claimmyland.core.claim.AccessGroup;
import mod.gottsch.neo.claimmyland.core.claim.AccessKind;
import mod.gottsch.neo.claimmyland.core.claim.AccessPolicy;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.Visitors;
import mod.gottsch.neo.claimmyland.core.util.LangUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static mod.gottsch.neo.claimmyland.core.command.helper.FormatterConstants.*;

/**
 * Shows in chat what visitors may use on an estate. Each setting is a button that changes it.
 *
 * @author Mark Gottschling on 12/23/2026
 */
public final class AccessFormatter {

    /** The word after "estate" in the command. */
    public static final String COMMAND = "access";

    private AccessFormatter() {
    }

    // ===== NAMES =====

    public static Component name(AccessGroup group) {
        return Component.translatable(key("group." + lower(group)));
    }

    public static Component name(Visitors visitors) {
        return Component.translatable(key(lower(visitors)));
    }

    /** One certain block, such as "Chest at 10, 64, -3". */
    public static Component block(Component block, String where) {
        return Component.translatable(key("block_at"), block, where);
    }

    public static String key(String suffix) {
        return LangUtil.chat("estate.access." + suffix);
    }

    private static String lower(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    // ===== LISTS =====

    /** @param ownerName the owner if an op asked, or null */
    public static List<Component> formatAccess(Estate estate, @Nullable String ownerName) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal(TITLE_BAR).withStyle(BOLD_GREEN));
        lines.add(Component.literal(LangUtil.INDENT4)
                .append(Component.translatable(key("title"), estate.name())).withStyle(BOLD_GREEN));
        lines.add(Component.literal(TITLE_BAR).withStyle(BOLD_GREEN));
        lines.add(newline());
        lines.add(Component.translatable(key("friends")).withStyle(ChatFormatting.GRAY));
        lines.add(newline());
        String name = StringArgumentType.escapeIfRequired(estate.name());
        lines.addAll(formatRules(estate, ownerName != null
                ? "/cml-ops estate " + COMMAND + " " + ownerName + " " + name + " "
                : "/cml estate " + COMMAND + " " + name + " "));
        return lines;
    }

    /** @param command what the buttons run, up to the name of the estate, or null to leave them out */
    static List<Component> formatRules(Estate estate, @Nullable String command) {
        List<Component> lines = new ArrayList<>();
        for (AccessKind kind : AccessKind.values()) {
            lines.add(Component.translatable(key("kind." + lower(kind))).withStyle(BOLD_AQUA));
            for (AccessGroup group : AccessGroup.values()) {
                if (group.kind() == kind) {
                    lines.add(Component.literal(LangUtil.INDENT2)
                            .append(name(group).copy().withStyle(ChatFormatting.GRAY)).append(": ")
                            .append(choices(estate, group, command)));
                }
            }
            lines.add(newline());
        }
        List<Component> exceptions = formatExceptions(estate.access(), command);
        lines.add(Component.translatable(key("exceptions"), exceptions.size()).withStyle(BOLD_AQUA));
        lines.addAll(exceptions);
        lines.add(newline());
        return lines;
    }

    /** The current setting, or all of them with the others as buttons. */
    private static Component choices(Estate estate, AccessGroup group, @Nullable String command) {
        Visitors current = estate.access().group(group);
        if (command == null) {
            return name(current).copy().withStyle(color(current));
        }
        MutableComponent choices = Component.empty();
        for (Visitors visitors : Visitors.values()) {
            if (visitors != current && !AccessPolicy.NONE.withGroup(group, visitors).isFitFor(estate.type())) {
                continue;
            }
            choices.append(visitors == current
                    ? Component.literal("[").append(name(visitors)).append("] ")
                            .withStyle(Style.EMPTY.withColor(color(visitors)).withBold(true))
                    : button(Component.empty().append(name(visitors)).append(" "),
                            command + lower(group) + " " + lower(visitors),
                            Component.translatable(key("set"), name(group), name(visitors)))
                            .withStyle(ChatFormatting.DARK_GRAY));
        }
        return choices;
    }

    private static List<Component> formatExceptions(AccessPolicy access, @Nullable String command) {
        List<Component> lines = new ArrayList<>();
        access.blocks().forEach((spot, exception) -> {
            Component block = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.tryParse(exception.block()))
                    .<Component>map(known -> known.getName()).orElseGet(() -> Component.literal(exception.block()));
            String pos = spot.x() + " " + spot.y() + " " + spot.z();
            lines.add(exception(block(block, spot.x() + ", " + spot.y() + ", " + spot.z()), exception.visitors(),
                    command == null ? null : command + "at " + pos + " default"));
        });
        for (AccessKind kind : AccessKind.values()) {
            access.exceptions(kind).forEach((id, visitors) -> lines.add(exception(Component.literal(id), visitors,
                    command == null ? null : command + lower(kind) + " " + id + " default")));
        }
        return lines;
    }

    private static Component exception(Component what, Visitors visitors, @Nullable String removal) {
        MutableComponent line = Component.literal(LangUtil.INDENT2)
                .append(what.copy().withStyle(ChatFormatting.WHITE)).append(": ")
                .append(name(visitors).copy().withStyle(color(visitors)));
        return removal == null ? line : line.append(button(Component.literal(" " + ICON_DELETE), removal,
                Component.translatable(key("remove_exception"))).withStyle(ChatFormatting.RED));
    }

    private static MutableComponent button(MutableComponent text, String command, Component hint) {
        return text.withStyle(style -> style
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, hint)));
    }

    private static ChatFormatting color(Visitors visitors) {
        return switch (visitors) {
            case NOBODY -> ChatFormatting.RED;
            case CITIZENS -> ChatFormatting.YELLOW;
            case EVERYONE -> ChatFormatting.GREEN;
        };
    }
}
