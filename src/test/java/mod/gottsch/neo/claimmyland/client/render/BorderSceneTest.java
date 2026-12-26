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

import mod.gottsch.neo.claimmyland.client.claim.ClientClaims;
import mod.gottsch.neo.claimmyland.client.render.BorderScene.Fill;
import mod.gottsch.neo.claimmyland.core.claim.AccessPolicy;
import mod.gottsch.neo.claimmyland.core.claim.BorderMark;
import mod.gottsch.neo.claimmyland.core.claim.Brackets;
import mod.gottsch.neo.claimmyland.core.claim.ClaimSettings;
import mod.gottsch.neo.claimmyland.core.claim.ColumnSet;
import mod.gottsch.neo.claimmyland.core.claim.DeedBudget;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.EstateType;
import mod.gottsch.neo.claimmyland.core.claim.Face;
import mod.gottsch.neo.claimmyland.core.claim.Parcel;
import mod.gottsch.neo.claimmyland.core.claim.RectFootprint;
import mod.gottsch.neo.claimmyland.network.ClaimSettingsPacket;
import mod.gottsch.neo.claimmyland.network.EstateInfo;
import mod.gottsch.neo.claimmyland.network.EstateSnapshotPacket;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * What is drawn around estates that have a border stone.
 *
 * @author Mark Gottschling on 12/25/2026
 */
class BorderSceneTest {

    private static final String WORLD = "minecraft:overworld";
    private static final UUID ANN = new UUID(0, 1);
    private static final int Y = 64;
    private static final int GREEN = BorderColors.of(EstateType.PERSONAL);

    private static Estate estate(EstateType type, Estate nation, boolean hasStone, int x, int z, int width) {
        return estate(type, nation, hasStone, x, z, width, 40, Y);
    }

    private static Estate estate(EstateType type, Estate nation, boolean hasStone, int x, int z, int width, int minY, int stoneY) {
        Parcel land = new Parcel(UUID.randomUUID(), null, WORLD, new RectFootprint(x, z, width, width), minY, 89,
                DeedBudget.blocks(Long.MAX_VALUE, 9999));
        Estate estate = Estate.create(UUID.randomUUID(), type, ANN, type + " " + x, nation == null ? null : nation.id(),
                AccessPolicy.NONE, List.of(land));
        return hasStone ? estate.withBorderMark(new BorderMark(ANN, land.id(), stoneY), true) : estate;
    }

    /** With a buffer of 3 around parcels and 10 around nations. */
    private static BorderScene scene(Estate... estates) {
        Map<EstateType, ClaimSettings.Limits> limits = new EnumMap<>(EstateType.class);
        for (EstateType type : EstateType.values()) {
            limits.put(type, new ClaimSettings.Limits(512, 8, 300_000));
        }
        ClientClaims claims = new ClientClaims();
        claims.accept(new ClaimSettingsPacket(new ClaimSettings(3, 10, 0, true, limits,
                Map.of(WORLD, new ClaimSettings.HeightRange(-64, 319))), Set.of(), true, false));
        claims.accept(new EstateSnapshotPacket(true, true,
                Arrays.stream(estates).map(estate -> new EstateInfo(estate, "Ann", true)).toList()));
        BorderScene scene = new BorderScene.Tracer().trace(claims, WORLD, ANN);
        Map<String, ColumnSet> planes = new HashMap<>();
        for (Fill fill : scene.fills()) {
            ColumnSet sides = fill.face().sides();
            planes.merge(fill.face().axis() + " " + fill.face().at(), sides, (a, b) -> {
                ColumnSet both = new ColumnSet.Builder().add(a).add(b).build();
                assertEquals(a.count() + b.count(), both.count(), "one side twice");
                return both;
            });
        }
        return scene;
    }

    private static ColumnSet square(int x, int z, int width) {
        return ColumnSet.of(new RectFootprint(x, z, width, width));
    }

    /** Which colour a block has at the height of the stones, or -1. */
    private static int color(BorderScene scene, int x, int z) {
        return scene.fills().stream().filter(BorderSceneTest::isOnTheGround).filter(fill -> fill.face().sides().contains(x, z))
                .map(Fill::rgb).findFirst().orElse(-1);
    }

    private static boolean isOnTheGround(Fill fill) {
        return fill.face().axis() == Face.Axis.Y && fill.face().at() == Y;
    }

    @Test
    void aBorderHasItsBufferAroundIt() {
        Estate anns = estate(EstateType.PERSONAL, null, true, 0, 0, 10);
        BorderScene scene = scene(anns, estate(EstateType.PERSONAL, null, false, 100, 0, 10));
        assertEquals(1, scene.borders().size(), "only with a stone");
        assertEquals(List.of(new Fill(Face.level(Y, square(0, 0, 10)), GREEN)),
                scene.fills().stream().filter(BorderSceneTest::isOnTheGround).toList(), "only its floor on the ground");
        assertEquals(Brackets.around(3, anns.parcels()).faces().stream().map(face -> new Fill(face, BorderColors.GAP)).toList(),
                scene.fills().stream().filter(fill -> !isOnTheGround(fill)).toList(), "and strips along its edges");
    }

    @Test
    void zonesHaveNoBufferAndNationsAWideOne() {
        Estate nation = estate(EstateType.NATION, null, true, 0, 0, 100);
        BorderScene scene = scene(nation, estate(EstateType.ZONE, nation, true, 20, 20, 40));
        assertEquals(Set.of(30, 100), scene.fills().stream().filter(fill -> fill.rgb() == BorderColors.GAP && !isOnTheGround(fill)
                && fill.face().axis() == Face.Axis.Y).map(fill -> fill.face().at()).collect(Collectors.toSet()));
        assertEquals(BorderColors.of(EstateType.ZONE), color(scene, 20, 20));
        assertEquals(BorderColors.of(EstateType.NATION), color(scene, 19, 20));
        assertEquals(-1, color(scene, -10, 50));
    }

    @Test
    void theBracketsOfACitizenLieOnTheNationButNotOnOtherCitizens() {
        Estate nation = estate(EstateType.NATION, null, true, 0, 0, 100);
        // the buffer of the first one ends at the height of the stones on the others
        BorderScene scene = scene(nation, estate(EstateType.CITIZEN, nation, true, 20, 20, 10, Y + 3, Y + 6),
                estate(EstateType.CITIZEN, nation, true, 30, 20, 10));
        assertEquals(BorderColors.GAP, color(scene, 17, 25));
        assertEquals(BorderColors.of(EstateType.NATION), color(scene, 18, 25));
        assertEquals(BorderColors.of(EstateType.CITIZEN), color(scene, 32, 25), "where the strip would be");
        assertEquals(3, scene.borders().size());
    }
}
