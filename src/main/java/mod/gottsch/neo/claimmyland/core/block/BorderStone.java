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
import mod.gottsch.neo.claimmyland.ClaimMyLand;
import mod.gottsch.neo.claimmyland.core.block.entity.BorderStoneBlockEntity;
import mod.gottsch.neo.claimmyland.core.block.entity.RenameSignBlockEntity;
import mod.gottsch.neo.claimmyland.core.claim.Holding;
import mod.gottsch.neo.claimmyland.core.command.helper.PlayerMessageHelper;
import mod.gottsch.neo.claimmyland.core.item.GoldNameTagItem;
import mod.gottsch.neo.claimmyland.core.item.IronNameTagItem;
import mod.gottsch.neo.claimmyland.core.parcel.ParcelType;
import mod.gottsch.neo.claimmyland.server.ClaimMessages;
import mod.gottsch.neo.claimmyland.server.ClaimSync;
import mod.gottsch.neo.claimmyland.server.Claims;
import mod.gottsch.neo.claimmyland.server.service.Actor;
import mod.gottsch.neo.claimmyland.server.service.Outcome;
import mod.gottsch.neo.claimmyland.server.service.Refusal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.function.BiFunction;

/**
 * @author Mark Gottschling on Sep 18, 2024.
 * a Border Stone is used to display a border.
 *
 */
public class BorderStone extends BaseEntityBlock {
    public static final EnumProperty<Direction> FACING = EnumProperty.create("facing", Direction.class);

    private static final VoxelShape BOTTOM = Block.box(0, 0, 0, 16, 3, 16);
    private static final VoxelShape MIDDLE = Block.box(1, 3, 1, 15, 7, 15);
    private static final VoxelShape TOP = Block.box(0, 7, 0, 16, 10, 16);

    // TODO finish
    private static final VoxelShape SHAPE = Shapes.or(BOTTOM, MIDDLE, TOP);

    /**
     *
     * @param properties
     */
    public BorderStone(Properties properties) {
        super(properties);
        this.registerDefaultState((BlockState)((BlockState)this.stateDefinition.any()).setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return ModBlocks.BORDER_STONE.get().codec();
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter getter, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        BorderStoneBlockEntity blockEntity = null;
        try {
            blockEntity = new BorderStoneBlockEntity(pos, state);
        } catch (Exception e) {
            ClaimMyLand.LOGGER.error("error", e);
        }

        return blockEntity;
    }

    /**
     * execute the block entity ticker
     * @param level
     * @param state
     * @param type
     * @return
     * @param <T>
     */
    @javax.annotation.Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (!level.isClientSide()) {
            return (lvl, pos, blockState, t) -> {
                if (t instanceof BorderStoneBlockEntity entity) { // test and cast
                    entity.tickServer();
                }
            };
        } else {
            return null;
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack itemStack, BlockState state, Level level,
                                              BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hitResult) {

        // --- Iron Name Tag: parcel rename ---
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return super.useItemOn(itemStack, state, level, pos, player, hand, hitResult);
        }
        if (itemStack.getItem() instanceof IronNameTagItem) {
            return rename(serverPlayer, itemStack, findHolding(level, pos), "parcel.rename.tag", (holding, name) ->
                    Claims.service().renameParcel(Actor.player(player.getUUID()), holding.parcel().id(), name));
        }
        if (itemStack.getItem() instanceof GoldNameTagItem) {
            return rename(serverPlayer, itemStack, findHolding(level, pos), "estate.rename.tag", (holding, name) ->
                    Claims.service().rename(Actor.player(player.getUUID()), holding.estate().id(), name));
        }
        if (itemStack.is(ItemTags.SIGNS)) {
            return placeRenameSign(serverPlayer, itemStack, level, pos, hitResult);
        }
        return super.useItemOn(itemStack, state, level, pos, player, hand, hitResult);
    }

    /**
     * Resolves the face on which to place the temporary rename sign.
     * Tries the clicked face first if it is horizontal; falls back to
     * NORTH → SOUTH → EAST → WEST for top/bottom clicks or blocked faces.
     *
     * @param level       the current level
     * @param pos         the Border Stone's position
     * @param clickedFace the face of the Border Stone that was clicked
     * @return the first free horizontal face, or {@code null} if all four are blocked
     */
    private static Optional<Holding> findHolding(Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof BorderStoneBlockEntity stone && stone.getParcelId() != null
                ? Claims.store().parcel(stone.getParcelId()) : Optional.empty();
    }

