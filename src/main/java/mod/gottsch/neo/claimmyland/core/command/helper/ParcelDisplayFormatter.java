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
import mod.gottsch.neo.claimmyland.core.claim.Holding;
import mod.gottsch.neo.claimmyland.core.claim.Parcel;
import mod.gottsch.neo.claimmyland.server.Claims;
import mod.gottsch.neo.gottschcore.spatial.ICoords;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.List;

import static mod.gottsch.neo.claimmyland.core.command.helper.FormatterConstants.*;

/**
 * formats parcel lists and individual parcel entries for display in chat.
 * extracted from EstateDisplayFormatter to keep parcel-specific formatting isolated.
 *
 * @author Mark Gottschling on 3/4/2026
 */
public class ParcelDisplayFormatter {

    private ParcelDisplayFormatter() {}

    // ===== PARCEL LIST =====

    public static List<Component> formatParcelList(ServerLevel level, List<Component> lines, List<Estate> estates,
                                                   boolean isOps) {
        List<Holding> holdings = estates.stream()
                .flatMap(estate -> estate.parcels().stream().map(parcel -> new Holding(estate, parcel))).toList();
        lines.add(Component.literal(TITLE_BAR).withStyle(BOLD_GOLD));
        lines.add(Component.literal("         PARCEL LIST").withStyle(BOLD_GOLD));
        lines.add(Component.literal(TITLE_BAR).withStyle(BOLD_GOLD));
        lines.add(newline());
        lines.add(line("", "Total Parcels: ", String.valueOf(holdings.size())));
        lines.add(newline());
        if (holdings.isEmpty()) {
            lines.add(Component.literal("No parcels found.").withStyle(ChatFormatting.YELLOW));
            lines.add(newline());
            return lines;
        }
        for (int i = 0; i < holdings.size(); i++) {
            lines.addAll(formatParcelEntry(holdings.get(i), i == holdings.size() - 1, isOps));
            lines.add(newline());
        }
        return lines;
    }

    private static List<Component> formatParcelEntry(Holding holding, boolean isLast, boolean isOps) {
        List<Component> lines = new ArrayList<>();
        Estate estate = holding.estate();
        Parcel parcel = holding.parcel();
        ChatFormatting color = getColor(estate.type());
        String indent = isLast ? SPACE : VERTICAL;
        String ownerName = Claims.playerName(estate.ownerId());
        String named = isOps && !ownerName.isEmpty() ? ownerName : null;

        MutableComponent title = Component.literal(isLast ? LAST_BRANCH : BRANCH)
                .append(Component.literal(parcel.name()).withStyle(color, ChatFormatting.BOLD))
                .append(Component.literal(" [ID: ").withStyle(ChatFormatting.GRAY))
                .append(hoverableUuid(parcel.id()))
                .append(Component.literal("]").withStyle(ChatFormatting.GRAY));
        if (named != null) {
            title.append(estateInfoIconOps(named, estate.name()))
                    .append(parcelRenameIconOps(named, estate.name(), parcel.name()))
                    .append(parcelDemolishIconOps(named, estate.name(), parcel.name()));
        } else {
            title.append(estateInfoIcon(estate.name()))
                    .append(parcelRenameIcon(estate.name(), parcel.name()))
                    .append(parcelDemolishIcon(estate.name(), parcel.name()));
        }
        lines.add(title.append(parcelTeleportIcon(getMinCoords(parcel))));

        lines.add(Component.literal(indent)
                .append(Component.literal("Estate: ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(estate.name()).withStyle(color, ChatFormatting.BOLD)
                        .withStyle(named != null ? opsEstateDetailsStyle(named, estate.name())
                                : playerEstateDetailsStyle(estate.name())))
                .append(Component.literal(" [ID: ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(estate.id().toString()).withStyle(ChatFormatting.WHITE))
                .append(Component.literal("]").withStyle(ChatFormatting.GRAY)));
        lines.addAll(EstateDisplayFormatter.formatFacts(estate, indent, ownerName));
        lines.addAll(formatLand(parcel, indent, true));
        return lines;
    }

    /** Where a parcel is, and how large. */
    static List<Component> formatLand(Parcel parcel, String indent, boolean hasTeleport) {
        List<Component> lines = new ArrayList<>();
        ICoords min = getMinCoords(parcel);
        ICoords max = getMaxCoords(parcel);
        lines.add(line(indent, "Dimension: ", parcel.dimension()));
        MutableComponent minLine = Component.literal(indent)
                .append(Component.literal("Min Pos: ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(formatLocation(min)).withStyle(ChatFormatting.GREEN).withStyle(tpStyle(min)));
        lines.add(hasTeleport ? minLine.append(parcelTeleportIcon(min)) : minLine);
        lines.add(Component.literal(indent)
                .append(Component.literal("Max Pos: ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(formatLocation(max)).withStyle(ChatFormatting.GREEN).withStyle(tpStyle(max))));
        lines.add(line(indent, "Size: ", formatSize(parcel)));
        return lines;
    }

    // ===== CLAIMED BY =====

    public static List<Component> formatClaimedBy(Holding holding) {
        List<Component> lines = new ArrayList<>();
        Estate estate = holding.estate();
        lines.add(Component.literal("▼ CLAIMED PARCEL").withStyle(ChatFormatting.BOLD, ChatFormatting.AQUA));
        lines.add(Component.literal(BRANCH)
                .append(Component.literal(estate.name()).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD)));
        lines.addAll(EstateDisplayFormatter.formatFacts(estate, VERTICAL, Claims.playerName(estate.ownerId())));
        lines.add(line(VERTICAL, "Parcel: ", holding.parcel().name()));
        lines.addAll(formatLand(holding.parcel(), VERTICAL, false));
        lines.add(newline());
        return lines;
    }
}
