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
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Part of everything that a player is to know. The client puts the parts together, and swaps them for what it
 * knew once it has the last.
 *
 * @author Mark Gottschling on 12/23/2026
 */
public record EstateSnapshotPacket(boolean isFirst, boolean isLast, List<EstateInfo> estates)
        implements CustomPacketPayload {

    public static final Type<EstateSnapshotPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ClaimMyLand.MOD_ID, "estate_snapshot"));

    public static final StreamCodec<RegistryFriendlyByteBuf, EstateSnapshotPacket> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.BOOL, EstateSnapshotPacket::isFirst,
                    ByteBufCodecs.BOOL, EstateSnapshotPacket::isLast,
                    EstateInfo.STREAM_CODEC.apply(ByteBufCodecs.list()), EstateSnapshotPacket::estates,
                    EstateSnapshotPacket::new);

    @Override
    public @NotNull Type<EstateSnapshotPacket> type() {
        return TYPE;
    }
}
