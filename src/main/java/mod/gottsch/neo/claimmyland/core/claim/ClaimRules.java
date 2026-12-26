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
package mod.gottsch.neo.claimmyland.core.claim;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Decides what may be claimed. The server asks before every change, and the client asks to colour its
 * preview, so both always agree.
 * <p>
 * Only new land is judged. Land that was already there may break a rule, because it comes from a 2.x
 * world or because a setting has changed since. It is left alone until someone moves or enlarges it.
 * <p>
 * Structures, the blacklist and the limits per player are not checked here, since a client cannot
 * know them.
 *
 * @author Mark Gottschling on 12/21/2026
 */
public final class ClaimRules {

    private final ClaimSettings settings;

    public ClaimRules(ClaimSettings settings) {
        this.settings = settings;
    }

    // ------------------------------------------------------------------ who may claim, and with what

    /**
     * Works out what a claim would become where it is, and whether the player may make it. The shape
     * itself is judged by {@link #check}.
     */
    public Placing place(EstateView view, ClaimRequest request) {
        // a request comes from a client, so its size must be known to be sane before anything is measured
        if (isOutsideWorld(request.parcel())) {
            return Placing.refused(Reason.OUTSIDE_WORLD);
        }
        if (request.parcel().budget().isTooWide(request.parcel().footprint())) {
            return Placing.refused(Reason.TOO_WIDE);
        }
        Optional<Estate> nation = nationAround(view, request.parcel());
        return switch (request.tool()) {
            case NATION_DEED -> Placing.as(EstateType.NATION);
            case PARK_DEED -> request.operator() ? Placing.as(EstateType.PARK) : Placing.refused(Reason.OPS_ONLY);
            case PERSONAL_DEED -> nation.isEmpty()
                    ? Placing.as(EstateType.PERSONAL)
                    : placeDeedIn(view, nation.get(), request);
            case CITIZEN_DEED -> nation.isEmpty()
                    ? Placing.refused(Reason.NOT_IN_NATION)
                    : placeDeedIn(view, nation.get(), request);
            case ZONE_MARKER -> placeMarkerIn(nation, request, EstateType.ZONE);
            case CITIZEN_MARKER -> placeMarkerIn(nation, request, EstateType.CITIZEN);
        };
    }

    private Placing placeDeedIn(EstateView view, Estate nation, ClaimRequest request) {
        if (!accepts(nation, request.tool(), request.deedNationId())) {
            return Placing.refused(Reason.NATION_CLOSED, nation);
        }
        if (zonesAt(view, nation.id(), request.parcel()).isEmpty()) {
            return Placing.refused(Reason.OUTSIDE_ZONE);
        }
        return Placing.in(nation, EstateType.CITIZEN);
    }

    private Placing placeMarkerIn(Optional<Estate> nation, ClaimRequest request, EstateType type) {
        if (nation.isEmpty()) {
            return Placing.refused(Reason.NOT_IN_NATION);
        }
        if (!request.operator() && !request.playerId().equals(nation.get().ownerId())) {
            return Placing.refused(Reason.NOT_NATION_OWNER, nation.get());
        }
        return Placing.in(nation.get(), type);
    }

    private static boolean accepts(Estate nation, ClaimRequest.Tool deed, UUID deedNationId) {
        return nation.access().nationAccess() == NationAccess.OPEN
                || deed == ClaimRequest.Tool.CITIZEN_DEED && nation.isKnownAs(deedNationId);
    }

    /** The estate that a claim would make, which has no name yet. */
    public static Estate draft(EstateView view, ClaimRequest request, Placing placing, AccessPolicy access) {
        boolean isMarker = request.tool() == ClaimRequest.Tool.ZONE_MARKER
                || request.tool() == ClaimRequest.Tool.CITIZEN_MARKER;
        UUID ownerId = placing.type() == EstateType.PARK ? null
                : isMarker ? view.get(placing.nationId()).map(Estate::ownerId).orElseThrow() : request.playerId();
        return Estate.create(UUID.randomUUID(), placing.type(), ownerId, "", placing.nationId(), access,
                List.of(request.parcel()));
    }

    /**
     * What is wrong with a claim, as far as the land goes. A client asks this for its preview. The server
     * has a few reasons of its own to refuse a claim, such as a structure.
     */
    public Verdict preview(EstateView view, ClaimRequest request) {
        Placing placing = place(view, request);
        return placing.isOk() ? check(view, EstateChange.put(draft(view, request, placing, AccessPolicy.NONE)))
                : new Verdict(List.of(placing.problem()));
    }

