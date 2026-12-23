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
package mod.gottsch.neo.claimmyland.server;

import mod.gottsch.neo.claimmyland.core.claim.Bounds;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.Holding;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

/**
 * Whether a piston may do what it is about to do. Nothing may be pushed or pulled into claimed land, out
 * of it, or around in it from outside.
 *
 * @author Mark Gottschling on 12/23/2026
 */
public final class Pistons {

    /** How far from itself a piston can move a block: 12 blocks in a row, and their new place. */
    private static final int REACH = PistonStructureResolver.MAX_PUSH_DEPTH + 2;

    private Pistons() {
    }

    public static boolean mayExtend(ServerLevel level, BlockPos piston, Direction facing) {
        return mayMove(level, piston, facing, true);
    }

    /** Whether a sticky piston may take what is in front of it along. If not, it has to let go. */
    public static boolean mayPull(ServerLevel level, BlockPos piston, Direction facing) {
        return mayMove(level, piston, facing, false);
    }

    private static boolean mayMove(ServerLevel level, BlockPos piston, Direction facing, boolean isExtending) {
        // most pistons are nowhere near a claim, and finding out what they move takes far longer than this
        if (!Protection.Action.PISTON.isProtectedAgainst() || Claims.isExcluded(Claims.dimension(level))
                || Claims.store().near(Claims.dimension(level),
                        new Bounds(piston.getX() - REACH, piston.getZ() - REACH, piston.getX() + REACH,
                                piston.getZ() + REACH),
                        piston.getY() - REACH, piston.getY() + REACH).isEmpty()) {
            return true;
        }
        PistonStructureResolver moved = new PistonStructureResolver(level, piston, facing, isExtending);
        BlockPos arm = piston.relative(facing);
        if (!(isExtending ? moved.resolve() : resolveWithoutArm(level, arm, moved))) {
            return true; // nothing will move
        }
        Set<BlockPos> affected = new HashSet<>(moved.getToDestroy());
        for (BlockPos pos : moved.getToPush()) {
            affected.add(pos);
            affected.add(pos.relative(moved.getPushDirection()));
        }
        if (isExtending) {
            affected.add(arm);
        }
        return affected.stream().allMatch(pos -> mayChange(level, piston, pos));
    }

    /** A piston may move blocks within its estate, and between estates of one owner. */
    private static boolean mayChange(ServerLevel level, BlockPos piston, BlockPos moved) {
        Optional<Estate> target = Protection.at(level, moved).map(Holding::estate);
        return target.isEmpty() || Protection.at(level, piston).map(Holding::estate)
                .filter(own -> own.id().equals(target.get().id())
                        || own.ownerId() != null && own.ownerId().equals(target.get().ownerId()))
                .isPresent();
    }

    /**
     * The arm is still there when a piston is about to pull, and counts as something in the way. The game
     * takes it out before it looks, so this does the same, without anything else noticing.
     */
    private static boolean resolveWithoutArm(ServerLevel level, BlockPos armPos, PistonStructureResolver moved) {
        BlockState arm = level.getBlockState(armPos);
        // the arm of a piston that is still moving is a MOVING_PISTON
        if (!arm.is(Blocks.PISTON_HEAD) && !arm.is(Blocks.MOVING_PISTON)) {
            return moved.resolve();
        }
        LevelChunkSection section = level.getChunk(armPos).getSection(level.getSectionIndex(armPos.getY()));
        int x = armPos.getX() & 15;
        int y = armPos.getY() & 15;
        int z = armPos.getZ() & 15;
        section.setBlockState(x, y, z, Blocks.AIR.defaultBlockState(), false);
        try {
            return moved.resolve();
        } finally {
            section.setBlockState(x, y, z, arm, false);
        }
    }
}
