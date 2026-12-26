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
package mod.gottsch.neo.claimmyland.client.claim;

import mod.gottsch.neo.claimmyland.ClaimMyLand;
import mod.gottsch.neo.claimmyland.network.RequestSnapshotPacket;
import mod.gottsch.neo.claimmyland.server.Claims;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Keeps what a client knows in step with the server it is on, and stops it from breaking blocks that the
 * server would put back.
 *
 * @author Mark Gottschling on 12/23/2026
 */
@EventBusSubscriber(modid = ClaimMyLand.MOD_ID, value = Dist.CLIENT)
public final class ClientClaimEvents {

    /** In ticks. The server does not answer more often than this. */
    private static final int REQUEST_INTERVAL = 100;

    private ClientClaimEvents() {
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientClaims.reset();
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null && ClientClaims.get().isOutdated()
                && minecraft.player.tickCount % REQUEST_INTERVAL == 0) {
            PacketDistributor.sendToServer(new RequestSnapshotPacket());
        }
    }

    /**
     * Without this, a protected block would be gone for a moment. The server is still told about the click,
     * and has the last word. The other events for breaking and placing never happen on a client. Using a
     * block is left alone, since a client that cancels it does not tell the server.
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        BlockPos pos = event.getPos();
        if (event.getLevel().isClientSide() && ClientClaims.get()
                .isBreakRefused(Claims.dimension(event.getLevel()), pos.getX(), pos.getY(), pos.getZ())) {
            if (event.getEntity().isCreative()) {
                event.setCanceled(true);
            } else {
                event.setUseItem(TriState.FALSE);
            }
        }
    }
}