    /**
     * The nation a claim is meant for: the one that holds more than half of its columns. This only
     * picks the reason a player is given. A claim that is partly outside is refused by {@link #check}
     * either way: as not covered if it was meant for the nation, as an overlap if it was not.
     */
    private Optional<Estate> nationAround(EstateView view, Parcel parcel) {
        Map<UUID, Estate> nations = new HashMap<>();
        Map<UUID, ColumnSet.Builder> held = new HashMap<>();
        for (Holding near : nearby(view, parcel, 0)) {
            if (near.estate().type() == EstateType.NATION) {
                nations.put(near.estate().id(), near.estate());
                held.computeIfAbsent(near.estate().id(), id -> new ColumnSet.Builder())
                        .add(ColumnSet.shared(parcel.footprint(), near.parcel().footprint()));
            }
        }
        long half = parcel.footprint().area() / 2;
        return nations.values().stream()
                .filter(nation -> held.get(nation.id()).build().count() > half)
                .findFirst();
    }

    /**
     * Whether a deed may take over relinquished land. The land keeps its shape, so its neighbours do
     * not matter.
     */
    public Verdict reclaim(EstateView view, Estate land, ClaimRequest.Tool deed, UUID deedNationId,
                           DeedBudget budget) {
        List<Problem> problems = new ArrayList<>();
        boolean isDeed = deed == ClaimRequest.Tool.PERSONAL_DEED || deed == ClaimRequest.Tool.CITIZEN_DEED;
        Optional<Estate> nation = land.nationId() == null ? Optional.empty() : view.get(land.nationId());
        if (!land.relinquished() || land.type() != EstateType.CITIZEN || !isDeed || nation.isEmpty()) {
            problems.add(Problem.of(Reason.CANNOT_RECLAIM, land));
            return new Verdict(problems);
        }
        if (!accepts(nation.get(), deed, deedNationId)) {
            problems.add(Problem.of(Reason.NATION_CLOSED, land));
        }
        for (Parcel parcel : land.parcels()) {
            if (!budget.canReclaim(parcel)) {
                problems.add(Problem.of(Reason.DEED_TOO_SMALL, land, parcel));
            }
        }
        return new Verdict(problems);
    }

    // ------------------------------------------------------------------ the land itself

    /** Judges a change as a whole, as if it had been made. Nothing is changed. */
    public Verdict check(EstateView before, EstateChange change) {
        List<Problem> problems = new ArrayList<>();
        EstateView after = new ViewAfter(before, change);
        NewLand newLand = new NewLand(before, change);

        for (Estate estate : change.put()) {
            checkLimits(before, estate, newLand, problems);
        }
        if (problems.stream().anyMatch(p -> p.reason() == Reason.TOO_WIDE || p.reason() == Reason.OUTSIDE_WORLD)) {
            // the other checks walk through every chunk of the land, and there is no end to it
            return new Verdict(problems);
        }
        for (Estate estate : change.put()) {
            checkCoverage(before, after, estate, newLand, problems);
        }
        for (Estate estate : change.put()) {
            for (Parcel parcel : newLand.grownIn(estate)) {
                checkNeighbours(after, estate, parcel, problems);
            }
        }
        checkDependents(before, after, change, newLand, problems);
        return problems.isEmpty() ? Verdict.OK : new Verdict(problems);
    }

    // 1. limits

    private void checkLimits(EstateView before, Estate estate, NewLand newLand, List<Problem> problems) {
        ClaimSettings.Limits limits = settings.limits().get(estate.type());
        List<Parcel> moved = newLand.movedIn(estate);
        List<Parcel> grown = newLand.grownIn(estate);
        boolean measurable = true;
        for (Parcel parcel : moved) {
            Bounds bounds = parcel.footprint().bounds();
            if (isOutsideWorld(parcel)) {
                problems.add(Problem.of(Reason.OUTSIDE_WORLD, estate, parcel));
                measurable = false;
            } else if (parcel.budget().isTooWide(parcel.footprint()) || grown.contains(parcel)
                    && (bounds.width() > limits.widestSide() || bounds.length() > limits.widestSide())) {
                problems.add(Problem.of(Reason.TOO_WIDE, estate, parcel));
                measurable = false;
            } else if (!parcel.budget().fits(parcel.footprint(), parcel.minY(), parcel.maxY())) {
                problems.add(Problem.of(Reason.OVER_BUDGET, estate, parcel));
            }
        }
        Optional<Estate> old = before.get(estate.id());
        int oldParcels = old.map(e -> e.parcels().size()).orElse(0);
        if (estate.parcels().size() > limits.maxParcels() && estate.parcels().size() > oldParcels) {
            problems.add(Problem.of(Reason.TOO_MANY_PARCELS, estate));
        }
        if (measurable && (!grown.isEmpty() || estate.parcels().size() > oldParcels)) {
            long area = estate.area();
            if (area > limits.maxArea() && area > old.map(Estate::area).orElse(0L)) {
                problems.add(Problem.of(Reason.TOO_MUCH_AREA, estate));
            }
        }
        Set<String> dimensions = estate.dimensions();
        if (dimensions.size() > 1 && !old.map(Estate::dimensions).orElse(Set.of()).containsAll(dimensions)) {
            problems.add(Problem.of(Reason.OTHER_DIMENSION, estate));
        }
    }

