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
import mod.gottsch.neo.claimmyland.core.block.entity.BorderStoneBlockEntity;
import mod.gottsch.neo.claimmyland.core.block.entity.FoundationStoneBlockEntity;
import mod.gottsch.neo.claimmyland.core.command.helper.CommandHelper;
import mod.gottsch.neo.claimmyland.core.command.helper.PlayerMessageHelper;
import mod.gottsch.neo.claimmyland.core.config.Config;
import mod.gottsch.neo.claimmyland.core.estate.Estate;
import mod.gottsch.neo.claimmyland.core.network.CMLNetwork;
import mod.gottsch.neo.claimmyland.core.parcel.Parcel;
import mod.gottsch.neo.claimmyland.core.persistence.PersistedData;
import mod.gottsch.neo.claimmyland.core.registry.ActiveBorderStoneRegistry;
import mod.gottsch.neo.claimmyland.core.registry.EstateRegistry;
import mod.gottsch.neo.claimmyland.core.registry.ParcelChunkIndex;
import mod.gottsch.neo.claimmyland.core.registry.ParcelRegistry;
import mod.gottsch.neo.gottschcore.spatial.Coords;
import mod.gottsch.neo.gottschcore.spatial.ICoords;
import mod.gottsch.neo.gottschcore.world.WorldInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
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
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.living.LivingDestroyBlockEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.*;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * @author Mark Gottschling on Sep 14, 2024
 */
