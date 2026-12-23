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
package mod.gottsch.neo.claimmyland.core.item;

import mod.gottsch.neo.claimmyland.core.block.BorderStone;
import mod.gottsch.neo.claimmyland.core.registry.ClientParcelRegistry;
import mod.gottsch.neo.claimmyland.server.Claims;
import mod.gottsch.neo.gottschcore.block.BlockContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * @author Mark Gottschling on Sep 20, 2024
 */
public class BorderStoneBlockItem extends BlockItem {
    public BorderStoneBlockItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public InteractionResult place(BlockPlaceContext context) {
        // a stone outside a parcel would have no border to show
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        boolean isClaimed = level.isClientSide()
                ? ClientParcelRegistry.findAt(pos.getX(), pos.getY(), pos.getZ(), Claims.dimension(level)).isPresent()
                : Claims.at(level, pos).isPresent();
        return isClaimed ? super.place(context) : InteractionResult.FAIL;
    }

    @Override
    protected boolean placeBlock(BlockPlaceContext context, BlockState state) {
        BlockPos blockPos = context.getClickedPos().relative(state.getValue(BorderStone.FACING).getOpposite());
        BlockContext blockContext = new BlockContext(context.getLevel(), blockPos);
        if (blockContext.isAir() || blockContext.isReplaceable()) {
            return context.getLevel().setBlock(context.getClickedPos(), state, 26);
        }
        return false;
    }
}
