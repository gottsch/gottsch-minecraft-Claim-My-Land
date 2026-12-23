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

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Judges a change by looking at every single block of a small world. Slow, obvious, and written
 * without any of the shapes, masks or lookups of the real rules, so that the two can check each other.
 *
 * @author Mark Gottschling on 12/21/2026
 */
final class BlockJudge {

    /** The world reaches from -HALF to HALF - 1 in X and Z, and from 0 to TOP - 1 in height. */
    static final int HALF = 24;
    static final int WIDTH = 2 * HALF;
    static final int TOP = 10;

    private final ClaimSettings settings;
    private final Map<UUID, Estate> before;
    private final Map<UUID, Estate> after;
    private final EstateChange change;
    private final Set<String> found = new TreeSet<>();
    private final Map<Parcel, BitSet> blocksOf = new HashMap<>();

    BlockJudge(ClaimSettings settings, Collection<Estate> estates, EstateChange change) {
        this.settings = settings;
        this.change = change;
        before = new HashMap<>();
        estates.forEach(estate -> before.put(estate.id(), estate));
        after = new HashMap<>(before);
        change.remove().forEach(after::remove);
        change.put().forEach(estate -> after.put(estate.id(), estate));
    }

    static int index(int x, int y, int z) {
        return ((x + HALF) * WIDTH + z + HALF) * TOP + y;
    }

    private static int column(int index) {
        return index / TOP;
    }

    static BitSet blocks(Parcel parcel) {
        BitSet blocks = new BitSet();
        for (int x = -HALF; x < HALF; x++) {
            for (int z = -HALF; z < HALF; z++) {
                if (FootprintTest.isIn(parcel.footprint(), x, z)) {
                    for (int y = Math.max(0, parcel.minY()); y <= Math.min(TOP - 1, parcel.maxY()); y++) {
                        blocks.set(index(x, y, z));
                    }
                }
            }
        }
        return blocks;
    }

    private BitSet of(Parcel parcel) {
        return blocksOf.computeIfAbsent(parcel, BlockJudge::blocks);
    }

    private BitSet of(Estate estate, String dimension) {
        BitSet all = new BitSet();
        estate.parcels().stream().filter(p -> p.dimension().equals(dimension)).forEach(p -> all.or(of(p)));
        return all;
    }

    private static BitSet minus(BitSet a, BitSet b) {
        BitSet left = (BitSet) a.clone();
        left.andNot(b);
        return left;
    }

    private static BitSet columns(BitSet blocks) {
        BitSet columns = new BitSet();
        blocks.stream().forEach(i -> columns.set(column(i)));
        return columns;
    }

    /** All problems, as text that can be compared with {@link #describe}. */
    Set<String> judge() {
        for (Estate estate : change.put()) {
            Estate old = before.get(estate.id());
            if (estate.type() == EstateType.NATION && !settings.nationOutposts()
                    && areas(estate) > Math.max(1, old == null ? 0 : areas(old))) {
                report(Reason.NO_OUTPOSTS, estate, null, null, new BitSet());
            }
            if (estate.type().isTenant()) {
                judgeTenant(estate, old);
            }
            for (Parcel parcel : estate.parcels()) {
                if (isNewLand(estate, parcel)) {
                    judgeNeighbours(estate, parcel);
                }
            }
        }
        judgeDependents();
        return found;
    }

    private void judgeTenant(Estate estate, Estate old) {
        Estate nation = after.get(estate.nationId());
        boolean relinked = old != null && !old.nationId().equals(estate.nationId());
        boolean anyJudged = false;
        for (Parcel parcel : estate.parcels()) {
            if (!relinked && !isNewLand(estate, parcel)) {
                continue;
            }
            anyJudged = true;
            BitSet outside = minus(of(parcel), of(nation, parcel.dimension()));
            if (!outside.isEmpty()) {
                report(Reason.NOT_COVERED, estate, parcel, nation, columns(outside));
            }
            if (estate.type() == EstateType.CITIZEN) {
                int half = outsideZones(after, estate, parcel);
                if (half > 0) {
                    found.add(Reason.HALF_IN_ZONE + " " + estate.id() + " " + parcel.id() + " " + half);
                }
            }
        }
        boolean gained = estate.parcels().size() > (old == null ? 0 : old.parcels().size());
        if (estate.type() == EstateType.ZONE && (anyJudged || gained) && isSplit(estate, nation)) {
            report(Reason.ZONE_SPLIT, estate, null, nation, new BitSet());
        }
    }

