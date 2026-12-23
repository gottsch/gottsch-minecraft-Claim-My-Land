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

package mod.gottsch.neo.claimmyland.core.network;

import mod.gottsch.neo.claimmyland.ClaimMyLand;
import mod.gottsch.neo.claimmyland.client.hud.ParcelEntryTitleRenderer;
import mod.gottsch.neo.claimmyland.core.cache.ClientParcelCache;
import mod.gottsch.neo.claimmyland.core.claim.Bounds;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.Holding;
import mod.gottsch.neo.claimmyland.core.claim.Parcel;
import mod.gottsch.neo.claimmyland.core.integration.journeymap.ParcelPolygonOverlayFactory;
import mod.gottsch.neo.claimmyland.core.parcel.ClientParcel;
import mod.gottsch.neo.claimmyland.core.parcel.ParcelType;
import mod.gottsch.neo.claimmyland.core.registry.ClientParcelRegistry;
import net.minecraft.Util;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Objects;
import java.util.UUID;
import javax.annotation.Nullable;

/**
 * Server → Client packet. Tells the client the parcel the player is currently
 * inside so the client can perform instant protection checks without a round-trip.
 *
 * <p>Carries only the fields the client needs:</p>
 * <ul>
 *   <li>parcelId — UUID, nullable (null = wilderness)</li>
 *   <li>estateId — UUID, nullable</li>
 *   <li>parcelName — String</li>
 *   <li>estateName — String</li>
 *   <li>ownerName — String (display name, for HUD)</li>
 *   <li>parcelType — ParcelType enum</li>
 *   <li>relinquished — boolean (Citizen parcels only)</li>   <!-- new -->
 *   <li>minX/Y/Z, maxX/Y/Z — int (absolute world coords)</li>
 *   <li>dimension — String</li>
 * </ul>
 *
 * <p>Approximate wire size: ~120-150 bytes per packet.</p>
 *
 * @author by Mark Gottschling on 3/3/2026
 */
