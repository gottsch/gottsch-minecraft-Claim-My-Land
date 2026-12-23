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

import mod.gottsch.neo.claimmyland.core.block.FoundationStone;
import mod.gottsch.neo.claimmyland.core.block.entity.FoundationStoneBlockEntity;
import mod.gottsch.neo.claimmyland.core.claim.Bounds;
import mod.gottsch.neo.claimmyland.core.claim.ClaimRequest;
import mod.gottsch.neo.claimmyland.core.claim.DeedBudget;
import mod.gottsch.neo.claimmyland.core.claim.Holding;
import mod.gottsch.neo.claimmyland.core.claim.Parcel;
import mod.gottsch.neo.claimmyland.core.claim.Reason;
import mod.gottsch.neo.claimmyland.core.claim.RectFootprint;
import mod.gottsch.neo.claimmyland.core.command.helper.PlayerMessageHelper;
import mod.gottsch.neo.claimmyland.core.config.Config;
import mod.gottsch.neo.claimmyland.core.network.CMLNetwork;
import mod.gottsch.neo.claimmyland.core.parcel.ParcelType;
import mod.gottsch.neo.claimmyland.core.util.CelebrationHelper;
import mod.gottsch.neo.claimmyland.core.util.LangUtil;
import mod.gottsch.neo.claimmyland.core.util.ModUtil;
import mod.gottsch.neo.claimmyland.server.ClaimMessages;
import mod.gottsch.neo.claimmyland.server.Claims;
import mod.gottsch.neo.claimmyland.server.service.Outcome;
import mod.gottsch.neo.claimmyland.server.service.Refusal;
import mod.gottsch.neo.gottschcore.spatial.Box;
import mod.gottsch.neo.gottschcore.spatial.Coords;
import mod.gottsch.neo.gottschcore.spatial.ICoords;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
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

import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 *
 * @author Mark Gottschling on Sep 14, 2024
 *
 */
public abstract class Deed extends Item {
    public static final String PARCEL_ID = "parcel_id";
    public static final String DEED_ID = "deed_id";
    public static final String OWNER_ID = "owner_id";
    public static final String SIZE = "size";
    public static final String NATION_ESTATE_ID = "nation_state_id";
    public static final String NATION_ESTATE_NAME = "nationEstateName";
    /** Where the deed has its stone. */
    private static final String POS = "pos";

    /** What is wrong with the deed itself, however the player walks around with it. */
    private static final Set<Reason> NEVER = EnumSet.of(Reason.OUTSIDE_WORLD, Reason.TOO_WIDE, Reason.OVER_BUDGET,
            Reason.TOO_MUCH_AREA);

    // default size = 1 chunk (16x16), but it is not necessarily aligned with a chunk
    public static final Box DEFAULT_SIZE = new Box(Coords.of(0, -15, 0), Coords.of(16, 16, 16));

    private final ParcelType parcelType;
    private final Box defaultSize;

    /** @param defaultSize the size of a deed that has none written on it */
    protected Deed(Properties properties, ParcelType parcelType, Box defaultSize) {
        super(properties.stacksTo(1));
        this.parcelType = parcelType;
        this.defaultSize = defaultSize;
    }

    public ParcelType getParcelType() {
        return parcelType;
    }

    public abstract Block getFoundationStone();

    public static ClaimRequest.Tool toolFor(ParcelType type) {
        return switch (type) {
            case NATION -> ClaimRequest.Tool.NATION_DEED;
            case CITIZEN -> ClaimRequest.Tool.CITIZEN_DEED;
            default -> ClaimRequest.Tool.PERSONAL_DEED;
        };
    }

    // ------------------------------------------------------------------ what is written on it

