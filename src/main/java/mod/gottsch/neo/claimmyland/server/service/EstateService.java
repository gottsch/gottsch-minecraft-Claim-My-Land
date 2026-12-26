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
package mod.gottsch.neo.claimmyland.server.service;

import mod.gottsch.neo.claimmyland.core.claim.AccessPolicy;
import mod.gottsch.neo.claimmyland.core.claim.BorderMark;
import mod.gottsch.neo.claimmyland.core.claim.ClaimRequest;
import mod.gottsch.neo.claimmyland.core.claim.ClaimRules;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.EstateChange;
import mod.gottsch.neo.claimmyland.core.claim.EstateStore;
import mod.gottsch.neo.claimmyland.core.claim.EstateType;
import mod.gottsch.neo.claimmyland.core.claim.Holding;
import mod.gottsch.neo.claimmyland.core.claim.Parcel;
import mod.gottsch.neo.claimmyland.core.claim.Placing;
import mod.gottsch.neo.claimmyland.core.claim.Problem;
import mod.gottsch.neo.claimmyland.core.claim.Verdict;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/**
 * The only way to change estates. Commands, deeds, tools and screens all come here.
 * <p>
 * Every request goes the same way: is the player allowed to, do the rules allow it, then the whole
 * change at once, and then everybody who needs to know is told. A request that is refused has changed
 * nothing.
 *
 * @author Mark Gottschling on 12/22/2026
 */
public final class EstateService {

    /** Is told about every change, after it was made. */
    @FunctionalInterface
    public interface Listener {
        /**
         * @param before the estates as they were. New ones are missing
         * @param after  the estates as they are now. Deleted ones are missing
         */
        void changed(Map<UUID, Estate> before, Map<UUID, Estate> after);
    }

    private final EstateStore store;
    private final ServerRules server;
    private final Listener listener;

    public EstateService(EstateStore store, ServerRules server, Listener listener) {
        this.store = store;
        this.server = server;
        this.listener = listener;
    }

    // ------------------------------------------------------------------ claiming

    /**
     * Claims land as a new estate. What it becomes depends on the tool and on where it is. A deed gives
     * the land to whoever uses it, and a marker gives it to the owner of the nation.
     */
    public Outcome claim(ClaimRequest request) {
        return claim(request, true);
    }

    /** What {@link #claim} would say. Nothing is changed. */
    public Outcome tryClaim(ClaimRequest request) {
        return claim(request, false);
    }

    private Outcome claim(ClaimRequest request, boolean commit) {
        Outcome judged = tryLand(request);
        if (!judged.isOk()) {
            return judged;
        }
        Estate estate = judged.estate();
        // last, since looking for structures takes by far the longest
        ServerRules.Ground ground = server.ground(estate.type(), request.parcel());
        if (ground == ServerRules.Ground.EXCLUDED_DIMENSION) {
            return Outcome.refused(Refusal.EXCLUDED_DIMENSION);
        }
        if (ground == ServerRules.Ground.STRUCTURE) {
            return Outcome.refused(Refusal.STRUCTURE);
        }
        if (commit) {
            // the name comes last, since asking for one uses it up
            Estate named = withParcelNames(estate.withName(server.newEstateName(estate.ownerId())));
            estate = apply(EstateChange.put(named)).get(0);
        }
        return Outcome.done(estate).withWarning(ground == ServerRules.Ground.WARNING);
    }

    /**
     * What {@link #claim} would say if there were no structures and no excluded dimensions. Quick enough
     * for a preview. Nothing is changed.
     */
    public Outcome tryLand(ClaimRequest request) {
        Parcel parcel = request.parcel();
        Placing placing = server.claimRules().place(store, request);
        if (!placing.isOk()) {
            // a closed nation says so, and so does one that keeps this player out
            return Outcome.refused(List.of(placing.problem()));
        }
        if (isBlacklisted(placing.nationId(), request)) {
            return Outcome.refused(Refusal.NOT_WELCOME);
        }
        // a deed belongs to whoever uses it, and what they claim is not for the nation's friends
        AccessPolicy access = isDeed(request.tool()) ? server.startingAccess(placing.type())
                : store.get(placing.nationId()).map(nation -> nation.access().forNewTenant(placing.type()))
                        .orElseGet(() -> server.startingAccess(placing.type()));
        Estate estate = ClaimRules.draft(store, request, placing, access);
        Optional<Refusal> limit = isDeed(request.tool()) && !request.operator()
                ? playerLimit(estate.ownerId(), parcel.footprint().area()) : Optional.empty();
        if (limit.isPresent()) {
            return Outcome.refused(limit.get());
        }
        Verdict verdict = server.claimRules().check(store, EstateChange.put(estate));
        return verdict.isOk() ? Outcome.done(estate) : Outcome.refused(verdict.problems());
    }

