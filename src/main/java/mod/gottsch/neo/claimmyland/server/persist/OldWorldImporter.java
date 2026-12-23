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
package mod.gottsch.neo.claimmyland.server.persist;

import com.google.gson.JsonArray;
import mod.gottsch.neo.claimmyland.core.claim.Bounds;
import mod.gottsch.neo.claimmyland.core.claim.ClaimRules;
import mod.gottsch.neo.claimmyland.core.claim.Coverage;
import mod.gottsch.neo.claimmyland.core.claim.DeedBudget;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.EstateChange;
import mod.gottsch.neo.claimmyland.core.claim.EstateStore;
import mod.gottsch.neo.claimmyland.core.claim.EstateType;
import mod.gottsch.neo.claimmyland.core.claim.EstateView;
import mod.gottsch.neo.claimmyland.core.claim.Holding;
import mod.gottsch.neo.claimmyland.core.claim.Parcel;
import mod.gottsch.neo.claimmyland.core.claim.Problem;
import net.minecraft.nbt.CompoundTag;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Turns the parcels of a 2.x world into estates.
 * <p>
 * Nobody's land is dropped because it breaks a rule. Land that v3 would refuse today is kept and
 * reported, and what 2.x bugs have left behind is repaired:
 * <ul>
 * <li>an estate with parcels of several kinds becomes one estate for each kind
 * <li>zones and citizens whose nation has no land join the nation they stand in, or get their nation
 * back on just the land they use
 * </ul>
 *
 * @author Mark Gottschling on 12/22/2026
 */
public final class OldWorldImporter {

    /** The estates of the old world, and what there is to say about them. */
    public record Result(List<Estate> estates, ImportReport report) {
    }

    /** The parcels that will be one estate. */
    private record Group(UUID estateId, EstateType type, UUID nationId) {

        static Group of(OldParcel parcel) {
            return new Group(parcel.estate().id(), parcel.type(),
                    parcel.nation() == null ? null : parcel.nation().id());
        }
    }

    private final ClaimRules rules;
    private final List<String> warnings = new ArrayList<>();
    private final Map<UUID, Estate> estates = new LinkedHashMap<>();
    private final Set<UUID> parcelIds = new HashSet<>();

    private OldWorldImporter(ClaimRules rules) {
        this.rules = rules;
    }

    /** @param data the data part of 2.x's own save file */
    public static Result importSave(CompoundTag data, String source, ClaimRules rules) {
        return new OldWorldImporter(rules).run(OldSaveReader.readSave(data), source);
    }

    public static Result importBackup(JsonArray backup, String source, ClaimRules rules) {
        return new OldWorldImporter(rules).run(OldSaveReader.readBackup(backup), source);
    }

    private Result run(OldSaveReader.Contents contents, String source) {
        warnings.addAll(contents.warnings());
        Map<Group, List<OldParcel>> groups = new LinkedHashMap<>();
        // nations first, since the others refer to the ID of theirs
        for (boolean nations : new boolean[] {true, false}) {
            for (OldParcel parcel : contents.parcels()) {
                if ((parcel.type() == EstateType.NATION) == nations) {
                    groups.computeIfAbsent(Group.of(parcel), group -> new ArrayList<>()).add(parcel);
                }
            }
        }
        Map<UUID, OldParcel.OldEstate> lostNations = new LinkedHashMap<>();
        Map<UUID, List<Estate>> homeless = new LinkedHashMap<>();
        groups.forEach((group, parcels) -> {
            Estate estate = estate(group, parcels);
            if (!group.type().isTenant() || estates.containsKey(group.nationId())) {
                estates.put(estate.id(), estate);
                return;
            }
            Optional<Estate> host = nationAround(estate);
            if (host.isPresent()) {
                warnings.add("Repaired: " + describe(estate) + " belonged to a nation without land. It now belongs to "
                        + describe(host.get()) + ", where it stands");
                estates.put(estate.id(), estate.withNation(host.get().id()));
            } else {
                lostNations.put(group.nationId(), parcels.get(0).nation());
                homeless.computeIfAbsent(group.nationId(), id -> new ArrayList<>()).add(estate);
            }
        });
        lostNations.forEach((id, nation) -> bringBack(id, nation, homeless.get(id)));
        warnAboutBrokenRules();
        int imported = estates.values().stream().mapToInt(estate -> estate.parcels().size()).sum();
        return new Result(List.copyOf(estates.values()),
                new ImportReport(source, contents.listed(), imported, estates.size(), warnings));
    }

    private Estate estate(Group group, List<OldParcel> old) {
        OldParcel.OldEstate from = old.get(0).estate();
        UUID id = group.estateId();
        String name = from.name().isBlank() ? "Estate-" + id.toString().substring(0, 8) : from.name();
        if (estates.containsKey(id)) {
            id = derivedId(id, group.type() + " " + group.nationId());
            warnings.add("Repaired: the estate '" + name + "' had parcels of more than one kind. Its "
                    + group.type().name().toLowerCase(Locale.ROOT) + " parcels are an estate of their own now");
        }
        List<Parcel> parcels = new ArrayList<>();
        for (OldParcel parcel : old) {
            UUID parcelId = parcel.id();
            if (!parcelIds.add(parcelId)) {
                parcelId = derivedId(parcelId, "copy " + parcelIds.size());
                parcelIds.add(parcelId);
                warnings.add("Repaired: two parcels had the same ID, one of them '" + parcel.name() + "' in '" + name + "'");
            }
            parcels.add(parcel.toParcel(parcelId));
        }
        Estate estate = Estate.create(id, group.type(), from.ownerId(), name, group.nationId(), from.access(), parcels);
        if (from.relinquished() && group.type() != EstateType.CITIZEN) {
            warnings.add("Repaired: " + describe(estate) + " was relinquished, which only citizens can be");
        }
        return estate.withRelinquished(from.relinquished() && group.type() == EstateType.CITIZEN);
    }

