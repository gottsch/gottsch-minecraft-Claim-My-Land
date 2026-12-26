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
import mod.gottsch.neo.claimmyland.core.claim.EstateType;
import mod.gottsch.neo.claimmyland.core.claim.Holding;
import mod.gottsch.neo.claimmyland.core.command.helper.FormatterConstants;
import mod.gottsch.neo.claimmyland.core.config.Config;
import mod.gottsch.neo.claimmyland.network.EstateInfo;
import mod.gottsch.neo.claimmyland.server.Claims;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Shows a title when the player walks into an estate. Zones have none, since they are part of a nation.
 *
 * @author Mark Gottschling on March 25, 2026
 */
@EventBusSubscriber(modid = ClaimMyLand.MOD_ID, value = Dist.CLIENT)
public final class ParcelEntryTitleRenderer {

    /** When the title of each estate was shown last, in milliseconds. */
    private static final Map<UUID, Long> SHOWN = new HashMap<>();
    private static UUID current;

    private ParcelEntryTitleRenderer() {
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        SHOWN.clear();
        current = null;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return;
        }
        BlockPos pos = minecraft.player.blockPosition();
        // the way from one parcel into the next of the same estate is no news
        Estate estate = ClientClaims.get().find(Claims.dimension(minecraft.player.level()), pos.getX(), pos.getY(),
                pos.getZ()).map(Holding::estate).orElse(null);
        UUID now = estate == null ? null : estate.id();
        if (now == null || now.equals(current)) {
            current = now;
            return;
        }
        current = now;
        if (estate.type() == EstateType.ZONE || !ClientClaims.get().showsEntryTitles()
                || !Config.CLIENT.gui.enableParcelEntryTitle.get()) {
            return;
        }
        long time = Util.getMillis();
        Long last = SHOWN.get(now);
        if (last == null || time - last >= Config.CLIENT.gui.parcelEntryCooldownSeconds.get() * 1000L) {
            SHOWN.put(now, time);
            show(minecraft, estate);
        }
    }

    private static void show(Minecraft minecraft, Estate estate) {
        String ownerName = ClientClaims.get().estate(estate.id()).map(EstateInfo::ownerName).orElse("");
        String details = FormatterConstants.getTypeName(estate.type())
                + (ownerName.isEmpty() ? "" : " \u2022 " + ownerName);
        boolean isNation = estate.type() == EstateType.NATION;
        minecraft.gui.setTimes(Config.CLIENT.gui.parcelEntryFadeInTicks.get(),
                Config.CLIENT.gui.parcelEntryStayTicks.get(), Config.CLIENT.gui.parcelEntryFadeOutTicks.get());
        // only a nation gets the large letters
        minecraft.gui.setTitle(isNation ? Component.literal(estate.name())
                .withStyle(style -> style.withBold(true).withColor(0x00AAFF)) : Component.empty());
        minecraft.gui.setSubtitle(Component.literal(isNation ? details : estate.name() + " \u2022 " + details)
                .withStyle(style -> style.withColor(0xAAAAAA)));
    }
}
