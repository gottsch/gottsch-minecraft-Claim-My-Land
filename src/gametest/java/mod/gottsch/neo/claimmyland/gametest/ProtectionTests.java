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
import mod.gottsch.neo.claimmyland.core.claim.AccessKind;
import mod.gottsch.neo.claimmyland.core.claim.ClaimRequest;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.EstateFlag;
import mod.gottsch.neo.claimmyland.core.claim.NationAccess;
import mod.gottsch.neo.claimmyland.core.claim.Visitors;
import mod.gottsch.neo.claimmyland.core.config.Config;
import mod.gottsch.neo.claimmyland.core.item.DeedFactory;
import mod.gottsch.neo.claimmyland.server.Claims;
import mod.gottsch.neo.claimmyland.server.service.Actor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.PistonType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import static mod.gottsch.neo.claimmyland.gametest.Stage.X;
import static mod.gottsch.neo.claimmyland.gametest.Stage.Y;
import static mod.gottsch.neo.claimmyland.gametest.Stage.Z;

/**
 * What the owner of a parcel, their friends and everyone else can do on claimed land, and what mobs,
 * pistons and explosions can.
 *
 * @author Mark Gottschling on 12/22/2026
 */
@GameTestHolder(ClaimMyLand.MOD_ID)
@PrefixGameTestTemplate(false)
public class ProtectionTests {

