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

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.ANN;
import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.BOB;
import static mod.gottsch.neo.claimmyland.core.claim.TestWorld.CAT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Makes thousands of random changes. After each, the rules must agree with {@link BlockJudge} on every
 * problem and every column, the lookups must be intact, and each block must belong to the right parcel.
 *
 * @author Mark Gottschling on 12/21/2026
 */
class RandomChangesTest {

    private static final int WORLDS = Integer.getInteger("claim.worlds", 40);
    private static final int FIRST_SEED = Integer.getInteger("claim.seed", 0);
    private static final int CHANGES = 150;
    private static final List<UUID> PLAYERS = List.of(ANN, BOB, CAT);

    @Test
    void theRulesAgreeWithTheBlocks() {
        Map<String, Integer> tally = new TreeMap<>();
        IntStream.range(FIRST_SEED, FIRST_SEED + WORLDS).parallel()
                .mapToObj(seed -> new World(seed).run())
                .forEachOrdered(counts -> counts.forEach((what, count) -> tally.merge(what, count, Integer::sum)));
        System.out.println(WORLDS * CHANGES + " changes: " + tally);
        for (Reason reason : List.of(Reason.NO_OUTPOSTS, Reason.NOT_COVERED, Reason.HALF_IN_ZONE, Reason.ZONE_SPLIT,
                Reason.OVERLAPS, Reason.TOO_CLOSE, Reason.LAND_IN_USE)) {
            assertTrue(tally.getOrDefault("" + reason, 0) >= WORLDS / 4, reason + " came up too rarely: " + tally);
        }
    }

    /**
     * One random world. The same seed always gives the same changes.
     *
     * @author Mark Gottschling on 12/21/2026
     */
    private static final class World {

        private final Map<String, Integer> tally = new TreeMap<>();
        private final EstateStore store = new EstateStore();
        private final int seed;
        private final Random random;

        World(int seed) {
            this.seed = seed;
            random = new Random(seed);
        }

        Map<String, Integer> run() {
            ClaimSettings settings = randomSettings();
            ClaimRules rules = new ClaimRules(settings);
            for (int i = 0; i < CHANGES; i++) {
                String kind = "";
                EstateChange change = null;
                while (change == null) {
                    int pick = random.nextInt(100);
                    kind = pick < 45 ? "claim" : pick < 60 ? "add parcel" : pick < 75 ? "resize" : pick < 81 ? "remove parcel"
                            : pick < 85 ? "transfer" : pick < 90 ? "join" : pick < 94 ? "split" : pick < 96 ? "relink" : "demolish";
                    change = randomChange(kind);
                }
                String text = "seed " + seed + ", change " + i + ", " + kind + ": " + change;
                Verdict verdict = rules.check(store, change);
                Set<String> expected = new BlockJudge(settings, store.all(), change).judge();
                assertEquals(expected, BlockJudge.describe(verdict, store, change), text);
                count(kind + (verdict.isOk() ? ": allowed" : ": refused"));
                verdict.problems().stream().map(p -> "" + p.reason()).distinct().forEach(this::count);

                // now and then break the rules, as land from an old world may
                boolean force = !verdict.isOk() && random.nextInt(12) == 0;
                if (verdict.isOk() || force) {
                    boolean stored = apply(change, force);
                    count(force ? (stored ? "forced" : "forced, but contradictory") : "applied");
                }
                assertEquals(List.of(), store.verify(), text);
                checkBlocks(i % 25 == 0 ? 0 : 60);
            }
            return tally;
        }

        private void count(String what) {
            tally.merge(what, 1, Integer::sum);
        }

        private boolean apply(EstateChange change, boolean mayFail) {
            List<Estate> all = List.copyOf(store.all());
            try {
                store.apply(change);
                return true;
            } catch (IllegalArgumentException e) {
                assertTrue(mayFail, () -> "the rules allowed what the store refuses: " + e.getMessage() + " in " + change);
                assertEquals(Set.copyOf(all), Set.copyOf(store.all()));
                return false;
            }
        }

        /** Compares the lookup with a search through all estates, at every block or at a number of random ones. */
        private void checkBlocks(int samples) {
            int half = BlockJudge.HALF;
            if (samples > 0) {
                for (int i = 0; i < samples; i++) {
                    checkBlock(random.nextInt(2 * half + 8) - half - 4, random.nextInt(BlockJudge.TOP + 2) - 1,
                            random.nextInt(2 * half + 8) - half - 4);
                }
                return;
            }
            for (int x = -half - 1; x <= half; x++) {
                for (int z = -half - 1; z <= half; z++) {
                    for (int y = -1; y <= BlockJudge.TOP; y++) {
                        checkBlock(x, y, z);
                    }
                }
            }
        }