    /** 0 if the citizen is fine, else how many columns lie outside the zone that holds most of it. */
    private int outsideZones(Map<UUID, Estate> estates, Estate citizen, Parcel parcel) {
        int least = 0;
        for (Estate zone : estates.values()) {
            if (zone.type() != EstateType.ZONE || !zone.nationId().equals(citizen.nationId())) {
                continue;
            }
            BitSet land = of(zone, parcel.dimension());
            if (!land.intersects(of(parcel))) {
                continue;
            }
            int outside = columns(minus(of(parcel), land)).cardinality();
            if (outside == 0) {
                return 0;
            }
            least = least == 0 ? outside : Math.min(least, outside);
        }
        return least;
    }

    private void judgeNeighbours(Estate estate, Parcel parcel) {
        for (Estate other : after.values()) {
            if (other.id().equals(estate.id()) || mayNest(estate, other)) {
                continue;
            }
            for (Parcel land : other.parcels()) {
                if (!land.dimension().equals(parcel.dimension())) {
                    continue;
                }
                BitSet shared = (BitSet) of(parcel).clone();
                shared.and(of(land));
                if (!shared.isEmpty()) {
                    report(Reason.OVERLAPS, estate, parcel, other, columns(shared));
                    continue;
                }
                int gap = gap(estate, other);
                BitSet close = new BitSet();
                if (gap > 0) {
                    of(parcel).stream().filter(i -> hasNear(of(land), i, gap)).forEach(i -> close.set(column(i)));
                }
                if (!close.isEmpty()) {
                    report(Reason.TOO_CLOSE, estate, parcel, other, close);
                }
            }
        }
    }

