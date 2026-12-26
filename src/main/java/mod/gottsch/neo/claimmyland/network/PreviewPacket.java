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
import mod.gottsch.neo.claimmyland.core.claim.ClaimRequest;
import mod.gottsch.neo.claimmyland.server.persist.EstateCodecs;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Land that a player is about to claim. Only they see it. The client judges the land itself, so that the
 * answer changes with what lies around it.
 *
 * @param id      of the preview
 * @param preview null once it is over
 *
 * @author Mark Gottschling on 12/23/2026
 */
public record PreviewPacket(UUID id, @Nullable Preview preview) implements CustomPacketPayload {

    /**
     * @param reclaims  the relinquished parcel that the player would take over, or null
     * @param stone     where the stone stands that shows it
     * @param isRefused whether the server refuses for a reason that a client cannot know, such as a structure
     * @param isNew     whether the player has just now placed the stone
     *
     * @author Mark Gottschling on 12/23/2026
     */
    public record Preview(ClaimRequest request, @Nullable UUID reclaims, BlockPos stone, boolean isRefused,
                          boolean isNew) {
    }

    public static final Type<PreviewPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ClaimMyLand.MOD_ID, "preview"));

    public static final StreamCodec<RegistryFriendlyByteBuf, PreviewPacket> STREAM_CODEC =
            StreamCodec.ofMember(PreviewPacket::write, PreviewPacket::read);

    private static final StreamCodec<RegistryFriendlyByteBuf, ClaimRequest> REQUEST = StreamCodec.of(
            (buf, request) -> {
                buf.writeUUID(request.playerId());
                buf.writeEnum(request.tool());
                writeId(buf, request.deedNationId());
                buf.writeBoolean(request.operator());
                ByteBufCodecs.fromCodecTrusted(EstateCodecs.PARCEL).encode(buf, request.parcel());
            },
            buf -> new ClaimRequest(buf.readUUID(), buf.readEnum(ClaimRequest.Tool.class), readId(buf),
                    buf.readBoolean(), ByteBufCodecs.fromCodecTrusted(EstateCodecs.PARCEL).decode(buf)));

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeUUID(id);
        buf.writeBoolean(preview != null);
        if (preview != null) {
            REQUEST.encode(buf, preview.request());
            writeId(buf, preview.reclaims());
            buf.writeBlockPos(preview.stone());
            buf.writeBoolean(preview.isRefused());
            buf.writeBoolean(preview.isNew());
        }
    }

    private static PreviewPacket read(RegistryFriendlyByteBuf buf) {
        UUID id = buf.readUUID();
        return new PreviewPacket(id, !buf.readBoolean() ? null : new Preview(REQUEST.decode(buf), readId(buf),
                buf.readBlockPos(), buf.readBoolean(), buf.readBoolean()));
    }

    private static void writeId(RegistryFriendlyByteBuf buf, @Nullable UUID id) {
        buf.writeBoolean(id != null);
        if (id != null) {
            buf.writeUUID(id);
        }
    }

    @Nullable
    private static UUID readId(RegistryFriendlyByteBuf buf) {
        return buf.readBoolean() ? buf.readUUID() : null;
    }

    @Override
    public @NotNull Type<PreviewPacket> type() {
        return TYPE;
    }
}
