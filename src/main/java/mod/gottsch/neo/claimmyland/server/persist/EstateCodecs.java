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

import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import mod.gottsch.neo.claimmyland.core.claim.AccessGroup;
import mod.gottsch.neo.claimmyland.core.claim.AccessKind;
import mod.gottsch.neo.claimmyland.core.claim.AccessPolicy;
import mod.gottsch.neo.claimmyland.core.claim.BlockException;
import mod.gottsch.neo.claimmyland.core.claim.BlockSpot;
import mod.gottsch.neo.claimmyland.core.claim.BorderMark;
import mod.gottsch.neo.claimmyland.core.claim.CircleFootprint;
import mod.gottsch.neo.claimmyland.core.claim.DeedBudget;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.EstateFlag;
import mod.gottsch.neo.claimmyland.core.claim.EstateType;
import mod.gottsch.neo.claimmyland.core.claim.Footprint;
import mod.gottsch.neo.claimmyland.core.claim.NationAccess;
import mod.gottsch.neo.claimmyland.core.claim.Parcel;
import mod.gottsch.neo.claimmyland.core.claim.RectFootprint;
import mod.gottsch.neo.claimmyland.core.claim.Visitors;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * How an estate is written down. The world's save file and the JSON backups share this one description,
 * so that nothing can be in the one and missing from the other.
 *
 * @author Mark Gottschling on 12/22/2026
 */
public final class EstateCodecs {

    private static final Codec<UUID> ID = Codec.STRING.comapFlatMap(EstateCodecs::parseId, UUID::toString);

    private static final Codec<Set<UUID>> IDS = sorted(ID, Comparator.naturalOrder());

    private static final MapCodec<RectFootprint> RECT = RecordCodecBuilder.mapCodec(it -> it.group(
            Codec.INT.fieldOf("x").forGetter(RectFootprint::minX),
            Codec.INT.fieldOf("z").forGetter(RectFootprint::minZ),
            Codec.INT.fieldOf("width").forGetter(RectFootprint::width),
            Codec.INT.fieldOf("length").forGetter(RectFootprint::length)
    ).apply(it, RectFootprint::new));

    private static final MapCodec<CircleFootprint> CIRCLE = RecordCodecBuilder.mapCodec(it -> it.group(
            Codec.INT.fieldOf("x").forGetter(CircleFootprint::minX),
            Codec.INT.fieldOf("z").forGetter(CircleFootprint::minZ),
            Codec.INT.fieldOf("width").forGetter(CircleFootprint::width)
    ).apply(it, CircleFootprint::new));

    /** A circle has no length, and that is how the two are told apart. */
    private static final Codec<Footprint> FOOTPRINT = Codec.either(RECT.codec(), CIRCLE.codec()).comapFlatMap(
            either -> DataResult.success(either.map(Function.identity(), Function.identity())),
            footprint -> footprint instanceof CircleFootprint circle
                    ? Either.right(circle) : Either.left((RectFootprint) footprint));

    private static final Codec<DeedBudget> BUDGET = RecordCodecBuilder.create(it -> it.group(
            byName(DeedBudget.Kind.class).fieldOf("kind").forGetter(DeedBudget::kind),
            Codec.LONG.fieldOf("amount").forGetter(DeedBudget::amount),
            Codec.INT.fieldOf("widestSide").forGetter(DeedBudget::widestSide),
            Codec.INT.optionalFieldOf("width", 0).forGetter(DeedBudget::width),
            Codec.INT.optionalFieldOf("height", 0).forGetter(DeedBudget::height),
            Codec.INT.optionalFieldOf("length", 0).forGetter(DeedBudget::length)
    ).apply(it, DeedBudget::new));

    public static final Codec<Parcel> PARCEL = RecordCodecBuilder.create(it -> it.group(
            ID.fieldOf("id").forGetter(Parcel::id),
            Codec.STRING.optionalFieldOf("name").forGetter(parcel -> Optional.ofNullable(parcel.name())),
            Codec.STRING.fieldOf("dimension").forGetter(Parcel::dimension),
            FOOTPRINT.fieldOf("footprint").forGetter(Parcel::footprint),
            Codec.INT.fieldOf("minY").forGetter(Parcel::minY),
            Codec.INT.fieldOf("maxY").forGetter(Parcel::maxY),
            BUDGET.fieldOf("budget").forGetter(Parcel::budget)
    ).apply(it, (id, name, dimension, footprint, minY, maxY, budget) ->
            new Parcel(id, name.orElse(null), dimension, footprint, minY, maxY, budget)));

    private static final Codec<Visitors> VISITORS = byName(Visitors.class);

    private static final Codec<Map.Entry<BlockSpot, BlockException>> BLOCK_EXCEPTION =
            RecordCodecBuilder.create(it -> it.group(
                    Codec.STRING.fieldOf("dimension").forGetter(entry -> entry.getKey().dimension()),
                    Codec.INT.fieldOf("x").forGetter(entry -> entry.getKey().x()),
                    Codec.INT.fieldOf("y").forGetter(entry -> entry.getKey().y()),
                    Codec.INT.fieldOf("z").forGetter(entry -> entry.getKey().z()),
                    Codec.STRING.fieldOf("block").forGetter(entry -> entry.getValue().block()),
                    byName(AccessGroup.class).fieldOf("group").forGetter(entry -> entry.getValue().group()),
                    VISITORS.fieldOf("visitors").forGetter(entry -> entry.getValue().visitors())
            ).apply(it, (dimension, x, y, z, block, group, visitors) -> Map.entry(
                    new BlockSpot(dimension, x, y, z), new BlockException(block, group, visitors))));

