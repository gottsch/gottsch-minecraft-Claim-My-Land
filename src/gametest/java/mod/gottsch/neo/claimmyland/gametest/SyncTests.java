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

import io.netty.buffer.Unpooled;
import mod.gottsch.neo.claimmyland.ClaimMyLand;
import mod.gottsch.neo.claimmyland.core.block.ModBlocks;
import mod.gottsch.neo.claimmyland.core.block.entity.BorderStoneBlockEntity;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.EstateFlag;
import mod.gottsch.neo.claimmyland.core.event.PlayerEvents;
import mod.gottsch.neo.claimmyland.core.item.DeedFactory;
import mod.gottsch.neo.claimmyland.core.item.ModItems;
import mod.gottsch.neo.claimmyland.core.network.CacheSyncPacket;
import mod.gottsch.neo.claimmyland.core.network.RemoveParcelPacket;
import mod.gottsch.neo.claimmyland.core.network.SyncAllParcelsPacket;
import mod.gottsch.neo.claimmyland.core.network.SyncParcelPacket;
import mod.gottsch.neo.claimmyland.core.parcel.ClientParcel;
import mod.gottsch.neo.claimmyland.server.ClaimSync;
import mod.gottsch.neo.claimmyland.server.Claims;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.connection.ConnectionType;