    /** Takes over a relinquished citizen parcel, with a deed that is large enough. */
    public Outcome reclaim(UUID estateId, ClaimRequest deed) {
        return reclaim(estateId, deed, true);
    }

    public Outcome tryReclaim(UUID estateId, ClaimRequest deed) {
        return reclaim(estateId, deed, false);
    }

    private Outcome reclaim(UUID estateId, ClaimRequest deed, boolean commit) {
        Optional<Estate> found = store.get(estateId);
        if (found.isEmpty()) {
            return Outcome.refused(Refusal.NO_SUCH_ESTATE);
        }
        Estate estate = found.get();
        if (isBlacklisted(estate.nationId(), deed)) {
            return Outcome.refused(Refusal.NOT_WELCOME);
        }
        Verdict verdict = server.claimRules().reclaim(store, estate, deed.tool(), deed.deedNationId(),
                deed.parcel().budget());
        if (!verdict.isOk()) {
            return Outcome.refused(verdict.problems());
        }
        Optional<Refusal> limit = deed.operator() ? Optional.empty() : playerLimit(deed.playerId(), estate.area());
        if (limit.isPresent()) {
            return Outcome.refused(limit.get());
        }
        if (!commit) {
            return Outcome.done(estate);
        }
        List<Estate> put = EstateChange.transfer(store, estateId, deed.playerId(),
                        server::startingAccess).put().stream()
                // demolishing it later gives back the deed that was used now
                .map(e -> e.withParcels(e.parcels().stream()
                        .map(parcel -> parcel.withBudget(deed.parcel().budget())).toList()))
                .toList();
        return change(new EstateChange(put, Set.of()), estateId);
    }

    /** The nation that a citizen deed names, also if that one has been joined to another since. */
    public Optional<Estate> nation(UUID nationId) {
        return store.get(nationId).or(() ->
                store.all().stream().filter(estate -> estate.isKnownAs(nationId)).findFirst());
    }

    private boolean isBlacklisted(UUID nationId, ClaimRequest request) {
        return nationId != null && !request.operator() && store.get(nationId)
                .filter(nation -> nation.access().blacklist().contains(request.playerId())).isPresent();
    }

    private static boolean isDeed(ClaimRequest.Tool tool) {
        return tool != ClaimRequest.Tool.ZONE_MARKER && tool != ClaimRequest.Tool.CITIZEN_MARKER;
    }

    private UUID ownerOf(UUID nationId) {
        return store.get(nationId).map(Estate::ownerId).orElseThrow();
    }

    private Optional<Refusal> playerLimit(UUID playerId, long added) {
        // what lies in the player's own nation is counted already, as land of the nation
        List<Estate> owned = store.ownedBy(playerId).stream()
                .filter(estate -> !estate.relinquished()
                        && (estate.nationId() == null || !playerId.equals(ownerOf(estate.nationId()))))
                .toList();
        if (owned.size() >= server.estatesPerPlayer()) {
            return Optional.of(Refusal.TOO_MANY_ESTATES);
        }
        return owned.stream().mapToLong(Estate::area).sum() + added > server.areaPerPlayer()
                ? Optional.of(Refusal.TOO_MUCH_LAND) : Optional.empty();
    }

    // ------------------------------------------------------------------ the land of an estate

    public Outcome addParcel(Actor actor, UUID estateId, Parcel parcel) {
        return withEstate(actor, estateId, estate -> {
            if (estate.relinquished()) {
                return Outcome.refused(Refusal.RELINQUISHED);
            }
            ServerRules.Ground ground = server.ground(estate.type(), parcel);
            if (ground == ServerRules.Ground.EXCLUDED_DIMENSION) {
                return Outcome.refused(Refusal.EXCLUDED_DIMENSION);
            }
            if (ground == ServerRules.Ground.STRUCTURE) {
                return Outcome.refused(Refusal.STRUCTURE);
            }
            List<Parcel> parcels = new ArrayList<>(estate.parcels());
            parcels.add(parcel);
            return change(EstateChange.put(withParcelNames(estate.withParcels(parcels))), estateId)
                    .withWarning(ground == ServerRules.Ground.WARNING);
        });
    }

