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
package mod.gottsch.neo.claimmyland.core.item;

import mod.gottsch.neo.claimmyland.ClaimMyLand;
import mod.gottsch.neo.claimmyland.core.block.ModBlocks;
import mod.gottsch.neo.claimmyland.core.block.entity.PlacementBlockEntity;
import mod.gottsch.neo.claimmyland.core.claim.Bounds;
import mod.gottsch.neo.claimmyland.core.claim.ClaimRequest;
import mod.gottsch.neo.claimmyland.core.claim.DeedBudget;
import mod.gottsch.neo.claimmyland.core.claim.EstateType;
import mod.gottsch.neo.claimmyland.core.claim.Holding;
import mod.gottsch.neo.claimmyland.core.claim.Parcel;
import mod.gottsch.neo.claimmyland.core.claim.Reason;
import mod.gottsch.neo.claimmyland.core.claim.RectFootprint;
import mod.gottsch.neo.claimmyland.core.command.helper.PlayerMessageHelper;
import mod.gottsch.neo.claimmyland.core.parcel.ParcelType;
import mod.gottsch.neo.claimmyland.core.util.LangUtil;
import mod.gottsch.neo.claimmyland.network.PreviewPacket.Preview;
import mod.gottsch.neo.claimmyland.server.ClaimMessages;
import mod.gottsch.neo.claimmyland.server.Claims;
import mod.gottsch.neo.claimmyland.server.service.Outcome;
import mod.gottsch.neo.claimmyland.server.service.Refusal;
import mod.gottsch.neo.gottschcore.spatial.Coords;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Marks out zones, and the parcels of citizens, for the owner of a nation. It takes the place of the
 * zoning tool and the citizen tool of 2.x, and sneaking switches between the two.
 *
 * Two uses place the corners, and one more on either corner claims what lies between them.
 *
 * @author Mark Gottschling on 12/22/2026
 */
public class MarkerItem extends Item {

    /** Tells the item model which of the two it is. */
    public static final ResourceLocation CITIZEN_PROPERTY =
            ResourceLocation.fromNamespaceAndPath(ClaimMyLand.MOD_ID, "citizen");

    private static final String MODE = "mode";
    private static final String COORDS1 = "coords1";
    private static final String COORDS2 = "coords2";

    /**
     * What the marker marks out.
     *
     * @author Mark Gottschling on 12/22/2026
     */
    public enum Mode {
        ZONE(ClaimRequest.Tool.ZONE_MARKER, ParcelType.ZONE),
        CITIZEN(ClaimRequest.Tool.CITIZEN_MARKER, ParcelType.CITIZEN);

        private final ClaimRequest.Tool tool;
        private final ParcelType parcelType;

        Mode(ClaimRequest.Tool tool, ParcelType parcelType) {
            this.tool = tool;
            this.parcelType = parcelType;
        }

        private Block block() {
            return this == ZONE ? ModBlocks.ZONE_PLACEMENT_BLOCK.get() : ModBlocks.CITIZEN_PLACEMENT_BLOCK.get();
        }
    }

    public MarkerItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    public static ItemStack create(Mode mode) {
        ItemStack marker = new ItemStack(ModItems.MARKER.get());
        setMode(marker, mode);
        return marker;
    }

    public static Mode getMode(ItemStack marker) {
        CompoundTag tag = marker.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return Mode.CITIZEN.name().equals(tag.getString(MODE)) ? Mode.CITIZEN : Mode.ZONE;
    }

    private static void setMode(ItemStack marker, Mode mode) {
        CustomData.update(DataComponents.CUSTOM_DATA, marker, tag -> tag.putString(MODE, mode.name()));
    }

    // ------------------------------------------------------------------ switching

    @Override
    public @NotNull InteractionResultHolder<ItemStack> use(@NotNull Level level, @NotNull Player player,
                                                           @NotNull InteractionHand hand) {
        ItemStack marker = player.getItemInHand(hand);
        if (!player.isSecondaryUseActive()) {
            return InteractionResultHolder.pass(marker);
        }
        switchMode(level, player, marker);
        return InteractionResultHolder.sidedSuccess(marker, level.isClientSide());
    }

