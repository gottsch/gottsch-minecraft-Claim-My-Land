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
import mod.gottsch.neo.claimmyland.server.Pistons;
import mod.gottsch.neo.claimmyland.server.Protection;
import mod.gottsch.neo.claimmyland.server.VisitorAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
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

import java.util.List;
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

    /** Last of all, when nothing has stopped it. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void afterBlockBreak(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof ServerLevel level) {
            VisitorAccess.blockBroken(level, event.getPos(), event.getState());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void afterBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        List<BlockSnapshot> replaced = event instanceof BlockEvent.EntityMultiPlaceEvent multi
                ? multi.getReplacedBlockSnapshots() : List.of(event.getBlockSnapshot());
        // anything that an item changes is reported as placed, such as a door that is waxed
        replaced.stream().filter(snapshot -> snapshot.getState().canBeReplaced())
                .forEach(snapshot -> VisitorAccess.blockPlaced(level, snapshot.getPos()));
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
        if (held.getItem() instanceof Deed || Protection.isAllowedItem(event.getEntity(), level, event.getPos(), held)) {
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
        // buckets and boats act where the player looks, not where they stand
        boolean isBucket = held.getItem() instanceof BucketItem;
        Optional<BlockPos> pos = isBucket
                ? findBucketTarget(level, event.getEntity(), (BucketItem) held.getItem())
                : held.getItem() instanceof BoatItem ? findBoatTarget(level, event.getEntity())
                : Optional.of(event.getPos());
        if (pos.isPresent() && !Protection.allows(Protection.Action.USE_ITEM, event.getEntity(), level, pos.get(),
                null, held)) {
            event.setCanceled(true);
            if (isBucket) {
                // the client has already emptied or filled it
                event.getEntity().inventoryMenu.sendAllDataToRemote();
            }
        }
    }

    /** The water or the block that a boat would be put on. */
    private static Optional<BlockPos> findBoatTarget(Level level, Player player) {
        BlockHitResult hit = Item.getPlayerPOVHitResult(level, player, ClipContext.Fluid.ANY);
        return hit.getType() == HitResult.Type.BLOCK ? Optional.of(BlockPos.containing(hit.getLocation()))
                : Optional.empty();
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

    /**
     * Only for a piston that extends. Stopping one that retracts would leave it stuck, so it lets go of what
     * it may not pull instead. PistonBaseBlockMixin sees to that.
     */
    @SubscribeEvent
    public static void onPiston(PistonEvent.Pre event) {
        if (event.getPistonMoveType() == PistonEvent.PistonMoveType.EXTEND
                && event.getLevel() instanceof ServerLevel level
                && !Pistons.mayExtend(level, event.getPos(), event.getDirection())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        event.getAffectedBlocks().removeIf(pos ->
                !Protection.allows(Protection.Action.EXPLOSION, event.getLevel(), pos));
    }
}