    /** Gives a parcel other land. It keeps its ID and name. */
    public Outcome resizeParcel(Actor actor, Parcel parcel) {
        return withParcel(actor, parcel.id(), holding -> {
            ServerRules.Ground ground = server.ground(holding.estate().type(), parcel);
            if (ground == ServerRules.Ground.STRUCTURE) {
                return Outcome.refused(Refusal.STRUCTURE);
            }
            return change(EstateChange.put(replaced(holding, parcel.withName(holding.parcel().name()))),
                    holding.estate().id()).withWarning(ground == ServerRules.Ground.WARNING);
        });
    }

    /** Deletes a parcel. The last one takes the estate with it, and a nation's zones and citizens too. */
    public Outcome removeParcel(Actor actor, UUID parcelId) {
        return withParcel(actor, parcelId, holding -> {
            Estate estate = holding.estate();
            if (estate.parcels().size() == 1) {
                return demolish(actor, estate.id());
            }
            return change(EstateChange.put(without(holding)), estate.id());
        });
    }

    /** Deletes an estate, and with a nation its zones and citizens. Nobody becomes a Personal owner. */
    public Outcome demolish(Actor actor, UUID estateId) {
        return withEstate(actor, estateId, estate -> {
            Outcome outcome = change(EstateChange.demolish(store, estateId), estateId);
            return outcome.isOk() ? Outcome.done(estate) : outcome;
        });
    }

    /** Deletes everything, or everything of one owner. */
    public int clear(UUID ownerId) {
        Set<UUID> remove = new HashSet<>();
        Collection<Estate> estates = ownerId == null ? store.all() : store.ownedBy(ownerId);
        estates.forEach(estate -> remove.addAll(EstateChange.demolish(store, estate.id()).remove()));
        apply(new EstateChange(List.of(), remove));
        return remove.size();
    }

    // ------------------------------------------------------------------ names

    public Outcome rename(Actor actor, UUID estateId, String name) {
        return withEstate(actor, estateId, estate -> {
            String trimmed = name.strip();
            if (trimmed.isEmpty()) {
                return Outcome.refused(Refusal.NAME_EMPTY);
            }
            if (store.all().stream().anyMatch(other -> !other.id().equals(estateId)
                    && other.name().equalsIgnoreCase(trimmed))) {
                return Outcome.refused(Refusal.NAME_TAKEN);
            }
            return change(EstateChange.put(estate.withName(trimmed)), estateId);
        });
    }

    /** Parcels of one estate must have different names, since commands find them that way. */
    public Outcome renameParcel(Actor actor, UUID parcelId, String name) {
        return withParcel(actor, parcelId, holding -> {
            String trimmed = name.strip();
            if (trimmed.isEmpty()) {
                return Outcome.refused(Refusal.NAME_EMPTY);
            }
            if (holding.estate().parcels().stream().anyMatch(other -> !other.id().equals(parcelId)
                    && trimmed.equalsIgnoreCase(other.name()))) {
                return Outcome.refused(Refusal.NAME_TAKEN);
            }
            return change(EstateChange.put(replaced(holding, holding.parcel().withName(trimmed))),
                    holding.estate().id());
        });
    }

    /** Gives a name to every parcel that has none, or that shares it with an earlier one. */
    private Estate withParcelNames(Estate estate) {
        Set<String> taken = new HashSet<>();
        estate.parcels().forEach(parcel -> taken.add(key(parcel.name())));
        Set<String> used = new HashSet<>();
        List<Parcel> parcels = new ArrayList<>();
        int number = 1;
        for (Parcel parcel : estate.parcels()) {
            if (parcel.name() != null && !parcel.name().isBlank() && used.add(key(parcel.name()))) {
                parcels.add(parcel);
                continue;
            }
            String name;
            do {
                name = server.playerName(estate.ownerId()) + "-parcel-" + number++;
            } while (!taken.add(key(name)));
            used.add(key(name));
            parcels.add(parcel.withName(name));
        }
        return estate.withParcels(parcels);
    }

    private static String key(String name) {
        return name == null ? "" : name.toLowerCase(Locale.ROOT);
    }

    // ------------------------------------------------------------------ owners

    /** The new owner gets the land without the old owner's whitelists. Zones go along with their nation. */
    public Outcome transfer(Actor actor, UUID estateId, UUID newOwnerId) {
        return withEstate(actor, estateId, estate -> estate.relinquished()
                ? Outcome.refused(Refusal.RELINQUISHED)
                : change(EstateChange.transfer(store, estateId, newOwnerId, server::startingAccess), estateId));
    }

