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
import mod.gottsch.neo.claimmyland.core.claim.ClaimSettings;
import mod.gottsch.neo.claimmyland.core.claim.ClaimSettings.HeightRange;
import mod.gottsch.neo.claimmyland.core.claim.ClaimSettings.Limits;
import mod.gottsch.neo.claimmyland.core.claim.EstateType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The server's settings, as far as a client needs them. Sent before any estate, and again when one changes.
 *
 * @param excluded         the dimensions without claims
 * @param showEntryTitles  whether the server allows a title when a player walks into a parcel
 * @param breaksEverything whether nothing stops this player from breaking blocks, since they are an op or
 *                         the server does not protect blocks
 *
 * @author Mark Gottschling on 12/23/2026
 */
public record ClaimSettingsPacket(ClaimSettings settings, Set<String> excluded, boolean showEntryTitles,
                                  boolean breaksEverything) implements CustomPacketPayload {

    public static final Type<ClaimSettingsPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ClaimMyLand.MOD_ID, "claim_settings"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ClaimSettingsPacket> STREAM_CODEC =
            StreamCodec.ofMember(ClaimSettingsPacket::write, ClaimSettingsPacket::read);

    public ClaimSettingsPacket {
        excluded = Set.copyOf(excluded);
    }

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(settings.parcelBuffer());
        buf.writeVarInt(settings.nationBuffer());
        buf.writeVarInt(settings.nationReserve());
        buf.writeBoolean(settings.nationOutposts());
        buf.writeMap(settings.limits(), (out, type) -> out.writeEnum(type), (out, limits) -> {
            out.writeVarInt(limits.widestSide());
            out.writeVarInt(limits.maxParcels());
            out.writeVarLong(limits.maxArea());
        });
        buf.writeMap(settings.buildLimits(), (out, dimension) -> out.writeUtf(dimension), (out, range) -> {
            out.writeVarInt(range.minY());
            out.writeVarInt(range.maxY());
        });
        buf.writeCollection(excluded, (out, dimension) -> out.writeUtf(dimension));
        buf.writeBoolean(showEntryTitles);
        buf.writeBoolean(breaksEverything);
    }

    private static ClaimSettingsPacket read(RegistryFriendlyByteBuf buf) {
        int parcelBuffer = buf.readVarInt();
        int nationBuffer = buf.readVarInt();
        int nationReserve = buf.readVarInt();
        boolean nationOutposts = buf.readBoolean();
        Map<EstateType, Limits> limits = buf.readMap(HashMap::new, in -> in.readEnum(EstateType.class),
                in -> new Limits(in.readVarInt(), in.readVarInt(), in.readVarLong()));
        Map<String, HeightRange> buildLimits = buf.readMap(HashMap::new, in -> in.readUtf(),
                in -> new HeightRange(in.readVarInt(), in.readVarInt()));
        Set<String> excluded = buf.readCollection(HashSet::new, in -> in.readUtf());
        return new ClaimSettingsPacket(new ClaimSettings(parcelBuffer, nationBuffer, nationReserve, nationOutposts,
                limits, buildLimits), excluded, buf.readBoolean(), buf.readBoolean());
    }

    @Override
    public @NotNull Type<ClaimSettingsPacket> type() {
        return TYPE;
    }
}
