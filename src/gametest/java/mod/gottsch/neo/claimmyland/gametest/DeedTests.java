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
package mod.gottsch.neo.claimmyland.gametest;

import mod.gottsch.neo.claimmyland.ClaimMyLand;
import mod.gottsch.neo.claimmyland.core.block.FoundationStone;
import mod.gottsch.neo.claimmyland.core.block.entity.FoundationStoneBlockEntity;
import mod.gottsch.neo.claimmyland.core.claim.Bounds;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.NationAccess;
import mod.gottsch.neo.claimmyland.core.claim.Parcel;
import mod.gottsch.neo.claimmyland.core.config.Config;
import mod.gottsch.neo.claimmyland.core.item.DeedFactory;
import mod.gottsch.neo.claimmyland.core.item.ModItems;
import mod.gottsch.neo.claimmyland.core.util.StructurePolicyFactory;
import mod.gottsch.neo.claimmyland.server.Claims;
import mod.gottsch.neo.claimmyland.server.service.Actor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static mod.gottsch.neo.claimmyland.gametest.Stage.X;
import static mod.gottsch.neo.claimmyland.gametest.Stage.Y;
import static mod.gottsch.neo.claimmyland.gametest.Stage.Z;

/**
 * Claiming land with deeds and foundation stones.
 *
 * @author Mark Gottschling on 12/22/2026
 */
@GameTestHolder(ClaimMyLand.MOD_ID)
@PrefixGameTestTemplate(false)
public class DeedTests {

    private static ItemStack personal(int... size) {
        return DeedFactory.createPlayerDeed(Stage.size(size[0], size[1], size[2]));
    }

    private static ItemStack citizen(Estate nation, int... size) {
        return DeedFactory.createCitizenDeed(Stage.size(size[0], size[1], size[2]), nation.id(), nation.name());
    }

    /** Such as "1995 100 1995 to 2004 109 2004". */
    private static String extent(Parcel parcel) {
        Bounds bounds = parcel.footprint().bounds();
        return bounds.minX() + " " + parcel.minY() + " " + bounds.minZ() + " to "
                + bounds.maxX() + " " + parcel.maxY() + " " + bounds.maxZ();
    }

    private static String extentAt(int x, int y, int z) {
        return Claims.store().find(Stage.OVERWORLD, x, y, z).map(holding -> extent(holding.parcel())).orElse("none");
    }