    /** Transfers one parcel. If its estate has others, they stay with the old owner. */
    public Outcome transferParcel(Actor actor, UUID parcelId, UUID newOwnerId) {
        return withParcel(actor, parcelId, holding -> {
            Estate estate = holding.estate();
            if (estate.parcels().size() == 1 || estate.relinquished()) {
                return transfer(actor, estate.id(), newOwnerId);
            }
            Estate taken = Estate.create(UUID.randomUUID(), estate.type(), newOwnerId, "", estate.nationId(),
                    server.startingAccess(estate.type()).withNationAccess(estate.access().nationAccess()),
                    List.of(holding.parcel()));
            return changeWithName(holding, taken);
        });
    }

    /** Puts all parcels of one estate under the name of another, which keeps its settings. */
    public Outcome join(Actor actor, UUID intoId, UUID fromId) {
        return withEstate(actor, intoId, into -> withEstate(actor, fromId, from -> {
            if (intoId.equals(fromId)) {
                return Outcome.refused(Refusal.SAME_ESTATE);
            }
            if (into.relinquished() || from.relinquished()) {
                return Outcome.refused(Refusal.RELINQUISHED);
            }
            if (into.type() != from.type()) {
                return Outcome.refused(Refusal.DIFFERENT_TYPES);
            }
            if (into.ownerId() == null ? from.ownerId() != null : !into.ownerId().equals(from.ownerId())) {
                return Outcome.refused(Refusal.DIFFERENT_OWNERS);
            }
            if (into.nationId() != null && !into.nationId().equals(from.nationId())) {
                return Outcome.refused(Refusal.DIFFERENT_NATIONS);
            }
            if (!into.dimensions().containsAll(from.dimensions())) {
                return Outcome.refused(Refusal.DIFFERENT_DIMENSIONS);
            }
            EstateChange join = EstateChange.join(store, into, from);
            List<Estate> put = join.put().stream()
                    .map(estate -> estate.id().equals(intoId) ? withParcelNames(estate) : estate).toList();
            return change(new EstateChange(put, join.remove()), intoId);
        }));
    }

    /** Makes one parcel an estate of its own, with the same settings. */
    public Outcome split(Actor actor, UUID parcelId) {
        return withParcel(actor, parcelId, holding -> {
            Estate estate = holding.estate();
            if (estate.relinquished()) {
                return Outcome.refused(Refusal.RELINQUISHED);
            }
            if (estate.parcels().size() == 1) {
                return Outcome.refused(Refusal.ONLY_PARCEL);
            }
            return changeWithName(holding, Estate.create(UUID.randomUUID(), estate.type(), estate.ownerId(), "",
                    estate.nationId(), estate.access(), List.of(holding.parcel()))
                    .withBorderMarks(estate.borderMarks()));
        });
    }

    // ------------------------------------------------------------------ giving citizen land back

    /** Leaves the land for anyone with a deed. Each parcel becomes an estate, to be reclaimed on its own. */
    public Outcome relinquish(Actor actor, UUID estateId) {
        return withEstate(actor, estateId, estate -> relinquish(estate, estate.parcels()));
    }

    public Outcome relinquishParcel(Actor actor, UUID parcelId) {
        return withParcel(actor, parcelId, holding -> relinquish(holding.estate(), List.of(holding.parcel())));
    }

    private Outcome relinquish(Estate estate, List<Parcel> parcels) {
        if (estate.type() != EstateType.CITIZEN) {
            return Outcome.refused(Refusal.NOT_A_CITIZEN);
        }
        if (estate.relinquished()) {
            return Outcome.refused(Refusal.RELINQUISHED);
        }
        List<Parcel> left = new ArrayList<>(estate.parcels());
        left.removeAll(parcels);
        AccessPolicy access = server.startingAccess(EstateType.CITIZEN);
        List<Estate> put = new ArrayList<>();
        // the estate itself lives on in what is kept, or in the first parcel if nothing is
        if (!left.isEmpty()) {
            put.add(estate.withParcels(left));
        }
        for (Parcel parcel : parcels) {
            put.add(put.isEmpty()
                    ? estate.withParcels(List.of(parcel)).withAccess(access).withRelinquished(true)
                    : Estate.create(UUID.randomUUID(), EstateType.CITIZEN, estate.ownerId(),
                            server.newEstateName(estate.ownerId()), estate.nationId(), access,
                            List.of(parcel)).withBorderMarks(estate.borderMarks()).withRelinquished(true));
        }
        return change(new EstateChange(put, Set.of()), estate.id());
    }

    // ------------------------------------------------------------------ who may do what