public class CacheSyncPacket implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<CacheSyncPacket> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(ClaimMyLand.MOD_ID, "cache_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CacheSyncPacket> STREAM_CODEC =
            StreamCodec.of(CacheSyncPacket::encode, CacheSyncPacket::decode);

    private static final String WILDERNESS = "";

    @Nullable private final UUID parcelId;
    @Nullable private final UUID estateId;
    private final String parcelName;
    private final String estateName;
    private final String nationName;
    private final String ownerName;
    private final UUID ownerId;
    private final ParcelType parcelType;
    private final boolean relinquished;
    private final int minX, minY, minZ;
    private final int maxX, maxY, maxZ;
    private final String dimension;
    private final int borderStoneY;

    // -------------------------------------------------------------------------
    // Constructors
    // -------------------------------------------------------------------------

    /** The player stands on land that nobody has claimed. */
    public static CacheSyncPacket wilderness() {
        return new CacheSyncPacket(null, null, WILDERNESS, WILDERNESS, WILDERNESS, WILDERNESS, null,
                ParcelType.NONE, false, 0, 0, 0, 0, 0, 0, WILDERNESS, 0);
    }

    /** The player stands in this parcel. */
    public static CacheSyncPacket of(Holding holding, @Nullable String nationName, String ownerName) {
        Estate estate = holding.estate();
        Parcel parcel = holding.parcel();
        Bounds bounds = parcel.footprint().bounds();
        return new CacheSyncPacket(
                parcel.id(), estate.id(), Objects.requireNonNullElse(parcel.name(), WILDERNESS), estate.name(),
                Objects.requireNonNullElse(nationName, WILDERNESS), ownerName,
                Objects.requireNonNullElse(estate.ownerId(), Util.NIL_UUID),
                ParcelType.of(estate.type()), estate.relinquished(),
                bounds.minX(), parcel.minY(), bounds.minZ(), bounds.maxX(), parcel.maxY(), bounds.maxZ(),
                parcel.dimension(), parcel.minY());
    }

    /**
     * Network decode constructor.
     */
    private CacheSyncPacket(
            @Nullable UUID parcelId, @Nullable UUID estateId,
            String parcelName, String estateName,
            String nationName, String ownerName,
            UUID ownerId, ParcelType parcelType, boolean relinquished,
            int minX, int minY, int minZ,
            int maxX, int maxY, int maxZ,
            String dimension, int borderStoneY) {
        this.parcelId     = parcelId;
        this.estateId     = estateId;
        this.parcelName   = parcelName;
        this.estateName   = estateName;
        this.nationName   = nationName;
        this.ownerName    = ownerName;
        this.ownerId      = ownerId;
        this.parcelType   = parcelType;
        this.relinquished = relinquished;
        this.minX = minX; this.minY = minY; this.minZ = minZ;
        this.maxX = maxX; this.maxY = maxY; this.maxZ = maxZ;
        this.dimension    = dimension;
        this.borderStoneY = borderStoneY;
    }

    // -------------------------------------------------------------------------
    // encode / decode
    // -------------------------------------------------------------------------

    private static void encode(RegistryFriendlyByteBuf buf, CacheSyncPacket packet) {
        boolean hasParcel = packet.parcelId != null;
        buf.writeBoolean(hasParcel);

        if (hasParcel) {
            buf.writeUUID(packet.parcelId);
            buf.writeUUID(packet.estateId);
            buf.writeUtf(packet.parcelName);
            buf.writeUtf(packet.estateName);
            buf.writeUtf(packet.nationName != null ? packet.nationName : "");
            buf.writeUtf(packet.ownerName);
            buf.writeUUID(packet.ownerId);
            buf.writeUtf(packet.parcelType.getSerializedName());
            buf.writeBoolean(packet.relinquished);
            buf.writeInt(packet.minX); buf.writeInt(packet.minY); buf.writeInt(packet.minZ);
            buf.writeInt(packet.maxX); buf.writeInt(packet.maxY); buf.writeInt(packet.maxZ);
            buf.writeUtf(packet.dimension);
            buf.writeInt(packet.borderStoneY);
        }
    }

    private static CacheSyncPacket decode(RegistryFriendlyByteBuf buf) {
        boolean hasParcel = buf.readBoolean();

        if (!hasParcel) {
            return wilderness();
        }

        UUID parcelId     = buf.readUUID();
        UUID estateId     = buf.readUUID();
        String parcelName = buf.readUtf();
        String estateName = buf.readUtf();
        String nationName = buf.readUtf();
        if (nationName.isEmpty()) nationName = null;
        String ownerName  = buf.readUtf();
        UUID ownerId      = buf.readUUID();
        ParcelType type   = ParcelType.fromString(buf.readUtf());
        boolean relinquished = buf.readBoolean();
        int minX = buf.readInt(), minY = buf.readInt(), minZ = buf.readInt();
        int maxX = buf.readInt(), maxY = buf.readInt(), maxZ = buf.readInt();
        String dimension  = buf.readUtf();
        int borderStoneY  = buf.readInt();

        return new CacheSyncPacket(
                parcelId, estateId,
                parcelName, estateName,
                nationName, ownerName,
                ownerId, type, relinquished,
                minX, minY, minZ,
                maxX, maxY, maxZ,
                dimension, borderStoneY
        );
    }

    // -------------------------------------------------------------------------
    // Handle
    // -------------------------------------------------------------------------

    public static void handle(CacheSyncPacket packet, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (packet.parcelId == null) {
                ClientParcelCache.setWilderness();
                ParcelEntryTitleRenderer.onParcelChanged(null);
            } else {
                ClientParcelCache.update(
                        packet.parcelId,
                        packet.estateId,
                        packet.parcelName,
                        packet.estateName,
                        packet.nationName,
                        packet.ownerName,
                        packet.ownerId,
                        packet.parcelType,
                        packet.minX, packet.minY, packet.minZ,
                        packet.maxX, packet.maxY, packet.maxZ,
                        packet.dimension,
                        packet.relinquished
                );

                ClientParcel existing = ClientParcelRegistry.findById(packet.parcelId).orElse(null);

                if (existing != null && existing.isPreview()) {
                     return;
                }

                boolean borderVisible = existing != null && existing.isBorderVisible();
                int conflictState     = existing != null ? existing.conflictState() : 0;
                int borderStoneY      = existing != null && existing.borderStoneY() != 0
                        ? existing.borderStoneY()
                        : packet.borderStoneY;
                UUID placingPlayer    = existing != null ? existing.placingPlayer() : null;
                String nationName     = packet.nationName != null
                        ? packet.nationName
                        : (existing != null ? existing.nationName() : null);

                ClientParcel clientParcel = new ClientParcel(
                        packet.parcelId,
                        packet.estateId,
                        packet.parcelName,
                        packet.estateName,
                        nationName,
                        packet.ownerName,
                        packet.ownerId,
                        packet.parcelType,
                        packet.relinquished,
                        packet.minX, packet.minY, packet.minZ,
                        packet.maxX, packet.maxY, packet.maxZ,
                        packet.dimension,
                        borderVisible, conflictState, borderStoneY,
                        false, placingPlayer
                );
//                ClaimMyLand.LOGGER.debug("CacheSyncPacket.handle: parcelId={}, borderVisible={} (from existing={})",
//                        packet.parcelId, borderVisible, existing != null);
                ClientParcelRegistry.register(clientParcel);

                if (ModList.get().isLoaded("journeymap")) {
                    ParcelPolygonOverlayFactory.notifyParcelAdded(clientParcel);
                }

                ParcelEntryTitleRenderer.onParcelChanged(clientParcel);
            }
        });
    }

    // -------------------------------------------------------------------------
    // CustomPacketPayload
    // -------------------------------------------------------------------------

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    // -------------------------------------------------------------------------
    // Accessors
    // -------------------------------------------------------------------------

    @Nullable public UUID getParcelId()   { return parcelId; }
    @Nullable public UUID getEstateId()   { return estateId; }
    public String getParcelName()         { return parcelName; }
    public String getEstateName()         { return estateName; }
    public String getNationName()         { return nationName; }
    public String getOwnerName()          { return ownerName; }
    public ParcelType getParcelType()     { return parcelType; }
    public int getMinX()                  { return minX; }
    public int getMinY()                  { return minY; }
    public int getMinZ()                  { return minZ; }
    public int getMaxX()                  { return maxX; }
    public int getMaxY()                  { return maxY; }
    public int getMaxZ()                  { return maxZ; }
    public String getDimension()          { return dimension; }
    public boolean isWilderness()         { return parcelId == null; }
}