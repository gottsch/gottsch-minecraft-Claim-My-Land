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

import mod.gottsch.neo.claimmyland.core.claim.ColumnSet;
import mod.gottsch.neo.claimmyland.core.claim.Outline;
import mod.gottsch.neo.claimmyland.core.claim.Outline.Loop;
import mod.gottsch.neo.claimmyland.core.claim.Outline.Point;
import mod.gottsch.neo.claimmyland.core.claim.Parcel;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * The particles around a stone that was placed, and along the border of land that was claimed.
 *
 * @author Mark Gottschling on 12/23/2026
 */
final class ClaimParticles {

    /** In blocks. The whole border of a parcel sparkles up to this length. */
    private static final int WHOLE_BORDER = 128;
    /** In blocks. How far to either side of the stone a longer one does. */
    private static final int REACH = 12;

    private ClaimParticles() {
    }

    /** A ring of dust from below the stone, and some smoke above it. */
    static void stonePlaced(BlockPos stone) {
        Level level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        double x = stone.getX() + 0.5;
        double z = stone.getZ() + 0.5;
        for (int i = 0; i < 24; i++) {
            double angle = 2 * Math.PI * i / 24;
            level.addParticle(ParticleTypes.POOF, x + Math.cos(angle) * 0.6, stone.getY(), z + Math.sin(angle) * 0.6,
                    Math.cos(angle) * 0.14, 0.025, Math.sin(angle) * 0.14);
        }
        RandomSource random = level.getRandom();
        for (int i = 0; i < 10; i++) {
            level.addParticle(ParticleTypes.SMOKE, x + jitter(random, 0.4), stone.getY() + 0.5,
                    z + jitter(random, 0.4), 0, 0.07 + random.nextDouble() * 0.06, 0);
        }
    }

    static void claimed(Parcel parcel, BlockPos stone) {
        Level level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        for (Loop loop : Outline.of(ColumnSet.of(parcel.footprint())).loops()) {
            List<Point> corners = loop.corners();
            for (int i = 0; i < corners.size(); i++) {
                sparkle(level, corners.get(i), corners.get((i + 1) % corners.size()), stone,
                        loop.length() <= WHOLE_BORDER);
            }
        }
    }

    private static void sparkle(Level level, Point from, Point to, BlockPos stone, boolean isWhole) {
        int stepX = Integer.signum(to.x() - from.x());
        int stepZ = Integer.signum(to.z() - from.z());
        for (int x = from.x(), z = from.z(); x != to.x() || z != to.z(); x += stepX, z += stepZ) {
            if (isWhole || Math.abs(stepX != 0 ? x - stone.getX() : z - stone.getZ()) <= REACH) {
                // the land is to the right, so left is away from it
                sparkle(level, x + stepX * 0.5, stone.getY() + 0.5, z + stepZ * 0.5, stepZ, -stepX);
            }
        }
    }

    private static void sparkle(Level level, double x, double y, double z, int awayX, int awayZ) {
        RandomSource random = level.getRandom();
        for (double height : new double[] {0, 0.3}) {
            level.addParticle(ParticleTypes.HAPPY_VILLAGER, x + jitter(random, 0.3), y + height,
                    z + jitter(random, 0.3), 0, 0.08 + random.nextDouble() * 0.05, 0);
        }
        level.addParticle(ParticleTypes.POOF, x, y, z, awayX * 0.12, 0.04, awayZ * 0.12);
        level.addParticle(ParticleTypes.POOF, x, y + 0.2, z, awayX * 0.08, 0.06, awayZ * 0.08);
    }

    private static double jitter(RandomSource random, double range) {
        return (random.nextDouble() - 0.5) * range;
    }
}