    private static CompoundTag getTag(ItemStack deed) {
        return deed.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    private static UUID getId(CompoundTag tag, String key) {
        return tag.hasUUID(key) ? tag.getUUID(key) : null;
    }

    public Box getSize(ItemStack deed) {
        CompoundTag tag = getTag(deed);
        return tag.contains(SIZE) ? Box.load(tag.getCompound(SIZE)) : defaultSize;
    }

    private DeedBudget getBudget(ItemStack deed, Level level) {
        ICoords size = ModUtil.getSize(getSize(deed));
        return DeedBudget.fixed(size.getX(), parcelType == ParcelType.NATION ? level.getHeight() : size.getY(),
                size.getZ());
    }

    // ------------------------------------------------------------------ using it

    /** The first use places a stone and shows the border. The second one, on the stone, claims the land. */
    @Override
    public @NotNull InteractionResult useOn(@NotNull UseOnContext context) {
        if (!(context.getLevel() instanceof ServerLevel level) || !(context.getPlayer() instanceof ServerPlayer player)) {
            return InteractionResult.SUCCESS;
        }
        ItemStack deed = context.getItemInHand();
        CompoundTag tag = getTag(deed);
        if (Claims.isExcluded(Claims.dimension(level))) {
            return refuse(player, Outcome.refused(Refusal.EXCLUDED_DIMENSION));
        }
        if (tag.hasUUID(OWNER_ID) && !tag.getUUID(OWNER_ID).equals(player.getUUID())) {
            PlayerMessageHelper.sendFailure(player, "deed.not_owner");
            return InteractionResult.FAIL;
        }
        if (parcelType == ParcelType.CITIZEN && Claims.service().nation(getId(tag, NATION_ESTATE_ID)).isEmpty()) {
            PlayerMessageHelper.sendFailure(player, "citizen_deed.invalid");
            return InteractionResult.FAIL;
        }
        // an op or another mod could have written anything on it
        ICoords size = ModUtil.getSize(getSize(deed));
        if (size.getX() < 2 || size.getY() < 2 && parcelType != ParcelType.NATION || size.getZ() < 2) {
            PlayerMessageHelper.sendFailure(player, "deed.too_small");
            return InteractionResult.FAIL;
        }
        if (level.getBlockEntity(context.getClickedPos()) instanceof FoundationStoneBlockEntity stone
                && level.getBlockState(context.getClickedPos()).is(getFoundationStone())) {
            return claim(level, player, context.getHand(), deed, stone);
        }
        return placeStone(level, player, deed, new BlockPlaceContext(context));
    }

    private static InteractionResult refuse(Player player, Outcome outcome) {
        ClaimMessages.refuse(player, "deed.cannot_place_here", outcome);
        return InteractionResult.FAIL;
    }

    private ClaimRequest requestFor(ItemStack deed, Player player, Parcel land) {
        return new ClaimRequest(player.getUUID(), toolFor(parcelType), getId(getTag(deed), NATION_ESTATE_ID),
                Claims.isOperator(player), land);
    }

    /** A citizen parcel that its owner has given up, and that a deed can take over. */
    private static Optional<Holding> findRelinquished(Level level, BlockPos pos) {
        return Claims.at(level, pos).filter(holding -> holding.estate().relinquished());
    }

    // ------------------------------------------------------------------ the first use

    private InteractionResult placeStone(ServerLevel level, ServerPlayer player, ItemStack deed,
                                         BlockPlaceContext context) {
        BlockPos pos = context.getClickedPos();
        if (!context.canPlace()) {
            return InteractionResult.FAIL;
        }
        Optional<Holding> relinquished = findRelinquished(level, pos);
        if (relinquished.isPresent()) {
            Outcome outcome = Claims.service().tryReclaim(relinquished.get().estate().id(),
                    requestFor(deed, player, relinquished.get().parcel().withBudget(getBudget(deed, level))));
            if (!outcome.isOk()) {
                return refuseReclaim(player, deed, relinquished.get().parcel(), outcome);
            }
        } else {
            // only where the stone stands. The rest may still overlap others, which the preview shows in red
            Parcel here = new Parcel(UUID.randomUUID(), null, Claims.dimension(level),
                    new RectFootprint(pos.getX(), pos.getZ(), 1, 1), pos.getY(), pos.getY(), DeedBudget.fixed(1, 1, 1));
            Outcome outcome = Claims.service().tryLand(requestFor(deed, player, here));
            if (outcome.refusal() != null && outcome.reason().orElse(null) != Reason.TOO_CLOSE) {
                return refuse(player, outcome);
            }
        }

        CompoundTag tag = getTag(deed);
        UUID deedId = tag.hasUUID(DEED_ID) ? tag.getUUID(DEED_ID) : UUID.randomUUID();
        // a copied deed has the ID of a parcel that exists by now
        UUID parcelId = tag.hasUUID(PARCEL_ID) && Claims.store().parcel(tag.getUUID(PARCEL_ID)).isEmpty()
                ? tag.getUUID(PARCEL_ID) : UUID.randomUUID();
        BlockPos oldPos = tag.contains(POS) ? Coords.EMPTY.load(tag.getCompound(POS)).toPos() : null;

        level.setBlock(pos, getFoundationStone().defaultBlockState()
                .setValue(FoundationStone.FACING, context.getHorizontalDirection().getOpposite()), Block.UPDATE_ALL);
        if (!(level.getBlockEntity(pos) instanceof FoundationStoneBlockEntity stone)) {
            return InteractionResult.FAIL;
        }
        stone.setDeedId(deedId);
        stone.setParcelId(parcelId);
        stone.setNationEstateId(getId(tag, NATION_ESTATE_ID));
        stone.setOwnerId(player.getUUID());
        stone.setPlacingPlayerId(player.getUUID());
        stone.setParcelType(parcelType.getSerializedName());
        stone.setExpireTime(level.getGameTime() + Config.SERVER.borders.foundationStoneLifeSpan.get());
        setLand(stone, Coords.of(pos), getSize(deed));
        relinquished.ifPresent(holding -> setLand(stone, holding.parcel()));
        if (relinquished.isEmpty()) {
            Outcome outcome = Claims.service().tryLand(requestFor(deed, player, stone.getLand()));
            if (outcome.problems().stream().anyMatch(problem -> NEVER.contains(problem.reason()))) {
                level.removeBlock(pos, false);
                return refuse(player, outcome);
            }
        }
        stone.setChanged();
        if (oldPos != null && !oldPos.equals(pos) && level.isLoaded(oldPos)
                && level.getBlockEntity(oldPos) instanceof FoundationStoneBlockEntity old && deedId.equals(old.getDeedId())) {
            level.removeBlock(oldPos, false);
        }
        tag.putUUID(DEED_ID, deedId);
        tag.putUUID(PARCEL_ID, parcelId);
        tag.put(POS, Coords.of(pos).save(new CompoundTag()));
        deed.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        stone.showBorder();
        return InteractionResult.SUCCESS;
    }

    private void setLand(FoundationStoneBlockEntity stone, ICoords coords, Box size) {
        Level level = stone.getLevel();
        stone.setCoords(coords);
        // a nation takes the full height of the world, wherever its stone stands
        stone.setRelativeBox(parcelType != ParcelType.NATION ? size : new Box(
                size.getMinCoords().withY(level.getMinBuildHeight() - coords.getY()),
                size.getMaxCoords().withY(level.getMaxBuildHeight() - 1 - coords.getY())));
    }

    /** The land of a parcel that exists already. The stone may stand anywhere in it. */
    private static void setLand(FoundationStoneBlockEntity stone, Parcel parcel) {
        Bounds bounds = parcel.footprint().bounds();
        boolean isCentered = Config.SERVER.general.foundationStoneCentered.get();
        stone.setParcelId(parcel.id());
        stone.setCoords(Coords.of(bounds.minX() + (isCentered ? bounds.width() / 2 : 0), parcel.minY(),
                bounds.minZ() + (isCentered ? bounds.length() / 2 : 0)));
        stone.setRelativeBox(DeedFactory.toBox(bounds.width(), parcel.height(), bounds.length()));
    }

    // ------------------------------------------------------------------ the second use

    private InteractionResult claim(ServerLevel level, ServerPlayer player, InteractionHand hand, ItemStack deed,
                                    FoundationStoneBlockEntity stone) {
        if (!Objects.equals(stone.getDeedId(), getId(getTag(deed), DEED_ID))) {
            PlayerMessageHelper.sendFailure(player, "foundation_stone.incorrect_deed");
            return InteractionResult.FAIL;
        }
        BlockPos pos = stone.getBlockPos();
        Optional<Holding> relinquished = findRelinquished(level, pos);
        Parcel land = relinquished.map(holding -> holding.parcel().withBudget(getBudget(deed, level)))
                .orElseGet(stone::getLand);
        ClaimRequest request = requestFor(deed, player, land);
        Outcome outcome = relinquished.isPresent()
                ? Claims.service().reclaim(relinquished.get().estate().id(), request) : Claims.service().claim(request);
        if (!outcome.isOk()) {
            if (relinquished.isPresent()) {
                return refuseReclaim(player, deed, land, outcome);
            }
            if (outcome.refusal() == Refusal.STRUCTURE) {
                PlayerMessageHelper.sendFailure(player, "deed.claim.structure_denied");
            } else {
                ClaimMessages.refuse(player, "deed.claim.unable_to_claim", outcome);
            }
            return InteractionResult.FAIL;
        }

        if (player.isCreative()) {
            player.setItemInHand(hand, ItemStack.EMPTY);
        } else {
            deed.shrink(1);
        }
        level.removeBlock(pos, false);
        CMLNetwork.sendClaimCelebration(player, land, pos);
        CelebrationHelper.spawnFireworks(level, outcome.estate().type(), land);
        PlayerMessageHelper.sendSuccess(player, "deed.claim.success", "deed.claim.success.detail",
                Coords.of(land.footprint().bounds().minX(), land.minY(), land.footprint().bounds().minZ()).toShortString(),
                sizeOf(land).toShortString());
        if (outcome.warning()) {
            PlayerMessageHelper.sendWarning(player, "deed.claim.structure_warning");
        }
        return InteractionResult.CONSUME;
    }

    private InteractionResult refuseReclaim(Player player, ItemStack deed, Parcel parcel, Outcome outcome) {
        if (outcome.reason().orElse(null) != Reason.DEED_TOO_SMALL) {
            ClaimMessages.refuse(player, "deed.claim.unable_to_claim", outcome);
        } else {
            PlayerMessageHelper.sendFailure(player, "deed.claim.insufficient_size", "deed.claim.insufficient_size.detail",
                    ModUtil.getSize(getSize(deed)).toShortString(), sizeOf(parcel).toShortString());
        }
        return InteractionResult.FAIL;
    }

    private static ICoords sizeOf(Parcel parcel) {
        Bounds bounds = parcel.footprint().bounds();
        return Coords.of(bounds.width(), parcel.height(), bounds.length());
    }

    // ------------------------------------------------------------------ tooltip

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {

        super.appendHoverText(stack, context, tooltip, flag);

        appendUsageHoverText(stack, context.level(), tooltip, flag);
        appendDetailsHoverText(stack, context.level(), tooltip, flag);

        // how to use
        LangUtil.appendAdvancedHoverText(tooltip, tt -> {
            appendHowToHoverText(stack, context.level(), tooltip, flag);
        });
    }

    public void appendUsageHoverText(ItemStack stack, Level world, List<Component> tooltip, TooltipFlag flag) {

    }

    public void appendDetailsHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(LangUtil.tooltip("deed.type"), ChatFormatting.BLUE + getParcelType().name())); //stack.getTag().getString(Deed.PARCEL_TYPE)));

