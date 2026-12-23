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
package mod.gottsch.neo.claimmyland.core.block.entity;

import mod.gottsch.neo.claimmyland.core.config.Config;
import mod.gottsch.neo.claimmyland.server.ClaimSync;
import mod.gottsch.neo.claimmyland.server.Claims;
import mod.gottsch.neo.gottschcore.spatial.Box;
import mod.gottsch.neo.gottschcore.spatial.Coords;
import mod.gottsch.neo.gottschcore.spatial.ICoords;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * @author Mark Gottschling on Sep 18, 2024
 */
public class BorderStoneBlockEntity extends BlockEntity {
    private static final String PARCEL_ID = "parcel_id";
    private static final String OWNER_ID = "owner_id";
    private static final String PLACING_PLAYER_ID = "placing_player_id";
    private static final String PARCEL_TYPE = "parcel_type";
    private static final String COORDS = "coords";
    private static final String EXPIRE_TIME = "expire_time";
    private static final String SIZE = "size";

    /** The parcel whose border is shown. Nothing with this ID is claimed while it is only a preview. */
    private UUID parcelId;
    private UUID ownerId;
    /** Whoever placed the stone sees the border too. */
    private UUID placingPlayerId;
    private String parcelType;
    private ICoords coords;
    /** Relative to the coords. */
    private Box relativeBox;
    private long expireTime;

    public BorderStoneBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.BORDER_STONE_ENTITY_TYPE.get(), pos, state);
    }

    public BorderStoneBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public void tickServer() {
    }

    // ------------------------------------------------------------------ the border

    /** The land around the stone, or null if it has none. */
    public Box getAbsoluteBox() {
        if (relativeBox == null || coords == null) {
            return null;
        }
        ICoords min = relativeBox.getMinCoords();
        ICoords max = relativeBox.getMaxCoords();
        int width = max.getX() - min.getX() + 1;
        int length = max.getZ() - min.getZ() + 1;
        boolean isCentered = Config.SERVER.general.foundationStoneCentered.get();
        int x = coords.getX() + (isCentered ? -(width / 2) : min.getX());
        int z = coords.getZ() + (isCentered ? -(length / 2) : min.getZ());
        return new Box(Coords.of(x, coords.getY() + min.getY(), z),
                Coords.of(x + width - 1, coords.getY() + max.getY(), z + length - 1));
    }

    /** Shows the border to everyone near the stone, or the preview to whoever placed it. */
    public void showBorder() {
        if (level instanceof ServerLevel serverLevel && parcelId != null && Claims.isOpen()) {
            Claims.store().parcel(parcelId).ifPresentOrElse(
                    holding -> ClaimSync.showBorder(serverLevel, this, holding), () -> showPreview(serverLevel));
        }
    }

    /** Only the stones of deeds have something to preview. */
    protected void showPreview(ServerLevel level) {
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel serverLevel && parcelId != null && !isRemoved() && Claims.isOpen()) {
            Claims.store().parcel(parcelId).ifPresentOrElse(
                    holding -> ClaimSync.restoreBorder(serverLevel, this, holding), () -> showPreview(serverLevel));
        }
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (parcelId != null) {
            tag.putUUID(PARCEL_ID, parcelId);
        }
        if (ownerId != null) {
            tag.putUUID(OWNER_ID, ownerId);
        }
        if (placingPlayerId != null) {
            tag.putUUID(PLACING_PLAYER_ID, placingPlayerId);
        }
        if (StringUtils.isNotBlank(parcelType)) {
            tag.putString(PARCEL_TYPE, parcelType);
        }
        if (coords != null) {
            tag.put(COORDS, coords.save(new CompoundTag()));
        }
        if (relativeBox != null) {
            CompoundTag sizeTag = new CompoundTag();
            relativeBox.save(sizeTag);
            tag.put(SIZE, sizeTag);
        }
        tag.putLong(EXPIRE_TIME, expireTime);
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains(PARCEL_ID)) {
            parcelId = tag.getUUID(PARCEL_ID);
        }
        if (tag.contains(OWNER_ID)) {
            ownerId = tag.getUUID(OWNER_ID);
        }
        if (tag.contains(PLACING_PLAYER_ID)) {
            placingPlayerId = tag.getUUID(PLACING_PLAYER_ID);
        }
        if (tag.contains(PARCEL_TYPE)) {
            parcelType = tag.getString(PARCEL_TYPE);
        }
        if (tag.contains(COORDS)) {
            coords = Coords.EMPTY.load(tag.getCompound(COORDS));
        }
        if (tag.contains(SIZE)) {
            relativeBox = Box.load(tag.getCompound(SIZE));
        }
        if (tag.contains(EXPIRE_TIME)) {
            expireTime = tag.getLong(EXPIRE_TIME);
        }
    }

    // ------------------------------------------------------------------ the client's copy

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        if (tag != null) {
            loadAdditional(tag, registries);
        }
    }

    @Nullable
    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket pkt, HolderLookup.Provider registries) {
        handleUpdateTag(pkt.getTag(), registries);
    }

    // ------------------------------------------------------------------

    public UUID getParcelId() {
        return parcelId;
    }

    public void setParcelId(UUID parcelId) {
        this.parcelId = parcelId;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public void setOwnerId(UUID ownerId) {
        this.ownerId = ownerId;
    }

    public UUID getPlacingPlayerId() {
        return placingPlayerId;
    }

    public void setPlacingPlayerId(UUID placingPlayerId) {
        this.placingPlayerId = placingPlayerId;
    }

    public String getParcelType() {
        return parcelType;
    }

    public void setParcelType(String parcelType) {
        this.parcelType = parcelType;
    }

    public ICoords getCoords() {
        return coords;
    }

    public void setCoords(ICoords coords) {
        this.coords = coords;
    }

    public Box getRelativeBox() {
        return relativeBox;
    }

    public void setRelativeBox(Box relativeBox) {
        this.relativeBox = relativeBox;
    }

    public long getExpireTime() {
        return expireTime;
    }

    public void setExpireTime(long expireTime) {
        this.expireTime = expireTime;
    }
}