    private static boolean hasNear(BitSet land, int index, int gap) {
        int y = index % TOP;
        int z = index / TOP % WIDTH;
        int x = index / TOP / WIDTH;
        for (int i = Math.max(0, x - gap); i <= Math.min(WIDTH - 1, x + gap); i++) {
            for (int k = Math.max(0, z - gap); k <= Math.min(WIDTH - 1, z + gap); k++) {
                int from = (i * WIDTH + k) * TOP + Math.max(0, y - gap);
                int next = land.nextSetBit(from);
                if (next >= 0 && next <= (i * WIDTH + k) * TOP + Math.min(TOP - 1, y + gap)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean mayNest(Estate a, Estate b) {
        Estate upper = a.type() == EstateType.NATION || a.type() == EstateType.ZONE && b.type() == EstateType.CITIZEN ? a : b;
        Estate lower = upper == a ? b : a;
        return switch (upper.type()) {
            case NATION -> upper.id().equals(lower.nationId());
            case ZONE -> lower.type() == EstateType.CITIZEN && upper.nationId().equals(lower.nationId());
            default -> false;
        };
    }

    /** The rules for buffers, as 2.x has them, one line after the other. */
    private int gap(Estate a, Estate b) {
        Set<EstateType> types = Set.copyOf(List.of(a.type(), b.type()));
        if (types.equals(Set.of(EstateType.NATION, EstateType.ZONE)) || types.equals(Set.of(EstateType.NATION, EstateType.CITIZEN))
                || types.equals(Set.of(EstateType.ZONE, EstateType.CITIZEN))) {
            return 0;
        }
        if (types.equals(Set.of(EstateType.PARK))) {
            return 0;
        }
        if (types.equals(Set.of(EstateType.ZONE)) && a.nationId().equals(b.nationId())) {
            return 0;
        }
        if (types.size() == 1 && Objects.equals(a.ownerId(), b.ownerId())) {
            return 0;
        }
        if (types.equals(Set.of(EstateType.NATION))) {
            return Math.max(settings.nationBuffer(), settings.nationReserve());
        }
        if (types.contains(EstateType.NATION)) {
            return Math.max(settings.nationBuffer(), settings.parcelBuffer());
        }
        return types.equals(Set.of(EstateType.ZONE)) ? 0 : settings.parcelBuffer();
    }

    private void judgeDependents() {
        for (Estate tenant : after.values()) {
            if (!tenant.type().isTenant()) {
                continue;
            }
            Estate was = before.get(tenant.id());
            if (was == null || !was.nationId().equals(tenant.nationId())) {
                continue;
            }
            Estate oldNation = before.get(tenant.nationId());
            Estate nation = after.get(tenant.nationId());
            if (nation == null) {
                found.add(Reason.LAND_IN_USE + " " + oldNation.id() + " " + tenant.id());
                continue;
            }
            boolean lostAny = false;
            boolean anyNew = false;
            for (Parcel parcel : tenant.parcels()) {
                if (isNewLand(tenant, parcel)) {
                    anyNew = true;
                    continue;
                }
                BitSet now = columns(minus(of(parcel), of(nation, parcel.dimension())));
                now.andNot(columns(minus(of(parcel), of(oldNation, parcel.dimension()))));
                if (!now.isEmpty()) {
                    lostAny = true;
                    report(Reason.LAND_IN_USE, oldNation, null, tenant, now);
                }
                if (tenant.type() == EstateType.CITIZEN && outsideZones(before, tenant, parcel) == 0) {
                    int half = outsideZones(after, tenant, parcel);
                    if (half > 0) {
                        found.add(Reason.HALF_IN_ZONE + " " + tenant.id() + " " + parcel.id() + " " + half);
                    }
                }
            }
            // a nation that only gains land takes none away, even if an old zone now touches an outpost
            boolean nationShrank = oldNation.dimensions().stream()
                    .anyMatch(d -> !minus(of(oldNation, d), of(nation, d)).isEmpty());
            if (tenant.type() == EstateType.ZONE && nationShrank && !lostAny && !anyNew
                    && !isSplit(tenant, oldNation) && isSplit(tenant, nation)) {
                report(Reason.LAND_IN_USE, oldNation, null, tenant, new BitSet());
            }
        }
    }

    private boolean isNewLand(Estate estate, Parcel parcel) {
        if (change.put().stream().noneMatch(put -> put.id().equals(estate.id()))) {
            return false;
        }
        for (Estate old : before.values()) {
            for (Parcel was : old.parcels()) {
                if (was.id().equals(parcel.id())) {
                    return !was.dimension().equals(parcel.dimension()) || !minus(of(parcel), of(was)).isEmpty();
                }
            }
        }
        return true;
    }

    /** Whether a zone touches more than one part of its nation within one dimension. */
    private boolean isSplit(Estate zone, Estate nation) {
        for (String dimension : zone.dimensions()) {
            BitSet land = of(zone, dimension);
            if (parts(of(nation, dimension)).stream().filter(part -> part.intersects(land)).count() > 1) {
                return true;
            }
        }
        return false;
    }

    private int areas(Estate estate) {
        return estate.dimensions().stream().mapToInt(dimension -> parts(of(estate, dimension)).size()).sum();
    }

    /** Floods the land from block to block, through faces only. */
    private static List<BitSet> parts(BitSet land) {
        List<BitSet> parts = new ArrayList<>();
        BitSet left = (BitSet) land.clone();
        while (!left.isEmpty()) {
            BitSet part = new BitSet();
            Deque<Integer> open = new ArrayDeque<>();
            open.add(left.nextSetBit(0));
            left.clear(open.peek());
            while (!open.isEmpty()) {
                int i = open.poll();
                part.set(i);
                int y = i % TOP;
                int z = i / TOP % WIDTH;
                int x = i / TOP / WIDTH;
                int[] next = {y > 0 ? i - 1 : -1, y < TOP - 1 ? i + 1 : -1, z > 0 ? i - TOP : -1, z < WIDTH - 1 ? i + TOP : -1,
                        x > 0 ? i - TOP * WIDTH : -1, x < WIDTH - 1 ? i + TOP * WIDTH : -1};
                for (int n : next) {
                    if (n >= 0 && left.get(n)) {
                        left.clear(n);
                        open.add(n);
                    }
                }
            }
            parts.add(part);
        }
        return parts;
    }

    private void report(Reason reason, Estate estate, Parcel parcel, Estate other, BitSet columns) {
        found.add(reason + " " + estate.id() + " " + (parcel == null ? null : parcel.id()) + " "
                + (other == null ? null : other.id()) + " " + columns);
    }

    /** What the real rules found, in the same words. */
    static Set<String> describe(Verdict verdict, EstateView before, EstateChange change) {
        Set<String> all = new HashSet<>();
        for (Problem p : verdict.problems()) {
            if (p.reason() == Reason.HALF_IN_ZONE) {
                // two zones may hold equally much, so only the number of columns is certain
                all.add(p.reason() + " " + p.estateId() + " " + p.parcelId() + " " + p.columns().count());
            } else if (p.reason() == Reason.LAND_IN_USE && change.remove().contains(p.estateId())) {
                all.add(p.reason() + " " + p.estateId() + " " + p.otherId());
            } else {
                BitSet columns = new BitSet();
                for (int x = -HALF; x < HALF; x++) {
                    for (int z = -HALF; z < HALF; z++) {
                        if (p.columns().contains(x, z)) {
                            columns.set(column(index(x, 0, z)));
                        }
                    }
                }
                if (columns.cardinality() != p.columns().count()) {
                    all.add("columns outside the test world");
                }
                all.add(p.reason() + " " + p.estateId() + " " + p.parcelId() + " " + p.otherId() + " " + columns);
            }
        }
        return new TreeSet<>(all);
    }
}
