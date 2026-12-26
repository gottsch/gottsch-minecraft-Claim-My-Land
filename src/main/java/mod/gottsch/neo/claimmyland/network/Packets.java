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
package mod.gottsch.neo.claimmyland.network;

import mod.gottsch.neo.claimmyland.ClaimMyLand;
import mod.gottsch.neo.claimmyland.client.claim.ClientPackets;
import mod.gottsch.neo.claimmyland.server.ClaimSync;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Every packet of the mod. What is sent to whom is decided in {@link ClaimSync}.
 *
 * @author Mark Gottschling on 12/23/2026
 */
public final class Packets {

    /** Raise this with every change to a packet, so that versions that do not understand each other say so. */
    private static final String VERSION = "3";

    private Packets() {
    }

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener(Packets::onRegisterPayloads);
    }

    private static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(ClaimMyLand.MOD_ID).versioned(VERSION);
        // lambdas, so that a dedicated server never loads the client's class
        registrar.playToClient(ClaimSettingsPacket.TYPE, ClaimSettingsPacket.STREAM_CODEC,
                (packet, context) -> ClientPackets.handle(packet));
        registrar.playToClient(EstateSnapshotPacket.TYPE, EstateSnapshotPacket.STREAM_CODEC,
                (packet, context) -> ClientPackets.handle(packet));
        registrar.playToClient(EstateUpdatePacket.TYPE, EstateUpdatePacket.STREAM_CODEC,
                (packet, context) -> ClientPackets.handle(packet));
        registrar.playToClient(PreviewPacket.TYPE, PreviewPacket.STREAM_CODEC,
                (packet, context) -> ClientPackets.handle(packet));
        registrar.playToClient(CelebrationPacket.TYPE, CelebrationPacket.STREAM_CODEC,
                (packet, context) -> ClientPackets.handle(packet));
        registrar.playToServer(RequestSnapshotPacket.TYPE, RequestSnapshotPacket.STREAM_CODEC,
                (packet, context) -> {
                    if (context.player() instanceof ServerPlayer player) {
                        ClaimSync.snapshotRequested(player);
                    }
                });
    }
}