@EventBusSubscriber(modid = ClaimMyLand.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public class ModEvents {

    private static final int RESYNC_INTERVAL = 6000; // 5 minutes @ 20 ticks/sec
    // the furthest block that a piston can move, plus one for where it goes and one for the arm
    private static final int PISTON_REACH = PistonStructureResolver.MAX_PUSH_DEPTH + 2;
    private static final Map<ResourceKey<Level>, Integer> resyncTickCounters = new ConcurrentHashMap<>();

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onWorldLoad(LevelEvent.Load event) {
        if (!event.getLevel().isClientSide()) {
            Level world = (Level) event.getLevel();
//            ClaimMyLand.LOGGER.debug("In world load event for dimension {}", WorldInfo.getDimension(world).toString());
            if (WorldInfo.isSurfaceWorld(world)) {
//                ClaimMyLand.LOGGER.debug("loading Claim My Land data...");
                ParcelRegistry.clear();
                PersistedData.get(world);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(final PlayerEvent.PlayerLoggedOutEvent event) {
        ParcelRegistry.REGION_CACHE.invalidatePlayer(event.getEntity().getUUID());
    }

    //    @SubscribeEvent
//    public static void onPlayerLogin(final PlayerEvent.PlayerLoggedInEvent event) {
//        if (!(event.getEntity() instanceof ServerPlayer player)) return;
//        ParcelRegistry.REGION_CACHE.invalidatePlayer(player.getUUID()); // ← ADD: force tick handler to BST on first tick
//        // Bulk sync all parcels to the joining player so their ClientParcelRegistry
//        // is populated immediately. CacheSyncPackets will keep it updated from there.
//        CMLNetwork.syncAllParcelsToPlayer(player);
//    }
    @SubscribeEvent
    public static void onPlayerLogin(final PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ParcelRegistry.REGION_CACHE.invalidatePlayer(player.getUUID());

        // delay by 1 tick to allow border stone onLoad() to fire first
        player.getServer().tell(new TickTask(
                player.getServer().getTickCount() + 1,
                () -> CMLNetwork.syncAllParcelsToPlayer(player)
        ));

        // Auto-whitelist: add the logging-in player to every estate that has autoWhitelist enabled
        applyAutoWhitelist(player);
    }

    private static void applyAutoWhitelist(ServerPlayer player) {
        UUID playerUuid = player.getUUID();
        boolean changed = false;
        for (Estate estate : EstateRegistry.getAll()) {
            if (estate.isAutoWhitelist() && !estate.getOwnerId().equals(playerUuid) && !estate.getPlayerWhitelist().contains(playerUuid)) {
                estate.getPlayerWhitelist().add(playerUuid);
                changed = true;
            }
        }
        if (changed) {
            CommandHelper.save(player.getServer().overworld());
        }
    }

    @SubscribeEvent
    public static void onPlayerChangeDimension(final PlayerEvent.PlayerChangedDimensionEvent event) {
        ParcelRegistry.REGION_CACHE.invalidatePlayer(event.getEntity().getUUID());
    }

    /**
     * Tracks which parcel each player is currently inside and sends a
     * CacheSyncPacket to their client whenever that changes.
     *
     * This is what drives ClientParcelCache during normal movement —
     * without it the HUD has no data. Protection checks also call
     * resolveParcelCached(), but only when the player actually interacts
     * with a block. This tick handler ensures the cache stays current
     * even when the player is just standing or walking.
     *
     * Performance notes:
     *   - END phase only  → fires once per tick, not twice
     *   - Chunk pre-filter → O(1) HashMap lookup before touching the BST
     *   - isCached() guard → wilderness packet sent only on transition,
     *     not every tick when the player is already in open land
     *   - resolveParcelCached() cache hit → bounds check only, no BST,
     *     no packet; packet only sent on boundary crossing (cache miss)
     *
     * @author by Mark Gottschling on Mar 06, 2026
     */
    @SubscribeEvent
    public static void onPlayerTick(final PlayerTickEvent.Post event) {
        // Once per tick (END phase), server side only
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.level().isClientSide()) return;

        BlockPos pos = player.blockPosition();

        // Dimension guard — unprotected dimension, clear client cache on transition
        if (!isInProtectedDimension(player.level())) {
            if (ParcelRegistry.REGION_CACHE.isCached(player.getUUID())) {
                ParcelRegistry.REGION_CACHE.invalidatePlayer(player.getUUID());
                CMLNetwork.syncWildernessToPlayer(player);
            }
            return;
        }

        String dimension = getDimensionString(player.level());

        // Chunk pre-filter — if this chunk has no parcels, handle wilderness
        // transition without touching the BST at all
        if (!ParcelChunkIndex.isChunkClaimed(pos.getX(), pos.getZ(), dimension)) {
            if (ParcelRegistry.REGION_CACHE.isCached(player.getUUID())) {
                ParcelRegistry.REGION_CACHE.invalidatePlayer(player.getUUID());
                CMLNetwork.syncWildernessToPlayer(player);
            }
            return;
        }

        // resolveParcelCached() does everything from here:
        //   cache hit  → bounds check only, no BST, no packet (client already knows)
        //   cache miss → BST query, updates server cache, sends CacheSyncPacket
        //   no parcel  → invalidates server cache, sends wilderness packet
//        ParcelRegistry.resolveParcelCached(player, Coords.of(pos), dimension);
        ParcelRegistry.syncParcelToClient(player, Coords.of(pos), dimension);
    }

    @SubscribeEvent
    public static void onChunkWatch(ChunkWatchEvent.Watch event) {
        ChunkPos chunk = event.getPos();
        ServerPlayer player = event.getPlayer();
        Set<BorderStoneBlockEntity> stones = ActiveBorderStoneRegistry.getInChunk(chunk);
        if (stones.isEmpty()) return;

        for (BorderStoneBlockEntity stone : stones) {
            if (stone.getParcelId() == null || stone.getLevel() == null) continue;
            if (!(stone.getLevel() instanceof ServerLevel serverLevel)) continue;

//            ParcelRegistry.findByParcelId(stone.getParcelId()).ifPresent(parcel -> {
//                // Send the full parcel data first so the client has it registered
//                CMLNetwork.syncParcelToPlayer(serverLevel, player, parcel);
//
//                // Then send border visibility as a second SyncParcelPacket with
//                // isBorderVisible=true and fresh server-computed conflictState
//                String dimension = serverLevel.dimension().location().toString();
//                int conflictState = ParcelRegistry.resolveConflictState(
//                        stone.getAbsoluteBox(), parcel.getEstate().getOwnerId(),
//                        parcel.getId(), parcel.getType(), dimension);
//
//                CMLNetwork.syncBorderVisibilityToPlayer(
//                        player, parcel.getId(), conflictState, stone.getBlockPos().getY());
//            });

            ParcelRegistry.findByParcelId(stone.getParcelId()).ifPresent(parcel -> {
                CMLNetwork.syncParcelToPlayer(serverLevel, player, parcel);
                CMLNetwork.syncBorderVisibilityToPlayer(
                        player, parcel.getId(), 0, stone.getBlockPos().getY());
            });
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        event.getServer().getAllLevels().forEach(level -> {
            if (level.players().isEmpty()) return;
            int count = resyncTickCounters.merge(level.dimension(), 1, Integer::sum);
            if (count >= RESYNC_INTERVAL) {
                resyncTickCounters.put(level.dimension(), 0);
                CMLNetwork.periodicResync(level);
            }
        });
    }

    @SubscribeEvent
    public static void onBlockBreak(final BlockEvent.BreakEvent event) {
        if (event.getLevel().isClientSide()) {
            return;
        }

        // chunk pre-filter
        BlockPos pos = event.getPos();
        String dimension = getDimensionString(event.getLevel());
        if (!ParcelChunkIndex.isChunkClaimed(pos.getX(), pos.getZ(), dimension)) {
            return; // O(1) — this chunk has no parcels, skip BST entirely
        }

        // execute if event is enabled
        if (!Config.SERVER.protection.enableBlockBreakEvent.get() || hasOpsPermission(event.getPlayer())) {
            return;
        }

        // check dimension
        if (!isInProtectedDimension(event.getLevel())) {
            return;
        }

        // allow a player to break their own Foundation Stone preview,
        // even inside another player's parcel ex. citizen inside zone/nation
        if (event.getLevel().getBlockEntity(event.getPos()) instanceof FoundationStoneBlockEntity fsbe) {
            if (fsbe.getOwnerId() != null && fsbe.getOwnerId().equals(event.getPlayer().getUUID())) {
                return;
            }
        }
        // prevent protected blocks from breaking
        if (!ParcelRegistry.hasAccess(
                (ServerPlayer) event.getPlayer(),
                Coords.of(event.getPos()),
                getDimensionString(event.getLevel()))) {

            event.setCanceled(true);
//            if (ClaimMyLand.LOGGER.isDebugEnabled()) {
//                ClaimMyLand.LOGGER.debug("denied block break -> {} @ {}", event.getPlayer().getDisplayName().getString(), Coords.of(event.getPos()).toShortString());
//            }
//            if (!event.getLevel().isClientSide()) {
//                sendProtectedMessage(event.getLevel(), event.getPlayer());
//            }
        }
    }

    @SubscribeEvent
    public static void onBlockPlace(final BlockEvent.EntityPlaceEvent event) {

        if (event.getLevel().isClientSide()) {
            return;
        }

        // chunk pre-filter
        BlockPos pos = event.getPos();
        String dimension = getDimensionString(event.getLevel());
        if (!ParcelChunkIndex.isChunkClaimed(pos.getX(), pos.getZ(), dimension)) {
            return; // O(1) — this chunk has no parcels, skip BST entirely
        }

        if (!Config.SERVER.protection.enableEntityPlaceEvent.get()
                || (event.getEntity() instanceof Player && hasOpsPermission((Player) event.getEntity()))) {
            return;
        }

        // check dimension
        if (!isInProtectedDimension(event.getLevel())) {
            return;
        }

        // prevent protected blocks from placing
        if (event.getEntity() instanceof Player player) {
            if (!ParcelRegistry.hasAccess(
                    (ServerPlayer) event.getEntity(),
                    Coords.of(event.getPos()),
                    getDimensionString(event.getLevel()),
                    ((Player) event.getEntity()).getItemInHand(InteractionHand.MAIN_HAND))) {

                event.setCanceled(true);
                /// //
//                if (ClaimMyLand.LOGGER.isDebugEnabled()) {
//                    ClaimMyLand.LOGGER.debug("denied block place -> {} @ {}", event.getEntity().getDisplayName().getString(), Coords.of(event.getPos()).toShortString());
//                }
//                if (!event.getLevel().isClientSide()) {
//                    sendProtectedMessage(event.getLevel(), (Player) event.getEntity());
//                }
                /// //
                PlayerMessageHelper.sendFailure(player, "parcel.place_block.block_claimed");

            }
        } else {
            // non-player entity placement (includes natural fire spread)
            if (ParcelRegistry.isFireSpreadPrevented(Coords.of(event.getPos()), event.getState(), dimension)) {
                event.setCanceled(true);
            } else if (ParcelRegistry.intersectsParcel(Coords.of(event.getPos()), dimension)) {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public static void onMutliBlockPlace(final BlockEvent.EntityMultiPlaceEvent event) {
        if (event.getLevel().isClientSide()) {
            return;
        }

        // chunk pre-filter
        BlockPos pos = event.getPos();
        String dimension = getDimensionString(event.getLevel());
        if (!ParcelChunkIndex.isChunkClaimed(pos.getX(), pos.getZ(), dimension)) {
            return; // O(1) — this chunk has no parcels, skip BST entirely
        }

        if (!Config.SERVER.protection.enableEntityMultiPlaceEvent.get()
                || hasOpsPermission((Player) event.getEntity())) {
            return;
        }

        // check dimension
        if (!isInProtectedDimension(event.getLevel())) {
            return;
        }

        // prevent parcel blocks from breaking
        if (event.getEntity() instanceof Player) {

//            ItemStack heldItem = ((Player)event.getEntity()).getItemInHand(InteractionHand.MAIN_HAND);
//                ClaimMyLand.LOGGER.debug("player -> {} is hold item in main hand -> {}", event.getEntity().getDisplayName().getString(), ((Player)event.getEntity()).getItemInHand(InteractionHand.MAIN_HAND));
//             // TODO check other hand
//            if (heldItem == ItemStack.EMPTY) {
//                // TODO
//            }
//            BlockState state = event.getLevel().getBlockState(event.getPos());
//
//            if (!ParcelRegistry.hasAccess(Coords.of(event.getPos()), event.getEntity().getUUID(), state, heldItem)) {
//            if (!ParcelRegistry.hasAccess(Coords.of(event.getPos()), event.getEntity().getUUID(), ((Player) event.getEntity()).getItemInHand(InteractionHand.MAIN_HAND))) {
            if (!ParcelRegistry.hasAccess(
                    (ServerPlayer) event.getEntity(),
                    Coords.of(event.getPos()),
                    getDimensionString(event.getLevel()),
                    ((Player) event.getEntity()).getItemInHand(InteractionHand.MAIN_HAND))) {

                event.setCanceled(true);
            }
        } else if (ParcelRegistry.intersectsParcel(Coords.of(event.getPos()), dimension)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onToolInteract(final BlockEvent.BlockToolModificationEvent event) {
        if (event.getLevel().isClientSide()) {
            return;
        }

        // chunk pre-filter
        BlockPos pos = event.getPos();
        String dimension = getDimensionString(event.getLevel());
        if (!ParcelChunkIndex.isChunkClaimed(pos.getX(), pos.getZ(), dimension)) {
            return; // O(1) — this chunk has no parcels, skip BST entirely
        }

        if (!Config.SERVER.protection.enableBlockToolInteractEvent.get()
                || (event.getPlayer() != null && hasOpsPermission(event.getPlayer()))) {
            return;
        }

        // check dimension
        if (!isInProtectedDimension(event.getLevel())) {
            return;
        }

        ItemStack heldItemStack = event.getHeldItemStack();

        ICoords coords = Coords.of(event.getPos());

        // No-player source (e.g. dispenser firing shears at a beehive/pumpkin).
        // Whitelist resolution requires a player UUID, so default-deny: cancel
        // if the position is inside any claimed parcel.
        if (event.getPlayer() == null) {
            if (ParcelRegistry.intersectsParcel(coords, dimension)) {
                event.setCanceled(true);
            }
            return;
        }

        if (!ParcelRegistry.hasAccess(
                (ServerPlayer) event.getPlayer(),
                coords,
                dimension,
                heldItemStack)) {
            event.setCanceled(true);
//            if (ClaimMyLand.LOGGER.isDebugEnabled()) {
//                ClaimMyLand.LOGGER.debug("denied tool interact -> {}", event.getPlayer().getDisplayName().getString(), Coords.of(event.getPos()).toShortString());
//            }
//            if (!event.getLevel().isClientSide()) {
//                sendProtectedMessage(event.getLevel(), event.getPlayer());
//            }
        }
    }

    // TODO this needs  a special case because it checks the whitelists, whereas other event do not
    @SubscribeEvent
    public static void onPlayerInteractBlock(final PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide) {
            return;
        }

        // chunk pre-filter
        BlockPos pos = event.getPos();
        String dimension = getDimensionString(event.getLevel());
        if (!ParcelChunkIndex.isChunkClaimed(pos.getX(), pos.getZ(), dimension)) {
            return; // O(1) — this chunk has no parcels, skip BST entirely
        }

        if (!Config.SERVER.protection.enableRightClickBlockEvent.get()
                || hasOpsPermission(event.getEntity())) {
            return;
        }

        // check dimension
        if (!isInProtectedDimension(event.getLevel())) {
            return;
        }

        // ensure to check entity, because mobs like Enderman can pickup/place blocks
        if (event.getEntity() instanceof Player) {

            ItemStack heldItem = ItemStack.EMPTY;
            if (event.getHand() == InteractionHand.MAIN_HAND) {
                heldItem = ((Player) event.getEntity()).getItemInHand(InteractionHand.MAIN_HAND);
//                ClaimMyLand.LOGGER.debug("player -> {} is hold item in main hand -> {}", event.getEntity().getDisplayName().getString(), ((Player) event.getEntity()).getItemInHand(InteractionHand.MAIN_HAND));
            } // TODO check other hand

//            ClaimMyLand.LOGGER.debug("event.pos -> {}", event.getPos());
//            ClaimMyLand.LOGGER.debug("event.face -> {}", event.getFace());
//            ClaimMyLand.LOGGER.debug("event.placement pos -> {}", event.getPos().relative(event.getFace()));

            BlockState state = event.getLevel().getBlockState(event.getPos());
            // Use event.getPos() (the actual clicked block), NOT pos.relative(face).
            // The face-offset was pushing the lookup outside the parcel for boundary blocks,
            // causing block-whitelist checks to find the wrong (or no) parcel and always
            // granting access from outside while denying it from inside.
            if (!ParcelRegistry.hasInteractAccess(
                    (ServerPlayer) event.getEntity(),
                    Coords.of(event.getPos()),
                    getDimensionString(event.getLevel()),
                    state)) {

                // a whitelisted item can be used on the land, but it doesn't open anything there.
                // the same goes for a deed, ex. in the zone of a nation. Deed.useOn() checks the rest.
                if (ParcelRegistry.hasInteractAccess(
                        (ServerPlayer) event.getEntity(),
                        Coords.of(event.getPos()),
                        getDimensionString(event.getLevel()),
                        heldItem)) {
                    event.setUseBlock(TriState.FALSE);
                } else {
                    event.setCanceled(true);
                }
//                if (ClaimMyLand.LOGGER.isDebugEnabled()) {
//                    ClaimMyLand.LOGGER.debug("denied right click -> {} @ {} w/ hand -> {}", event.getEntity().getDisplayName().getString(), Coords.of(event.getPos()).toShortString(), event.getHand().toString());
//                }
//                if (event.getHand() == InteractionHand.MAIN_HAND) { // reduces to only 1 message per action
//                    if (!event.getLevel().isClientSide()) {
//                        sendProtectedMessage(event.getLevel(), (Player) event.getEntity());
//                    }
//                }
            }
        } else if (ParcelRegistry.intersectsParcel(Coords.of(event.getPos()), dimension)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPlayerInteractItem(final PlayerInteractEvent.RightClickItem event) {
        if (event.getLevel().isClientSide) {
            return;
        }

        // event.getPos() is the player's position, but a bucket changes the block that the player is aiming at
        BlockPos pos = event.getPos();
        ItemStack heldItem = event.getItemStack();
        boolean isBucket = heldItem.getItem() instanceof BucketItem;
        if (isBucket) {
            Optional<BlockPos> target = findBucketTarget(event.getLevel(), event.getEntity(), (BucketItem) heldItem.getItem());
            if (target.isEmpty()) {
                return;
            }
            pos = target.get();
        }

        // chunk pre-filter
        String dimension = getDimensionString(event.getLevel());
        if (!ParcelChunkIndex.isChunkClaimed(pos.getX(), pos.getZ(), dimension)) {
            return; // O(1) — this chunk has no parcels, skip BST entirely
        }

        if (!Config.SERVER.protection.enableRightClickItemEvent.get() || hasOpsPermission(event.getEntity())) {
            return;
        }

        // check dimension
        if (!isInProtectedDimension(event.getLevel())) {
            return;
        }

//        if (event.getEntity() instanceof Player) {

        // Consumables (food, potions, milk) only affect the player — never restrict them inside a parcel.
        UseAnim useAnim = heldItem.getUseAnimation();
        if (useAnim == UseAnim.EAT || useAnim == UseAnim.DRINK) {
            return;
        }

        if (!ParcelRegistry.hasInteractAccess(
                (ServerPlayer) event.getEntity(),
                Coords.of(pos),
                dimension,
                heldItem)) {
            event.setCanceled(true);
            if (isBucket) {
                // the client has already filled or emptied its own copy of the bucket
                event.getEntity().inventoryMenu.sendAllDataToRemote();
            }
            if (ClaimMyLand.LOGGER.isDebugEnabled()) {
                ClaimMyLand.LOGGER.debug("denied right click -> {} @ {} w/ hand -> {}", event.getEntity().getDisplayName().getString(), Coords.of(pos).toShortString(), event.getHand().toString());
            }
//                if (event.getHand() == InteractionHand.MAIN_HAND) { // reduces to only 1 message per action
//                    if (!event.getLevel().isClientSide()) {
//                        sendProtectedMessage(event.getLevel(), (Player) event.getEntity());
//                    }
//                }
//            }
        }
//        else if (ParcelRegistry.intersectsParcel(Coords.of(event.getPos()))) {
//            event.setCanceled(true);
//        }
    }

    /**
     * finds the block that a bucket would fill or empty. uses the same targeting as BucketItem.use().
     *
     * @return empty if the player isn't aiming at a block within reach
     */
    private static Optional<BlockPos> findBucketTarget(Level level, Player player, BucketItem bucket) {
        boolean isEmptyBucket = bucket.content == Fluids.EMPTY;
        BlockHitResult hit = Item.getPlayerPOVHitResult(level, player,
                isEmptyBucket ? ClipContext.Fluid.SOURCE_ONLY : ClipContext.Fluid.NONE);
        if (hit.getType() != HitResult.Type.BLOCK) {
            return Optional.empty();
        }

        BlockPos pos = hit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        // an empty bucket takes from the block itself, and a full one can waterlog it
        if (isEmptyBucket || (state.getBlock() instanceof LiquidBlockContainer container
                && container.canPlaceLiquid(player, level, pos, state, bucket.content))) {
            return Optional.of(pos);
        }
        return Optional.of(pos.relative(hit.getDirection()));
    }

    @SubscribeEvent
    public static void onLivingDestroyBlock(final LivingDestroyBlockEvent event) {
        if (event.getEntity().level().isClientSide()) return;

        BlockPos pos = event.getPos();
        String dimension = getDimensionString(event.getEntity().level());
        if (!ParcelChunkIndex.isChunkClaimed(pos.getX(), pos.getZ(), dimension)) return;
        if (!Config.SERVER.protection.enableLivingDestroyBlockEvent.get()) return;
        if (!isInProtectedDimension(event.getEntity().level())) return;

        if (ParcelRegistry.intersectsParcel(Coords.of(pos), dimension)) {
            event.setCanceled(true);
        }
    }

    /**
     * Stops a piston from extending. It may always retract, as cancelling that would leave it stuck. What a
     * retracting piston pulls is checked just before, in {@link #isPullPrevented}.
     */
    @SubscribeEvent
    public static void onPiston(final PistonEvent.Pre event) {
        if (event.getPistonMoveType() == PistonEvent.PistonMoveType.EXTEND
                && event.getLevel() instanceof ServerLevel level
                && isPistonMovePrevented(level, event.getPos(), event.getDirection(), true)) {
            event.setCanceled(true);
        }
    }

    /**
     * Whether a sticky piston that is about to retract has to let go of the blocks in front of it, because it
     * may not move one of them.
     */
    public static boolean isPullPrevented(ServerLevel level, BlockPos piston, Direction facing) {
        return isPistonMovePrevented(level, piston, facing, false);
    }

    private static boolean isPistonMovePrevented(ServerLevel level, BlockPos piston, Direction facing,
                                                 boolean isExtending) {
        // chunk pre-filter, for every block that the piston can reach
        String dimension = getDimensionString(level);
        if (!ParcelChunkIndex.isAnyChunkClaimed(piston.getX(), piston.getZ(), PISTON_REACH, dimension)) {
            return false;
        }

        if (!Config.SERVER.protection.enablePistionEvent.get()) {
            return false;
        }

        // check dimension
        if (!isInProtectedDimension(level)) {
            return false;
        }

        PistonStructureResolver structure = new PistonStructureResolver(level, piston, facing, isExtending);
        BlockPos armPos = piston.relative(facing);
        if (!(isExtending ? structure.resolve() : resolvePull(level, armPos, structure))) {
            return false; // nothing will move
        }

        Set<BlockPos> affected = new HashSet<>(structure.getToDestroy());
        for (BlockPos pos : structure.getToPush()) {
            affected.add(pos);
            affected.add(pos.relative(structure.getPushDirection()));
        }
        if (isExtending) {
            affected.add(armPos);
        }

        for (BlockPos pos : affected) {
            if (ParcelChunkIndex.isChunkClaimed(pos.getX(), pos.getZ(), dimension)
                    && !ParcelRegistry.isPistonAllowed(Coords.of(piston), Coords.of(pos), dimension)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Finds the blocks that a retracting sticky piston will pull. Its arm is still in the way, so nothing
     * would be found. The game removes the arm before it looks, so this does the same, but only in the
     * chunk's data: no block updates, and nothing is sent to players.
     *
     * @return false if the piston won't pull anything
     */
    private static boolean resolvePull(ServerLevel level, BlockPos armPos, PistonStructureResolver structure) {
        BlockState arm = level.getBlockState(armPos);
        // the arm of a moving piston is a MOVING_PISTON
        if (!arm.is(Blocks.PISTON_HEAD) && !arm.is(Blocks.MOVING_PISTON)) {
            return structure.resolve();
        }

        LevelChunkSection section = level.getChunk(armPos).getSection(level.getSectionIndex(armPos.getY()));
        int x = armPos.getX() & 15;
        int y = armPos.getY() & 15;
        int z = armPos.getZ() & 15;
        section.setBlockState(x, y, z, Blocks.AIR.defaultBlockState());
        try {
            return structure.resolve();
        } finally {
            section.setBlockState(x, y, z, arm);
        }
    }

    @SubscribeEvent
    public static void onExplosion(final ExplosionEvent.Detonate event) {
        if (!Config.SERVER.protection.enableExplosionDetonateEvent.get()) return;
        if (!isInProtectedDimension(event.getLevel())) return;

        String dimension = getDimensionString(event.getLevel());
        List<BlockPos> affectedBlocks = event.getAffectedBlocks();

        // remove (protect) any affected blocks that fall inside a claimed parcel
        affectedBlocks.removeIf(pos -> {
            if (!ParcelChunkIndex.isChunkClaimed(pos.getX(), pos.getZ(), dimension)) return false;
            return ParcelRegistry.intersectsParcel(Coords.of(pos.getX(), pos.getY(), pos.getZ()), dimension);
        });
    }

    @SubscribeEvent
    public static void onFarmlandTrample(BlockEvent.FarmlandTrampleEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (!Config.SERVER.protection.enableFarmlandTrampleEvent.get()) return;

        BlockPos pos = event.getPos();
        String dimension = getDimensionString(event.getLevel());
        if (!ParcelChunkIndex.isChunkClaimed(pos.getX(), pos.getZ(), dimension)) return;
        if (!isInProtectedDimension(event.getLevel())) return;
        if (event.getEntity() instanceof Player player && hasOpsPermission(player)) return;

        if (event.getEntity() instanceof ServerPlayer serverPlayer) {
            if (!ParcelRegistry.hasAccess(serverPlayer, Coords.of(pos), dimension)) {
                event.setCanceled(true);
            }
        } else if (ParcelRegistry.intersectsParcel(Coords.of(pos), dimension)) {
            // mob or non-player entity — deny if chunk is claimed
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onChorusFruitTeleport(EntityTeleportEvent.ChorusFruit event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!Config.SERVER.protection.enableChorusFruitTeleport.get()) return;

        String dimension = player.level().dimension().location().toString();
        ICoords dest = Coords.of((int) event.getTargetX(), (int) event.getTargetY(), (int) event.getTargetZ());
        if (!ParcelChunkIndex.isChunkClaimed((int) event.getTargetX(), (int) event.getTargetZ(), dimension)) return;
        if (!isInProtectedDimension(player.level())) return;
        if (hasOpsPermission(player)) return;

        if (!ParcelRegistry.hasAccess(player, dest, dimension)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onEnderpearlTeleport(EntityTeleportEvent.EnderPearl event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!Config.SERVER.protection.enableEnderpearlTeleport.get()) return;

        String dimension = player.level().dimension().location().toString();
        ICoords dest = Coords.of((int) event.getTargetX(), (int) event.getTargetY(), (int) event.getTargetZ());

        // chunk pre-filter — O(1) skip when no parcels exist in the target chunk
        if (!ParcelChunkIndex.isChunkClaimed((int) event.getTargetX(), (int) event.getTargetZ(), dimension)) return;

        if (!isInProtectedDimension(player.level())) return;
        if (hasOpsPermission(player)) return;

        /*
         * Nation bypass — resolve the innermost parcel at the landing position.
         * If it is a Nation, allow the teleport regardless of ownership:
         * Nations are public-access by default (embedded Zone/Citizen/Player
         * parcels are the protection boundary, not the Nation itself). For any
         * other parcel type, defer to the existing access model via hasAccess
         * (owner + whitelist check).
         */
        Parcel target = ParcelRegistry.findLeastSignificant(dest, dimension).orElse(null);
        if (target == null) return;                 // wilderness — allow
        if (target.isNation()) return;              // Nation — allow

        if (!ParcelRegistry.hasAccess(player, dest, dimension)) {
            event.setCanceled(true);
            PlayerMessageHelper.sendFailure(player, "teleport.enderpearl.blocked");
        }
    }

    /**
     * Whether fire is kept from burning or spreading to a position. Called by FireBlockMixin, as there is no
     * event for it.
     *
     * @param fire the state of the fire block
     */
    public static boolean isFireSpreadPrevented(Level level, BlockPos pos, BlockState fire) {
        if (level.isClientSide()) return false;

        String dimension = getDimensionString(level);
        if (!ParcelChunkIndex.isChunkClaimed(pos.getX(), pos.getZ(), dimension)) return false;
        if (!isInProtectedDimension(level)) return false;

        return ParcelRegistry.isFireSpreadPrevented(Coords.of(pos), fire, dimension);
    }

    /**
     * Ops permission.
     *
     * @param player
     * @return
     */
    private static boolean hasOpsPermission(Player player) {
        if (player.hasPermissions(Config.SERVER.general.opsPermissionLevel.get())) return true;
        return Config.SERVER.general.opsList.get().contains(player.getUUID().toString());
    }

    private static boolean isInProtectedDimension(LevelAccessor level) {
        ResourceLocation dimId = ((Level) level).dimension().location();
        List<? extends String> excluded = Config.SERVER.dimensions.excludedDimensions.get();
        return excluded.stream().noneMatch(e -> e.equals(dimId.toString()));
    }

    private static String getDimensionString(LevelAccessor level) {
        return ((Level) level).dimension().location().toString();
        // Returns e.g. "minecraft:overworld", "minecraft:the_nether", etc.
    }
}
