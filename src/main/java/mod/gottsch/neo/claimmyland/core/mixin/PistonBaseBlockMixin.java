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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Makes a sticky piston let go of blocks that it may not pull, and retract without them. PistonEvent can only
 * stop the whole move, which would leave the piston extended.
 *
 * @author Mark Gottschling on 12/22/2026
 */
@Mixin(PistonBaseBlock.class)
public abstract class PistonBaseBlockMixin extends DirectionalBlock {

    @Shadow
    @Final
    private boolean isSticky;

    private PistonBaseBlockMixin(Properties properties) {
        super(properties);
    }

    /**
     * The game has its own block event for a piston that retracts without its block. Players' games repeat the
     * event that the server ran, so it has to be replaced: just leaving the block behind here would still
     * show it moving for them.
     */
    @Inject(method = "triggerEvent", at = @At("HEAD"), cancellable = true)
    private void claimMyLand_triggerEvent(BlockState state, Level level, BlockPos pos, int id, int param,
                                          CallbackInfoReturnable<Boolean> cir) {
        if (id == PistonBaseBlock.TRIGGER_CONTRACT && isSticky && level instanceof ServerLevel serverLevel
                && ModEvents.isPullPrevented(serverLevel, pos, state.getValue(FACING))) {
            level.blockEvent(pos, this, PistonBaseBlock.TRIGGER_DROP, param);
            cir.setReturnValue(false);
        }
    }
}
