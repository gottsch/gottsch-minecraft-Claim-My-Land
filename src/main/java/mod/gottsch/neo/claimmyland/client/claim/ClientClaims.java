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

import mod.gottsch.neo.claimmyland.core.claim.ClaimRules;
import mod.gottsch.neo.claimmyland.core.claim.ClaimSettings;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.EstateChange;
import mod.gottsch.neo.claimmyland.core.claim.EstateStore;
import mod.gottsch.neo.claimmyland.core.claim.EstateType;
import mod.gottsch.neo.claimmyland.core.claim.Holding;
import mod.gottsch.neo.claimmyland.core.claim.Parcel;
import mod.gottsch.neo.claimmyland.network.ClaimSettingsPacket;
import mod.gottsch.neo.claimmyland.network.EstateInfo;
import mod.gottsch.neo.claimmyland.network.EstateSnapshotPacket;
import mod.gottsch.neo.claimmyland.network.EstateUpdatePacket;
import mod.gottsch.neo.claimmyland.network.PreviewPacket;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * What the server has told this client about claims. The HUD, the map and the borders all read from here, and
 * nothing else is kept anywhere. Only for the client's main thread.
 *
 * @author Mark Gottschling on 12/23/2026
 */
public final class ClientClaims {

    private static ClientClaims current = new ClientClaims();

    private final EstateStore store = new EstateStore();
    private final Map<UUID, EstateInfo> infos = new HashMap<>();
    /** The parts of a snapshot that is still coming in. */
    private final List<EstateInfo> incoming = new ArrayList<>();
    private final Map<UUID, PreviewPacket.Preview> previews = new LinkedHashMap<>();
    private List<ClientPreview> judged = List.of();
    private ClaimSettingsPacket settings;
    private int version;
    private boolean isOutdated;

    /** What this client knows. Another object after it has left a server. */
    public static ClientClaims get() {
        return current;
    }

    /** Forgets everything, when leaving a server. */
    public static void reset() {
        current = new ClientClaims();
    }

    // ------------------------------------------------------------------ what the server says

    public void accept(ClaimSettingsPacket packet) {
        settings = packet;
        changed();
    }

    public void accept(EstateSnapshotPacket packet) {
        if (packet.isFirst()) {
            incoming.clear();
        }
        incoming.addAll(packet.estates());
        if (packet.isLast()) {
            store.load(incoming.stream().map(EstateInfo::estate).toList());
            infos.clear();
            incoming.forEach(info -> infos.put(info.estate().id(), info));
            incoming.clear();
            isOutdated = false;
            changed();
        }
    }

    /**
     * @return false if the change does not fit what is known here. Nothing has changed then, and only a new
     *         snapshot helps
     */
    public boolean accept(EstateUpdatePacket packet) {
        for (EstateInfo info : packet.put()) {
            Estate known = store.get(info.estate().id()).orElse(null);
            // every change is sent, so a gap means that something was lost
            if (known != null && info.estate().revision() != known.revision() + 1) {
                isOutdated = true;
                return false;
            }
        }
        try {
            store.replay(new EstateChange(packet.put().stream().map(EstateInfo::estate).toList(),
                    Set.copyOf(packet.remove())));
        } catch (IllegalArgumentException e) {
            isOutdated = true;
            return false;
        }
        packet.remove().forEach(infos::remove);
        packet.put().forEach(info -> infos.put(info.estate().id(), info));
        changed();
        return true;
    }

    public void accept(PreviewPacket packet) {
        if (packet.preview() == null) {
            previews.remove(packet.id());
        } else {
            previews.put(packet.id(), packet.preview());
        }
        changed();
    }

    private void changed() {
        version++;
        // a preview may be in someone's way by now, or no longer. Once its land is claimed, it is over
        judged = settings == null ? List.of() : previews.entrySet().stream()
                .filter(entry -> store.parcel(entry.getValue().request().parcel().id()).isEmpty())
                .map(entry -> ClientPreview.judge(entry.getKey(), entry.getValue(), store,
                        new ClaimRules(settings.settings())))
                .toList();
    }

    // ------------------------------------------------------------------ asking

    /** Goes up with every change, so that what was worked out from here can tell whether it still holds. */
    public int version() {
        return version;
    }

    /** False until the server has said anything, which it does not if it lacks the mod. */
    public boolean isKnown() {
        return settings != null;
    }

    /** Whether a change did not fit. Then this stays as it was until there is a new snapshot. */
    public boolean isOutdated() {
        return isOutdated;
    }

    public Collection<EstateInfo> estates() {
        return infos.values();
    }

    public Optional<EstateInfo> estate(UUID estateId) {
        return Optional.ofNullable(infos.get(estateId));
    }

    /** What a block belongs to. Inside a nation, that is the citizen or zone if there is one. */
    public Optional<Holding> find(String dimension, int x, int y, int z) {
        return isKnown() && !settings.excluded().contains(dimension) ? store.find(dimension, x, y, z)
                : Optional.empty();
    }

    /** What lies on a map at a block, whatever its height. */
    public Optional<Holding> findOnMap(String dimension, int x, int z) {
        Holding best = null;
        for (EstateInfo info : infos.values()) {
            Estate estate = info.estate();
            for (Parcel parcel : estate.parcels()) {
                if (parcel.dimension().equals(dimension) && parcel.footprint().contains(x, z)
                        && (best == null || isAbove(estate, parcel, best))) {
                    best = new Holding(estate, parcel);
                }
            }
        }
        return Optional.ofNullable(best);
    }

    private static boolean isAbove(Estate estate, Parcel parcel, Holding other) {
        int difference = depth(estate.type()) - depth(other.estate().type());
        return difference > 0 || difference == 0 && parcel.maxY() > other.parcel().maxY();
    }

    private static int depth(EstateType type) {
        return switch (type) {
            case NATION -> 0;
            case ZONE -> 1;
            default -> 2;
        };
    }

    /** Whether the server would not let this player break a block here. */
    public boolean isBreakRefused(String dimension, int x, int y, int z) {
        return isKnown() && !settings.breaksEverything() && find(dimension, x, y, z)
                .filter(holding -> !infos.get(holding.estate().id()).mayBuild()).isPresent();
    }

    /** The name of the nation that a zone or citizen belongs to. */
    public Optional<String> nationName(Estate estate) {
        return estate.nationId() == null ? Optional.empty() : store.get(estate.nationId()).map(Estate::name);
    }

    /** The settings that the rules need. Only once {@link #isKnown}. */
    public ClaimSettings settings() {
        return settings.settings();
    }

    public boolean showsEntryTitles() {
        return settings != null && settings.showEntryTitles();
    }

    public List<ClientPreview> previews() {
        return judged;
    }

    /** Whether everything worked out from the estates is right. For tests. */
    public List<String> verify() {
        return store.verify();
    }
}