    private static final Codec<Map<BlockSpot, BlockException>> BLOCK_EXCEPTIONS = BLOCK_EXCEPTION.listOf().xmap(
            entries -> entries.stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (a, b) -> b)),
            exceptions -> List.copyOf(exceptions.entrySet()));

    private static final Codec<AccessPolicy> ACCESS = RecordCodecBuilder.create(it -> it.group(
            IDS.optionalFieldOf("players", Set.of()).forGetter(AccessPolicy::players),
            IDS.optionalFieldOf("blacklist", Set.of()).forGetter(AccessPolicy::blacklist),
            Codec.unboundedMap(byName(AccessGroup.class), VISITORS).optionalFieldOf("groups", Map.of())
                    .forGetter(AccessPolicy::groups),
            Codec.unboundedMap(byName(AccessKind.class), Codec.unboundedMap(Codec.STRING, VISITORS))
                    .optionalFieldOf("exceptions", Map.of()).forGetter(AccessPolicy::kinds),
            BLOCK_EXCEPTIONS.optionalFieldOf("blocks", Map.of()).forGetter(AccessPolicy::blocks),
            Codec.unboundedMap(byName(EstateFlag.class), Codec.BOOL).optionalFieldOf("flags", Map.of())
                    .forGetter(AccessPolicy::flags),
            byName(NationAccess.class).optionalFieldOf("nationAccess", NationAccess.CLOSED)
                    .forGetter(AccessPolicy::nationAccess)
    ).apply(it, AccessPolicy::new));

    private static final Codec<BorderMark> BORDER_MARK = RecordCodecBuilder.create(it -> it.group(
            ID.fieldOf("viewer").forGetter(BorderMark::viewerId),
            ID.fieldOf("parcel").forGetter(BorderMark::parcelId),
            Codec.INT.fieldOf("y").forGetter(BorderMark::y)
    ).apply(it, BorderMark::new));

    /** The records refuse values that make no sense. Here that becomes an error for the one estate. */
    public static final Codec<Estate> ESTATE = safely(RecordCodecBuilder.create(it -> it.group(
            ID.fieldOf("id").forGetter(Estate::id),
            byName(EstateType.class).fieldOf("type").forGetter(Estate::type),
            ID.optionalFieldOf("owner").forGetter(estate -> Optional.ofNullable(estate.ownerId())),
            Codec.STRING.fieldOf("name").forGetter(Estate::name),
            ID.optionalFieldOf("nation").forGetter(estate -> Optional.ofNullable(estate.nationId())),
            ACCESS.optionalFieldOf("access", AccessPolicy.NONE).forGetter(Estate::access),
            PARCEL.listOf().fieldOf("parcels").forGetter(Estate::parcels),
            BORDER_MARK.listOf().optionalFieldOf("borderMarks", List.of()).forGetter(Estate::borderMarks),
            Codec.BOOL.optionalFieldOf("relinquished", false).forGetter(Estate::relinquished),
            Codec.INT.optionalFieldOf("revision", 1).forGetter(Estate::revision),
            IDS.optionalFieldOf("formerIds", Set.of()).forGetter(Estate::formerIds)
    ).apply(it, (id, type, owner, name, nation, access, parcels, marks, relinquished, revision,
                 formerIds) ->
            new Estate(id, type, owner.orElse(null), name, nation.orElse(null), access, parcels, marks,
                    relinquished, revision, formerIds))));

    private EstateCodecs() {
    }

    private static DataResult<UUID> parseId(String text) {
        try {
            return DataResult.success(UUID.fromString(text));
        } catch (IllegalArgumentException e) {
            return DataResult.error(() -> "not an ID: " + text);
        }
    }

    private static <E extends Enum<E>> Codec<E> byName(Class<E> type) {
        return Codec.STRING.comapFlatMap(text -> {
            try {
                return DataResult.success(Enum.valueOf(type, text.toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                return DataResult.error(() -> "unknown " + type.getSimpleName() + ": " + text);
            }
        }, value -> value.name().toLowerCase(Locale.ROOT));
    }

    /** Always in the same order, so that two backups of the same estate are the same text. */
    private static <T> Codec<Set<T>> sorted(Codec<T> element, Comparator<T> order) {
        return element.listOf().xmap(Set::copyOf, set -> set.stream().sorted(order).toList());
    }

    private static <T> Codec<T> safely(Codec<T> codec) {
        return new Codec<>() {
            @Override
            public <D> DataResult<Pair<T, D>> decode(DynamicOps<D> ops, D input) {
                try {
                    return codec.decode(ops, input);
                } catch (RuntimeException e) {
                    return DataResult.error(e::getMessage);
                }
            }

            @Override
            public <D> DataResult<D> encode(T input, DynamicOps<D> ops, D prefix) {
                return codec.encode(input, ops, prefix);
            }
        };
    }
}
