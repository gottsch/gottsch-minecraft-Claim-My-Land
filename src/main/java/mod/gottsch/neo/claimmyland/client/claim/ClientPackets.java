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
import mod.gottsch.neo.claimmyland.network.CelebrationPacket;
import mod.gottsch.neo.claimmyland.network.ClaimSettingsPacket;
import mod.gottsch.neo.claimmyland.network.EstateSnapshotPacket;
import mod.gottsch.neo.claimmyland.network.EstateUpdatePacket;
import mod.gottsch.neo.claimmyland.network.PreviewPacket;

/**
 * What a client does with each packet.
 *
 * @author Mark Gottschling on 12/23/2026
 */
public final class ClientPackets {

    private ClientPackets() {
    }

    public static void handle(ClaimSettingsPacket packet) {
        ClientClaims.get().accept(packet);
    }

    public static void handle(EstateSnapshotPacket packet) {
        ClientClaims.get().accept(packet);
    }

    public static void handle(EstateUpdatePacket packet) {
        if (!ClientClaims.get().accept(packet)) {
            ClaimMyLand.LOGGER.warn("A change to {} estates does not fit what this client knows. Asking for all of them.",
                    packet.put().size() + packet.remove().size());
        }
    }

    public static void handle(PreviewPacket packet) {
        ClientClaims.get().accept(packet);
        if (packet.preview() != null && packet.preview().isNew()) {
            ClaimParticles.stonePlaced(packet.preview().stone());
        }
    }

    public static void handle(CelebrationPacket packet) {
        ClaimParticles.claimed(packet.parcel(), packet.stone());
    }
}
