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
package mod.gottsch.neo.claimmyland.client.render;

import mod.gottsch.neo.claimmyland.core.claim.EstateType;

import java.awt.Color;

/**
 * The colours of borders, in the world and on the map. All are 0xRRGGBB.
 *
 * @author Mark Gottschling on 12/23/2026
 */
public final class BorderColors {

    /** A preview that would be refused. No estate that exists is ever red. */
    public static final int REFUSED = 0xFF0000;
    /** An estate that a preview runs into or comes too close to. */
    public static final int IN_THE_WAY = 0xFF8000;
    /** The gap that others have to keep. */
    public static final int GAP = 0xFFFFFF;

    private BorderColors() {
    }

    public static int of(EstateType type) {
        return switch (type) {
            case NATION -> 0x00AAFF;
            case ZONE -> 0xFFFF55;
            case CITIZEN -> 0xAA55FF;
            case PERSONAL, PARK -> 0x55FF55;
        };
    }

    /** What belongs to someone else is less bright. */
    public static int of(EstateType type, boolean isMine) {
        int rgb = of(type);
        if (isMine) {
            return rgb;
        }
        float[] hsb = Color.RGBtoHSB(rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF, null);
        return Color.HSBtoRGB(hsb[0], hsb[1] * 0.3f, hsb[2] * 0.6f) & 0xFFFFFF;
    }
}
