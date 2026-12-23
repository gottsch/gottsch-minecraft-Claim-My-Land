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

import mod.gottsch.neo.claimmyland.core.claim.AccessPolicy;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.EstateType;
import mod.gottsch.neo.claimmyland.core.claim.Parcel;
import mod.gottsch.neo.claimmyland.core.util.LangUtil;
import mod.gottsch.neo.claimmyland.server.Claims;
import mod.gottsch.neo.gottschcore.spatial.ICoords;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static mod.gottsch.neo.claimmyland.core.command.helper.FormatterConstants.*;

/**
 * formats estate lists, estate entries, and estate details for display in chat.
 *
 * <p>parcel-specific formatting is delegated to {@link ParcelDisplayFormatter}.
 * whitelist formatting is delegated to {@link WhitelistFormatter}.
 * shared constants and utilities live in {@link FormatterConstants}.</p>
 *
 * @author Mark Gottschling on 2/18/2026
 */
public class EstateDisplayFormatter {

    private static final int NAMES_PER_LINE = 5;

    private EstateDisplayFormatter() {}

    // ===== ESTATE LIST =====

    public static void formatEstateList(ServerLevel level, List<Component> lines, List<Estate> estates,
                                        boolean isOps) {
        lines.add(Component.literal(TITLE_BAR).withStyle(BOLD_GOLD));
        lines.add(Component.literal("         ESTATE LIST").withStyle(BOLD_GOLD));
        lines.add(Component.literal(TITLE_BAR).withStyle(BOLD_GOLD));
        lines.add(newline());
        lines.add(line("", "Total Estates: ", String.valueOf(estates.size())));
        if (estates.isEmpty()) {
            lines.add(Component.literal("No estates found.").withStyle(ChatFormatting.YELLOW));
            lines.add(newline());
            return;
        }
        formatEstatesOfType(level, lines, estates, EstateType.NATION, "▼ NATION ESTATES", BOLD_BLUE, isOps);
        formatEstatesOfType(level, lines, estates, EstateType.ZONE, "▼ ZONE ESTATES", BOLD_YELLOW, isOps);
        formatEstatesOfType(level, lines, estates, EstateType.CITIZEN, "▼ CITIZEN ESTATES", BOLD_LIGHT_PURPLE, isOps);
        formatEstatesOfType(level, lines, estates, EstateType.PERSONAL, "▼ PLAYER ESTATES", BOLD_GREEN, isOps);
    }

    private static void formatEstatesOfType(ServerLevel level, List<Component> lines, List<Estate> estates,
                                            EstateType type, String title, Style style, boolean isOps) {
        List<Estate> ofType = estates.stream().filter(estate -> estate.type() == type)
                .sorted(Comparator.comparing(Estate::name, String.CASE_INSENSITIVE_ORDER)).toList();
        if (ofType.isEmpty()) {
            return;
        }
        lines.add(Component.literal(title).withStyle(style));
        for (int i = 0; i < ofType.size(); i++) {
            lines.addAll(formatEstateEntry(level, ofType.get(i), i == ofType.size() - 1, isOps));
            lines.add(newline());
        }
    }

