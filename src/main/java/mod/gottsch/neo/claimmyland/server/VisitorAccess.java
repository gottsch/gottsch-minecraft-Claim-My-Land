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
import mod.gottsch.neo.claimmyland.core.claim.AccessPolicy;
import mod.gottsch.neo.claimmyland.core.claim.BlockException;
import mod.gottsch.neo.claimmyland.core.claim.BlockSpot;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.Holding;
import mod.gottsch.neo.claimmyland.core.claim.Visitors;
import mod.gottsch.neo.claimmyland.core.tags.ModTags;
import mod.gottsch.neo.claimmyland.server.service.Actor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

/**
 * What visitors may use on claimed land. {@link Protection} asks this for everyone who may not build there.
 *
 * @author Mark Gottschling on 12/23/2026
 */
public final class VisitorAccess {

    private VisitorAccess() {
    }

    // ------------------------------------------------------------------ what is allowed

    static boolean mayUse(Estate estate, Player player, Level level, BlockPos pos, BlockState state) {
        return include(visitors(estate.access(), level, pos, state), estate, player);
    }

    static boolean mayUse(Estate estate, Player player, ItemStack item) {
        return !item.isEmpty() && include(visitors(estate.access(), item), estate, player);
    }

    /** Creatures have no owner to ask about, so it is either all or none of them. */
    static boolean maySpawn(Estate estate, EntityType<?> type) {
        return visitors(estate.access(), AccessKind.CREATURE, type.builtInRegistryHolder(), Registries.ENTITY_TYPE,
                AccessGroups.of(type)) == Visitors.EVERYONE;
    }

    /** Such as books and maps. They do nothing to the land, so no owner has to allow them. */
    static boolean isHarmless(ItemStack item) {
        return item.is(ModTags.Items.ACCESS_ALWAYS);
    }

    private static boolean include(Visitors visitors, Estate estate, Player player) {
        return visitors.include(visitors == Visitors.CITIZENS && Claims.store().isCitizen(player.getUUID(), estate));
    }

    /** Which visitors may use a block. The most exact rule counts. */
    public static Visitors visitors(AccessPolicy access, Level level, BlockPos pos, BlockState state) {
        return exception(access, level, pos, state).map(BlockException::visitors)
                .orElseGet(() -> visitors(access, AccessKind.BLOCK, state.getBlockHolder(), Registries.BLOCK,
                        AccessGroups.of(level, pos, state)));
    }

    public static Visitors visitors(AccessPolicy access, ItemStack item) {
        return visitors(access, AccessKind.ITEM, item.getItemHolder(), Registries.ITEM,
                AccessGroups.of(item).orElse(null));
    }

    private static <T> Visitors visitors(AccessPolicy access, AccessKind kind, Holder<T> holder,
                                         ResourceKey<Registry<T>> registry, AccessGroup group) {
        Predicate<String> isTagged = tag -> {
            ResourceLocation id = ResourceLocation.tryParse(tag);
            return id != null && holder.is(TagKey.create(registry, id));
        };
        return access.visitors(kind, holder.getRegisteredName(), isTagged, group);
    }

    // ------------------------------------------------------------------ exceptions for one block

    /** The exception for this very block, or for its other half. */
    public static Optional<BlockException> exception(AccessPolicy access, Level level, BlockPos pos,
                                                     BlockState state) {
        if (access.blocks().isEmpty()) {
            return Optional.empty();
        }
        return Stream.concat(Stream.of(pos), otherHalf(pos, state).stream())
                .flatMap(half -> Optional.ofNullable(access.blocks().get(spot(level, half))).stream())
                .filter(exception -> exception.isFor(id(state), AccessGroups.of(level, pos, state)))
                // two chests with one each can only end up as one if somebody replaces them by command
                .reduce((a, b) -> a.visitors().orStricter(b.visitors()) == a.visitors() ? a : b);
    }

    /** The policy with an exception for this very block, or without the one it has if visitors is null. */
    public static AccessPolicy withException(AccessPolicy access, Level level, BlockPos pos, BlockState state,
                                             Visitors visitors) {
        AccessPolicy changed = access;
        for (BlockPos half : otherHalf(pos, state).stream().toList()) {
            changed = changed.withBlock(spot(level, half), null);
        }
        return changed.withBlock(spot(level, pos), visitors == null ? null
                : new BlockException(id(state), AccessGroups.of(level, pos, state), visitors));
    }

    /** The other block of a door, a bed or a double chest. */
    static Optional<BlockPos> otherHalf(BlockPos pos, BlockState state) {
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            return Optional.of(state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER
                    ? pos.above() : pos.below());
        }
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            if (state.hasProperty(BlockStateProperties.BED_PART)) {
                return Optional.of(pos.relative(BedBlock.getConnectedDirection(state)));
            }
            if (isDoubleChest(state)) {
                return Optional.of(pos.relative(ChestBlock.getConnectedDirection(state)));
            }
        }
        return Optional.empty();
    }

    private static boolean isDoubleChest(BlockState state) {
        return state.hasProperty(BlockStateProperties.CHEST_TYPE)
                && state.getValue(BlockStateProperties.CHEST_TYPE) != ChestType.SINGLE;
    }

    /** A player is about to break a block. Its exception goes with it. */
    public static void blockBroken(Level level, BlockPos pos, BlockState state) {
        edit(level, pos, access -> {
            Optional<BlockException> exception = exception(access, level, pos, state);
            AccessPolicy without = withException(access, level, pos, state, null);
            // the other half of a double chest stays behind as a chest, and the exception with it
            return exception.isPresent() && isDoubleChest(state)
                    ? without.withBlock(spot(level, otherHalf(pos, state).orElseThrow()), exception.get()) : without;
        });
    }

    /**
     * A block has been put where there was none. It is not the one that an exception was made for, which may
     * have gone in any other way. Waxing a copper door also counts as placing, but does not come here.
     */
    public static void blockPlaced(Level level, BlockPos pos) {
        edit(level, pos, access -> access.withBlock(spot(level, pos), null));
    }

    private static void edit(Level level, BlockPos pos, UnaryOperator<AccessPolicy> change) {
        Optional<Estate> estate = Claims.at(level, pos).map(Holding::estate)
                .filter(land -> !land.access().blocks().isEmpty());
        estate.ifPresent(land -> Claims.service().editAccess(new Actor(land.ownerId(), true), land.id(), change));
    }

    public static BlockSpot spot(Level level, BlockPos pos) {
        return new BlockSpot(Claims.dimension(level), pos.getX(), pos.getY(), pos.getZ());
    }

    private static String id(BlockState state) {
        return state.getBlockHolder().getRegisteredName();
    }
}
