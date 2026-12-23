/*
 * This file is part of  Claim My Land.
 * Copyright (c) 2026 Mark Gottschling (gottsch)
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
package mod.gottsch.neo.claimmyland.core.mixin;

import mod.gottsch.neo.claimmyland.core.event.ModEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps fire from burning blocks, and from spreading, in parcels that prevent it. No event covers either.
 * It is the position that burns that counts, not where the fire is.
 *
 * @author Mark Gottschling on 12/22/2026
 */
@Mixin(FireBlock.class)
public abstract class FireBlockMixin extends BaseFireBlock {

    private FireBlockMixin(Properties properties, float fireDamage) {
        super(properties, fireDamage);
    }

    /**
     * Fire burns away, or replaces, the block next to it. This is also what sets off TNT.
     */
    @Inject(method = "checkBurnOut", at = @At("HEAD"), cancellable = true)
    private void claimMyLand_checkBurnOut(Level level, BlockPos pos, int chance, RandomSource random, int age,
                                          Direction face, CallbackInfo ci) {
        BlockState state = level.getBlockState(pos);
        if (state.getFlammability(level, pos, face) <= 0
                || !ModEvents.isFireSpreadPrevented(level, pos, defaultBlockState())) {
            return;
        }
        ci.cancel();

        // fire on top of a block that can burn only goes out once that block is gone. here it never will be,
        // so give it the same chance to go out as fire on any other block.
        BlockPos firePos = pos.above();
        if (face == Direction.UP && age == FireBlock.MAX_AGE && random.nextInt(4) == 0
                && !state.isFireSource(level, pos, face)
                && level.getBlockState(firePos).is(this)) {
            level.removeBlock(firePos, false);
        }
    }

    /**
     * Fire spreads through the air to a position near something that can burn. Without odds it doesn't.
     */
    @Inject(method = "getIgniteOdds(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)I",
            at = @At("RETURN"), cancellable = true)
    private void claimMyLand_getIgniteOdds(LevelReader reader, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        if (cir.getReturnValueI() > 0 && reader instanceof Level level
                && ModEvents.isFireSpreadPrevented(level, pos, defaultBlockState())) {
            cir.setReturnValue(0);
        }
    }
}