    @GameTest(template = "empty")
    public static void claimingLand(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            ItemStack deed = personal(10, 11, 12);
            stage.checkEquals("a personal deed", "PERSONAL alice", stage.useDeed(stage.alice, deed, X, Y, Z));
            stage.check("is used up", deed.isEmpty());
            stage.check("and says so", stage.heard("Parcel claimed!") && stage.heard("[10 11 12]"));
            stage.checkEquals("the land lies around the stone",
                    "%d %d %d to %d %d %d".formatted(X - 5, Y, Z - 6, X + 4, Y + 10, Z + 5), extentAt(X, Y, Z));
            stage.check("the estate has a name", !Claims.store().all().iterator().next().name().isBlank());

            stage.reset();
            stage.useDeed(stage.alice, new ItemStack(ModItems.PLAYER_DEED_10.get()), X, Y, Z);
            stage.checkEquals("a deed with a set size goes down too",
                    "%d %d %d to %d %d %d".formatted(X - 5, Y - 10, Z - 5, X + 4, Y + 9, Z + 4), extentAt(X, Y, Z));

            stage.reset();
            stage.checkEquals("a nation deed", "NATION alice",
                    stage.useDeed(stage.alice, new ItemStack(ModItems.NATION_DEED_100.get()), X, Y, Z));
            stage.checkEquals("takes the full height", "%d %d %d to %d %d %d".formatted(X - 50,
                    stage.level.getMinBuildHeight(), Z - 50, X + 49, stage.level.getMaxBuildHeight() - 1, Z + 49),
                    extentAt(X, Y, Z));

            stage.reset();
            stage.set(Config.SERVER.general.foundationStoneCentered, false);
            stage.useDeed(stage.alice, personal(10, 11, 12), X, Y, Z);
            stage.checkEquals("the stone can be a corner instead",
                    "%d %d %d to %d %d %d".formatted(X, Y, Z, X + 9, Y + 10, Z + 11), extentAt(X, Y, Z));
        });
    }

    @GameTest(template = "empty")
    public static void foundationStones(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            stage.personal(stage.bob, "bobland", X, Y, Z, 16, 16, 16);
            stage.checkEquals("a deed on someone's land", "PERSONAL bob",
                    stage.useDeed(stage.alice, personal(5, 5, 5), X + 8, Y + 8, Z + 8));
            stage.check("gets no stone", stage.heard("It overlaps bobland"));

            ItemStack deed = personal(5, 5, 5);
            BlockPos near = new BlockPos(X - 4, Y - 1, Z + 8);
            stage.placeStone(stage.alice, deed, near);
            stage.check("next to it, the stone shows what is wrong", isStone(stage, near.above()));
            stage.chat.clear();
            stage.click(stage.alice, deed, near.above(), Direction.UP);
            stage.check("but cannot claim", Stage.at(X - 4, Y, Z + 8).equals("none")
                    && stage.heard("too close to bobland"));
            stage.checkEquals("the deed is kept", 1, deed.getCount());

            BlockPos away = near.west(30);
            stage.placeStone(stage.alice, deed, away);
            stage.check("the stone moves along", !isStone(stage, near.above()) && isStone(stage, away.above()));
            stage.chat.clear();
            stage.click(stage.alice, personal(5, 5, 5), away.above(), Direction.UP);
            stage.check("another deed cannot use it", stage.heard("Only the deed used to place"));
            FoundationStoneBlockEntity stone = (FoundationStoneBlockEntity) stage.level.getBlockEntity(away.above());
            stone.setExpireTime(stage.level.getGameTime() - 1);
            stone.tickServer();
            stage.check("and it does not last", !isStone(stage, away.above()));

            stage.useDeed(stage.alice, personal(5, 1, 5), X - 40, Y, Z);
            stage.check("a flat deed", stage.heard("too small"));
            int top = stage.level.getMaxBuildHeight() - 3;
            stage.useDeed(stage.alice, personal(5, 5, 5), X - 40, top, Z);
            stage.check("above the top of the world", stage.heard("beyond the world boundaries"));
            stage.set(Config.SERVER.general.parcelsPerPlayer, 1);
            stage.useDeed(stage.alice, personal(5, 5, 5), X - 40, Y, Z);
            stage.useDeed(stage.alice, personal(5, 5, 5), X - 80, Y, Z);
            stage.check("one estate too many", Stage.at(X - 80, Y, Z).equals("none") && stage.heard("max. number"));
            stage.fill(near, near.above(), Blocks.AIR);
            stage.fill(away, away.above(), Blocks.AIR);
        });
    }

    private static boolean isStone(Stage stage, BlockPos pos) {
        return stage.level.getBlockState(pos).getBlock() instanceof FoundationStone;
    }

    @GameTest(template = "empty")
    public static void deedsInNations(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Estate gar = stage.nation(stage.alice, "Gar", X, Z);
            Estate far = stage.nation(stage.bob, "Far", X + 500, Z);
            stage.zone(stage.alice, "market", X + 10, Y, Z + 10, 60, 30, 60);
            stage.checkEquals("a new nation is closed", NationAccess.CLOSED, gar.access().nationAccess());
            stage.checkEquals("closed: its own citizen deed", "CITIZEN carol",
                    stage.useDeed(stage.carol, citizen(gar, 6, 6, 6), X + 20, Y + 5, Z + 20));
            stage.check("the citizen builds there, others do not", stage.canBreak(stage.carol, X + 20, Y + 6, Z + 20)
                    && !stage.canBreak(stage.bob, X + 20, Y + 6, Z + 20));
            stage.checkEquals("closed: another nation's deed", "ZONE alice",
                    stage.useDeed(stage.carol, citizen(far, 6, 6, 6), X + 20, Y + 5, Z + 40));
            stage.checkEquals("closed: a personal deed", "ZONE alice",
                    stage.useDeed(stage.carol, personal(6, 6, 6), X + 20, Y + 5, Z + 40));
            stage.check("and says why", stage.heard("not accepting foreign claims"));
            stage.checkEquals("its own deed outside the zones", "NATION alice",
                    stage.useDeed(stage.carol, citizen(gar, 6, 6, 6), X + 85, Y + 5, Z + 85));
            stage.check("and says why", stage.heard("inside a Zone"));
            stage.checkEquals("its own deed outside the nation", "none",
                    stage.useDeed(stage.carol, citizen(gar, 6, 6, 6), X + 200, Y + 5, Z));

            stage.access(gar, access -> access.withNationAccess(NationAccess.OPEN));
            stage.checkEquals("open: another nation's deed", "CITIZEN carol",
                    stage.useDeed(stage.carol, citizen(far, 6, 6, 6), X + 20, Y + 5, Z + 40));
            stage.checkEquals("open: a personal deed", "CITIZEN carol",
                    stage.useDeed(stage.carol, personal(6, 6, 6), X + 40, Y + 5, Z + 20));
            stage.access(gar, access -> access.withBlacklist(Set.of(stage.carol.getUUID())));
            stage.checkEquals("a blacklisted player", "ZONE alice",
                    stage.useDeed(stage.carol, citizen(gar, 6, 6, 6), X + 40, Y + 5, Z + 40));
            stage.checkEquals("a nation in a nation", "ZONE alice",
                    stage.useDeed(stage.bob, new ItemStack(ModItems.NATION_DEED_100.get()), X + 40, Y + 5, Z + 40));

            ItemStack orphan = citizen(far, 6, 6, 6);
            Stage.done(Claims.service().demolish(Actor.player(stage.bob.getUUID()), far.id()));
            stage.useDeed(stage.carol, orphan, X + 200, Y + 5, Z);
            stage.check("a deed whose nation is gone", stage.heard("Invalid deed"));
        });
    }

    @GameTest(template = "empty")
    public static void reclaiming(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            int[] same = {20, 20, 20};
            int[] wide = {40, 10, 20};
            Estate gar = relinquished(stage, NationAccess.CLOSED);
            stage.checkEquals("closed: its own deed of the same size", "CITIZEN bob",
                    reclaim(stage, citizen(gar, same)));
            stage.checkEquals("no longer relinquished", false,
                    Claims.store().ownedBy(stage.bob.getUUID()).get(0).relinquished());
            gar = relinquished(stage, NationAccess.CLOSED);
            stage.checkEquals("the same volume in another shape", "CITIZEN bob", reclaim(stage, citizen(gar, wide)));
            stage.checkEquals("the land keeps its own", "%d %d %d to %d %d %d".formatted(X + 20, Y, Z + 20, X + 39,
                    Y + 19, Z + 39), extentAt(X + 30, Y + 5, Z + 30));
            for (int[] small : new int[][] {{20, 19, 20}, {3, 3, 3}}) {
                gar = relinquished(stage, NationAccess.CLOSED);
                ItemStack deed = citizen(gar, small);
                stage.checkEquals("a deed of " + Arrays.toString(small), "CITIZEN carol", reclaim(stage, deed));
                stage.check("is too small, and kept", deed.getCount() == 1 && stage.heard("insufficient"));
            }
            relinquished(stage, NationAccess.CLOSED);
            stage.checkEquals("closed: a personal deed", "CITIZEN carol", reclaim(stage, personal(same)));
            stage.check("and says why", stage.heard("not accepting foreign claims"));
            Estate far = stage.nation(stage.alice, "Far", X + 500, Z);
            stage.checkEquals("closed: another nation's deed", "CITIZEN carol", reclaim(stage, citizen(far, same)));

            relinquished(stage, NationAccess.OPEN);
            stage.checkEquals("open: a personal deed", "CITIZEN bob", reclaim(stage, personal(same)));
            relinquished(stage, NationAccess.OPEN);
            stage.checkEquals("open: a small personal deed", "CITIZEN carol", reclaim(stage, personal(3, 3, 3)));

            Estate closing = relinquished(stage, NationAccess.OPEN);
            ItemStack deed = personal(same);
            stage.checkEquals("the nation closes between the two uses", "CITIZEN carol", stage.useDeed(stage.bob, deed,
                    X + 30, Y + 5, Z + 30,
                    () -> stage.access(closing, access -> access.withNationAccess(NationAccess.CLOSED))));
            stage.checkEquals("and the deed is kept", 1, deed.getCount());

            gar = relinquished(stage, NationAccess.OPEN);
            stage.access(gar, access -> access.withBlacklist(Set.of(stage.bob.getUUID())));
            stage.checkEquals("a blacklisted player", "CITIZEN carol", reclaim(stage, citizen(gar, same)));
        });
    }

    /** A nation in which carol has given up a parcel of 20 x 20 x 20. Returns the nation. */
    private static Estate relinquished(Stage stage, NationAccess nationAccess) {
        stage.reset();
        Estate gar = stage.nation(stage.alice, "Gar", X, Z);
        stage.zone(stage.alice, "market", X + 10, Y, Z + 10, 60, 30, 60);
        Estate stall = stage.citizen(stage.carol, gar, "stall", X + 20, Y, Z + 20, 20, 20, 20);
        Stage.done(Claims.service().relinquish(Actor.player(stage.carol.getUUID()), stall.id()));
        stage.access(gar, access -> access.withNationAccess(nationAccess));
        return gar;
    }

    private static String reclaim(Stage stage, ItemStack deed) {
        return stage.useDeed(stage.bob, deed, X + 30, Y + 5, Z + 30);
    }

    @GameTest(template = "empty")
    public static void deedsAreGivenBack(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            stage.useDeed(stage.alice, personal(10, 11, 12), X, Y, Z);
            Estate estate = Claims.store().ownedBy(stage.alice.getUUID()).get(0);
            UUID parcelId = estate.parcels().get(0).id();
            stage.run(stage.alice, "cml estate demolish \"" + estate.name() + "\"");
            stage.checkEquals("the deed", List.of("player_deed 10x11x12"), Stage.deeds(stage.alice));
            stage.useDeed(stage.alice, stage.alice.getInventory().items.stream().filter(item -> !item.isEmpty())
                    .findFirst().orElseThrow().copy(), X + 50, Y, Z);
            Estate again = Claims.store().ownedBy(stage.alice.getUUID()).get(0);
            stage.checkEquals("claims the same parcel elsewhere", parcelId, again.parcels().get(0).id());
        });
    }

    @GameTest(template = "empty")
    public static void structures(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            stage.set(Config.SERVER.structureProtection.enabled, true);
            StructurePolicyFactory.invalidate();
            withStructure(stage, BuiltinStructures.VILLAGE_PLAINS, () -> {
                stage.checkEquals("a village", "PERSONAL alice",
                        stage.useDeed(stage.alice, personal(9, 9, 9), X, Y, Z));
                stage.check("only gives a warning", stage.heard("overlaps a shared vanilla structure"));
            });
            stage.reset();
            withStructure(stage, BuiltinStructures.STRONGHOLD, () -> {
                ItemStack deed = personal(9, 9, 9);
                stage.checkEquals("a stronghold", "none", stage.useDeed(stage.alice, deed, X, Y, Z));
                stage.check("stops the claim", deed.getCount() == 1 && stage.heard("overlaps a protected vanilla"));
                stage.set(Config.SERVER.structureProtection.enabled, false);
                stage.checkEquals("unless it is switched off", "PERSONAL alice",
                        stage.useDeed(stage.alice, deed, X, Y, Z));
            });
        });
    }

    /** Lets a chunk say that a structure reaches into it, without building one. */
    private static void withStructure(Stage stage, ResourceKey<Structure> key, Runnable test) {
        Structure structure = stage.level.registryAccess().registryOrThrow(Registries.STRUCTURE).getOrThrow(key);
        ChunkAccess chunk = stage.level.getChunk(new BlockPos(X, Y, Z));
        chunk.addReferenceForStructure(structure, chunk.getPos().toLong());
        try {
            test.run();
        } finally {
            chunk.setAllReferences(Map.of());
        }
    }
}
