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

import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.registry.PlayerRegistry;
import mod.gottsch.neo.claimmyland.core.util.LangUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static mod.gottsch.neo.claimmyland.core.command.helper.FormatterConstants.*;

/**
 * formats all whitelist types — player, block, block-tag, item, item-tag, entity,
 * entity-tag — for display in chat. Extracted from EstateDisplayFormatter.
 *
 * <p>all public methods return {@code List<Component>} (one entry per logical line)
 * so callers can append to an existing message list or forward to Chat Plus.</p>
 *
 * @author Mark Gottschling on 3/4/2026
 */
public class WhitelistFormatter {

    private WhitelistFormatter() {}

    // ===== STAND-ALONE LISTS =====

    /** @param ownerName the owner if an op asked, or null */
    public static List<Component> formatStandAlonePlayerWhitelist(ServerLevel level, Set<UUID> players, String title,
                                                                  String estateName, @Nullable String ownerName) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal(TITLE_BAR).withStyle(BOLD_YELLOW));
        lines.add(Component.literal(LangUtil.INDENT4 + title).withStyle(BOLD_YELLOW)
                .append(ownerName != null ? playerWhitelistAddIconOps(ownerName, estateName)
                        : playerWhitelistAddIcon(estateName))
                .append(ownerName != null ? whitelistClearIconOps(ownerName, estateName, WhitelistType.FRIENDS)
                        : whitelistClearIcon(estateName, WhitelistType.FRIENDS)));
        lines.add(Component.literal(TITLE_BAR).withStyle(BOLD_YELLOW));
        lines.add(newline());
        if (players.isEmpty()) {
            lines.add(Component.literal("No friends whitelisted").withStyle(ChatFormatting.GRAY));
            lines.add(newline());
            return lines;
        }
        lines.add(line("", "Total Friends: ", String.valueOf(players.size())));
        lines.add(newline());
        lines.addAll(formatPlayers(level, players, LangUtil.INDENT2, estateName, ownerName, true));
        lines.add(newline());
        return lines;
    }

    public static List<Component> formatBlacklist(ServerLevel level, Estate nation) {
        Set<UUID> players = nation.access().blacklist();
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal(TITLE_BAR).withStyle(BOLD_RED));
        lines.add(Component.literal(LangUtil.INDENT4 + "PLAYER BLACKLIST - " + nation.name()).withStyle(BOLD_RED)
                .append(playerBlacklistAddIcon(nation.name())));
        lines.add(Component.literal(TITLE_BAR).withStyle(BOLD_RED));
        lines.add(newline());
        if (players.isEmpty()) {
            lines.add(Component.literal("No players blacklisted").withStyle(ChatFormatting.GRAY));
            lines.add(newline());
            return lines;
        }
        lines.add(line("", "Total Players: ", String.valueOf(players.size())));
        lines.add(newline());
        lines.addAll(formatPlayers(level, players, LangUtil.INDENT2, nation.name(), null, false));
        lines.add(newline());
        return lines;
    }

    /** @param ownerName the owner if an op asked, or null */
    public static List<Component> formatStandAloneGenericWhitelist(Set<String> ids, WhitelistType type, String title,
                                                                   String estateName, @Nullable String ownerName) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal(TITLE_BAR).withStyle(ChatFormatting.BOLD, type.getColor()));
        lines.add(Component.literal(LangUtil.INDENT4 + title)
                .withStyle(ChatFormatting.BOLD, type.getColor())
                .append(ownerName != null ? whitelistClearIconOps(ownerName, estateName, type)
                        : whitelistClearIcon(estateName, type)));
        lines.add(Component.literal(TITLE_BAR).withStyle(ChatFormatting.BOLD, type.getColor()));
        lines.add(newline());
        if (ids.isEmpty()) {
            lines.add(Component.literal("No entries in whitelist").withStyle(ChatFormatting.GRAY));
            lines.add(newline());
            return lines;
        }
        lines.add(line("", "Total: ", String.valueOf(ids.size())));
        lines.add(newline());
        lines.addAll(formatGenericList(ids, type, ""));
        lines.add(newline());
        return lines;
    }

    public static List<Component> formatClearConfirmation(String estateName, WhitelistType type, int count,
                                                          @Nullable String ownerName) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal("⚠ WARNING").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD));
        lines.add(Component.literal(TITLE_BAR).withStyle(ChatFormatting.YELLOW));
        lines.add(newline());
        lines.add(Component.translatable(LangUtil.chat("estate.whitelist.clear.confirm"))
                .withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD));
        lines.add(newline());
        lines.add(Component.translatable(LangUtil.chat("estate.whitelist.clear.confirm.body"), count, estateName)
                .withStyle(ChatFormatting.GRAY)
                .append(ownerName != null ? whitelistClearConfirmIconOps(ownerName, estateName, type)
                        : whitelistClearConfirmIcon(estateName, type)));
        lines.add(newline());
        return lines;
    }

    // ===== PARTS OF THE ESTATE LIST AND DETAILS =====

    static List<Component> formatEstateListPlayerWhitelist(ServerLevel level, Set<UUID> players, String indent,
                                                           String estateName, @Nullable String ownerName) {
        return formatPlayers(level, players, indent + LangUtil.INDENT2, estateName, ownerName, true);
    }

    static List<Component> formatEstateListPlayerBlacklist(ServerLevel level, Set<UUID> players, String indent,
                                                           String estateName, @Nullable String ownerName) {
        return formatPlayers(level, players, indent + LangUtil.INDENT2, estateName, ownerName, false);
    }

    static List<Component> formatEstateDetailsPlayers(ServerLevel level, Set<UUID> players, String estateName,
                                                      boolean isWhitelist) {
        return formatPlayers(level, players, LangUtil.INDENT2, estateName, null, isWhitelist);
    }

    /** Every player with a button that takes them off the list. */
    private static List<Component> formatPlayers(ServerLevel level, Set<UUID> players, String indent,
                                                 String estateName, @Nullable String ownerName, boolean isWhitelist) {
        return players.stream()
                .map(id -> PlayerRegistry.getPlayerName(level, id).orElse(id.toString().substring(0, 8)))
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .<Component>map(name -> Component.literal(indent + name).withStyle(ChatFormatting.WHITE)
                        .append(isWhitelist
                                ? ownerName != null ? playerWhitelistRemoveIconOps(ownerName, estateName, name)
                                        : playerWhitelistRemoveIcon(estateName, name)
                                : ownerName != null ? playerBlacklistRemoveIconOps(ownerName, estateName, name)
                                        : playerBlacklistRemoveIcon(estateName, name)))
                .toList();
    }

    static List<Component> formatGenericList(Set<String> ids, WhitelistType type, String indent) {
        List<Component> lines = new ArrayList<>();
        List<String> sorted = ids.stream().sorted().toList();
        for (int i = 0; i < sorted.size(); i++) {
            lines.add(Component.literal(indent + (i == sorted.size() - 1 ? LAST_BRANCH : BRANCH))
                    .append(Component.literal(sorted.get(i)).withStyle(type.getColor())));
        }
        lines.add(newline());
        return lines;
    }
}
