/*
 * This file is part of  Claim My Land.
 * Copyright (c) 2024 Mark Gottschling (gottsch)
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
package mod.gottsch.neo.claimmyland.core.parcel;

import mod.gottsch.neo.claimmyland.core.claim.EstateType;
import net.minecraft.util.StringRepresentable;
import org.jetbrains.annotations.NotNull;

import java.util.EnumSet;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Create by Mark Gottschling on Sep 14, 2024
 */
public enum ParcelType implements StringRepresentable {
    PLAYER,
    NATION,
    CITIZEN,
    ZONE,
    NONE;
    // TODO add TRANSFER

    public static List<String> getNames() {
        return EnumSet.allOf(ParcelType.class).stream().map(Enum::name).collect(Collectors.toList());
    }

    /** What the client calls a type of the new core. Goes away with the client's own store in M3. */
    public static ParcelType of(EstateType type) {
        return switch (type) {
            case PERSONAL -> PLAYER;
            case NATION -> NATION;
            case ZONE -> ZONE;
            case CITIZEN -> CITIZEN;
            case PARK -> NONE;
        };
    }

    public static ParcelType fromString(String value) {
        try {
            return valueOf(value);
        } catch (IllegalArgumentException e) {
            return NONE;
        }
    }

    public boolean isLeaf() {
        return this == CITIZEN || this == PLAYER;
    }

    public static boolean isAllowedAncestor(ParcelType enclosingType, ParcelType placingType) {
        return switch (placingType) {
            case ZONE    -> enclosingType == ParcelType.NATION;
            case CITIZEN -> enclosingType == ParcelType.NATION || enclosingType == ParcelType.ZONE;
            default      -> false; // NATION, PLAYER — no allowed ancestors
        };
    }

    public static boolean isAllowedDescendant(ParcelType enclosedType, ParcelType placingType) {
        return switch (placingType) {
            case NATION -> enclosedType == ParcelType.ZONE || enclosedType == ParcelType.CITIZEN;
            case ZONE   -> enclosedType == ParcelType.CITIZEN;
            default     -> false; // CITIZEN, PLAYER — no allowed descendants
        };
    }

    @Override
    public String toString() {
        return this.name();
    }

    @Override
    public @NotNull String getSerializedName() {
        return this.name();
    }
}