    /** Changes the friends, what visitors may use, the blacklist, flags or whether a nation is open. */
    public Outcome editAccess(Actor actor, UUID estateId, UnaryOperator<AccessPolicy> edit) {
        return withEstate(actor, estateId, estate -> {
            AccessPolicy access = edit.apply(estate.access());
            if (estate.type() != EstateType.NATION && (access.nationAccess() != estate.access().nationAccess()
                    || !access.blacklist().equals(estate.access().blacklist()))) {
                return Outcome.refused(Refusal.NOT_A_NATION);
            }
            if (!access.isFitFor(estate.type())) {
                return Outcome.refused(Refusal.NO_CITIZENS_HERE);
            }
            if (!estate.withAccess(access).access().equals(access)) {
                return Outcome.refused(Refusal.NOT_ON_THE_LAND);
            }
            // nothing to save or to send around
            return access.equals(estate.access()) ? Outcome.done(estate)
                    : change(EstateChange.put(estate.withAccess(access)), estateId);
        });
    }

    /**
     * A border stone shows the border to whoever placed it. Anyone may look at any border.
     *
     * @param isNewest whether it was placed just now
     */
    public Outcome showBorder(BorderMark stone, boolean isNewest) {
        return withMarks(stone.parcelId(), estate -> estate.withBorderMark(stone, isNewest));
    }

    public Outcome hideBorder(UUID parcelId, UUID viewerId) {
        return withMarks(parcelId, estate -> estate.withoutBorderMark(viewerId, parcelId));
    }

    private Outcome withMarks(UUID parcelId, UnaryOperator<Estate> edit) {
        return store.parcel(parcelId).map(Holding::estate).map(estate -> {
            Estate edited = edit.apply(estate);
            return edited.borderMarks().equals(estate.borderMarks()) ? Outcome.done(estate)
                    : change(EstateChange.put(edited), estate.id());
        }).orElseGet(() -> Outcome.refused(Refusal.NO_SUCH_PARCEL));
    }

    // ------------------------------------------------------------------ making the change

    private Outcome withEstate(Actor actor, UUID estateId, Function<Estate, Outcome> request) {
        Optional<Estate> estate = store.get(estateId);
        if (estate.isEmpty()) {
            return Outcome.refused(Refusal.NO_SUCH_ESTATE);
        }
        return actor.mayChange(estate.get()) ? request.apply(estate.get()) : Outcome.refused(Refusal.NOT_OWNER);
    }

    private Outcome withParcel(Actor actor, UUID parcelId, Function<Holding, Outcome> request) {
        Optional<Holding> holding = store.parcel(parcelId);
        if (holding.isEmpty()) {
            return Outcome.refused(Refusal.NO_SUCH_PARCEL);
        }
        return actor.mayChange(holding.get().estate())
                ? request.apply(holding.get()) : Outcome.refused(Refusal.NOT_OWNER);
    }

    private static Estate without(Holding holding) {
        return holding.estate().withParcels(holding.estate().parcels().stream()
                .filter(parcel -> !parcel.id().equals(holding.parcel().id())).toList());
    }

    private static Estate replaced(Holding holding, Parcel parcel) {
        return holding.estate().withParcels(holding.estate().parcels().stream()
                .map(old -> old.id().equals(parcel.id()) ? parcel : old).toList());
    }

    /** Takes a parcel out of its estate and into a new one, which only gets its name if the rules agree. */
    private Outcome changeWithName(Holding holding, Estate created) {
        Estate rest = without(holding);
        List<Problem> problems = server.claimRules().check(store, EstateChange.put(rest, created)).problems();
        return problems.isEmpty()
                ? change(EstateChange.put(rest, created.withName(server.newEstateName(created.ownerId()))), created.id())
                : Outcome.refused(problems);
    }

    private Outcome change(EstateChange change, UUID about) {
        Verdict verdict = server.claimRules().check(store, change);
        if (!verdict.isOk()) {
            return Outcome.refused(verdict.problems());
        }
        apply(change);
        return Outcome.done(store.get(about).orElse(null));
    }

    private List<Estate> apply(EstateChange change) {
        Map<UUID, Estate> before = new LinkedHashMap<>();
        Map<UUID, Estate> after = new LinkedHashMap<>();
        change.remove().forEach(id -> store.get(id).ifPresent(estate -> before.put(id, estate)));
        change.put().forEach(put -> store.get(put.id()).ifPresent(estate -> before.put(put.id(), estate)));
        List<Estate> stored = store.apply(change);
        stored.forEach(estate -> after.put(estate.id(), estate));
        if (!before.isEmpty() || !after.isEmpty()) {
            listener.changed(before, after);
        }
        return stored;
    }
}