    private Optional<Estate> nationAround(Estate tenant) {
        return estates.values().stream()
                .filter(estate -> estate.type() == EstateType.NATION)
                .filter(nation -> tenant.parcels().stream()
                        .allMatch(parcel -> Coverage.uncovered(parcel, nation.parcels()).isEmpty()))
                .findFirst();
    }

    /** 2.x saves a copy of the nation in each of its zones and citizens. Only its land is lost. */
    private void bringBack(UUID id, OldParcel.OldEstate nation, List<Estate> tenants) {
        List<Parcel> land = new ArrayList<>();
        // zones first, since most citizens stand in one
        for (EstateType type : List.of(EstateType.ZONE, EstateType.CITIZEN)) {
            for (Estate tenant : tenants) {
                for (Parcel parcel : tenant.parcels()) {
                    if (tenant.type() == type && !Coverage.uncovered(parcel, land).isEmpty()) {
                        Bounds bounds = parcel.footprint().bounds();
                        land.add(new Parcel(derivedId(parcel.id(), "nation"), null, parcel.dimension(),
                                parcel.footprint(), parcel.minY(), parcel.maxY(),
                                DeedBudget.fixed(bounds.width(), parcel.height(), bounds.length())));
                    }
                }
            }
        }
        UUID newId = estates.containsKey(id) ? derivedId(id, "nation") : id;
        String name = nation.name().isBlank() ? "Estate-" + id.toString().substring(0, 8) : nation.name();
        Estate estate = Estate.create(newId, EstateType.NATION, nation.ownerId(), name, null, nation.access(), land);
        estates.put(newId, estate);
        tenants.forEach(tenant -> estates.put(tenant.id(), tenant.withNation(newId)));
        warnings.add("Repaired: " + describe(estate) + " had " + tenants.size() + " estates in it but no land. "
                + "It has the land that they use now");
    }

    private static UUID derivedId(UUID id, String what) {
        return UUID.nameUUIDFromBytes((id + " " + what).getBytes(StandardCharsets.UTF_8));
    }

    // ------------------------------------------------------------------ what v3 would refuse today

    private void warnAboutBrokenRules() {
        EstateStore store = new EstateStore();
        store.load(estates.values());
        Set<String> said = new HashSet<>();
        for (Estate estate : estates.values()) {
            // as if this one were being claimed now, and all others were there already
            for (Problem problem : rules.check(new Without(store, estate.id()), EstateChange.put(estate)).problems()) {
                Estate other = problem.otherId() == null ? null : estates.get(problem.otherId());
                String pair = problem.reason() + " " + (other == null || estate.id().compareTo(other.id()) < 0
                        ? estate.id() + " " + problem.otherId() : other.id() + " " + estate.id());
                if (said.add(pair)) {
                    warnings.add("Kept as it is: " + describe(estate) + " " + inWords(problem)
                            + (other == null ? "" : " " + describe(other)));
                }
            }
        }
    }

    private static String inWords(Problem problem) {
        return switch (problem.reason()) {
            case OUTSIDE_WORLD -> "reaches outside the world";
            case TOO_WIDE -> "is wider than the settings allow";
            case TOO_MANY_PARCELS -> "has more parcels than the settings allow";
            case TOO_MUCH_AREA -> "has more land than the settings allow";
            case OTHER_DIMENSION -> "has land in more than one dimension";
            case NO_OUTPOSTS -> "has outposts, which are turned off";
            case NOT_COVERED -> "is not completely inside";
            case HALF_IN_ZONE -> "is only partly inside";
            case ZONE_SPLIT -> "lies in two separate parts of";
            case OVERLAPS -> "overlaps";
            case TOO_CLOSE -> "is closer than the buffer allows to";
            default -> "breaks the rule " + problem.reason();
        };
    }

    private static String describe(Estate estate) {
        Parcel first = estate.parcels().get(0);
        Bounds bounds = first.footprint().bounds();
        return estate.type().name().toLowerCase(Locale.ROOT) + " '" + estate.name() + "' at "
                + bounds.minX() + ", " + first.minY() + ", " + bounds.minZ();
    }

    /** The world without one estate. Its zones and citizens stay, and still refer to it. */
    private record Without(EstateStore store, UUID id) implements EstateView {

        @Override
        public Optional<Estate> get(UUID estateId) {
            return estateId.equals(id) ? Optional.empty() : store.get(estateId);
        }

        @Override
        public Collection<Estate> tenants(UUID nationId) {
            return store.tenants(nationId);
        }

        @Override
        public List<Holding> near(String dimension, Bounds area, int minY, int maxY) {
            return store.near(dimension, area, minY, maxY).stream()
                    .filter(holding -> !holding.estate().id().equals(id)).toList();
        }
    }
}