    private boolean isOutsideWorld(Parcel parcel) {
        Bounds bounds = parcel.footprint().bounds();
        if (bounds.minX() < -ClaimSettings.WORLD_EDGE || bounds.maxX() >= ClaimSettings.WORLD_EDGE
                || bounds.minZ() < -ClaimSettings.WORLD_EDGE || bounds.maxZ() >= ClaimSettings.WORLD_EDGE) {
            return true;
        }
        ClaimSettings.HeightRange height = settings.buildLimits().get(parcel.dimension());
        return height != null && (parcel.minY() < height.minY() || parcel.maxY() > height.maxY());
    }

    // 2. coverage

    private void checkCoverage(EstateView before, EstateView after, Estate estate, NewLand newLand,
                               List<Problem> problems) {
        if (estate.type() == EstateType.NATION) {
            int areas = Coverage.areas(estate.parcels()).size();
            int oldAreas = before.get(estate.id()).map(old -> Coverage.areas(old.parcels()).size()).orElse(0);
            if (!settings.nationOutposts() && areas > Math.max(1, oldAreas)) {
                problems.add(Problem.of(Reason.NO_OUTPOSTS, estate));
            }
            return;
        }
        if (!estate.type().isTenant()) {
            return;
        }
        Optional<Estate> nation = nationOf(after, estate);
        if (nation.isEmpty()) {
            problems.add(Problem.of(Reason.NOT_IN_NATION, estate));
            return;
        }
        boolean isRelinked = newLand.isRelinked(estate);
        List<Parcel> toCover = isRelinked ? estate.parcels() : newLand.grownIn(estate);
        for (Parcel parcel : toCover) {
            ColumnSet uncovered = Coverage.uncovered(parcel, nation.get().parcels());
            if (!uncovered.isEmpty()) {
                problems.add(new Problem(Reason.NOT_COVERED, estate.id(), parcel.id(), nation.get().id(), uncovered));
            }
            if (estate.type() == EstateType.CITIZEN) {
                halfInZone(after, estate, parcel).ifPresent(problems::add);
            }
        }
        if (estate.type() == EstateType.ZONE
                && (!toCover.isEmpty() || estate.parcels().size() > before.get(estate.id()).map(e -> e.parcels().size()).orElse(0))
                && !Coverage.isInOneArea(estate.parcels(), nation.get().parcels())) {
            problems.add(new Problem(Reason.ZONE_SPLIT, estate.id(), null, nation.get().id(), ColumnSet.EMPTY));
        }
    }

    private static Optional<Estate> nationOf(EstateView view, Estate tenant) {
        return view.get(tenant.nationId()).filter(nation -> nation.type() == EstateType.NATION);
    }

    /** A citizen parcel lies completely inside one zone, or completely outside every zone. */
    private Optional<Problem> halfInZone(EstateView view, Estate citizen, Parcel parcel) {
        Problem best = null;
        for (Estate zone : zonesAt(view, citizen.nationId(), parcel)) {
            ColumnSet outside = Coverage.uncovered(parcel, zone.parcels());
            if (outside.isEmpty()) {
                return Optional.empty();
            }
            if (best == null || outside.count() < best.columns().count()) {
                best = new Problem(Reason.HALF_IN_ZONE, citizen.id(), parcel.id(), zone.id(), outside);
            }
        }
        return Optional.ofNullable(best);
    }

    private Collection<Estate> zonesAt(EstateView view, UUID nationId, Parcel parcel) {
        Map<UUID, Estate> zones = new HashMap<>();
        for (Holding near : nearby(view, parcel, 0)) {
            Estate estate = near.estate();
            if (estate.type() == EstateType.ZONE && nationId.equals(estate.nationId())
                    && near.parcel().overlaps(parcel)) {
                zones.put(estate.id(), estate);
            }
        }
        return zones.values();
    }

    // 3. overlap and 4. buffer

