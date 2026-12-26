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
package mod.gottsch.neo.claimmyland.client.claim;

import mod.gottsch.neo.claimmyland.core.claim.ClaimRequest;
import mod.gottsch.neo.claimmyland.core.claim.ClaimRules;
import mod.gottsch.neo.claimmyland.core.claim.EstateStore;
import mod.gottsch.neo.claimmyland.core.claim.EstateType;
import mod.gottsch.neo.claimmyland.core.claim.Holding;
import mod.gottsch.neo.claimmyland.core.claim.Parcel;
import mod.gottsch.neo.claimmyland.core.claim.Placing;
import mod.gottsch.neo.claimmyland.core.claim.Problem;
import mod.gottsch.neo.claimmyland.core.claim.Verdict;
import mod.gottsch.neo.claimmyland.network.PreviewPacket.Preview;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Land that this player is about to claim, and what the rules say about it right now.
 *
 * @param type    what it would become, or what comes closest if it is refused
 * @param verdict what the rules have against it
 *
 * @author Mark Gottschling on 12/23/2026
 */
public record ClientPreview(UUID id, Preview preview, EstateType type, Verdict verdict) {

    static ClientPreview judge(UUID id, Preview preview, EstateStore store, ClaimRules rules) {
        ClaimRequest request = preview.request();
        if (preview.reclaims() != null) {
            Optional<Holding> land = store.parcel(preview.reclaims());
            // without the land, a claim update is still on its way
            return new ClientPreview(id, preview, EstateType.CITIZEN, land.map(holding -> rules.reclaim(store,
                    holding.estate(), request.tool(), request.deedNationId(), request.parcel().budget()))
                    .orElse(new Verdict(List.of())));
        }
        Placing placing = rules.place(store, request);
        return new ClientPreview(id, preview, placing.isOk() ? placing.type() : typeOf(request.tool()),
                rules.preview(store, request));
    }

    private static EstateType typeOf(ClaimRequest.Tool tool) {
        return switch (tool) {
            case PERSONAL_DEED -> EstateType.PERSONAL;
            case CITIZEN_DEED, CITIZEN_MARKER -> EstateType.CITIZEN;
            case NATION_DEED -> EstateType.NATION;
            case PARK_DEED -> EstateType.PARK;
            case ZONE_MARKER -> EstateType.ZONE;
        };
    }

    public Parcel land() {
        return preview.request().parcel();
    }

    public boolean isRefused() {
        return preview.isRefused() || !verdict.isOk();
    }

    /** The estates that the land runs into or comes too close to. */
    public Set<UUID> inTheWay() {
        return verdict.problems().stream().map(Problem::otherId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }
}
