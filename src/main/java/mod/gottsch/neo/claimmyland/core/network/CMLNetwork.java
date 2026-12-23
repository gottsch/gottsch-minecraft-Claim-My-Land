/*
 * This file is part of  Claim My Land.
 * Copyright (c) 2024 Mark Gottschling (gottsch)
 *
 * All rights reserved.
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
 */
package mod.gottsch.neo.claimmyland.core.network;

import mod.gottsch.neo.claimmyland.ClaimMyLand;
import mod.gottsch.neo.claimmyland.core.claim.Bounds;
import mod.gottsch.neo.claimmyland.core.claim.Parcel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.*;

/**
 * @author Mark Gottschling on March 3, 2026
 */
public class CMLNetwork {

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener(CMLNetwork::onRegisterPayloads);
    }

    private static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(ClaimMyLand.MOD_ID).versioned("2");

        registrar.playToClient(
                CacheSyncPacket.TYPE,
                CacheSyncPacket.STREAM_CODEC,
                CacheSyncPacket::handle
        );
        registrar.playToClient(
                SyncParcelPacket.TYPE,
                SyncParcelPacket.STREAM_CODEC,
                SyncParcelPacket::handle
        );
        registrar.playToClient(
                SyncAllParcelsPacket.TYPE,
                SyncAllParcelsPacket.STREAM_CODEC,
                SyncAllParcelsPacket::handle
        );
        registrar.playToClient(
                BorderVisibilityPacket.TYPE,
                BorderVisibilityPacket.STREAM_CODEC,
                BorderVisibilityPacket::handle
        );
        registrar.playToClient(
                RemoveParcelPacket.TYPE,
                RemoveParcelPacket.STREAM_CODEC,
                RemoveParcelPacket::handle
        );
        registrar.playToClient(
                ClaimCelebrationPacket.TYPE,
                ClaimCelebrationPacket.STREAM_CODEC,
                ClaimCelebrationPacket::handle
        );
        registrar.playToClient(
                ServerConfigSyncPacket.TYPE,
                ServerConfigSyncPacket.STREAM_CODEC,
                ServerConfigSyncPacket::handle
        );
    }

    /** Shows a player the celebration of a claim. */
    public static void sendClaimCelebration(ServerPlayer player, Parcel parcel, BlockPos stonePos) {
        Bounds bounds = parcel.footprint().bounds();
        PacketDistributor.sendToPlayer(player, new ClaimCelebrationPacket(
                bounds.minX(), bounds.minZ(), bounds.maxX(), bounds.maxZ(),
                stonePos.getX(), stonePos.getY(), stonePos.getZ()));
    }
}