import java.util.List;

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

    /** The parcels that a client would have been sent one by one, after going over the wire. */
    private static List<ClientParcel> parcels(Stage.Actress player) {
        return player.received(SyncParcelPacket.class).stream().map(packet -> {
            var wire = new RegistryFriendlyByteBuf(Unpooled.buffer(), player.level().registryAccess(),
                    ConnectionType.NEOFORGE);
            SyncParcelPacket.STREAM_CODEC.encode(wire, packet);
            ClientParcel parcel = SyncParcelPacket.STREAM_CODEC.decode(wire).toClientParcel();
            if (wire.isReadable()) {
                throw new AssertionError("some of the packet was not read");
            }
            return parcel;
        }).toList();
    }

    private static ClientParcel last(Stage.Actress player) {
        List<ClientParcel> parcels = parcels(player);
        return parcels.isEmpty() ? null : parcels.get(parcels.size() - 1);
    }

    @GameTest(template = "empty")
    public static void changesAreSent(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            stage.joinServer(stage.bob);
            Estate gar = stage.nation(stage.alice, "Gar", X, Z);
            stage.zone(stage.alice, "market", X + 10, Y, Z + 10, 40, 30, 40);
            var zone = last(stage.bob);
            stage.check("a claim: " + zone, zone != null && zone.estateName().equals("market")
                    && zone.nationName().equals("Gar") && zone.ownerName().equals("alice")
                    && zone.minX() == X + 10 && zone.maxX() == X + 49 && zone.minY() == Y && zone.maxY() == Y + 29);
            stage.bob.received.clear();
            stage.run(stage.alice, "cml estate rename Gar Garland");
            stage.checkEquals("a new name, also for the zone", 2, parcels(stage.bob).size());
            stage.check("which shows it", parcels(stage.bob).stream()
                    .anyMatch(packet -> packet.nationName() != null && packet.nationName().equals("Garland")));
            stage.bob.received.clear();
            stage.run(stage.alice, "cml estate demolish Garland");
            stage.checkEquals("what is gone", 2, stage.bob.received(RemoveParcelPacket.class).size());
            stage.check("the nation is gone", !Stage.exists(gar));

            stage.personal(stage.alice, "base", X, Y, Z, 16, 16, 16);
            stage.bob.received.clear();
            ClaimSync.sendAll(stage.bob);
            stage.checkEquals("everything at once", 1,
                    stage.bob.received(SyncAllParcelsPacket.class).get(0).getParcels().size());
        });
    }

    @GameTest(template = "empty")
    public static void whereAPlayerStands(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Estate base = stage.personal(stage.alice, "base", X, Y, Z, 16, 16, 16);
            ClaimSync.forget(stage.bob);
            stage.bob.setPos(X + 5, Y + 1, Z + 5);
            ClaimSync.tick(stage.bob);
            ClaimSync.tick(stage.bob);
            stage.checkEquals("told once on the way in", 1, stage.bob.received(CacheSyncPacket.class).size());
            stage.run(stage.alice, "cml estate rename base home");
            ClaimSync.tick(stage.bob);
            stage.checkEquals("again when it changes", 2, stage.bob.received(CacheSyncPacket.class).size());
            stage.bob.setPos(X - 5, Y + 1, Z + 5);
            ClaimSync.tick(stage.bob);
            stage.checkEquals("and on the way out", 3, stage.bob.received(CacheSyncPacket.class).size());
            stage.check("the estate is still there", Stage.exists(base));
        });
    }

    @GameTest(template = "empty")
    public static void previews(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            stage.joinServer(stage.alice);
            stage.joinServer(stage.carol);
            stage.personal(stage.bob, "bobland", X, Y, Z, 16, 16, 16);
            stage.alice.received.clear();
            stage.carol.received.clear();
            ItemStack deed = DeedFactory.createPlayerDeed(Stage.size(9, 9, 9));
            BlockPos near = new BlockPos(X - 4, Y - 1, Z + 8);
            stage.placeStone(stage.alice, deed, near);
            ClientParcel preview = last(stage.alice);
            stage.check("one that overlaps is red: " + preview, preview != null && preview.isPreview()
                    && preview.isBorderVisible() && preview.conflictState() != 0);
            stage.checkEquals("no one else sees it", 0, stage.carol.received.size());
            stage.placeStone(stage.alice, deed, near.west(30));
            ClientParcel free = last(stage.alice);
            stage.check("one that does not is not", free.isPreview() && free.conflictState() == 0);
            stage.check("the first one is taken away", stage.alice.received(RemoveParcelPacket.class).size() == 1);
            stage.alice.received.clear();
            stage.click(stage.alice, deed, near.west(30).above(), Direction.UP);
            stage.check("the claim takes its place", Stage.at(X - 34, Y, Z + 8).equals("PERSONAL alice")
                    && !last(stage.alice).isPreview() && last(stage.alice).parcelId().equals(free.parcelId())
                    && stage.alice.received(RemoveParcelPacket.class).isEmpty());
            stage.fill(near, near.above(), Blocks.AIR);
            stage.fill(near.west(30), near.west(30).above(), Blocks.AIR);
        });
    }

    @GameTest(template = "empty")
    public static void borderStones(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            stage.joinServer(stage.alice);
            Estate base = stage.personal(stage.alice, "base", X, Y, Z, 16, 16, 16);
            BlockPos floor = new BlockPos(X + 5, Y - 1, Z + 5);
            stage.put(floor, Blocks.STONE);
            stage.put(floor.west(20), Blocks.STONE);
            ItemStack stones = new ItemStack(ModItems.BORDER_STONE.get(), 2);
            stage.click(stage.alice, stones, floor.west(20), Direction.UP);
            stage.check("outside a parcel there is nothing to show", stage.is(floor.west(20).above(), Blocks.AIR));
            stage.click(stage.alice, stones, floor, Direction.UP);
            BlockPos pos = floor.above();
            stage.check("inside it is placed", stage.is(pos, ModBlocks.BORDER_STONE.get()) && stones.getCount() == 1);
            stage.check("and knows its parcel", stage.level.getBlockEntity(pos) instanceof BorderStoneBlockEntity stone
                    && base.parcels().get(0).id().equals(stone.getParcelId())
                    && stage.alice.getUUID().equals(stone.getPlacingPlayerId()));
            ClaimSync.sendAll(stage.alice);
            stage.check("the border shows", lastAll(stage.alice).isBorderVisible());

            stage.click(stage.alice, named(new ItemStack(ModItems.GOLD_NAME_TAG.get()), "Home"), pos, Direction.UP);
            stage.checkEquals("a gold tag names the estate", "Home", Stage.now(base).name());
            stage.click(stage.alice, named(new ItemStack(ModItems.IRON_NAME_TAG.get()), "Attic"), pos, Direction.UP);
            stage.checkEquals("an iron tag names the parcel", "Attic", Stage.now(base).parcels().get(0).name());
            stage.click(stage.alice, new ItemStack(ModItems.IRON_NAME_TAG.get()), pos, Direction.UP);
            stage.check("a blank one does not", stage.heard("Name the tag in an anvil first"));

            stage.put(pos, Blocks.AIR);
            stage.check("without the stone the border goes", !last(stage.alice).isBorderVisible());
            stage.fill(floor, pos, Blocks.AIR);
            stage.put(floor.west(20), Blocks.AIR);
        });
    }

    private static ClientParcel lastAll(Stage.Actress player) {
        List<SyncAllParcelsPacket> packets = player.received(SyncAllParcelsPacket.class);
        return packets.get(packets.size() - 1).getParcels().get(0).toClientParcel();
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
