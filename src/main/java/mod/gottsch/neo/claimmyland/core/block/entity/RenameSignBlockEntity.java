/*
 * This file is part of  Claim My Land.
 * Copyright (c) 2026 Mark Gottschling (gottsch)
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
package mod.gottsch.neo.claimmyland.core.block.entity;

import mod.gottsch.neo.claimmyland.core.block.RenameSignBlock;
import mod.gottsch.neo.claimmyland.core.command.helper.PlayerMessageHelper;
import mod.gottsch.neo.claimmyland.server.ClaimMessages;
import mod.gottsch.neo.claimmyland.server.Claims;
import mod.gottsch.neo.claimmyland.server.service.Actor;
import mod.gottsch.neo.claimmyland.server.service.Outcome;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.FilteredText;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.UUID;

/**
 * Block entity for {@link RenameSignBlock}. Captures the parcel ID and owner
 * player ID when the rename workflow is initiated by {@link BorderStoneBlock#useItemOn},
 * then executes the rename when the player submits the sign editor via
 * {@link #updateText}.
 *
 * <p>Lifecycle:
 * <ol>
 *   <li>Block placed programmatically by {@code BorderStoneBlock.useItemOn}.</li>
 *   <li>{@code parcelId} and {@code ownerPlayerId} set immediately after placement.</li>
 *   <li>Sign editor opened for the owner player.</li>
 *   <li>Player submits — vanilla fires {@code ServerboundSignUpdatePacket} →
 *       {@link #updateText} is called on the server.</li>
 *   <li>{@code updateText} renames the parcel, syncs to tracking players, sends
 *       a feedback message, and removes this block from the world.</li>
 * </ol>
 *
 * <p>The two UUIDs are persisted so that a server restart between placement and
 * submission (unlikely but possible) does not silently corrupt world state.
 *
 * @author Mark Gottschling on Apr 16, 2026
 */
public class RenameSignBlockEntity extends SignBlockEntity {

    private static final String TAG_PARCEL_ID = "ParcelId";
    private static final String TAG_OWNER_PLAYER_ID = "OwnerPlayerId";

    /** The parcel whose name will be updated when the sign is submitted. */
    private UUID parcelId;

    /** The UUID of the player who initiated the rename. Used to verify ownership and send feedback. */
    private UUID ownerPlayerId;

    public RenameSignBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RENAME_SIGN_BLOCK_ENTITY.get(), pos, state);
    }

    // -------------------------------------------------------------------------
    // Core rename logic
    // -------------------------------------------------------------------------

    @Override
    public void updateSignText(Player player, boolean isFrontText, List<FilteredText> filteredText) {
        // Let vanilla commit the text first
        super.updateSignText(player, isFrontText, filteredText);

        if (!(level instanceof ServerLevel serverLevel)) return;

        // Build name directly from filteredText parameter — raw player input,
        // no dependency on SignText state readback
        // the sign is only there to type on
        serverLevel.removeBlock(getBlockPos(), false);
        ServerPlayer owner = ownerPlayerId == null ? null
                : serverLevel.getServer().getPlayerList().getPlayer(ownerPlayerId);
        if (owner == null || parcelId == null) {
            return;
        }
        String newName = buildName(filteredText);
        Outcome outcome = Claims.service().renameParcel(Actor.player(ownerPlayerId), parcelId, newName);
        if (outcome.isOk()) {
            PlayerMessageHelper.sendSuccess(owner, "parcel.rename.sign.success", (Object) newName);
        } else {
            ClaimMessages.refuse(owner, "parcel.rename.failure", outcome);
        }
    }

    /**
     * Concatenates all non-empty lines from the sign text with a single space,
     * trimming leading/trailing whitespace from each line and the result.
     *
     * @param filteredText the text submitted by the player
     * @return the concatenated name, or an empty string if all lines were blank
     */
    private static String buildName(List<FilteredText> filteredText) {
        StringBuilder sb = new StringBuilder();
        for (FilteredText ft : filteredText) {
            String line = ft.raw().trim();
            if (!line.isEmpty()) {
                if (!sb.isEmpty()) sb.append(" ");
                sb.append(line);
            }
        }
        return sb.toString().trim();
    }

    // -------------------------------------------------------------------------
    // Persistence
    // -------------------------------------------------------------------------

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.saveAdditional(tag, provider);
        if (parcelId != null) tag.putUUID(TAG_PARCEL_ID, parcelId);
        if (ownerPlayerId != null) tag.putUUID(TAG_OWNER_PLAYER_ID, ownerPlayerId);
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);
        if (tag.hasUUID(TAG_PARCEL_ID)) parcelId = tag.getUUID(TAG_PARCEL_ID);
        if (tag.hasUUID(TAG_OWNER_PLAYER_ID)) ownerPlayerId = tag.getUUID(TAG_OWNER_PLAYER_ID);
    }

    // -------------------------------------------------------------------------
    // Accessors
    // -------------------------------------------------------------------------

    public UUID getParcelId() { return parcelId; }
    public void setParcelId(UUID parcelId) { this.parcelId = parcelId; }

    public UUID getOwnerPlayerId() { return ownerPlayerId; }
    public void setOwnerPlayerId(UUID ownerPlayerId) { this.ownerPlayerId = ownerPlayerId; }
}