    private static void switchMode(Level level, Player player, ItemStack marker) {
        if (level.isClientSide()) {
            return;
        }
        // corners of the one are no use to the other
        removeCorners(level, marker);
        setMode(marker, getMode(marker) == Mode.ZONE ? Mode.CITIZEN : Mode.ZONE);
        player.displayClientMessage(marker.getHoverName(), true);
    }

    // ------------------------------------------------------------------ marking out

    @Override
    public @NotNull InteractionResult useOn(@NotNull UseOnContext context) {
        if (!(context.getLevel() instanceof ServerLevel level) || !(context.getPlayer() instanceof ServerPlayer player)) {
            return InteractionResult.SUCCESS;
        }
        ItemStack marker = context.getItemInHand();
        if (player.isSecondaryUseActive()) {
            switchMode(level, player, marker);
            return InteractionResult.SUCCESS;
        }
        if (Claims.isExcluded(Claims.dimension(level))) {
            ClaimMessages.refuse(player, "parcel.add.failure", Outcome.refused(Refusal.EXCLUDED_DIMENSION));
            return InteractionResult.FAIL;
        }
        Mode mode = getMode(marker);
        return level.getBlockState(context.getClickedPos()).is(mode.block())
                ? claim(level, player, marker, mode)
                : placeCorner(level, player, marker, mode, new BlockPlaceContext(context));
    }

    private static InteractionResult placeCorner(ServerLevel level, ServerPlayer player, ItemStack marker, Mode mode,
                                                 BlockPlaceContext context) {
        BlockPos pos = context.getClickedPos();
        if (!context.canPlace()) {
            return InteractionResult.FAIL;
        }
        Outcome here = tryCorner(level, player, mode, pos);
        if (!mayStand(here)) {
            ClaimMessages.refuse(player, "parcel.add.failure", here);
            return InteractionResult.FAIL;
        }
        BlockPos first = findCorner(level, marker, mode, COORDS1);
        boolean isSecond = first != null && !first.equals(pos) && findCorner(level, marker, mode, COORDS2) == null;
        if (isSecond && !Objects.equals(nationAt(level, first), nationAt(level, pos))) {
            PlayerMessageHelper.sendFailure(player, "zone_placement.not_same_nation");
            return InteractionResult.FAIL;
        }
        if (!isSecond) {
            // with two corners already there, this starts over
            removeCorners(level, marker);
        }
        level.setBlock(pos, mode.block().defaultBlockState(), Block.UPDATE_ALL);
        CustomData.update(DataComponents.CUSTOM_DATA, marker,
                tag -> tag.put(isSecond ? COORDS2 : COORDS1, Coords.of(pos).save(new CompoundTag())));
        if (isSecond) {
            showPreview(level, player, mode, first, pos);
        }
        return InteractionResult.SUCCESS;
    }

    /** What the rules say about a single block. */
    private static Outcome tryCorner(Level level, Player player, Mode mode, BlockPos pos) {
        return Claims.service().tryLand(requestFor(player, mode, toLand(level, UUID.randomUUID(), pos, pos)));
    }

    /** Too close to another parcel still gets a corner, so that the preview can show it in red. */
    private static boolean mayStand(Outcome outcome) {
        return outcome.isOk() || outcome.reason().orElse(null) == Reason.TOO_CLOSE;
    }

    private static UUID nationAt(Level level, BlockPos pos) {
        return Claims.at(level, pos).map(Holding::estate)
                .map(estate -> estate.type() == EstateType.NATION ? estate.id() : estate.nationId()).orElse(null);
    }

    private static void showPreview(ServerLevel level, ServerPlayer player, Mode mode, BlockPos first, BlockPos second) {
        UUID previewId = UUID.randomUUID();
        for (BlockPos pos : List.of(first, second)) {
            if (level.getBlockEntity(pos) instanceof PlacementBlockEntity corner) {
                corner.link(Coords.of(first), Coords.of(second), player.getUUID(), previewId);
            }
        }
        if (level.getBlockEntity(second) instanceof PlacementBlockEntity corner) {
            corner.showBorder();
        }
    }

    /** What the marker would claim between two corners. */
    public static Preview preview(ServerPlayer player, Mode mode, UUID previewId, BlockPos first, BlockPos second,
                                  BlockPos stone, boolean isNew) {
        ClaimRequest request = requestFor(player, mode, toLand(player.level(), previewId, first, second));
        return new Preview(request, null, stone, Claims.service().tryClaim(request).isServerOnly(), isNew);
    }

