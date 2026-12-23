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
package mod.gottsch.neo.claimmyland.core.event;

import mod.gottsch.neo.claimmyland.ClaimMyLand;
import mod.gottsch.neo.claimmyland.core.block.FoundationStone;
import mod.gottsch.neo.claimmyland.core.block.entity.FoundationStoneBlockEntity;
import mod.gottsch.neo.claimmyland.core.command.helper.PlayerMessageHelper;
import mod.gottsch.neo.claimmyland.core.item.Deed;
import mod.gottsch.neo.claimmyland.server.Claims;
import mod.gottsch.neo.claimmyland.server.Protection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.living.LivingDestroyBlockEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.level.PistonEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

import java.util.Optional;

/**
 * @author Mark Gottschling on Sep 14, 2024
 */
@EventBusSubscriber(modid = ClaimMyLand.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public class ModEvents {

    // ------------------------------------------------------------------ the world

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onWorldLoad(LevelEvent.Load event) {
        // the claims of every dimension are kept with the Overworld, which loads first
        if (event.getLevel() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD) {
            Claims.open(level);
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        Claims.close();
    }

    // ------------------------------------------------------------------ breaking and placing

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        // whoever placed a foundation stone may always take it back
        if (level.getBlockEntity(event.getPos()) instanceof FoundationStoneBlockEntity stone
                && event.getPlayer().getUUID().equals(stone.getOwnerId())) {
            return;
        }
        if (!Protection.allows(Protection.Action.BREAK, event.getPlayer(), level, event.getPos())) {
            event.setCanceled(true);
        }
    }

    /** Also called for beds, doors and everything else that is more than one block. */
    @SubscribeEvent
    public static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        boolean isAllowed = event instanceof BlockEvent.EntityMultiPlaceEvent multi
                ? multi.getReplacedBlockSnapshots().stream().allMatch(snapshot ->
                        mayPlace(Protection.Action.MULTI_PLACE, event.getEntity(), level, snapshot))
                : mayPlace(Protection.Action.PLACE, event.getEntity(), level, event.getBlockSnapshot());
        if (!isAllowed) {
            event.setCanceled(true);
            if (event.getEntity() instanceof ServerPlayer player) {
                PlayerMessageHelper.sendFailure(player, "parcel.place_block.block_claimed");
            }
        }
    }

    private static boolean mayPlace(Protection.Action action, Entity entity, ServerLevel level, BlockSnapshot replaced) {
        BlockPos pos = replaced.getPos();
        // a deed has its own rules for where its stone may stand, and takes the last one away
        if (replaced.getState().getBlock() instanceof FoundationStone
                || level.getBlockState(pos).getBlock() instanceof FoundationStone) {
            return true;
        }
        return entity instanceof Player player ? Protection.allows(action, player, level, pos)
                : Protection.allows(action, level, pos);
    }

    @SubscribeEvent
    public static void onToolInteract(BlockEvent.BlockToolModificationEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        // dispensers have no player
        Player player = event.getPlayer();
        if (player == null ? !Protection.allows(Protection.Action.MODIFY, level, event.getPos())
                : !Protection.allows(Protection.Action.MODIFY, player, level, event.getPos())) {
            event.setCanceled(true);
        }
    }

    // ------------------------------------------------------------------ using blocks and items

    /** Never cancel this one on the client: modded blocks would no longer hear about the click. */
    @SubscribeEvent
    public static void onPlayerInteractBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        ItemStack held = event.getItemStack();
        if (Protection.allows(Protection.Action.USE_BLOCK, event.getEntity(), level, event.getPos(),
                level.getBlockState(event.getPos()), held)) {
            return;
        }
        if (held.getItem() instanceof Deed || Protection.isAllowedItem(level, event.getPos(), held)) {
            // deeds and allowed items may be used on the land, but they open no doors there
            event.setUseBlock(TriState.FALSE);
        } else {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPlayerInteractItem(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        ItemStack held = event.getItemStack();
        // food and potions only affect who consumes them
        UseAnim animation = held.getUseAnimation();
        if (animation == UseAnim.EAT || animation == UseAnim.DRINK) {
            return;
        }
        // a bucket acts where the player looks, not where they stand
        boolean isBucket = held.getItem() instanceof BucketItem;
        Optional<BlockPos> pos = isBucket
                ? findBucketTarget(level, event.getEntity(), (BucketItem) held.getItem()) : Optional.of(event.getPos());
        if (pos.isPresent() && !Protection.allows(Protection.Action.USE_ITEM, event.getEntity(), level, pos.get(),
                null, held)) {
            event.setCanceled(true);
            if (isBucket) {
                // the client has already emptied or filled it
                event.getEntity().inventoryMenu.sendAllDataToRemote();
            }
        }
    }

    /** The block that a bucket would empty into, or take its liquid from. */
    private static Optional<BlockPos> findBucketTarget(Level level, Player player, BucketItem bucket) {
        boolean isEmpty = bucket.content == Fluids.EMPTY;
        BlockHitResult hit = Item.getPlayerPOVHitResult(level, player,
                isEmpty ? ClipContext.Fluid.SOURCE_ONLY : ClipContext.Fluid.NONE);
        if (hit.getType() != HitResult.Type.BLOCK) {
            return Optional.empty();
        }
        BlockPos pos = hit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        if (isEmpty || state.getBlock() instanceof LiquidBlockContainer container
                && container.canPlaceLiquid(player, level, pos, state, bucket.content)) {
            return Optional.of(pos);
        }
        return Optional.of(pos.relative(hit.getDirection()));
    }

    @SubscribeEvent
    public static void onFarmlandTrample(BlockEvent.FarmlandTrampleEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        if (event.getEntity() instanceof Player player
                ? !Protection.allows(Protection.Action.TRAMPLE, player, level, event.getPos())
                : !Protection.allows(Protection.Action.TRAMPLE, level, event.getPos())) {
            event.setCanceled(true);
        }
    }

    // ------------------------------------------------------------------ teleporting in

    @SubscribeEvent
    public static void onChorusFruitTeleport(EntityTeleportEvent.ChorusFruit event) {
        if (event.getEntity() instanceof ServerPlayer player
                && !mayTeleport(Protection.Action.CHORUS_FRUIT, player, event)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onEnderpearlTeleport(EntityTeleportEvent.EnderPearl event) {
        if (event.getEntity() instanceof ServerPlayer player
                && !mayTeleport(Protection.Action.ENDER_PEARL, player, event)) {
            event.setCanceled(true);
            PlayerMessageHelper.sendFailure(player, "teleport.enderpearl.blocked");
        }
    }

    private static boolean mayTeleport(Protection.Action action, ServerPlayer player, EntityTeleportEvent event) {
        return Protection.allows(action, player, player.level(),
                BlockPos.containing(event.getTargetX(), event.getTargetY(), event.getTargetZ()));
    }

    // ------------------------------------------------------------------ mobs, pistons and explosions

    @SubscribeEvent
    public static void onLivingDestroyBlock(LivingDestroyBlockEvent event) {
        if (!Protection.allows(Protection.Action.MOB_BREAK, event.getEntity().level(), event.getPos())) {
            event.setCanceled(true);
        }
    }

    /** Nothing may be pushed or pulled into claimed land, out of it, or around in it from outside. */
    @SubscribeEvent
    public static void onPiston(PistonEvent.Pre event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        BlockPos piston = event.getPos();
        boolean isExtending = event.getPistonMoveType() == PistonEvent.PistonMoveType.EXTEND;
        if (!isExtending && !level.getBlockState(piston).is(Blocks.STICKY_PISTON)) {
            return;
        }
        PistonStructureResolver moved = event.getStructureHelper();
        if (moved == null || !(isExtending ? moved.resolve()
                : resolveWithoutArm(level, event.getFaceOffsetPos(), moved))) {
            return;
        }
        boolean isAllowed = !isExtending || Protection.allowsPiston(level, piston, event.getFaceOffsetPos());
        for (BlockPos pos : moved.getToPush()) {
            isAllowed = isAllowed && Protection.allowsPiston(level, piston, pos)
                    && Protection.allowsPiston(level, piston, pos.relative(moved.getPushDirection()));
        }
        for (BlockPos pos : moved.getToDestroy()) {
            isAllowed = isAllowed && Protection.allowsPiston(level, piston, pos);
        }
        if (!isAllowed) {
            event.setCanceled(true);
        }
    }

    /**
     * The arm is still there when a piston is about to pull, and counts as something in the way. The game
     * takes it out before it looks, so this does the same, without anything else noticing.
     */
    private static boolean resolveWithoutArm(ServerLevel level, BlockPos armPos, PistonStructureResolver moved) {
        BlockState arm = level.getBlockState(armPos);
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

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        event.getAffectedBlocks().removeIf(pos ->
                !Protection.allows(Protection.Action.EXPLOSION, event.getLevel(), pos));
    }
}
