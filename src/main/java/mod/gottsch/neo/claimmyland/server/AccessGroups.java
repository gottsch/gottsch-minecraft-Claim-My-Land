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

import mod.gottsch.neo.claimmyland.core.claim.AccessGroup;
import mod.gottsch.neo.claimmyland.core.claim.AccessKind;
import mod.gottsch.neo.claimmyland.core.tags.ModTags;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MinecartItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BrewingStandBlock;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CartographyTableBlock;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EnchantingTableBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.GrindstoneBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.LoomBlock;
import net.minecraft.world.level.block.StonecutterBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.Tags;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Sorts blocks, items and creatures into the groups that owners switch on and off. A tag such as
 * claimmyland:access/doors decides first, so a mod pack can move anything. What has none is sorted by what it
 * is, which also works for modded blocks that build on those of the game.
 *
 * @author Mark Gottschling on 12/23/2026
 */
public final class AccessGroups {

    private AccessGroups() {
    }

    public static AccessGroup of(Level level, BlockPos pos, BlockState state) {
        return tagged(AccessKind.BLOCK, group -> state.is(ModTags.Blocks.access(group)))
                .orElseGet(() -> sort(level, pos, state));
    }

    private static AccessGroup sort(Level level, BlockPos pos, BlockState state) {
        Block block = state.getBlock();
        if (block instanceof DoorBlock || block instanceof TrapDoorBlock || block instanceof FenceGateBlock
                || state.is(BlockTags.DOORS) || state.is(BlockTags.TRAPDOORS) || state.is(BlockTags.FENCE_GATES)) {
            return AccessGroup.DOORS;
        }
        if (block instanceof ButtonBlock || block instanceof LeverBlock || state.is(BlockTags.BUTTONS)) {
            return AccessGroup.BUTTONS;
        }
        if (block instanceof BedBlock || state.is(BlockTags.BEDS)) {
            return AccessGroup.SEATS;
        }
        // before storage, since furnaces and brewing stands have an inventory too
        if (block instanceof CraftingTableBlock || block instanceof AbstractFurnaceBlock || block instanceof AnvilBlock
                || block instanceof BrewingStandBlock || block instanceof CartographyTableBlock
                || block instanceof EnchantingTableBlock || block instanceof GrindstoneBlock
                || block instanceof LoomBlock || block instanceof StonecutterBlock
                || state.is(Tags.Blocks.PLAYER_WORKSTATIONS_CRAFTING_TABLES)
                || state.is(Tags.Blocks.PLAYER_WORKSTATIONS_FURNACES)) {
            return AccessGroup.CRAFTING;
        }
        if (block instanceof EnderChestBlock || state.is(Tags.Blocks.CHESTS) || state.is(Tags.Blocks.BARRELS)
                || state.is(BlockTags.SHULKER_BOXES) || hasInventory(level, pos, state)) {
            return AccessGroup.STORAGE;
        }
        // modded doors and gates that are not built on those of the game. After storage, since barrels open too
        return state.hasProperty(BlockStateProperties.OPEN) ? AccessGroup.DOORS : AccessGroup.OTHER;
    }

    private static boolean hasInventory(Level level, BlockPos pos, BlockState state) {
        BlockEntity entity = level.getBlockEntity(pos);
        return entity instanceof Container
                || level.getCapability(Capabilities.ItemHandler.BLOCK, pos, state, entity, null) != null;
    }

    /** Empty for most items. Those are only allowed by an exception. */
    public static Optional<AccessGroup> of(ItemStack item) {
        return tagged(AccessKind.ITEM, group -> item.is(ModTags.Items.access(group)))
                .or(() -> item.getItem() instanceof BoatItem || item.getItem() instanceof MinecartItem
                        ? Optional.of(AccessGroup.VEHICLES) : Optional.empty());
    }

    public static AccessGroup of(EntityType<?> type) {
        return tagged(AccessKind.CREATURE, group -> type.is(ModTags.Entities.access(group)))
                .orElseGet(() -> type.getCategory() == MobCategory.MONSTER ? AccessGroup.MONSTERS
                        // the game puts villagers and golems there, and no other creature
                        : type.getCategory() == MobCategory.MISC ? AccessGroup.VILLAGERS : AccessGroup.ANIMALS);
    }

    private static Optional<AccessGroup> tagged(AccessKind kind, Predicate<AccessGroup> isTagged) {
        return GROUPS.stream().filter(group -> group.kind() == kind && isTagged.test(group)).findFirst();
    }

    private static final List<AccessGroup> GROUPS = Arrays.asList(AccessGroup.values());
}
