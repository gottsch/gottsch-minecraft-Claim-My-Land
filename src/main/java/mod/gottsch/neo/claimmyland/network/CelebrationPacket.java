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
import mod.gottsch.neo.claimmyland.core.claim.Parcel;
import mod.gottsch.neo.claimmyland.server.persist.EstateCodecs;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

/**
 * Celebrates a claim that a player has just made.
 *
 * @param stone where the stone stood that the player claimed with
 *
 * @author Mark Gottschling on 12/23/2026
 */
public record CelebrationPacket(Parcel parcel, BlockPos stone) implements CustomPacketPayload {

    public static final Type<CelebrationPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ClaimMyLand.MOD_ID, "celebration"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CelebrationPacket> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.fromCodecTrusted(EstateCodecs.PARCEL), CelebrationPacket::parcel,
            BlockPos.STREAM_CODEC, CelebrationPacket::stone,
            CelebrationPacket::new);

    @Override
    public @NotNull Type<CelebrationPacket> type() {
        return TYPE;
    }
}