    @GameTest(template = "empty")
    public static void breakingBlocks(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Estate base = stage.personal(stage.alice, "base", X, Y, Z, 16, 16, 16);
            stage.access(base, access -> access.withPlayers(Set.of(stage.carol.getUUID())));
            stage.check("the owner can", stage.canBreak(stage.alice, X + 5, Y + 5, Z + 5));
            stage.check("a friend can", stage.canBreak(stage.carol, X + 5, Y + 5, Z + 5));
            stage.check("no one else can", !stage.canBreak(stage.bob, X + 5, Y + 5, Z + 5));
            for (int[] corner : new int[][] {{X, Y, Z}, {X + 15, Y + 15, Z + 15}}) {
                stage.check("the corners belong to it", !stage.canBreak(stage.bob, corner[0], corner[1], corner[2]));
            }
            for (int[] near : new int[][] {
                    {X - 1, Y, Z}, {X, Y - 1, Z}, {X, Y, Z - 1}, {X + 16, Y, Z}, {X, Y + 16, Z}}) {
                stage.check("the blocks around it do not", stage.canBreak(stage.bob, near[0], near[1], near[2]));
            }
            stage.set(Config.SERVER.protection.enableBlockBreakEvent, false);
            stage.check("the server can switch it off", stage.canBreak(stage.bob, X + 5, Y + 5, Z + 5));
        });
    }

    @GameTest(template = "empty")
    public static void placingBlocks(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            stage.personal(stage.alice, "base", X, Y, Z, 16, 16, 16);
            BlockPos inside = new BlockPos(X, Y + 5, Z + 5);
            BlockPos outside = inside.west();
            for (var player : List.of(stage.alice, stage.bob)) {
                // against a block outside, into the parcel
                stage.put(outside, Blocks.STONE);
                ItemStack planks = new ItemStack(Items.OAK_PLANKS, 5);
                stage.click(player, planks, outside, Direction.EAST);
                boolean isOwner = player == stage.alice;
                stage.checkEquals(player.getScoreboardName() + " places into it", isOwner,
                        stage.is(inside, Blocks.OAK_PLANKS));
                stage.checkEquals("and keeps the item if refused", isOwner ? 4 : 5, planks.getCount());
                stage.put(inside, Blocks.AIR);
            }
            stage.check("bob is told", stage.heard("already claimed"));
            stage.put(outside, Blocks.AIR);
            // against a block inside, out of the parcel
            stage.put(inside, Blocks.STONE);
            stage.click(stage.bob, new ItemStack(Items.OAK_PLANKS), inside, Direction.WEST);
            stage.check("a stranger cannot use a block inside to place one outside", stage.is(outside, Blocks.AIR));
            stage.put(inside, Blocks.AIR);
        });
    }

    @GameTest(template = "empty")
    public static void placingABedAcrossTheBorder(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            stage.personal(stage.alice, "base", X, Y, Z, 16, 16, 16);
            BlockPos foot = new BlockPos(X - 1, Y + 5, Z + 5);
            stage.fill(foot.below(), foot.east().below(), Blocks.STONE);
            stage.bob.setYRot(-90);
            stage.click(stage.bob, new ItemStack(Items.RED_BED), foot.below(), Direction.UP);
            stage.check("neither half is placed", stage.is(foot, Blocks.AIR) && stage.is(foot.east(), Blocks.AIR));
            stage.alice.setYRot(-90);
            stage.click(stage.alice, new ItemStack(Items.RED_BED), foot.below(), Direction.UP);
            stage.check("the owner's bed is", stage.level.getBlockState(foot.east()).getBlock() instanceof BedBlock);
            stage.fill(foot.below(), foot.east(), Blocks.AIR);
        });
    }

    @GameTest(template = "empty")
    public static void usingBlocks(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Estate base = stage.personal(stage.alice, "base", X, Y, Z, 16, 16, 16);
            BlockPos lever = new BlockPos(X + 5, Y + 5, Z + 5);
            stage.put(lever.below(), Blocks.STONE);
            stage.check("bob with an empty hand", !flip(stage, stage.bob, ItemStack.EMPTY, lever));
            stage.check("bob with a stick", !flip(stage, stage.bob, new ItemStack(Items.STICK), lever));
            // in 2.9.2 a deed in the hand opened everything
            ItemStack deed = DeedFactory.createPlayerDeed(Stage.size(9, 9, 9));
            stage.check("bob with a deed", !flip(stage, stage.bob, deed, lever));
            stage.check("alice", flip(stage, stage.alice, ItemStack.EMPTY, lever));
            stage.access(base, access -> access.withException(AccessKind.BLOCK, "minecraft:lever",
                    Visitors.EVERYONE));
            stage.check("bob, once levers are on the whitelist", flip(stage, stage.bob, ItemStack.EMPTY, lever));
            stage.access(base, access -> access.withException(AccessKind.BLOCK, "minecraft:lever", null)
                    .withException(AccessKind.ITEM, "minecraft:stick", Visitors.EVERYONE));
            // in 2.9.2 an allowed item in the hand opened everything
            stage.check("an allowed item opens nothing",
                    !flip(stage, stage.bob, new ItemStack(Items.STICK), lever));
            stage.check("bob with an empty hand, once sticks are", !flip(stage, stage.bob, ItemStack.EMPTY, lever));
            stage.access(base, access -> access.withException(AccessKind.ITEM, "minecraft:stick", null)
                    .withException(AccessKind.BLOCK, "#minecraft:doors", Visitors.EVERYONE));
            stage.put(lever, Blocks.OAK_DOOR);
            stage.click(stage.bob, ItemStack.EMPTY, lever, Direction.SOUTH);
            stage.check("bob opens a door, once doors are", stage.level.getBlockState(lever)
                    .getValue(DoorBlock.OPEN));
            stage.set(Config.SERVER.general.opsList, List.of(stage.bob.getUUID().toString()));
            stage.check("bob as an op", flip(stage, stage.bob, ItemStack.EMPTY, lever));
            stage.fill(lever.below(), lever, Blocks.AIR);
        });
    }

    @GameTest(template = "empty")
    public static void usingAllowedItemsOnBlocks(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Estate base = stage.personal(stage.alice, "base", X, Y, Z, 16, 16, 16);
            BlockPos lever = new BlockPos(X + 5, Y + 5, Z + 5);
            BlockPos log = lever.east(2);
            stage.put(lever.below(), Blocks.STONE);
            stage.put(log, Blocks.OAK_LOG);
            stage.access(base, access -> access.withException(AccessKind.ITEM,
                    "#claimmyland:common_nation_item_whitelist", Visitors.EVERYONE));
            for (var item : List.of(Items.BOOK, Items.OAK_BOAT, Items.MAP)) {
                stage.check(item + " opens nothing", !flip(stage, stage.bob, new ItemStack(item), lever));
            }
            stage.access(base, access -> access.withException(AccessKind.BLOCK, "minecraft:lever",
                    Visitors.EVERYONE));
            stage.check("an allowed block works with an allowed item",
                    flip(stage, stage.bob, new ItemStack(Items.BOOK), lever));
            stage.check("and with any other", flip(stage, stage.bob, new ItemStack(Items.STICK), lever));
            // these are only used on the block, which shows that the item itself still works
            stage.access(base, access -> access.withException(AccessKind.BLOCK, "minecraft:lever", null));
            stage.put(log, Blocks.LODESTONE);
            ItemStack compass = new ItemStack(Items.COMPASS);
            stage.click(stage.bob, compass, log, Direction.UP);
            stage.check("a compass harms nothing", compass.has(DataComponents.LODESTONE_TRACKER));
            stage.put(log, Blocks.RAIL);
            stage.check("a minecart is not allowed", !putsMinecart(stage, log));
            stage.access(base, access -> access.withException(AccessKind.ITEM, "minecraft:minecart",
                    Visitors.EVERYONE));
            stage.check("until it is", putsMinecart(stage, log));
            stage.put(log, Blocks.AIR);
            stage.fill(lever.below(), lever, Blocks.AIR);
        });
    }

    private static boolean putsMinecart(Stage stage, BlockPos rail) {
        return Stage.entitiesFrom(AbstractMinecart.class, () -> stage.click(stage.bob, new ItemStack(Items.MINECART),
                rail, Direction.UP)) == 1;
    }

    private static boolean flip(Stage stage, Stage.Actress player, ItemStack held, BlockPos lever) {
        stage.put(lever, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR));
        stage.click(player, held, lever, Direction.UP);
        return stage.level.getBlockState(lever).getValue(LeverBlock.POWERED);
    }

    @GameTest(template = "empty")
    public static void usingToolsOnBlocks(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            stage.personal(stage.alice, "base", X, Y, Z, 16, 16, 16);
            BlockPos log = new BlockPos(X + 5, Y + 5, Z + 5);
            stage.put(log, Blocks.OAK_LOG);
            stage.click(stage.bob, new ItemStack(Items.IRON_AXE), log, Direction.EAST);
            stage.check("a stranger cannot strip a log", stage.is(log, Blocks.OAK_LOG));
            stage.click(stage.alice, new ItemStack(Items.IRON_AXE), log, Direction.EAST);
            stage.check("the owner can", stage.is(log, Blocks.STRIPPED_OAK_LOG));
            stage.put(log, Blocks.AIR);
        });
    }

    @GameTest(template = "empty")
    public static void buckets(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Estate land = stage.personal(stage.bob, "bobland", X, Y, Z, 16, 16, 16);
            BlockPos from = new BlockPos(X - 8, Y - 1, Z - 8);
            stage.fill(from, from.offset(31, 0, 31), Blocks.STONE);
            Runnable clean = () -> stage.fill(from.above(), from.offset(31, 7, 31), Blocks.AIR);
            clean.run();
            // the floor is below the parcel, the blocks on it are inside, and the border is at X
            BlockPos inside = new BlockPos(X + 1, Y, Z + 5);
            BlockPos outside = new BlockPos(X - 2, Y, Z + 5);
            Vec3 standOutside = Vec3.atBottomCenterOf(outside);
            Vec3 standInside = Vec3.atBottomCenterOf(inside);
            InteractionHand main = InteractionHand.MAIN_HAND;

            for (InteractionHand hand : InteractionHand.values()) {
                ItemStack left = stage.use(stage.alice, standOutside, standInside, hand,
                        new ItemStack(Items.LAVA_BUCKET));
                stage.check("alice pours lava in from outside, " + hand,
                        stage.is(inside, Blocks.AIR) && left.is(Items.LAVA_BUCKET));
                clean.run();
            }
            ItemStack left = stage.use(stage.bob, standOutside, standInside, main, new ItemStack(Items.LAVA_BUCKET));
            stage.check("bob does it on his land", stage.is(inside, Blocks.LAVA) && left.is(Items.BUCKET));
            clean.run();

            stage.put(inside, Blocks.WATER);
            left = stage.use(stage.alice, standOutside, standInside, main, new ItemStack(Items.BUCKET));
            stage.check("alice takes bob's water", stage.is(inside, Blocks.WATER) && left.is(Items.BUCKET));
            clean.run();

            stage.put(inside, Blocks.STONE_SLAB);
            left = stage.use(stage.alice, standOutside, standInside.add(0, 0.5, 0), main,
                    new ItemStack(Items.WATER_BUCKET));
            stage.check("alice waterlogs bob's slab", left.is(Items.WATER_BUCKET)
                    && !stage.level.getBlockState(inside).getValue(SlabBlock.WATERLOGGED));
            clean.run();

            left = stage.use(stage.alice, standInside, standOutside, main, new ItemStack(Items.WATER_BUCKET));
            stage.check("alice pours out of the parcel", stage.is(outside, Blocks.WATER) && left.is(Items.BUCKET));
            clean.run();

            BlockPos wall = new BlockPos(X, Y + 1, Z + 5);
            stage.put(wall, Blocks.STONE);
            left = stage.use(stage.alice, standOutside, Vec3.atCenterOf(wall).add(-0.5, 0, 0), main,
                    new ItemStack(Items.WATER_BUCKET));
            stage.check("alice pours against the outside of bob's wall",
                    stage.is(wall.west(), Blocks.WATER) && left.is(Items.BUCKET));
            clean.run();

            left = stage.use(stage.alice, standInside, standInside.add(0, 30, 0.01), main,
                    new ItemStack(Items.WATER_BUCKET));
            stage.check("alice aims at the sky", left.is(Items.WATER_BUCKET));

            stage.access(land, access -> access.withPlayers(Set.of(stage.alice.getUUID())));
            left = stage.use(stage.alice, standOutside, standInside, main, new ItemStack(Items.LAVA_BUCKET));
            stage.check("alice as a friend", stage.is(inside, Blocks.LAVA) && left.is(Items.BUCKET));
            clean.run();
            stage.fill(from, from.offset(31, 0, 31), Blocks.AIR);
        });
    }

    @GameTest(template = "empty")
    public static void usingItems(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            stage.personal(stage.bob, "bobland", X, Y, Z, 16, 16, 16);
            Vec3 feet = new Vec3(X + 5.5, Y, Z + 5.5);
            stage.use(stage.alice, feet, feet.add(5, 30, 0), InteractionHand.OFF_HAND,
                    new ItemStack(Items.GOLDEN_APPLE));
            stage.check("anyone may eat", stage.alice.isUsingItem());
            stage.alice.stopUsingItem();
            ItemStack left = stage.use(stage.alice, feet, feet.add(5, 30, 0), InteractionHand.MAIN_HAND,
                    new ItemStack(Items.ENDER_EYE));
            stage.checkEquals("but not use an eye of ender", 1, left.getCount());
        });
    }

    @GameTest(template = "empty")
    public static void teleportingIn(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            // left of zero, where a cast rounds the wrong way
            Estate base = stage.personal(stage.alice, "base", -516, Y, -516, 16, 16, 16);
            stage.set(Config.SERVER.protection.enableEnderpearlTeleport, true);
            double inside = -500.5;
            stage.check("bob's fruit", !eatChorus(stage, stage.bob, inside));
            stage.check("alice's fruit", eatChorus(stage, stage.alice, inside));
            stage.check("bob's fruit, just outside", eatChorus(stage, stage.bob, inside + 1));
            stage.check("bob's pearl", !throwPearl(stage, stage.bob, inside) && stage.heard("Cannot teleport"));
            stage.check("alice's pearl", throwPearl(stage, stage.alice, inside));
            stage.access(base, access -> access.withFlag(EstateFlag.ALLOW_TELEPORT_IN, true));
            stage.check("bob's pearl, once it is allowed", throwPearl(stage, stage.bob, inside));
            stage.nation(stage.alice, "Gar", X, Z);
            stage.check("bob's pearl into a nation", !NeoForge.EVENT_BUS.post(new EntityTeleportEvent.EnderPearl(
                    stage.bob, X + 50, Y, Z + 50, new ThrownEnderpearl(stage.level, stage.bob), 5, null)).isCanceled());
        });
    }

    private static boolean eatChorus(Stage stage, Stage.Actress player, double to) {
        return !NeoForge.EVENT_BUS.post(new EntityTeleportEvent.ChorusFruit(player, to, Y + 1, to)).isCanceled();
    }

    private static boolean throwPearl(Stage stage, Stage.Actress player, double to) {
        return !NeoForge.EVENT_BUS.post(new EntityTeleportEvent.EnderPearl(player, to, Y + 1, to,
                new ThrownEnderpearl(stage.level, player), 5, null)).isCanceled();
    }

    @GameTest(template = "empty")
    public static void pistons(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Estate base = stage.personal(stage.alice, "base", X, Y, Z, 16, 16, 16);
            BlockPos border = new BlockPos(X, Y + 5, Z + 5);
            stage.check("pushing into it", !push(stage, border.west(2), Direction.EAST));
            stage.check("pushing out of it, from outside", !push(stage, border.west(), Direction.EAST));
            stage.check("pushing past it", push(stage, border.west(3).above(20), Direction.EAST));
            stage.check("pushing around in it, from inside", push(stage, border.east(3), Direction.EAST));
            stage.check("pushing out of it, from inside", push(stage, border.east(2), Direction.WEST));
            stage.check("pushing down into it", !push(stage, border.atY(Y + 17), Direction.DOWN));

            // sticky pistons outside, whose arm holds a block of the parcel
            stage.check("pulling out of it", !pull(stage, border.west(2), Direction.EAST));
            stage.check("pulling up out of it", !pull(stage, border.atY(Y + 17), Direction.DOWN));
            stage.check("pulling up to it", pull(stage, border.west(3), Direction.WEST));
            stage.check("pulling inside it", pull(stage, border.east(3), Direction.EAST));
            stage.check("pulling into it, from inside", pull(stage, border.east(), Direction.WEST));

            stage.set(Config.SERVER.general.parcelBufferRadius, 0);
            Estate next = stage.personal(stage.bob, "next", X - 16, Y, Z, 16, 16, 16);
            stage.check("a neighbour pushing into it", !push(stage, border.west(2), Direction.EAST));
            stage.check("a neighbour pulling out of it", !pull(stage, border.west(2), Direction.EAST));
            stage.set(Config.SERVER.protection.enablePistionEvent, false);
            stage.check("once the server allows it", pull(stage, border.west(2), Direction.EAST)
                    && push(stage, border.west(2), Direction.EAST));
            stage.set(Config.SERVER.protection.enablePistionEvent, true);
            Stage.done(Claims.service().demolish(Actor.player(next.ownerId()), next.id()));
            stage.personal(stage.alice, "other", X - 16, Y, Z, 16, 16, 16);
            stage.check("pushing between two estates of one owner", push(stage, border.west(2), Direction.EAST));
            stage.check("pulling between them", pull(stage, border.west(2), Direction.EAST));
            stage.check("the parcel is still alice's", Stage.now(base).ownerId().equals(stage.alice.getUUID()));
        });
    }

    /** Whether a piston moves the block in front of it by one. */
    private static boolean push(Stage stage, BlockPos piston, Direction direction) {
        BlockPos load = piston.relative(direction);
        stage.put(piston, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, direction));
        stage.put(piston.relative(direction.getOpposite()), Blocks.REDSTONE_BLOCK);
        stage.put(load, Blocks.STONE);
        stage.level.getBlockState(piston).triggerEvent(stage.level, piston, PistonBaseBlock.TRIGGER_EXTEND,
                direction.get3DDataValue());
        boolean isMoved = !stage.is(load, Blocks.STONE);
        for (int i = -1; i < 4; i++) {
            stage.put(piston.relative(direction, i), Blocks.AIR);
        }
        return isMoved;
    }

    /** Whether a sticky piston takes the block at its arm along. If it does not, it has to let go of it. */
    private static boolean pull(Stage stage, BlockPos piston, Direction direction) {
        BlockPos load = piston.relative(direction, 2);
        BlockState extended = Blocks.STICKY_PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, direction)
                .setValue(PistonBaseBlock.EXTENDED, true);
        stage.put(piston, extended);
        stage.put(piston.relative(direction), Blocks.PISTON_HEAD.defaultBlockState()
                .setValue(PistonHeadBlock.FACING, direction)
                .setValue(PistonHeadBlock.TYPE, PistonType.STICKY));
        stage.put(load, Blocks.STONE);
        boolean isSent = extended.triggerEvent(stage.level, piston, PistonBaseBlock.TRIGGER_CONTRACT,
                direction.get3DDataValue());
        boolean isMoved = !stage.is(load, Blocks.STONE);
        stage.checkEquals("clients only hear about a pull that happens", isMoved, isSent);
        if (!isMoved) {
            // what the mod asks for instead. The test with redstone goes through the real queue
            extended.triggerEvent(stage.level, piston, PistonBaseBlock.TRIGGER_DROP, direction.get3DDataValue());
            stage.check("the piston retracts without the block", stage.is(piston, Blocks.MOVING_PISTON)
                    && stage.is(piston.relative(direction), Blocks.AIR) && stage.is(load, Blocks.STONE));
        }
        for (int i = 0; i < 4; i++) {
            stage.put(piston.relative(direction, i), Blocks.AIR);
        }
        return isMoved;
    }

    /**
     * With real redstone and time in between, so that the game's own queue of piston moves is used. In a batch
     * of its own, since every other test clears all claims.
     */
    @GameTest(template = "empty", batch = "redstone", timeoutTicks = 200)
    public static void aStickyPistonLetsGo(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        // the chunks around the test tick, those of the other tests do not. The parcel is high above it
        BlockPos edge = helper.absolutePos(BlockPos.ZERO).above(40);
        BlockPos thief = edge.west(2);
        BlockPos own = edge.east(4);
        UUID owner = new UUID(9, 77);
        Stage.done(Claims.service().claim(new ClaimRequest(owner, ClaimRequest.Tool.PERSONAL_DEED, null, true,
                Stage.land("live", edge.getX(), edge.getY() - 4, edge.getZ() - 4, 12, 9, 9))));
        Consumer<Boolean> power = isOn -> List.of(thief.west(), own.west()).forEach(pos -> level.setBlockAndUpdate(pos,
                isOn ? Blocks.REDSTONE_BLOCK.defaultBlockState() : Blocks.AIR.defaultBlockState()));
        BlockState piston = Blocks.STICKY_PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST);
        BlockState extended = piston.setValue(PistonBaseBlock.EXTENDED, true);
        level.setBlockAndUpdate(thief, piston);
        level.setBlockAndUpdate(own, piston);
        level.setBlockAndUpdate(edge, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(own.east(), Blocks.STONE.defaultBlockState());
        power.accept(true);
        var steps = helper.startSequence();
        for (int round = 1; round <= 2; round++) {
            String when = " in round " + round;
            steps.thenExecuteAfter(10, () -> {
                helper.assertTrue(level.getBlockState(thief) == extended, "the piston outside extends" + when);
                helper.assertTrue(level.getBlockState(own) == extended, "the owner's piston extends" + when);
                power.accept(false);
            }).thenExecuteAfter(10, () -> {
                helper.assertTrue(level.getBlockState(thief) == piston, "the piston outside retracts" + when);
                helper.assertTrue(level.getBlockState(edge).is(Blocks.STONE), "without the block" + when);
                helper.assertTrue(level.getBlockState(own) == piston && level.getBlockState(own.east()).is(Blocks.STONE),
                        "the owner's piston brings its block back" + when);
                power.accept(true);
            });
        }
        steps.thenExecute(() -> {
            BlockPos.betweenClosed(thief.west(2), own.east(4)).forEach(pos ->
                    level.setBlockAndUpdate(pos.immutable(), Blocks.AIR.defaultBlockState()));
            Claims.service().clear(owner);
        }).thenSucceed();
    }

    @GameTest(template = "empty")
    public static void fire(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            // the test server starts with this off, and then no fire does anything
            GameRules.BooleanValue ticks = stage.level.getGameRules().getRule(GameRules.RULE_DOFIRETICK);
            ticks.set(true, stage.level.getServer());
            stage.onCleanup(() -> ticks.set(false, stage.level.getServer()));

            Estate base = stage.personal(stage.alice, "base", X, Y, Z, 16, 16, 16);
            BlockPos edge = new BlockPos(X, Y + 5, Z + 5);
            stage.checkEquals("planks just inside", 0, burns(stage, edge.west(), edge));
            stage.checkEquals("planks two blocks from the fire", 0, burns(stage, edge.west(2), edge));
            stage.checkEquals("planks beside a fire of alice's own", 0, burns(stage, edge.east(5), edge.east(6)));
            // most of them must burn where nothing prevents it, or the zeros would prove nothing
            mostBurn(stage, "outside", burns(stage, edge.west(6), edge.west(5)));
            BlockPos hearth = edge.east(5);
            stage.put(hearth.below(), Blocks.NETHERRACK);
            stage.put(hearth, Blocks.FIRE);
            tickFires(stage, hearth, 300);
            stage.check("a fireplace stays lit", stage.is(hearth, Blocks.FIRE));
            stage.put(hearth.below(), Blocks.OAK_PLANKS);
            stage.put(hearth, Blocks.FIRE);
            tickFires(stage, hearth, 1000);
            stage.check("a fire on planks goes out, and leaves them",
                    stage.is(hearth, Blocks.AIR) && stage.is(hearth.below(), Blocks.OAK_PLANKS));
            stage.put(hearth.below(), Blocks.AIR);

            stage.access(base, access -> access.withFlag(EstateFlag.PREVENT_FIRE_SPREAD, false));
            mostBurn(stage, "once alice allows it", burns(stage, edge.west(), edge));
            stage.access(base, access -> access.withFlag(EstateFlag.PREVENT_FIRE_SPREAD, true));
            stage.checkEquals("and no longer", 0, burns(stage, edge.west(), edge));
            stage.set(Config.SERVER.protection.preventFireSpread, false);
            mostBurn(stage, "once the server allows it", burns(stage, edge.west(), edge));
        });
    }

    private static final int FIRES = 30;

    private static void mostBurn(Stage stage, String what, int burnt) {
        stage.check("fire burns " + what + ", but only " + burnt + " of " + FIRES, burnt >= FIRES * 3 / 4);
    }

    /** Lights a fire that never goes out next to planks, and counts how often anything happens to them. */
    private static int burns(Stage stage, BlockPos fire, BlockPos planks) {
        int burnt = 0;
        for (int i = 0; i < FIRES; i++) {
            stage.fill(fire.offset(-3, -1, -3), fire.offset(3, 5, 3), Blocks.AIR);
            stage.put(fire.below(), Blocks.NETHERRACK);
            stage.put(planks, Blocks.OAK_PLANKS);
            stage.put(fire, Blocks.FIRE);
            for (int n = 0; n < 200; n++) {
                tickFires(stage, fire, 1);
                if (!stage.is(planks, Blocks.OAK_PLANKS) || !stage.is(planks.above(), Blocks.AIR)) {
                    burnt++;
                    break;
                }
            }
        }
        stage.fill(fire.offset(-3, -1, -3), fire.offset(3, 5, 3), Blocks.AIR);
        return burnt;
    }

    private static void tickFires(Stage stage, BlockPos around, int times) {
        for (int i = 0; i < times; i++) {
            for (BlockPos pos : BlockPos.betweenClosed(around.offset(-2, -1, -2), around.offset(2, 3, 2))) {
                if (stage.is(pos, Blocks.FIRE)) {
                    stage.level.getBlockState(pos).tick(stage.level, pos.immutable(), stage.level.random);
                }
            }
        }
    }

    @GameTest(template = "empty")
    public static void explosionsAndMobs(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Estate base = stage.personal(stage.alice, "base", X, Y, Z, 16, 16, 16);
            BlockPos inside = new BlockPos(X, Y + 5, Z + 5);
            BlockPos outside = inside.west(2);
            stage.put(inside, Blocks.OAK_PLANKS);
            stage.put(outside, Blocks.OAK_PLANKS);
            stage.level.explode(null, X - 0.5, Y + 5.5, Z + 5.5, 3, Level.ExplosionInteraction.TNT);
            stage.check("only what is outside blows up",
                    stage.is(inside, Blocks.OAK_PLANKS) && !stage.is(outside, Blocks.OAK_PLANKS));

            Mob zombie = EntityType.ZOMBIE.create(stage.level);
            zombie.setPos(Vec3.atBottomCenterOf(inside.above()));
            stage.check("a mob breaks nothing inside",
                    !EventHooks.onEntityDestroyBlock(zombie, inside, stage.level.getBlockState(inside)));
            stage.check("but it does outside",
                    EventHooks.onEntityDestroyBlock(zombie, outside, Blocks.OAK_PLANKS.defaultBlockState()));
            for (LivingEntity walker : List.of(zombie, stage.bob, stage.alice)) {
                stage.checkEquals("trampling by " + walker.getScoreboardName(), walker == stage.alice,
                        CommonHooks.onFarmlandTrample(stage.level, inside,
                                Blocks.FARMLAND.defaultBlockState(), 5, walker));
            }

            stage.check("nothing spawns inside", !spawns(stage, zombie, MobSpawnType.NATURAL));
            stage.check("except from an egg", spawns(stage, zombie, MobSpawnType.SPAWN_EGG));
            stage.access(base, access -> access.withException(AccessKind.CREATURE, "minecraft:zombie",
                    Visitors.EVERYONE));
            stage.check("or if there is an exception", spawns(stage, zombie, MobSpawnType.NATURAL));
            stage.put(inside, Blocks.AIR);
        });
    }

    /** False only if an event says so. The game's own reasons, such as light, do not matter here. */
    private static boolean spawns(Stage stage, Mob mob, MobSpawnType how) {
        var event = new MobSpawnEvent.PositionCheck(mob, stage.level, how, null);
        return NeoForge.EVENT_BUS.post(event).getResult()
                != MobSpawnEvent.PositionCheck.Result.FAIL;
    }

    @GameTest(template = "empty")
    public static void playersAreSafeOnClaimedLand(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            stage.personal(stage.alice, "base", X, Y, Z, 16, 16, 16);
            Mob zombie = EntityType.ZOMBIE.create(stage.level);
            for (int x : new int[] {X + 5, X - 5}) {
                stage.bob.setPos(x, Y + 1, Z + 5);
                boolean isInside = x > X;
                stage.checkEquals("a zombie at " + x, isInside,
                        isStopped(stage, stage.level.damageSources().mobAttack(zombie)));
                stage.checkEquals("a player at " + x, isInside,
                        isStopped(stage, stage.level.damageSources().playerAttack(stage.carol)));
                stage.check("falling always hurts", !isStopped(stage, stage.level.damageSources().fall()));
            }
        });
    }

    private static boolean isStopped(Stage stage, DamageSource source) {
        return NeoForge.EVENT_BUS.post(new LivingIncomingDamageEvent(stage.bob, new DamageContainer(source, 5)))
                .isCanceled();
    }

    @GameTest(template = "empty")
    public static void tenantsAndTheirNation(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Estate gar = stage.nation(stage.alice, "Gar", X, Z);
            stage.zone(stage.alice, "market", X + 10, Y, Z + 10, 40, 30, 40);
            stage.citizen(stage.carol, gar, "stall", X + 12, Y, Z + 12, 10, 10, 10);
            stage.check("the nation's owner builds in the zone", stage.canBreak(stage.alice, X + 40, Y + 5, Z + 40));
            stage.check("but not at a citizen's", !stage.canBreak(stage.alice, X + 15, Y + 5, Z + 15));
            stage.check("the citizen does", stage.canBreak(stage.carol, X + 15, Y + 5, Z + 15));
            stage.check("but not in the zone", !stage.canBreak(stage.carol, X + 40, Y + 5, Z + 40));
            stage.access(gar, access -> access.withNationAccess(NationAccess.OPEN));
            stage.check("an open nation is still protected", !stage.canBreak(stage.bob, X + 90, Y + 5, Z + 90));
        });
    }

    @GameTest(template = "empty")
    public static void excludedDimensions(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            stage.personal(stage.alice, "base", X, Y, Z, 16, 16, 16);
            stage.set(Config.SERVER.dimensions.excludedDimensions, List.of(Stage.OVERWORLD));
            stage.check("land there is no longer protected", stage.canBreak(stage.bob, X + 5, Y + 5, Z + 5));
            stage.useDeed(stage.bob, DeedFactory.createPlayerDeed(Stage.size(9, 9, 9)), X + 100, Y, Z);
            stage.check("and none can be claimed: " + stage.chat, stage.heard("in this dimension"));
        });
    }
}
