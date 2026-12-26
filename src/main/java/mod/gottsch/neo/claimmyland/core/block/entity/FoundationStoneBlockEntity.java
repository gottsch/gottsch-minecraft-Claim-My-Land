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

import mod.gottsch.neo.claimmyland.core.claim.ClaimRequest;
import mod.gottsch.neo.claimmyland.core.claim.DeedBudget;
import mod.gottsch.neo.claimmyland.core.claim.Holding;
import mod.gottsch.neo.claimmyland.core.claim.Parcel;
import mod.gottsch.neo.claimmyland.core.claim.RectFootprint;
import mod.gottsch.neo.claimmyland.core.item.Deed;
import mod.gottsch.neo.claimmyland.core.parcel.ParcelType;
import mod.gottsch.neo.claimmyland.network.PreviewPacket.Preview;
import mod.gottsch.neo.claimmyland.server.Claims;
import mod.gottsch.neo.claimmyland.server.service.Outcome;
import mod.gottsch.neo.gottschcore.spatial.Box;
import mod.gottsch.neo.gottschcore.spatial.ICoords;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Optional;
import java.util.UUID;

/**
 * @author Mark Gottschling on Sep 14, 2024
 */
public abstract class FoundationStoneBlockEntity extends BorderStoneBlockEntity {

    private static final String DEED_ID = "deed_id";
    private static final String NATION_ESTATE_ID = "nation_estate_id";

    /** The deed that placed the stone. No other can claim with it. */
    private UUID deedId;
    /** The nation that a citizen deed was made for, or null. */
    private UUID nationEstateId;

    public FoundationStoneBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void tickServer() {
        if (getExpireTime() != 0 && getLevel().getGameTime() > getExpireTime()) {
            // the block takes its preview with it
            getLevel().setBlockAndUpdate(getBlockPos(), Blocks.AIR.defaultBlockState());
        }
    }

    // ------------------------------------------------------------------ the claim

    /** The land that the deed would claim from here. A nation takes the full height of the world. */
    public Parcel getLand() {
        Box box = getAbsoluteBox();
        boolean isNation = ParcelType.fromString(getParcelType()) == ParcelType.NATION;
        ICoords min = box.getMinCoords();
        ICoords max = box.getMaxCoords();
        int width = max.getX() - min.getX() + 1;
        int length = max.getZ() - min.getZ() + 1;
        int minY = isNation ? getLevel().getMinBuildHeight() : min.getY();
        int maxY = isNation ? getLevel().getMaxBuildHeight() - 1 : max.getY();
        // a deed that was given back has the ID of its old parcel, which may have been split off since
        UUID id = Claims.store().parcel(getParcelId()).isEmpty() ? getParcelId() : UUID.randomUUID();
        return new Parcel(id, null, Claims.dimension(getLevel()),
                new RectFootprint(min.getX(), min.getZ(), width, length), minY, maxY,
                DeedBudget.fixed(width, maxY - minY + 1, length));
    }

    public ClaimRequest toRequest(Player player, Parcel land) {
        return new ClaimRequest(player.getUUID(), Deed.toolFor(ParcelType.fromString(getParcelType())),
                nationEstateId, Claims.isOperator(player), land);
    }

    @Override
    protected Optional<Preview> getPreview(ServerPlayer viewer, boolean isNew) {
        if (getAbsoluteBox() == null || !Claims.isOpen()) {
            return Optional.empty();
        }
        ClaimRequest request = toRequest(viewer, getLand());
        Optional<Holding> reclaimed = Deed.findRelinquished(getLevel(), getBlockPos());
        Outcome outcome = reclaimed.isPresent()
                ? Claims.service().tryReclaim(reclaimed.get().estate().id(), request) : Claims.service().tryClaim(request);
        return Optional.of(new Preview(request, reclaimed.map(holding -> holding.parcel().id()).orElse(null),
                getBlockPos(), outcome.isServerOnly(), isNew));
    }

    /** The land is not claimed yet, so there is only a preview. */
    @Override
    public void showBorder() {
        showPreview();
    }

    @Override
    public void hideBorder() {
        hidePreview();
    }

    // ------------------------------------------------------------------ saving

    @Override
    public void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (deedId != null) {
            tag.putUUID(DEED_ID, deedId);
        }
        if (nationEstateId != null) {
            tag.putUUID(NATION_ESTATE_ID, nationEstateId);
        }
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains(DEED_ID)) {
            deedId = tag.getUUID(DEED_ID);
        }
        if (tag.contains(NATION_ESTATE_ID)) {
            nationEstateId = tag.getUUID(NATION_ESTATE_ID);
        }
    }

    // ------------------------------------------------------------------

    public UUID getDeedId() {
        return deedId;
    }

    public void setDeedId(UUID deedId) {
        this.deedId = deedId;
    }

    public UUID getNationEstateId() {
        return nationEstateId;
    }

    public void setNationEstateId(UUID nationEstateId) {
        this.nationEstateId = nationEstateId;
    }
}