    private static List<Component> formatEstateEntry(ServerLevel level, Estate estate, boolean isLast, boolean isOps) {
        List<Component> lines = new ArrayList<>();
        String name = estate.name();
        String ownerName = Claims.playerName(estate.ownerId());
        // the buttons of ops name the owner. If nobody knows who that is, there is nothing to name
        String named = isOps && !ownerName.isEmpty() ? ownerName : null;
        MutableComponent title = Component.literal(isLast ? LAST_BRANCH : BRANCH)
                .append(Component.literal(name).withStyle(getColor(estate.type()), ChatFormatting.BOLD))
                .append(Component.literal(" [ID: ").withStyle(ChatFormatting.GRAY))
                .append(hoverableUuid(estate.id()))
                .append(Component.literal("]").withStyle(ChatFormatting.GRAY));
        boolean isZone = estate.type() == EstateType.ZONE;
        if (named != null) {
            title.append(estateInfoIconOps(named, name))
                    .append(estateRenameIconOps(named, name))
                    .append(isZone ? estateRemoveIconOps(named, name) : estateDemolishIconOps(named, name))
                    .append(estateTransferIconOps(named, name));
        } else {
            title.append(estateInfoIcon(name))
                    .append(estateRenameIcon(name))
                    .append(isZone ? estateRemoveIcon(nationName(estate), name) : estateDemolishIcon(name))
                    .append(estateTransferIcon(name));
        }
        lines.add(title);

        lines.addAll(formatFacts(estate, VERTICAL, ownerName));
        lines.add(line(VERTICAL, "Parcels: ", String.valueOf(estate.parcels().size())));
        ICoords location = getMinCoords(estate.parcels().get(0));
        lines.add(Component.literal(VERTICAL)
                .append(Component.literal("Location: ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(formatLocation(location))
                        .withStyle(ChatFormatting.GREEN)
                        .withStyle(tpStyle(location)))
                .append(parcelTeleportIcon(location)));

        Set<UUID> friends = estate.access().players();
        lines.add(Component.literal(VERTICAL)
                .append(Component.translatable(LangUtil.chat("estate.player.whitelist")).withStyle(ChatFormatting.GRAY))
                .append(Component.literal("(" + friends.size() + " friends)").withStyle(ChatFormatting.YELLOW))
                .append(named != null ? playerWhitelistAddIconOps(named, name) : playerWhitelistAddIcon(name)));
        lines.addAll(WhitelistFormatter.formatEstateListPlayerWhitelist(
                level, friends, VERTICAL + LangUtil.INDENT2, name, named));

        if (estate.type() == EstateType.NATION) {
            Set<UUID> blacklist = estate.access().blacklist();
            lines.add(Component.literal(VERTICAL)
                    .append(Component.literal("Blacklisted: ").withStyle(ChatFormatting.GRAY))
                    .append(Component.literal("(" + blacklist.size() + " players)").withStyle(ChatFormatting.RED))
                    .append(named != null ? playerBlacklistAddIconOps(named, name) : playerBlacklistAddIcon(name)));
            lines.addAll(WhitelistFormatter.formatEstateListPlayerBlacklist(
                    level, blacklist, VERTICAL + LangUtil.INDENT2, name, named));
            formatTenantNames(lines, Claims.store().tenants(estate.id()));
        }
        lines.add(Component.literal(VERTICAL + VERTICAL));
        return lines;
    }

    private static void formatTenantNames(List<Component> lines, List<Estate> tenants) {
        if (tenants.isEmpty()) {
            return;
        }
        lines.add(Component.literal(VERTICAL)
                .append(Component.translatable(LangUtil.chat("estate.tenants")).withStyle(ChatFormatting.GRAY))
                .append(Component.literal(" (" + tenants.size() + " estates)").withStyle(ChatFormatting.AQUA)));
        List<String> names = tenants.stream().map(Estate::name).sorted(String.CASE_INSENSITIVE_ORDER).toList();
        for (int i = 0; i < names.size(); i += NAMES_PER_LINE) {
            lines.add(Component.literal(VERTICAL + LangUtil.INDENT2).append(Component.literal(
                    String.join(", ", names.subList(i, Math.min(i + NAMES_PER_LINE, names.size()))))
                    .withStyle(ChatFormatting.WHITE)));
        }
        lines.add(newline());
    }

    // ===== ESTATE DETAILS =====

    public static List<Component> formatEstateDetails(ServerLevel level, Estate estate) {
        List<Component> lines = new ArrayList<>();
        AccessPolicy access = estate.access();
        lines.add(Component.literal(TITLE_BAR).withStyle(BOLD_GOLD));
        lines.add(Component.literal(LangUtil.INDENT5 + " ESTATE DETAILS").withStyle(BOLD_GOLD));
        lines.add(Component.literal(TITLE_BAR).withStyle(BOLD_GOLD));
        lines.add(newline());
        lines.add(Component.literal(estate.name()).withStyle(getColor(estate.type()), ChatFormatting.BOLD));
        lines.add(line("", "Estate ID: ", estate.id().toString()));
        lines.addAll(formatFacts(estate, "", Claims.playerName(estate.ownerId())));
        lines.add(newline());

        lines.add(heading(Component.literal("Friends Whitelist "),
                " (" + access.players().size() + " friends)", ChatFormatting.YELLOW));
        lines.addAll(WhitelistFormatter.formatEstateDetailsPlayers(level, access.players(), estate.name(), true));
        lines.add(newline());
        if (estate.type() == EstateType.NATION) {
            lines.add(heading(Component.literal("Blacklisted Players "),
                    " (" + access.blacklist().size() + " restricted)", ChatFormatting.RED));
            lines.addAll(WhitelistFormatter.formatEstateDetailsPlayers(level, access.blacklist(), estate.name(), false));
            lines.add(newline());
        }
        formatList(lines, access, WhitelistType.BLOCK, "estate.block.whitelist", "blocks");
        formatList(lines, access, WhitelistType.BLOCK_TAG, "estate.block_tag.whitelist", "block tags");
        formatList(lines, access, WhitelistType.ITEM, "estate.item.whitelist", "items");
        formatList(lines, access, WhitelistType.ITEM_TAG, "estate.item_tag.whitelist", "item tags");
        formatList(lines, access, WhitelistType.ENTITY, "estate.entity_spawn.whitelist", "entities");
        formatList(lines, access, WhitelistType.ENTITY_TAG, "estate.entity_spawn_tag.whitelist", "entity tags");

        lines.add(Component.literal("▼ Parcels (" + estate.parcels().size() + "):").withStyle(BOLD_AQUA));
        for (int i = 0; i < estate.parcels().size(); i++) {
            Parcel parcel = estate.parcels().get(i);
            lines.add(entry(parcel.name(), parcel.id(), estate.type(), i == estate.parcels().size() - 1));
            lines.addAll(ParcelDisplayFormatter.formatLand(parcel, VERTICAL, false));
        }
        lines.add(newline());
        if (estate.type() == EstateType.NATION) {
            List<Estate> tenants = Claims.store().tenants(estate.id());
            lines.add(Component.literal("▼ Tenant Estates (" + tenants.size() + "):").withStyle(BOLD_AQUA));
            if (tenants.isEmpty()) {
                lines.add(Component.literal(LangUtil.INDENT2)
                        .append(Component.literal("No tenant estates").withStyle(ChatFormatting.GRAY)));
            }
            for (int i = 0; i < tenants.size(); i++) {
                Estate tenant = tenants.get(i);
                lines.add(entry(tenant.name(), tenant.id(), tenant.type(), i == tenants.size() - 1));
                lines.add(line(VERTICAL, "Owner: ", ownerOrId(tenant, Claims.playerName(tenant.ownerId()))));
                lines.add(relinquished(VERTICAL, tenant));
            }
            lines.add(newline());
        }
        lines.add(newline());
        return lines;
    }

    private static void formatList(List<Component> lines, AccessPolicy access, WhitelistType type, String titleKey,
                                   String unit) {
        Set<String> ids = access.list(type.getList());
        lines.add(heading(Component.translatable(LangUtil.chat(titleKey)),
                " (" + ids.size() + " " + unit + ")", ChatFormatting.AQUA));
        if (!ids.isEmpty()) {
            lines.addAll(WhitelistFormatter.formatGenericList(ids, type, ""));
        }
        lines.add(newline());
    }

    // ===== PARTS OF BOTH =====

    /** Who owns it, what it is, and in which nation. */
    static List<Component> formatFacts(Estate estate, String indent, String ownerName) {
        List<Component> lines = new ArrayList<>();
        lines.add(line(indent, "Owner: ", ownerOrId(estate, ownerName)));
        lines.add(Component.literal(indent)
                .append(Component.literal("Type: ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(getTypeName(estate.type())).withStyle(getColor(estate.type()))));
        if (estate.type() == EstateType.NATION) {
            lines.add(line(indent, "Access Type: ", estate.access().nationAccess().name()));
        }
        if (estate.nationId() != null) {
            lines.add(line(indent, "Nation: ", nationName(estate)));
        }
        lines.add(relinquished(indent, estate));
        return lines;
    }

    private static String ownerOrId(Estate estate, String ownerName) {
        return !ownerName.isEmpty() ? ownerName : estate.ownerId() == null ? "-" : estate.ownerId().toString();
    }

    private static String nationName(Estate tenant) {
        return Claims.store().get(tenant.nationId()).map(Estate::name).orElse("");
    }

    private static Component relinquished(String indent, Estate estate) {
        return Component.literal(indent)
                .append(Component.literal("Relinquished: ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(String.valueOf(estate.relinquished()))
                        .withStyle(estate.relinquished() ? ChatFormatting.RED : ChatFormatting.WHITE));
    }

    private static Component heading(MutableComponent title, String count, ChatFormatting color) {
        return Component.literal("")
                .append(Component.literal("▼ ").withStyle(ChatFormatting.GRAY, ChatFormatting.BOLD))
                .append(title.withStyle(ChatFormatting.GRAY))
                .append(Component.literal(count).withStyle(color));
    }

    private static Component entry(String name, UUID id, EstateType type, boolean isLast) {
        return Component.literal(isLast ? LAST_BRANCH : BRANCH)
                .append(Component.literal(name).withStyle(getColor(type), ChatFormatting.BOLD))
                .append(Component.literal(" [ID: ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(id.toString()).withStyle(ChatFormatting.WHITE))
                .append(Component.literal("]").withStyle(ChatFormatting.GRAY));
    }
}