        private void checkBlock(int x, int y, int z) {
            List<EstateType> deepestFirst = List.of(EstateType.CITIZEN, EstateType.ZONE);
            for (String dimension : List.of("a", "b")) {
                Set<UUID> here = store.all().stream().flatMap(estate -> estate.parcels().stream())
                        .filter(p -> p.dimension().equals(dimension) && y >= p.minY() && y <= p.maxY()
                                && FootprintTest.isIn(p.footprint(), x, z))
                        .map(Parcel::id).collect(Collectors.toSet());
                List<Holding> found = store.findAll(dimension, x, y, z);
                assertEquals(here, found.stream().map(h -> h.parcel().id()).collect(Collectors.toSet()));
                Optional<Holding> top = store.find(dimension, x, y, z);
                assertEquals(!here.isEmpty(), top.isPresent());
                if (top.isPresent()) {
                    Set<EstateType> types = found.stream().map(h -> h.estate().type()).collect(Collectors.toSet());
                    deepestFirst.stream().filter(types::contains).findFirst()
                            .ifPresent(deepest -> assertEquals(deepest, top.get().estate().type()));
                    assertEquals(store.get(top.get().estate().id()).orElseThrow(), top.get().estate());
                }
            }
        }

        private ClaimSettings randomSettings() {
            Map<EstateType, ClaimSettings.Limits> limits = new EnumMap<>(EstateType.class);
            for (EstateType type : EstateType.values()) {
                limits.put(type, new ClaimSettings.Limits(1000, 1000, 1_000_000));
            }
            return new ClaimSettings(random.nextInt(3), random.nextInt(4), random.nextInt(3) == 0 ? 5 : 0,
                    random.nextInt(3) > 0, limits, Map.of());
        }

        // ------------------------------------------------------------------ making up changes

        private <T> T pick(List<T> from) {
            return from.isEmpty() ? null : from.get(random.nextInt(from.size()));
        }

        private Estate pick(EstateType type) {
            return pick(sorted().stream().filter(estate -> type == null || estate.type() == type).toList());
        }

        /** In a fixed order, so that a seed always gives the same world. */
        private List<Estate> sorted() {
            return store.all().stream().sorted(java.util.Comparator.comparing(Estate::id)).toList();
        }

        private UUID newId() {
            return new UUID(random.nextLong(), random.nextLong());
        }

        private EstateChange randomChange(String kind) {
            return switch (kind) {
                case "claim" -> {
                    EstateType type = pick(List.of(EstateType.NATION, EstateType.NATION, EstateType.ZONE, EstateType.ZONE,
                            EstateType.CITIZEN, EstateType.CITIZEN, EstateType.CITIZEN, EstateType.PERSONAL, EstateType.PARK));
                    Estate nation = pick(EstateType.NATION);
                    if (type.isTenant() && nation == null || store.all().size() > 14) {
                        yield null;
                    }
                    UUID owner = type == EstateType.ZONE ? nation.ownerId() : type == EstateType.PARK ? null : pick(PLAYERS);
                    yield EstateChange.put(Estate.create(newId(), type, owner, "", type.isTenant() ? nation.id() : null,
                            AccessPolicy.NONE, List.of(randomParcel(type, nation))));
                }
                case "add parcel" -> {
                    Estate estate = pick((EstateType) null);
                    if (estate == null || estate.parcels().size() > 4) {
                        yield null;
                    }
                    Estate nation = estate.nationId() == null ? estate : store.get(estate.nationId()).orElseThrow();
                    List<Parcel> parcels = new ArrayList<>(estate.parcels());
                    // the dimension check has tests of its own, and this judge does not know it
                    Parcel more = randomParcel(estate.type(), nation);
                    parcels.add(new Parcel(more.id(), null, pick(estate.parcels()).dimension(), more.footprint(), more.minY(),
                            more.maxY(), TestWorld.ANY));
                    yield EstateChange.put(estate.withParcels(parcels));
                }
                case "resize" -> {
                    Estate estate = pick((EstateType) null);
                    if (estate == null) {
                        yield null;
                    }
                    List<Parcel> parcels = new ArrayList<>(estate.parcels());
                    int i = random.nextInt(parcels.size());
                    Parcel old = parcels.get(i);
                    Bounds b = old.footprint().bounds();
                    int x = fit(b.minX() + random.nextInt(7) - 3, -BlockJudge.HALF, BlockJudge.HALF - 1);
                    int z = fit(b.minZ() + random.nextInt(7) - 3, -BlockJudge.HALF, BlockJudge.HALF - 1);
                    int width = fit(b.width() + random.nextInt(9) - 4, 1, BlockJudge.HALF - x);
                    int length = fit(b.length() + random.nextInt(9) - 4, 1, BlockJudge.HALF - z);
                    Footprint shape = old.footprint() instanceof CircleFootprint
                            ? new CircleFootprint(x, z, Math.min(width, length)) : new RectFootprint(x, z, width, length);
                    int minY = fit(old.minY() + random.nextInt(3) - 1, 0, BlockJudge.TOP - 1);
                    parcels.set(i, old.withLand(shape, minY, fit(old.maxY() + random.nextInt(3) - 1, minY, BlockJudge.TOP - 1)));
                    yield EstateChange.put(estate.withParcels(parcels));
                }
                case "remove parcel" -> {
                    Estate estate = pick((EstateType) null);
                    if (estate == null || estate.parcels().size() < 2) {
                        yield null;
                    }
                    List<Parcel> parcels = new ArrayList<>(estate.parcels());
                    parcels.remove(random.nextInt(parcels.size()));
                    yield EstateChange.put(estate.withParcels(parcels));
                }
                case "transfer" -> {
                    Estate estate = pick((EstateType) null);
                    yield estate == null || estate.type() == EstateType.PARK ? null
                            : EstateChange.transfer(store, estate.id(), pick(PLAYERS), AccessPolicy::startingFor);
                }
                case "join" -> {
                    Estate into = pick((EstateType) null);
                    Estate from = into == null ? null : pick(sorted().stream().filter(estate -> !estate.id().equals(into.id())
                            && estate.type() == into.type() && java.util.Objects.equals(estate.ownerId(), into.ownerId())
                            && java.util.Objects.equals(estate.nationId(), into.nationId())
                            && estate.dimensions().equals(into.dimensions())).toList());
                    yield from == null ? null : EstateChange.join(store, into, from);
                }
                case "split" -> {
                    Estate estate = pick((EstateType) null);
                    if (estate == null || estate.parcels().size() < 2) {
                        yield null;
                    }
                    List<Parcel> parcels = new ArrayList<>(estate.parcels());
                    Parcel off = parcels.remove(random.nextInt(parcels.size()));
                    yield EstateChange.put(estate.withParcels(parcels), Estate.create(newId(), estate.type(), estate.ownerId(), "",
                            estate.nationId(), estate.access(), List.of(off)));
                }
                case "relink" -> {
                    Estate tenant = pick(sorted().stream().filter(estate -> estate.type().isTenant()).toList());
                    Estate nation = pick(EstateType.NATION);
                    yield tenant == null || tenant.nationId().equals(nation.id()) ? null
                            : EstateChange.put(tenant.withNation(nation.id()));
                }
                default -> {
                    Estate estate = pick((EstateType) null);
                    yield estate == null ? null : random.nextInt(4) == 0 ? new EstateChange(List.of(), Set.of(estate.id()))
                            : EstateChange.demolish(store, estate.id());
                }
            };
        }

