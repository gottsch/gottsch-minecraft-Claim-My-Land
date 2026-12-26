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
package mod.gottsch.neo.claimmyland.core.block.entity;

import mod.gottsch.neo.claimmyland.core.block.PlacementBlock;
import mod.gottsch.neo.claimmyland.core.item.MarkerItem;
import mod.gottsch.neo.claimmyland.network.PreviewPacket.Preview;
import mod.gottsch.neo.claimmyland.server.Claims;
import mod.gottsch.neo.gottschcore.spatial.Coords;
import mod.gottsch.neo.gottschcore.spatial.ICoords;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * One of the two corners that a marker has placed. Both know where the other one is.
 *
 * @author Mark Gottschling on 12/22/2026
 */
public abstract class PlacementBlockEntity extends BorderStoneBlockEntity {

    private static final String COORDS1 = "coords1";
    private static final String COORDS2 = "coords2";

    private ICoords coords1;
    private ICoords coords2;

    protected PlacementBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** Called for both corners once there are two. */
    public void link(ICoords first, ICoords second, UUID ownerId, UUID previewId) {
        coords1 = first;
        coords2 = second;
        setOwnerId(ownerId);
        setParcelId(previewId);
        setChanged();
    }

    /** The corners that are linked, or an empty list while there is only one. */
    public List<BlockPos> getCorners() {
        return coords1 == null || coords2 == null ? List.of() : List.of(coords1.toPos(), coords2.toPos());
    }

    @Override
    protected Optional<Preview> getPreview(ServerPlayer viewer, boolean isNew) {
        List<BlockPos> corners = getCorners();
        return corners.isEmpty() || !Claims.isOpen() || !(getBlockState().getBlock() instanceof PlacementBlock block)
                ? Optional.empty() : Optional.of(MarkerItem.preview(viewer, block.getMode(), getParcelId(),
                        corners.get(0), corners.get(1), getBlockPos(), isNew));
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

    @Override
    public void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (coords1 != null) {
            tag.put(COORDS1, coords1.save(new CompoundTag()));
        }
        if (coords2 != null) {
            tag.put(COORDS2, coords2.save(new CompoundTag()));
        }
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains(COORDS1)) {
            coords1 = Coords.EMPTY.load(tag.getCompound(COORDS1));
        }
        if (tag.contains(COORDS2)) {
            coords2 = Coords.EMPTY.load(tag.getCompound(COORDS2));
        }
    }
}