    private static InteractionResult claim(ServerLevel level, ServerPlayer player, ItemStack marker, Mode mode) {
        BlockPos first = findCorner(level, marker, mode, COORDS1);
        BlockPos second = findCorner(level, marker, mode, COORDS2);
        if (first == null || second == null) {
            PlayerMessageHelper.sendFailure(player, "zone_placement.begin_end_required");
            return InteractionResult.FAIL;
        }
        Parcel land = toLand(level, UUID.randomUUID(), first, second);
        Bounds bounds = land.footprint().bounds();
        if (bounds.width() < 2 || land.height() < 2 || bounds.length() < 2) {
            PlayerMessageHelper.sendFailure(player, "parcel.add.failure_too_small");
            return InteractionResult.FAIL;
        }
        Outcome outcome = Claims.service().claim(requestFor(player, mode, land));
        if (!outcome.isOk()) {
            // the corners stay, so that the player can see what is wrong
            if (outcome.refusal() == Refusal.STRUCTURE) {
                PlayerMessageHelper.sendFailure(player, "parcel.add.structure_denied");
            } else {
                ClaimMessages.refuse(player, "parcel.add.failure", outcome);
            }
            return InteractionResult.FAIL;
        }
        removeCorners(level, marker);
        if (outcome.warning()) {
            PlayerMessageHelper.sendWarning(player, "parcel.add.structure_warning");
        } else {
            PlayerMessageHelper.sendSuccess(player, "parcel.add.success");
        }
        return InteractionResult.CONSUME;
    }

    // ------------------------------------------------------------------ corners

    private static ClaimRequest requestFor(Player player, Mode mode, Parcel land) {
        return new ClaimRequest(player.getUUID(), mode.tool, null, Claims.isOperator(player), land);
    }

    /** The box between two corners. Both are part of it. */
    private static Parcel toLand(Level level, UUID id, BlockPos first, BlockPos second) {
        int minX = Math.min(first.getX(), second.getX());
        int minY = Math.min(first.getY(), second.getY());
        int minZ = Math.min(first.getZ(), second.getZ());
        int width = Math.abs(first.getX() - second.getX()) + 1;
        int height = Math.abs(first.getY() - second.getY()) + 1;
        int length = Math.abs(first.getZ() - second.getZ()) + 1;
        return new Parcel(id, null, Claims.dimension(level), new RectFootprint(minX, minZ, width, length),
                minY, minY + height - 1, DeedBudget.fixed(width, height, length));
    }

    /**
     * Null if there is none, or if it has been broken since. This loads the chunk if need be: a nation is
     * wider than what stays loaded around a player, who must not lose the first corner on the way.
     */
    private static BlockPos findCorner(Level level, ItemStack marker, Mode mode, String key) {
        CompoundTag tag = marker.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (!tag.contains(key)) {
            return null;
        }
        BlockPos pos = Coords.EMPTY.load(tag.getCompound(key)).toPos();
        return level.getBlockState(pos).is(mode.block()) ? pos : null;
    }

    private static void removeCorners(Level level, ItemStack marker) {
        for (String key : List.of(COORDS1, COORDS2)) {
            BlockPos pos = findCorner(level, marker, getMode(marker), key);
            if (pos != null) {
                level.removeBlock(pos, false);
            }
        }
        CustomData.update(DataComponents.CUSTOM_DATA, marker, tag -> {
            tag.remove(COORDS1);
            tag.remove(COORDS2);
        });
    }

    // ------------------------------------------------------------------ how it looks

    @Override
    public @NotNull Component getName(@NotNull ItemStack marker) {
        return Component.translatable(getDescriptionId() + "." + getMode(marker).name().toLowerCase(Locale.ROOT));
    }

    @Override
    public void appendHoverText(@NotNull ItemStack marker, @NotNull TooltipContext context,
                                @NotNull List<Component> tooltip, @NotNull TooltipFlag flag) {
        for (String line : List.of("marker.corners", "marker.claim", "marker.switch")) {
            tooltip.add(Component.translatable(LangUtil.tooltip(line)).withStyle(ChatFormatting.GRAY));
        }
    }
}
