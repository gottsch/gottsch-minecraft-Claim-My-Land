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
package mod.gottsch.neo.claimmyland.client.hud;

import mod.gottsch.neo.claimmyland.ClaimMyLand;
import mod.gottsch.neo.claimmyland.client.claim.ClientClaims;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.Holding;
import mod.gottsch.neo.claimmyland.core.command.helper.FormatterConstants;
import mod.gottsch.neo.claimmyland.core.config.Config;
import mod.gottsch.neo.claimmyland.network.EstateInfo;
import mod.gottsch.neo.claimmyland.server.Claims;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

import java.util.ArrayList;
import java.util.List;

/**
 * Shows which parcel the player stands in, in the lower left corner.
 *
 * @author Mark Gottschling on Mar 06, 2026
 */
@EventBusSubscriber(modid = ClaimMyLand.MOD_ID, value = Dist.CLIENT)
public final class ParcelHud {

    private static final int MARGIN_LEFT = 8;
    private static final int MARGIN_BOTTOM = 44;
    private static final int LINE_HEIGHT = 10;
    private static final int BORDER_WIDTH = 2;
    private static final int BORDER_GAP = 3;
    private static final int BACKGROUND = 0x60000000;
    private static final int TITLE_BACKGROUND = 0x90000000;

    private ParcelHud() {
    }

    @SubscribeEvent
    public static void onRenderGuiLayer(RenderGuiLayerEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!event.getName().equals(VanillaGuiLayers.HOTBAR) || !Config.CLIENT.gui.showParcelHud.get()
                || minecraft.options.hideGui || minecraft.screen != null || minecraft.player == null) {
            return;
        }
        BlockPos pos = minecraft.player.blockPosition();
        ClientClaims.get().find(Claims.dimension(minecraft.player.level()), pos.getX(), pos.getY(), pos.getZ())
                .ifPresent(holding -> render(event.getGuiGraphics(), minecraft.font, holding));
    }

    private static void render(GuiGraphics graphics, Font font, Holding holding) {
        Component title = Component.literal("- Claim My Land -").withStyle(ChatFormatting.BOLD, ChatFormatting.GOLD);
        List<Component> lines = describe(holding);
        int width = font.width(title);
        for (Component line : lines) {
            width = Math.max(width, font.width(line));
        }
        int top = graphics.guiHeight() - MARGIN_BOTTOM - lines.size() * LINE_HEIGHT;
        int titleTop = top - LINE_HEIGHT - 2;
        int left = MARGIN_LEFT - BORDER_GAP - BORDER_WIDTH - 2;
        int right = MARGIN_LEFT + width + 2;
        int bottom = top + lines.size() * LINE_HEIGHT + 1;
        graphics.fill(left, titleTop - 1, right, titleTop + LINE_HEIGHT + 1, TITLE_BACKGROUND);
        graphics.fill(left, top - 1, right, bottom, BACKGROUND);
        graphics.fill(left, titleTop - 1, left + BORDER_WIDTH, bottom,
                0xFF000000 | FormatterConstants.getColor(holding.estate().type()).getColor());
        graphics.drawString(font, title, MARGIN_LEFT, titleTop, 0xFFFFFF, false);
        for (int i = 0; i < lines.size(); i++) {
            graphics.drawString(font, lines.get(i), MARGIN_LEFT, top + i * LINE_HEIGHT, 0xFFFFFF, false);
        }
    }

    private static List<Component> describe(Holding holding) {
        Estate estate = holding.estate();
        ClientClaims claims = ClientClaims.get();
        String ownerName = claims.estate(estate.id()).map(EstateInfo::ownerName).orElse("");
        String parcelName = holding.parcel().name();
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal(estate.name()).append(
                Component.literal(" (" + FormatterConstants.getTypeName(estate.type()) + ")")
                        .withStyle(FormatterConstants.getColor(estate.type()))));
        lines.add(Component.literal((parcelName == null || parcelName.isEmpty() ? "(unnamed parcel)" : parcelName)
                + " | " + (ownerName.isEmpty() ? "Unknown" : ownerName)));
        claims.nationName(estate).ifPresent(nation ->
                lines.add(Component.literal("Nation: " + nation).withStyle(ChatFormatting.AQUA)));
        if (estate.relinquished()) {
            lines.add(Component.literal("RELINQUISHED").withStyle(ChatFormatting.RED));
        }
        return lines;
    }
}