        appendSizeHoverText(stack, level, tooltip, flag);
    }

    public void appendSizeHoverText(ItemStack stack, Level world, List<Component> tooltip, TooltipFlag flag) {
        Box size = getSize(stack);
        tooltip.add(Component.translatable(LangUtil.tooltip("deed.size"), ChatFormatting.BLUE + ModUtil.getSize(size).toShortString()));
        tooltip.add(Component.literal(LangUtil.INDENT2).append(Component.literal("X: ").append(Component.literal(String.valueOf(size.getMaxCoords().getX() - size.getMinCoords().getX() + 1)).withStyle(ChatFormatting.AQUA))));
        tooltip.add(Component.literal(LangUtil.INDENT2).append(Component.literal("Up: ").append(Component.literal(String.valueOf(size.getMaxCoords().getY()+1)).withStyle(ChatFormatting.AQUA))));
        tooltip.add(Component.literal(LangUtil.INDENT2).append(Component.literal("Down: ").append(Component.literal(String.valueOf(Math.abs(size.getMinCoords().getY()))).withStyle(ChatFormatting.AQUA))));
        tooltip.add(Component.literal(LangUtil.INDENT2).append(Component.literal("Z: ").append(Component.literal(String.valueOf(size.getMaxCoords().getZ() - size.getMinCoords().getZ() + 1)).withStyle(ChatFormatting.AQUA))));
    }

    public void appendHowToHoverText(ItemStack stack, Level world, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal(LangUtil.NEWLINE));
        // howto may be multiple lines, so separate on ~ and add to tooltip
        Component lore = Component.translatable(LangUtil.tooltip("deed.howto"));
        for (String s : lore.getString().split("~")) {
            tooltip.add(Component.literal(LangUtil.INDENT2)
                    .append(Component.translatable(s)).withStyle(ChatFormatting.DARK_PURPLE).withStyle(ChatFormatting.ITALIC));
        }
        tooltip.add(Component.literal(LangUtil.NEWLINE));
    }
}
