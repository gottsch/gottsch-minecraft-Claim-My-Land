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
package mod.gottsch.neo.claimmyland.core.block;

import com.mojang.serialization.MapCodec;
import mod.gottsch.neo.claimmyland.core.block.entity.CitizenPlacementBlockEntity;
import mod.gottsch.neo.claimmyland.core.item.MarkerItem;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * @author Mark Gottschling on Oct 11, 2024
 */
public class CitizenPlacementBlock extends PlacementBlock {

    private static final MapCodec<CitizenPlacementBlock> CODEC = simpleCodec(CitizenPlacementBlock::new);

    public CitizenPlacementBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected MarkerItem.Mode getMode() {
        return MarkerItem.Mode.CITIZEN;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CitizenPlacementBlockEntity(pos, state);
    }
}
