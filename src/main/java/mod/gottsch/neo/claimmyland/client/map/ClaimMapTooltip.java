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
package mod.gottsch.neo.claimmyland.client.map;

import mod.gottsch.neo.claimmyland.ClaimMyLand;
import mod.gottsch.neo.claimmyland.client.claim.ClientClaims;
import mod.gottsch.neo.claimmyland.core.claim.Bounds;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.EstateType;
import mod.gottsch.neo.claimmyland.core.claim.Holding;
import mod.gottsch.neo.claimmyland.core.claim.NationAccess;
import mod.gottsch.neo.claimmyland.core.claim.Parcel;
import mod.gottsch.neo.claimmyland.core.command.helper.FormatterConstants;
import mod.gottsch.neo.claimmyland.network.EstateInfo;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * What is said about the parcel under the mouse on JourneyMap's full screen. Knows that screen only by its
 * name, since the map is optional.
 *
 * @author Mark Gottschling on 12/23/2026
 */
@EventBusSubscriber(modid = ClaimMyLand.MOD_ID, value = Dist.CLIENT)
public final class ClaimMapTooltip {

    private static final String FULLSCREEN = "journeymap.client.ui.fullscreen.Fullscreen";

    /** Where the mouse is on the map. */
    private static String dimension = "";
    private static int x;
    private static int z;

    private ClaimMapTooltip() {
    }

    static void hover(String newDimension, int newX, int newZ) {
        dimension = newDimension;
        x = newX;
        z = newZ;
    }

    /** The map may open somewhere else than where it was closed, and says nothing until the mouse moves. */
    @SubscribeEvent
    public static void onScreenOpening(ScreenEvent.Opening event) {
        dimension = "";
    }

    @SubscribeEvent
    public static void onScreenRender(ScreenEvent.Render.Post event) {
        if (event.getScreen().getClass().getName().equals(FULLSCREEN)) {
            ClientClaims.get().findOnMap(dimension, x, z).ifPresent(holding ->
                    event.getGuiGraphics().renderComponentTooltip(Minecraft.getInstance().font, describe(holding),
                            event.getMouseX(), event.getMouseY()));
        }
    }

    private static List<Component> describe(Holding holding) {
        Estate estate = holding.estate();
        Parcel parcel = holding.parcel();
        String ownerName = ClientClaims.get().estate(estate.id()).map(EstateInfo::ownerName).orElse("");
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal(estate.name()).withStyle(style -> style.withBold(true).withColor(0xFFFFFF)));
        lines.add(colored(FormatterConstants.getTypeName(estate.type())
                + (ownerName.isEmpty() ? "" : " \u2022 " + ownerName), 0xAAAAAA));
        if (parcel.name() != null && !parcel.name().equalsIgnoreCase(estate.name())) {
            lines.add(colored(parcel.name(), 0xDDDDDD));
        }
        ClientClaims.get().nationName(estate).ifPresent(nation -> lines.add(colored("Nation: " + nation, 0x00AAFF)));
        if (estate.type() == EstateType.NATION) {
            lines.add(colored(estate.access().nationAccess() == NationAccess.OPEN ? "Open" : "Closed", 0x00AAFF));
        }
        Bounds bounds = parcel.footprint().bounds();
        lines.add(colored(bounds.maxX() - bounds.minX() + 1 + " \u00d7 " + (parcel.maxY() - parcel.minY() + 1)
                + " \u00d7 " + (bounds.maxZ() - bounds.minZ() + 1) + " blocks", 0x888888));
        if (estate.relinquished()) {
            lines.add(Component.literal("RELINQUISHED").withStyle(ChatFormatting.RED));
        }
        return lines;
    }

    private static Component colored(String text, int rgb) {
        return Component.literal(text).withStyle(style -> style.withColor(rgb));
    }
}