    private void checkNeighbours(EstateView after, Estate estate, Parcel parcel, List<Problem> problems) {
        for (Holding near : nearby(after, parcel, settings.widestBuffer())) {
            Estate other = near.estate();
            if (other.id().equals(estate.id()) || isParentAndChild(estate, other)) {
                continue;
            }
            Parcel land = near.parcel();
            if (land.overlaps(parcel)) {
                problems.add(new Problem(Reason.OVERLAPS, estate.id(), parcel.id(), other.id(),
                        ColumnSet.shared(parcel.footprint(), land.footprint())));
                continue;
            }
            int gap = gapBetween(estate, other);
            if (gap > 0 && land.sharesHeight(parcel.minY() - gap, parcel.maxY() + gap)) {
                ColumnSet tooClose = ColumnSet.shared(parcel.footprint(), land.footprint().inflate(gap));
                if (!tooClose.isEmpty()) {
                    problems.add(new Problem(Reason.TOO_CLOSE, estate.id(), parcel.id(), other.id(), tooClose));
                }
            }
        }
    }

    /** True if one may lie inside the other. */
    private static boolean isParentAndChild(Estate a, Estate b) {
        if (a.type() == EstateType.NATION) {
            return a.id().equals(b.nationId());
        }
        if (b.type() == EstateType.NATION) {
            return b.id().equals(a.nationId());
        }
        return a.type().nestsWith(b.type()) && a.nationId().equals(b.nationId());
    }

    /**
     * How many free blocks there must be between two estates, in every direction. The larger of the
     * two buffers counts, not both.
     */
    int gapBetween(Estate a, Estate b) {
        if (a.type().nestsWith(b.type())) {
            // also for the tenant of one nation beside another nation: their borders keep the gap
            return 0;
        }
        if (a.type() == b.type() && (a.type() == EstateType.PARK || Objects.equals(a.ownerId(), b.ownerId())
                || a.type() == EstateType.ZONE && a.nationId().equals(b.nationId()))) {
            return 0;
        }
        int gap = Math.max(settings.buffer(a.type()), settings.buffer(b.type()));
        return a.type() == EstateType.NATION && b.type() == EstateType.NATION
                ? Math.max(gap, settings.nationReserve())
                : gap;
    }

    private static List<Holding> nearby(EstateView view, Parcel parcel, int reach) {
        return view.near(parcel.dimension(), parcel.footprint().bounds().grow(reach),
                parcel.minY() - reach, parcel.maxY() + reach);
    }

    // 5. dependents

    /** A change must not take land from under a zone or citizen, or leave a citizen half in a zone. */
    private void checkDependents(EstateView before, EstateView after, EstateChange change, NewLand newLand,
                                 List<Problem> problems) {
        Set<UUID> rezoned = new HashSet<>();
        for (Estate old : newLand.replaced()) {
            Optional<Estate> now = after.get(old.id());
            if (old.type() == EstateType.NATION && (now.isEmpty() || hasLostLand(old, now.get()))) {
                for (Estate tenant : after.tenants(old.id())) {
                    checkTenant(old, now, tenant, newLand, problems);
                }
            }
            if (old.type() == EstateType.ZONE && (now.isEmpty() || hasLostLand(old, now.get())
                    || !old.nationId().equals(now.get().nationId()))) {
                rezoned.add(old.nationId());
            }
        }
        for (Estate estate : change.put()) {
            if (estate.type() == EstateType.ZONE
                    && (newLand.isRelinked(estate) || !newLand.movedIn(estate).isEmpty())) {
                rezoned.add(estate.nationId());
            }
        }
        for (UUID nationId : rezoned) {
            for (Estate citizen : after.tenants(nationId)) {
                if (citizen.type() == EstateType.CITIZEN && !newLand.isRelinked(citizen)) {
                    for (Parcel parcel : citizen.parcels()) {
                        if (!newLand.grownIn(citizen).contains(parcel)
                                && halfInZone(before, citizen, parcel).isEmpty()) {
                            halfInZone(after, citizen, parcel).ifPresent(problems::add);
                        }
                    }
                }
            }
        }
    }

    private void checkTenant(Estate old, Optional<Estate> now, Estate tenant, NewLand newLand,
                             List<Problem> problems) {
        if (now.isEmpty()) {
            problems.add(new Problem(Reason.LAND_IN_USE, old.id(), null, tenant.id(), ColumnSet.EMPTY));
            return;
        }
        List<Parcel> left = now.get().parcels();
        boolean isUncovered = false;
        for (Parcel parcel : tenant.parcels()) {
            if (newLand.grownIn(tenant).contains(parcel)) {
                continue;
            }
            ColumnSet lost = Coverage.uncovered(parcel, left).minus(Coverage.uncovered(parcel, old.parcels()));
            if (!lost.isEmpty()) {
                isUncovered = true;
                problems.add(new Problem(Reason.LAND_IN_USE, old.id(), null, tenant.id(), lost));
            }
        }
        if (!isUncovered && tenant.type() == EstateType.ZONE && newLand.grownIn(tenant).isEmpty()
                && Coverage.isInOneArea(tenant.parcels(), old.parcels())
                && !Coverage.isInOneArea(tenant.parcels(), left)) {
            problems.add(new Problem(Reason.LAND_IN_USE, old.id(), null, tenant.id(), ColumnSet.EMPTY));
        }
    }

