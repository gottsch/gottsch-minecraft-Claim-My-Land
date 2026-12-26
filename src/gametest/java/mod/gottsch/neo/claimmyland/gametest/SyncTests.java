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
import mod.gottsch.neo.claimmyland.core.block.ModBlocks;
import mod.gottsch.neo.claimmyland.core.block.entity.BorderStoneBlockEntity;
import mod.gottsch.neo.claimmyland.core.claim.ClaimRequest;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.EstateFlag;
import mod.gottsch.neo.claimmyland.core.claim.Outline;
import mod.gottsch.neo.claimmyland.core.claim.Parcel;
import mod.gottsch.neo.claimmyland.core.claim.Wireframe;
import mod.gottsch.neo.claimmyland.core.config.Config;
import mod.gottsch.neo.claimmyland.core.event.PlayerEvents;
import mod.gottsch.neo.claimmyland.core.item.DeedFactory;
import mod.gottsch.neo.claimmyland.core.item.ModItems;
import mod.gottsch.neo.claimmyland.network.CelebrationPacket;
import mod.gottsch.neo.claimmyland.network.EstateSnapshotPacket;
import mod.gottsch.neo.claimmyland.network.EstateUpdatePacket;
import mod.gottsch.neo.claimmyland.server.ClaimSync;
import mod.gottsch.neo.claimmyland.server.Claims;
import mod.gottsch.neo.claimmyland.server.service.Actor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Set;

import static mod.gottsch.neo.claimmyland.gametest.Stage.X;
import static mod.gottsch.neo.claimmyland.gametest.Stage.Y;
import static mod.gottsch.neo.claimmyland.gametest.Stage.Z;

/**
 * What clients are told, which is all they have to draw borders, the HUD and the map with, and the
 * border stones that decide which borders are shown.
 *
 * @author Mark Gottschling on 12/22/2026
 */
@GameTestHolder(ClaimMyLand.MOD_ID)
@PrefixGameTestTemplate(false)
public class SyncTests {