    /** Gives the name on a name tag to whatever it stands for. */
    private static ItemInteractionResult rename(ServerPlayer player, ItemStack tag, Optional<Holding> holding,
                                                String key, BiFunction<Holding, String, Outcome> action) {
        String name = tag.has(DataComponents.CUSTOM_NAME) ? tag.getHoverName().getString().strip() : "";
        if (name.isEmpty()) {
            PlayerMessageHelper.sendFailure(player, key + ".not_named");
            return ItemInteractionResult.FAIL;
        }
        if (holding.isEmpty()) {
            return ItemInteractionResult.FAIL;
        }
        Outcome outcome = action.apply(holding.get(), name);
        if (outcome.refusal() == Refusal.NOT_OWNER) {
            PlayerMessageHelper.sendFailure(player, key + ".not_owner");
            return ItemInteractionResult.FAIL;
        }
        if (!outcome.isOk()) {
            ClaimMessages.refuse(player, key.replace(".tag", ".failure"), outcome);
            return ItemInteractionResult.FAIL;
        }
        tag.consume(1, player);
        PlayerMessageHelper.sendSuccess(player, key + ".success", (Object) name);
        return ItemInteractionResult.SUCCESS;
    }

    /** A sign on the stone opens the sign screen, and what is written there becomes the parcel's name. */
    private static ItemInteractionResult placeRenameSign(ServerPlayer player, ItemStack sign, Level level,
                                                         BlockPos pos, BlockHitResult hitResult) {
        Optional<Holding> holding = findHolding(level, pos);
        if (holding.isEmpty()) {
            return ItemInteractionResult.FAIL;
        }
        if (!player.getUUID().equals(holding.get().estate().ownerId())) {
            PlayerMessageHelper.sendFailure(player, "parcel.rename.sign.not_owner");
            return ItemInteractionResult.FAIL;
        }
        Direction face = resolvePlacementFace(level, pos, hitResult.getDirection());
        if (face == null) {
            PlayerMessageHelper.sendFailure(player, "parcel.rename.sign.no_space");
            return ItemInteractionResult.FAIL;
        }
        BlockPos signPos = pos.relative(face);
        level.setBlock(signPos, ModBlocks.RENAME_SIGN.get().defaultBlockState()
                .setValue(WallSignBlock.FACING, face).setValue(WallSignBlock.WATERLOGGED, false), Block.UPDATE_ALL);
        if (!(level.getBlockEntity(signPos) instanceof RenameSignBlockEntity renameSign)) {
            level.removeBlock(signPos, false);
            return ItemInteractionResult.FAIL;
        }
        renameSign.setParcelId(holding.get().parcel().id());
        renameSign.setOwnerPlayerId(player.getUUID());
        sign.consume(1, player);
        player.openTextEdit(renameSign, true);
        return ItemInteractionResult.SUCCESS;
    }

    private static Direction resolvePlacementFace(Level level, BlockPos pos, Direction clickedFace) {
        if (clickedFace.getAxis().isHorizontal()
                && level.getBlockState(pos.relative(clickedFace)).canBeReplaced()) {
            return clickedFace;
        }
        for (Direction face : new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
            if (face == clickedFace) continue;
            if (level.getBlockState(pos.relative(face)).canBeReplaced()) {
                return face;
            }
        }
        return null;
    }

    // first
    /** With an item, this comes before {@link #onPlace}. */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state,
                            @Nullable LivingEntity entity, ItemStack itemStack) {
        super.setPlacedBy(level, pos, state, entity, itemStack);
        if (!level.isClientSide() && entity instanceof ServerPlayer player
                && level.getBlockEntity(pos) instanceof BorderStoneBlockEntity stone) {
            stone.setPlacingPlayerId(player.getUUID());
        }
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        if (!state.is(oldState.getBlock()) && level.getBlockEntity(pos) instanceof BorderStoneBlockEntity stone) {
            Claims.at(level, pos).ifPresent(holding -> {
                stone.setParcelId(holding.parcel().id());
                stone.setOwnerId(holding.estate().ownerId());
                stone.setParcelType(ParcelType.of(holding.estate().type()).getSerializedName());
                stone.setChanged();
                stone.showBorder();
            });
        }
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean b) {
        if (level instanceof ServerLevel serverLevel && !state.is(newState.getBlock())
                && level.getBlockEntity(pos) instanceof BorderStoneBlockEntity stone) {
            ClaimSync.hideBorder(serverLevel, stone);
        }
        super.onRemove(state, level, pos, newState, b);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING,
                context.getHorizontalDirection().getOpposite());
    }
}