    private static boolean hasLostLand(Estate old, Estate now) {
        return old.parcels().stream().anyMatch(parcel -> !Coverage.uncovered(parcel, now.parcels()).isEmpty());
    }

    /**
     * Tells new land from land that was already there, also when a parcel moves between estates.
     *
     * @author Mark Gottschling on 12/21/2026
     */
    private static final class NewLand {

        private final Map<UUID, Holding> oldParcels = new HashMap<>();
        private final Map<UUID, Estate> oldEstates = new HashMap<>();
        private final Set<UUID> changed = new HashSet<>();

        NewLand(EstateView before, EstateChange change) {
            change.put().forEach(estate -> changed.add(estate.id()));
            change.remove().forEach(id -> before.get(id).ifPresent(this::remember));
            change.put().forEach(estate -> before.get(estate.id()).ifPresent(this::remember));
        }

        private void remember(Estate estate) {
            oldEstates.put(estate.id(), estate);
            estate.parcels().forEach(parcel -> oldParcels.put(parcel.id(), new Holding(estate, parcel)));
        }

        Collection<Estate> replaced() {
            return oldEstates.values();
        }

        /** The parcels that are new, or no longer have the same land. None if the change leaves the estate alone. */
        List<Parcel> movedIn(Estate estate) {
            if (!changed.contains(estate.id())) {
                return List.of();
            }
            return estate.parcels().stream()
                    .filter(parcel -> {
                        Holding old = oldParcels.get(parcel.id());
                        return old == null || old.estate().type() != estate.type()
                                || !old.parcel().isSameLand(parcel);
                    })
                    .toList();
        }

        /** The parcels with land they did not have before. One that only shrinks can hinder nobody new. */
        List<Parcel> grownIn(Estate estate) {
            return movedIn(estate).stream()
                    .filter(parcel -> {
                        Holding old = oldParcels.get(parcel.id());
                        return old == null || old.estate().type() != estate.type()
                                || !parcel.isWithin(old.parcel());
                    })
                    .toList();
        }

        /** True if a zone or citizen that was already there now belongs to another nation. */
        boolean isRelinked(Estate estate) {
            Estate old = oldEstates.get(estate.id());
            return old != null && !Objects.equals(old.nationId(), estate.nationId());
        }
    }

    /**
     * The estates as they would be after a change.
     *
     * @author Mark Gottschling on 12/21/2026
     */
    private static final class ViewAfter implements EstateView {

        private final EstateView before;
        private final EstateChange change;
        private final Map<UUID, Estate> put = new HashMap<>();

        ViewAfter(EstateView before, EstateChange change) {
            this.before = before;
            this.change = change;
            change.put().forEach(estate -> put.put(estate.id(), estate));
        }

        private boolean isUnchanged(Estate estate) {
            return !put.containsKey(estate.id()) && !change.remove().contains(estate.id());
        }

        @Override
        public Optional<Estate> get(UUID estateId) {
            Estate changed = put.get(estateId);
            return changed != null ? Optional.of(changed) : before.get(estateId).filter(this::isUnchanged);
        }

        @Override
        public Collection<Estate> tenants(UUID nationId) {
            List<Estate> tenants = new ArrayList<>();
            before.tenants(nationId).stream().filter(this::isUnchanged).forEach(tenants::add);
            change.put().stream().filter(estate -> nationId.equals(estate.nationId())).forEach(tenants::add);
            return tenants;
        }

        @Override
        public List<Holding> near(String dimension, Bounds area, int minY, int maxY) {
            List<Holding> found = new ArrayList<>();
            before.near(dimension, area, minY, maxY).stream()
                    .filter(holding -> isUnchanged(holding.estate()))
                    .forEach(found::add);
            for (Estate estate : change.put()) {
                for (Parcel parcel : estate.parcels()) {
                    if (parcel.dimension().equals(dimension) && EstateStore.isNear(parcel, area, minY, maxY)) {
                        found.add(new Holding(estate, parcel));
                    }
                }
            }
            return found;
        }
    }
}