    @GameTest(template = "empty")
    public static void everyoneFollowsEveryChange(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Client alice = new Client(stage, stage.alice);
            Client bob = new Client(stage, stage.bob);
            Client carol = new Client(stage, stage.carol);
            Runnable allAgree = () -> {
                String when = "after " + stage.chat;
                alice.agrees(when);
                bob.agrees(when);
                carol.agrees(when);
            };
            Estate gar = stage.nation(stage.alice, "Gar", X, Z);
            allAgree.run();
            // a second parcel, and a zone across the seam
            stage.more(gar, "east", X + 100, stage.level.getMinBuildHeight(), Z, 50, stage.level.getHeight(), 100);
            stage.zone(stage.alice, "market", X + 80, Y, Z + 10, 40, 30, 40);
            stage.checkEquals("the zone lies on both sides", "ZONE alice ZONE alice",
                    bob.at(X + 99, Y, Z + 20) + " " + bob.at(X + 100, Y, Z + 20));
            allAgree.run();
            Estate shop = stage.citizen(stage.bob, gar, "shop", X + 90, Y, Z + 12, 20, 10, 20);
            stage.checkEquals("the citizen too", "CITIZEN bob", carol.at(X + 100, Y, Z + 20));
            allAgree.run();
            for (String command : List.of("cml estate rename Gar Garland", "cml nation access Garland open",
                    "cml estate whitelist friends add Garland carol", "cml estate access Garland storage everyone")) {
                stage.run(stage.alice, command);
                allAgree.run();
            }
            Stage.done(Claims.service().transfer(Actor.player(stage.bob.getUUID()), shop.id(), stage.carol.getUUID()));
            stage.checkEquals("a new owner", "CITIZEN carol", bob.at(X + 100, Y, Z + 20));
            allAgree.run();
            Stage.done(Claims.service().relinquish(Actor.player(stage.carol.getUUID()), shop.id()));
            allAgree.run();
            Stage.done(Claims.service().reclaim(shop.id(), new ClaimRequest(stage.bob.getUUID(),
                    ClaimRequest.Tool.CITIZEN_DEED, gar.id(), false,
                    Stage.land(null, 0, 0, 0, 20, 10, 20))));
            stage.checkEquals("reclaimed", "CITIZEN bob", alice.at(X + 100, Y, Z + 20));
            allAgree.run();
            Estate twin = stage.nation(stage.alice, "Twin", X, Z + 100);
            allAgree.run();
            Stage.done(Claims.service().join(Actor.player(stage.alice.getUUID()), gar.id(), twin.id()));
            stage.check("one nation of three parcels", !Stage.exists(twin) && Stage.now(gar).parcels().size() == 3);
            allAgree.run();
            stage.run(stage.alice, "cml estate demolish Garland");
            stage.check("all gone: " + stage.chat, Claims.store().all().isEmpty() && bob.at(X, Y, Z).equals("none"));
            allAgree.run();
        });
    }

    @GameTest(template = "empty")
    public static void leavingAndJoining(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Client bob = new Client(stage, stage.bob);
            stage.personal(stage.alice, "base", X, Y, Z, 16, 16, 16);
            for (int i = 0; i < 300; i++) {
                stage.personal(stage.carol, "row " + i, X + 100 + i % 20 * 20, Y, Z + i / 20 * 20, 8, 8, 8);
            }
            bob.agrees("after many claims");
            bob.rejoin();
            stage.check("everything comes in parts", stage.bob.received(EstateSnapshotPacket.class).size() >= 3);
            bob.agrees("after joining again");
            stage.checkEquals("the parcel is there", "PERSONAL alice", bob.at(X + 5, Y, Z + 5));
            stage.bob.received.clear();
            ClaimSync.forget(stage.bob);
            stage.personal(stage.alice, "late", X, Y, Z + 50, 16, 16, 16);
            stage.checkEquals("whoever left hears nothing", 0, stage.bob.received.size());
        });
    }

    @GameTest(template = "empty")
    public static void somethingGetsLost(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Client bob = new Client(stage, stage.bob);
            Estate base = stage.personal(stage.alice, "base", X, Y, Z, 16, 16, 16);
            bob.agrees("at first");
            stage.run(stage.alice, "cml estate rename base home");
            bob.miss();
            stage.run(stage.alice, "cml estate rename home castle");
            EstateUpdatePacket update = stage.bob.received(EstateUpdatePacket.class)
                    .get(stage.bob.received(EstateUpdatePacket.class).size() - 1);
            stage.check("the client notices the gap", !bob.claims.accept(update) && bob.claims.isOutdated());
            bob.miss();
            stage.checkEquals("and keeps what it had", "PERSONAL alice", bob.at(X + 5, Y, Z + 5));
            ClaimSync.snapshotRequested(stage.bob);
            stage.checkEquals("too soon to ask", 0, bob.catchUp().size());
            ClaimSync.sendAll(stage.bob);
            bob.agrees("after a new snapshot");
            stage.checkEquals("the name", "castle", bob.claims.estate(base.id()).orElseThrow().estate().name());
        });
    }

    @GameTest(template = "empty")
    public static void otherDimensions(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            stage.nation(stage.alice, "Gar", X, Z);
            stage.personal(stage.bob, "bobland", X + 200, Y, Z, 16, 16, 16);
            Client bob = new Client(stage, stage.bob);
            Client carol = new Client(stage, stage.carol);
            ServerLevel nether = stage.level.getServer().getLevel(Level.NETHER);
            stage.onCleanup(() -> List.of(stage.bob, stage.carol).forEach(player -> player.setServerLevel(stage.level)));
            for (Stage.Actress player : List.of(stage.bob, stage.carol)) {
                player.setServerLevel(nether);
                ClaimSync.tick(player);
            }
            bob.agrees("in the Nether");
            carol.agrees("in the Nether");
            stage.check("only what is their own", bob.claims.estates().size() == 1 && carol.claims.estates().isEmpty());
            stage.checkEquals("the same place is free there", "none", bob.at(X + 205, Y, Z + 5));
            stage.run(stage.alice, "cml estate rename Gar Garland");
            bob.agrees("after a change elsewhere");
            for (Stage.Actress player : List.of(stage.bob, stage.carol)) {
                player.setServerLevel(stage.level);
                ClaimSync.tick(player);
            }
            bob.agrees("back again");
            carol.agrees("back again");
            stage.checkEquals("with the nation", "NATION alice", carol.at(X, Y, Z));
        });
    }

    @GameTest(template = "empty")
    public static void whatAClientMayBreak(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Client alice = new Client(stage, stage.alice);
            Client bob = new Client(stage, stage.bob);
            Estate gar = stage.nation(stage.alice, "Gar", X, Z);
            stage.zone(stage.alice, "market", X + 10, Y, Z + 10, 40, 30, 40);
            stage.citizen(stage.bob, gar, "shop", X + 12, Y, Z + 12, 10, 10, 10);
            stage.access(gar, access -> access.withPlayers(List.of(stage.bob.getUUID())));
            alice.catchUp();
            bob.catchUp();
            for (BlockPos pos : List.of(new BlockPos(X, Y, Z), new BlockPos(X + 10, Y, Z + 10),
                    new BlockPos(X + 15, Y, Z + 15), new BlockPos(X - 1, Y, Z))) {
                stage.check("both sides say the same at " + pos, alice.agreesOnBreaking(pos) && bob.agreesOnBreaking(pos));
            }
            stage.set(Config.SERVER.general.opsList, List.of(stage.bob.getUUID().toString()));
            stage.bob.tickCount = 20;
            ClaimSync.tick(stage.bob);
            bob.catchUp();
            stage.check("an operator may", bob.agreesOnBreaking(new BlockPos(X + 10, Y, Z + 10)));
        });
    }

    @GameTest(template = "empty")
    public static void previews(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Client alice = new Client(stage, stage.alice);
            Client carol = new Client(stage, stage.carol);
            Estate bobland = stage.personal(stage.bob, "bobland", X, Y, Z, 16, 16, 16);
            alice.catchUp();
            carol.catchUp();
            ItemStack deed = DeedFactory.createPlayerDeed(Stage.size(9, 9, 9));
            BlockPos near = new BlockPos(X - 4, Y - 1, Z + 8);
            stage.placeStone(stage.alice, deed, near);
            stage.checkEquals("one that overlaps", "PERSONAL refused", alice.preview());
            stage.check("because of bob", alice.claims.previews().get(0).inTheWay().equals(Set.of(bobland.id())));
            stage.checkEquals("no one else sees it", 0, carol.catchUp().size());
            Stage.done(Claims.service().demolish(Actor.player(stage.bob.getUUID()), bobland.id()));
            stage.checkEquals("it turns free when bob leaves", "PERSONAL free", alice.preview());
            stage.personal(stage.bob, "bobland", X, Y, Z, 16, 16, 16);
            stage.checkEquals("and red when he is back", "PERSONAL refused", alice.preview());

            stage.placeStone(stage.alice, deed, near.west(30));
            stage.checkEquals("the second stone replaces the first", "PERSONAL free", alice.preview());
            stage.click(stage.alice, deed, near.west(30).above(), Direction.UP);
            stage.checkEquals("the claim takes its place", "none", alice.preview());
            stage.checkEquals("on the client too", "PERSONAL alice", alice.at(X - 34, Y, Z + 8));
            stage.check("and is celebrated", stage.alice.received(CelebrationPacket.class).size() == 1);
            stage.fill(near, near.above(), Blocks.AIR);
            stage.fill(near.west(30), near.west(30).above(), Blocks.AIR);

            deed = DeedFactory.createPlayerDeed(Stage.size(9, 9, 9));
            stage.placeStone(stage.alice, deed, near.west(60));
            stage.checkEquals("another", "PERSONAL free", alice.preview());
            alice.rejoin();
            stage.checkEquals("a client that joins knows none", "none", alice.preview());
            LevelChunk chunk = stage.level.getChunkAt(near.west(60));
            ClaimSync.chunkWatched(stage.alice, chunk);
            ClaimSync.chunkWatched(stage.carol, chunk);
            stage.checkEquals("until it gets the chunk", "PERSONAL free", alice.preview());
            stage.checkEquals("which shows nothing to others", "none", carol.preview());
            stage.fill(near.west(60), near.west(60).above(), Blocks.AIR);
            stage.checkEquals("without the stone it is gone", "none", alice.preview());
        });
    }

    @GameTest(template = "empty")
    public static void borderStones(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Client alice = new Client(stage, stage.alice);
            Client bob = new Client(stage, stage.bob);
            Estate base = stage.personal(stage.alice, "base", X, Y, Z, 16, 16, 16);
            stage.more(base, "annex", X + 16, Y, Z, 16, 16, 16);
            BlockPos floor = new BlockPos(X + 5, Y - 1, Z + 5);
            BlockPos second = floor.east(16);
            stage.put(floor, Blocks.STONE);
            stage.put(second, Blocks.STONE);
            stage.put(floor.west(20), Blocks.STONE);
            ItemStack stones = new ItemStack(ModItems.BORDER_STONE.get(), 3);
            stage.click(stage.alice, stones, floor.west(20), Direction.UP);
            stage.check("outside a parcel there is nothing to show", stage.is(floor.west(20).above(), Blocks.AIR));
            stage.click(stage.alice, stones, floor, Direction.UP);
            BlockPos pos = floor.above();
            stage.check("inside it is placed", stage.is(pos, ModBlocks.BORDER_STONE.get()) && stones.getCount() == 2);
            stage.check("and knows its parcel", stage.level.getBlockEntity(pos) instanceof BorderStoneBlockEntity stone
                    && base.parcels().get(0).id().equals(stone.getParcelId())
                    && stage.alice.getUUID().equals(stone.getPlacingPlayerId()));
            stage.check("the border shows", alice.showsBorder(base));
            stage.checkEquals("with a floor at the foot of the stone", List.of(Y), alice.floors(base));
            stage.check("but not to bob", !bob.showsBorder(base));
            alice.rejoin();
            stage.check("also after joining again", alice.showsBorder(base));

            stage.click(stage.alice, named(new ItemStack(ModItems.GOLD_NAME_TAG.get()), "Home"), pos, Direction.UP);
            stage.checkEquals("a gold tag names the estate", "Home", Stage.now(base).name());
            stage.click(stage.alice, named(new ItemStack(ModItems.IRON_NAME_TAG.get()), "Attic"), pos, Direction.UP);
            stage.checkEquals("an iron tag names the parcel", "Attic", Stage.now(base).parcels().get(0).name());
            stage.click(stage.alice, new ItemStack(ModItems.IRON_NAME_TAG.get()), pos, Direction.UP);
            stage.check("a blank one does not", stage.heard("Name the tag in an anvil first"));

            stage.put(second.above(), Blocks.STONE);
            stage.click(stage.alice, stones, second.above(), Direction.UP);
            stage.checkEquals("the last stone decides about the floor of both parcels", List.of(Y + 1), alice.floors(base));
            alice.agrees("with two stones");
            stage.put(second.above(2), Blocks.AIR);
            stage.checkEquals("without it, the first one does again", List.of(Y), alice.floors(base));
            stage.click(stage.alice, new ItemStack(ModItems.BORDER_STONE.get()), second.above(), Direction.UP);
            stage.put(pos, Blocks.AIR);
            stage.check("the other stone keeps the border", alice.showsBorder(base));
            stage.fill(second.above(), second.above(2), Blocks.AIR);
            stage.check("without any it goes", !alice.showsBorder(base));

            // a friend sees it as well, and the stone of one does not end what the other sees
            stage.access(base, access -> access.withPlayers(List.of(stage.bob.getUUID())));
            stage.click(stage.bob, new ItemStack(ModItems.BORDER_STONE.get()), second, Direction.UP);
            stage.click(stage.alice, stones, floor, Direction.UP);
            stage.check("both see it", alice.showsBorder(base) && bob.showsBorder(base));
            stage.put(pos, Blocks.AIR);
            stage.check("bob still does", bob.showsBorder(base));
            alice.agrees("at the end");
            bob.agrees("at the end");
            stage.fill(second, second.above(), Blocks.AIR);
            stage.fill(floor, pos, Blocks.AIR);
            stage.put(floor.west(20), Blocks.AIR);
        });
    }

    /** The outline that the client would draw: one around everything of the same name. */
    @GameTest(template = "empty")
    public static void joinedParcelsHaveOneOutline(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Client alice = new Client(stage, stage.alice);
            Estate gar = stage.nation(stage.alice, "Gar", X, Z);
            stage.more(gar, "east", X + 100, stage.level.getMinBuildHeight(), Z + 20, 50, stage.level.getHeight(), 50);
            alice.catchUp();
            List<Parcel> parcels = alice.claims.estate(gar.id()).orElseThrow().estate().parcels();
            Outline outline = Wireframe.of(parcels).layers().get(0).outline();
            stage.checkEquals("one line, with 8 corners", "1 8", outline.loops().size() + " "
                    + outline.loops().get(0).corners().size());
        });
    }

    private static ItemStack named(ItemStack tag, String name) {
        tag.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return tag;
    }

    @GameTest(template = "empty")
    public static void loggingIn(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Estate open = stage.personal(stage.alice, "open", X, Y, Z, 16, 16, 16);
            Estate shut = stage.personal(stage.alice, "shut", X + 50, Y, Z, 16, 16, 16);
            stage.access(open, access -> access.withFlag(EstateFlag.AUTO_WHITELIST, true));
            // not over the event bus, since other mods do not expect players without a client
            PlayerEvents.onPlayerLogin(new PlayerEvent.PlayerLoggedInEvent(stage.bob));
            stage.check("the estate that welcomes everyone welcomes bob",
                    Stage.now(open).access().players().contains(stage.bob.getUUID()));
            stage.check("the other one does not", Stage.now(shut).access().players().isEmpty());
            stage.check("no one is their own friend",
                    !Stage.now(open).access().players().contains(stage.alice.getUUID())
                    && Claims.store().all().size() == 2);
        });
    }
}
