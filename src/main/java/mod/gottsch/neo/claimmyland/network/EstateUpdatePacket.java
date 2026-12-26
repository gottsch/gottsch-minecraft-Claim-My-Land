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
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.UUID;

/**
 * One change to what a player knows. All of it happens at once, so that a client never has a zone without
 * its nation, or a parcel in two estates.
 *
 * @author Mark Gottschling on 12/23/2026
 */
public record EstateUpdatePacket(List<EstateInfo> put, List<UUID> remove) implements CustomPacketPayload {

    public static final Type<EstateUpdatePacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ClaimMyLand.MOD_ID, "estate_update"));

    public static final StreamCodec<RegistryFriendlyByteBuf, EstateUpdatePacket> STREAM_CODEC =
            StreamCodec.composite(
                    EstateInfo.STREAM_CODEC.apply(ByteBufCodecs.list()), EstateUpdatePacket::put,
                    UUIDUtil.STREAM_CODEC.apply(ByteBufCodecs.list()), EstateUpdatePacket::remove,
                    EstateUpdatePacket::new);

    @Override
    public @NotNull Type<EstateUpdatePacket> type() {
        return TYPE;
    }
}
