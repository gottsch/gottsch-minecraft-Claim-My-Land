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

import mod.gottsch.neo.claimmyland.core.claim.AccessList;
import mod.gottsch.neo.claimmyland.core.claim.AccessPolicy;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.EstateFlag;
import mod.gottsch.neo.claimmyland.core.claim.EstateType;
import mod.gottsch.neo.claimmyland.core.claim.Holding;
import mod.gottsch.neo.claimmyland.core.config.Config;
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
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/**
 * Decides what may happen to claimed land. Every event handler works out <b>which block is affected</b>,
 * which is not always the one that was clicked, and asks here.
 *
 * @author Mark Gottschling on 12/22/2026
 */
public final class Protection {

    /**
     * What is about to happen to a block. Each can be switched off in the server config.
     *
     * @author Mark Gottschling on 12/22/2026
     */
    public enum Action {
        BREAK(config -> config.enableBlockBreakEvent),
        PLACE(config -> config.enableEntityPlaceEvent),
        MULTI_PLACE(config -> config.enableEntityMultiPlaceEvent),
        /** Stripping logs, making paths, tilling. */
        MODIFY(config -> config.enableBlockToolInteractEvent),
        USE_BLOCK(config -> config.enableRightClickBlockEvent),
        USE_ITEM(config -> config.enableRightClickItemEvent),
        TRAMPLE(config -> config.enableFarmlandTrampleEvent),
        CHORUS_FRUIT(config -> config.enableChorusFruitTeleport),
        ENDER_PEARL(config -> config.enableEnderpearlTeleport),
        MOB_BREAK(config -> config.enableLivingDestroyBlockEvent),
        PISTON(config -> config.enablePistionEvent),
        EXPLOSION(config -> config.enableExplosionDetonateEvent);

        private final Function<Config.Protection, ModConfigSpec.BooleanValue> setting;

        Action(Function<Config.Protection, ModConfigSpec.BooleanValue> setting) {
            this.setting = setting;
        }

        private boolean isProtectedAgainst() {
            return setting.apply(Config.SERVER.protection).get();
        }
    }

    private Protection() {
    }

    /** The land that protects a block, if any does. Excluded dimensions have no protection. */
    public static Optional<Holding> at(Level level, BlockPos pos) {
        // most blocks are not claimed, so the dimension is only looked at when it matters
        return level.isClientSide() ? Optional.empty()
                : Claims.at(level, pos).filter(holding -> !Claims.isExcluded(holding.parcel().dimension()));
    }

    // ------------------------------------------------------------------ what players do

    public static boolean allows(Action action, Player player, Level level, BlockPos pos) {
        return allows(action, player, level, pos, null, ItemStack.EMPTY);
    }

    /**
     * @param state the block that is used, or null if none is
     * @param held  the item that is used
     */
    public static boolean allows(Action action, Player player, Level level, BlockPos pos, BlockState state,
                                 ItemStack held) {
        Optional<Holding> holding = at(level, pos);
        if (holding.isEmpty() || !action.isProtectedAgainst() || Claims.isOperator(player)) {
            return true;
        }
        Estate estate = holding.get().estate();
        return mayBuild(estate, player.getUUID()) || switch (action) {
            // an allowed item opens nothing, or a book would open every chest
            case USE_BLOCK -> state != null && isListed(estate.access(), state);
            case USE_ITEM -> isListed(estate.access(), held);
            // a nation is open to travellers, unless its owner says otherwise
            case ENDER_PEARL -> estate.access().flag(EstateFlag.ALLOW_TELEPORT_IN)
                    .orElse(estate.type() == EstateType.NATION);
            default -> false;
        };
    }

    /** Whether the owner lets everyone use an item here. That says nothing about the block it is used on. */
    public static boolean isAllowedItem(Level level, BlockPos pos, ItemStack held) {
        return at(level, pos).filter(holding -> !isListed(holding.estate().access(), held)).isEmpty();
    }

    /** The owner and the friends on the whitelist. Land without an owner is a park, and only ops build there. */
    public static boolean mayBuild(Estate estate, UUID playerId) {
        return playerId.equals(estate.ownerId()) || estate.access().players().contains(playerId);
    }

    private static boolean isListed(AccessPolicy access, BlockState state) {
        return isListed(access, state.getBlockHolder(), Registries.BLOCK, AccessList.BLOCK_TAGS, AccessList.BLOCKS);
    }

    private static boolean isListed(AccessPolicy access, ItemStack held) {
        return !held.isEmpty()
                && isListed(access, held.getItemHolder(), Registries.ITEM, AccessList.ITEM_TAGS, AccessList.ITEMS);
    }

    private static <T> boolean isListed(AccessPolicy access, Holder<T> holder, ResourceKey<Registry<T>> registry,
                                        AccessList tags, AccessList names) {
        for (String name : access.list(names)) {
            ResourceLocation id = ResourceLocation.tryParse(name);
            if (id != null && holder.is(id)) {
                return true;
            }
        }
        for (String name : access.list(tags)) {
            ResourceLocation id = ResourceLocation.tryParse(name);
            if (id != null && holder.is(TagKey.create(registry, id))) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ what the world does

    /** For whatever has no player behind it: mobs, dispensers, explosions. */
    public static boolean allows(Action action, Level level, BlockPos pos) {
        return at(level, pos).isEmpty() || !action.isProtectedAgainst();
    }

    /** Whether a piston may move a block. It may within an estate, and between estates of one owner. */
    public static boolean allowsPiston(Level level, BlockPos piston, BlockPos moved) {
        Optional<Holding> target = at(level, moved);
        if (target.isEmpty() || !Action.PISTON.isProtectedAgainst()) {
            return true;
        }
        Estate estate = target.get().estate();
        return at(level, piston).map(Holding::estate)
                .filter(own -> own.id().equals(estate.id())
                        || own.ownerId() != null && own.ownerId().equals(estate.ownerId()))
                .isPresent();
    }

    public static boolean allowsSpawn(EntityType<?> type, Level level, BlockPos pos) {
        return at(level, pos).map(holding -> isListed(holding.estate().access(), type.builtInRegistryHolder(),
                Registries.ENTITY_TYPE, AccessList.ENTITY_SPAWN_TAGS, AccessList.ENTITY_SPAWNS)).orElse(true);
    }
}