        private static int fit(int value, int least, int most) {
            return Math.max(least, Math.min(most, value));
        }

        /** Zones and citizens are aimed at their nation, or they would hardly ever fit. */
        private Parcel randomParcel(EstateType type, Estate nation) {
            int half = BlockJudge.HALF;
            int size = switch (type) {
                case NATION -> 8 + random.nextInt(16);
                case ZONE -> 4 + random.nextInt(10);
                default -> 1 + random.nextInt(8);
            };
            int other = Math.max(1, size + random.nextInt(7) - 3);
            int x = random.nextInt(2 * half) - half;
            int z = random.nextInt(2 * half) - half;
            int minY = random.nextInt(4);
            int maxY = BlockJudge.TOP - 1 - random.nextInt(4);
            String dimension = random.nextInt(5) == 0 ? "b" : "a";
            if (nation != null && type.isTenant()) {
                Parcel in = pick(nation.parcels());
                Estate zone = pick(sorted().stream().filter(estate -> estate.type() == EstateType.ZONE
                        && nation.id().equals(estate.nationId())).toList());
                if (type == EstateType.CITIZEN && zone != null && random.nextInt(3) > 0) {
                    in = pick(zone.parcels());
                }
                Bounds b = in.footprint().bounds();
                x = b.minX() + random.nextInt(b.width() + 2) - 1;
                z = b.minZ() + random.nextInt(b.length() + 2) - 1;
                dimension = in.dimension();
                if (random.nextInt(4) > 0) {
                    size = Math.min(size, Math.max(1, b.maxX() - x + 1));
                    other = Math.min(other, Math.max(1, b.maxZ() - z + 1));
                    minY = Math.max(minY, in.minY());
                    maxY = Math.min(maxY, in.maxY());
                }
            }
            x = fit(x, -half, half - 1);
            z = fit(z, -half, half - 1);
            size = Math.min(size, half - x);
            other = Math.min(other, half - z);
            maxY = Math.max(minY, maxY);
            Footprint shape = random.nextInt(4) == 0 ? new CircleFootprint(x, z, Math.min(size, other))
                    : new RectFootprint(x, z, size, other);
            return new Parcel(newId(), null, dimension, shape, minY, maxY, TestWorld.ANY);
        }
    }
}
