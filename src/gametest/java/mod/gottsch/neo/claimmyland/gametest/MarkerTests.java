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
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.item.MarkerItem;
import mod.gottsch.neo.claimmyland.core.item.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static mod.gottsch.neo.claimmyland.gametest.Stage.X;
import static mod.gottsch.neo.claimmyland.gametest.Stage.Y;
import static mod.gottsch.neo.claimmyland.gametest.Stage.Z;

/**
 * Zones and citizen parcels, placed with the marker, and the tools of 2.x that turn into one.
 *
 * @author Mark Gottschling on 12/22/2026
 */
@GameTestHolder(ClaimMyLand.MOD_ID)
@PrefixGameTestTemplate(false)
public class MarkerTests {

    /** Marks a corner in the air, on a block that is there for that only. Returns the corner. */
    private static BlockPos mark(Stage stage, Stage.Actress player, ItemStack marker, int x, int y, int z) {
        BlockPos corner = new BlockPos(x, y, z);
        stage.put(corner.below(), Blocks.STONE);
        stage.click(player, marker, corner.below(), Direction.UP);
        stage.put(corner.below(), Blocks.AIR);
        return corner;
    }

    @GameTest(template = "empty")
    public static void placingZonesAndCitizens(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            stage.nation(stage.alice, "Gar", X, Z);
            Block zoneCorner = ModBlocks.ZONE_PLACEMENT_BLOCK.get();
            ItemStack marker = MarkerItem.create(MarkerItem.Mode.ZONE);
            // the higher corner first
            BlockPos first = mark(stage, stage.alice, marker, X + 49, Y + 29, Z + 39);
            stage.click(stage.alice, marker, first, Direction.UP);
            stage.check("one corner is not enough", stage.heard("Mark both corners") && stage.is(first, zoneCorner));
            BlockPos second = mark(stage, stage.alice, marker, X + 10, Y, Z + 10);
            stage.check("both corners are marked", stage.is(first, zoneCorner) && stage.is(second, zoneCorner));
            stage.click(stage.alice, marker, second, Direction.UP);
            stage.checkEquals("the zone", "ZONE alice", Stage.at(X + 10, Y, Z + 10));
            stage.checkEquals("has both corners in it", "ZONE alice", Stage.at(X + 49, Y + 29, Z + 39));
            stage.checkEquals("and nothing more", "NATION alice", Stage.at(X + 50, Y + 29, Z + 39));
            stage.check("the corners are gone", stage.is(first, Blocks.AIR) && stage.is(second, Blocks.AIR));
            stage.checkEquals("the marker is not used up", 1, marker.getCount());

            stage.alice.setShiftKeyDown(true);
            stage.alice.setItemInHand(InteractionHand.MAIN_HAND, marker);
            marker.use(stage.level, stage.alice, InteractionHand.MAIN_HAND);
            stage.alice.setShiftKeyDown(false);
            stage.checkEquals("sneaking switches it", MarkerItem.Mode.CITIZEN, MarkerItem.getMode(marker));
            stage.checkEquals("and its name", "Marker (Citizen)", marker.getHoverName().getString());
            mark(stage, stage.alice, marker, X + 60, Y, Z + 60);
            stage.click(stage.alice, marker, mark(stage, stage.alice, marker, X + 69, Y + 9, Z + 69), Direction.UP);
            stage.checkEquals("a citizen parcel, outside the zones", "CITIZEN alice", Stage.at(X + 65, Y + 5, Z + 65));
        });
    }

    @GameTest(template = "empty")
    public static void whereTheMarkerIsRefused(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            stage.nation(stage.alice, "Gar", X, Z);
            stage.nation(stage.alice, "Far", X + 500, Z);
            Block zoneCorner = ModBlocks.ZONE_PLACEMENT_BLOCK.get();
            ItemStack marker = MarkerItem.create(MarkerItem.Mode.ZONE);
            stage.check("in the wilderness", !stage.is(mark(stage, stage.alice, marker, X - 50, Y, Z), zoneCorner)
                    && stage.heard("inside a Nation"));
            stage.check("in someone else's nation", !stage.is(mark(stage, stage.bob, marker, X + 5, Y, Z + 5),
                    zoneCorner));

            BlockPos first = mark(stage, stage.alice, marker, X + 10, Y, Z + 10);
            stage.check("in two nations", !stage.is(mark(stage, stage.alice, marker, X + 510, Y, Z + 10), zoneCorner)
                    && stage.heard("not within the same nation"));
            BlockPos flat = mark(stage, stage.alice, marker, X + 20, Y, Z + 20);
            stage.click(stage.alice, marker, flat, Direction.UP);
            stage.check("if it is flat", stage.heard("too small")
                    && Stage.at(X + 15, Y, Z + 15).equals("NATION alice"));
            stage.level.destroyBlock(flat, false);
            stage.check("breaking a corner takes the other along", stage.is(first, Blocks.AIR));

            stage.zone(stage.alice, "market", X + 30, Y, Z + 30, 20, 20, 20);
            mark(stage, stage.alice, marker, X + 25, Y, Z + 25);
            BlockPos last = mark(stage, stage.alice, marker, X + 60, Y + 5, Z + 60);
            stage.chat.clear();
            stage.click(stage.alice, marker, last, Direction.UP);
            stage.check("if it overlaps a zone", stage.heard("overlaps market") && stage.is(last, zoneCorner));
            mark(stage, stage.alice, marker, X + 60, Y + 5, Z + 70);
            stage.check("a third corner starts over", stage.is(last, Blocks.AIR));
            stage.level.destroyBlock(new BlockPos(X + 60, Y + 5, Z + 70), false);
        });
    }

    @GameTest(template = "empty")
    public static void acrossTheSeamOfANation(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Estate gar = stage.nation(stage.alice, "Gar", X, Z);
            stage.more(gar, "east", X + 100, stage.level.getMinBuildHeight(), Z, 50, stage.level.getHeight(), 100);
            ItemStack marker = MarkerItem.create(MarkerItem.Mode.ZONE);
            mark(stage, stage.alice, marker, X + 90, Y, Z + 10);
            stage.click(stage.alice, marker, mark(stage, stage.alice, marker, X + 120, Y + 20, Z + 40), Direction.UP);
            stage.check("one zone in both parcels", Stage.at(X + 95, Y + 5, Z + 20).equals("ZONE alice")
                    && Stage.at(X + 115, Y + 5, Z + 20).equals("ZONE alice"));
        });
    }

    /** In a batch of its own, since it has to wait until the game lets go of the chunk. */
    @GameTest(template = "empty", batch = "unloading", timeoutTicks = 1200)
    public static void aCornerInAChunkThatUnloads(GameTestHelper helper) {
        ItemStack marker = MarkerItem.create(MarkerItem.Mode.ZONE);
        BlockPos first = new BlockPos(X + 5, Y, Z + 5);
        Stage.prepare(helper, stage -> {
            stage.nation(stage.alice, "Gar", X, Z);
            mark(stage, stage.alice, marker, first.getX(), first.getY(), first.getZ());
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertFalse(helper.getLevel().isLoaded(first), "still loaded"))
                .thenExecute(() -> Stage.play(helper, stage -> {
                    stage.nation(stage.alice, "Gar", X, Z);
                    stage.click(stage.alice, marker, mark(stage, stage.alice, marker, X + 90, Y + 20, Z + 90),
                            Direction.UP);
                    stage.checkEquals("it still counts", "ZONE alice", Stage.at(X + 50, Y + 5, Z + 50));
                    stage.check("and is taken away", stage.is(first, Blocks.AIR));
                }));
    }

    @GameTest(template = "empty")
    public static void toolsOfOldWorlds(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            for (String id : new String[] {"zone_placement", "citizen_placement"}) {
                CompoundTag saved;
                try {
                    saved = TagParser.parseTag("{id:\"claimmyland:" + id
                            + "\",count:1,components:{\"minecraft:custom_name\":'\"Old\"'}}");
                } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
                    throw new AssertionError(e);
                }
                ItemStack tool = ItemStack.parse(stage.level.registryAccess(), saved).orElse(ItemStack.EMPTY);
                stage.check(id + " is a marker now", tool.is(ModItems.MARKER.get()));
                stage.checkEquals("and keeps its name", Component.literal("Old"), tool.get(DataComponents.CUSTOM_NAME));
            }
        });
    }
}
