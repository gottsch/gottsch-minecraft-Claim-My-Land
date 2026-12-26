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
package mod.gottsch.neo.claimmyland.network;

import mod.gottsch.neo.claimmyland.core.claim.AccessPolicy;
import mod.gottsch.neo.claimmyland.core.claim.BorderMark;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.server.persist.EstateCodecs;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.List;
import java.util.UUID;

/**
 * What one player is told about an estate. The lists of friends and settings stay on the server.
 *
 * @param estate    with the player as its only border viewer if they are to see its border
 * @param ownerName empty if there is no owner, or no one knows the name
 * @param mayBuild  whether the player is the owner or a friend
 *
 * @author Mark Gottschling on 12/23/2026
 */
public record EstateInfo(Estate estate, String ownerName, boolean mayBuild) {

    public static final StreamCodec<RegistryFriendlyByteBuf, EstateInfo> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.fromCodecTrusted(EstateCodecs.ESTATE), EstateInfo::estate,
            ByteBufCodecs.STRING_UTF8, EstateInfo::ownerName,
            ByteBufCodecs.BOOL, EstateInfo::mayBuild,
            EstateInfo::new);

    public static EstateInfo of(Estate estate, UUID playerId, String ownerName, boolean mayBuild) {
        // a border stone shows the border to whoever placed it, and to the owner, who need not know whose it is
        List<BorderMark> marks = estate.borderMarksFor(playerId).stream()
                .map(mark -> new BorderMark(playerId, mark.parcelId(), mark.y())).toList();
        return new EstateInfo(estate.withAccess(AccessPolicy.NONE.withNationAccess(estate.access().nationAccess()))
                .withBorderMarks(marks), ownerName, mayBuild);
    }

    public boolean showsBorder() {
        return !estate.borderMarks().isEmpty();
    }
}
