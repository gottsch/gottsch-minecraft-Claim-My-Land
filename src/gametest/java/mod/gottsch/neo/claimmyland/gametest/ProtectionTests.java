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
import mod.gottsch.neo.claimmyland.core.claim.AccessList;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.EstateFlag;
import mod.gottsch.neo.claimmyland.core.claim.NationAccess;
import mod.gottsch.neo.claimmyland.core.config.Config;
import mod.gottsch.neo.claimmyland.core.item.DeedFactory;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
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
            stage.access(base, access -> access.withList(AccessList.BLOCKS, Set.of("minecraft:lever")));
            stage.check("bob, once levers are on the whitelist", flip(stage, stage.bob, ItemStack.EMPTY, lever));
            stage.access(base, access -> access.withList(AccessList.BLOCKS, Set.of())
                    .withList(AccessList.ITEMS, Set.of("minecraft:stick")));
            // in 2.9.2 an allowed item in the hand opened everything
            stage.check("an allowed item opens nothing",
                    !flip(stage, stage.bob, new ItemStack(Items.STICK), lever));
            stage.check("bob with an empty hand, once sticks are", !flip(stage, stage.bob, ItemStack.EMPTY, lever));
            stage.access(base, access -> access.withList(AccessList.ITEMS, Set.of())
                    .withList(AccessList.BLOCK_TAGS, Set.of("minecraft:doors")));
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
            stage.access(base, access -> access.withList(AccessList.ITEM_TAGS,
                    Set.of("claimmyland:common_nation_item_whitelist")));
            for (var item : List.of(Items.BOOK, Items.OAK_BOAT, Items.MAP)) {
                stage.check(item + " opens nothing", !flip(stage, stage.bob, new ItemStack(item), lever));
            }
            stage.access(base, access -> access.withList(AccessList.BLOCKS, Set.of("minecraft:lever")));
            stage.check("an allowed block works with an allowed item",
                    flip(stage, stage.bob, new ItemStack(Items.BOOK), lever));
            stage.check("and with any other", flip(stage, stage.bob, new ItemStack(Items.STICK), lever));
            // a compass is only used on the block, which shows that the item itself still works
            stage.access(base, access -> access.withList(AccessList.BLOCKS, Set.of()));
            stage.put(log, Blocks.LODESTONE);
            ItemStack refused = new ItemStack(Items.COMPASS);
            stage.click(stage.bob, refused, log, Direction.UP);
            stage.check("an item that is not allowed does nothing", !refused.has(DataComponents.LODESTONE_TRACKER));
            stage.access(base, access -> access.withList(AccessList.ITEMS, Set.of("minecraft:compass")));
            ItemStack compass = new ItemStack(Items.COMPASS, 1);
            stage.click(stage.bob, compass, log, Direction.UP);
            stage.check("an allowed one still works on the land", compass.has(DataComponents.LODESTONE_TRACKER));
            stage.put(log, Blocks.AIR);
            stage.fill(lever.below(), lever, Blocks.AIR);
        });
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
            stage.personal(stage.alice, "base", X, Y, Z, 16, 16, 16);
            BlockPos border = new BlockPos(X, Y + 5, Z + 5);
            stage.check("pushing into it", !push(stage, border.west(2), Direction.EAST));
            stage.check("pushing out of it, from outside", !push(stage, border.west(), Direction.EAST));
            stage.check("pushing past it", push(stage, border.west(3).above(20), Direction.EAST));
            stage.check("pushing around in it, from inside", push(stage, border.east(3), Direction.EAST));
            stage.check("pushing out of it, from inside", push(stage, border.east(2), Direction.WEST));
            stage.check("pushing down into it", !push(stage, border.atY(Y + 17), Direction.DOWN));

            // a sticky piston outside, whose arm holds a block of the parcel
            BlockPos piston = border.west(2);
            stage.check("pulling out of it", !pull(stage, piston));
            stage.personal(stage.alice, "next", X - 16, Y, Z, 16, 16, 16);
            stage.check("pushing between two estates of one owner", push(stage, border.west(2), Direction.EAST));
            stage.check("pulling between them", pull(stage, piston));
        });
    }

    /** Whether a piston moves the block in front of it by one. */
    private static boolean push(Stage stage, BlockPos piston, Direction direction) {
        BlockPos load = piston.relative(direction);
        stage.put(piston, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, direction));
        stage.put(piston.relative(direction.getOpposite()), Blocks.REDSTONE_BLOCK);
        stage.put(load, Blocks.STONE);
        stage.level.getBlockState(piston).triggerEvent(stage.level, piston, 0, direction.get3DDataValue());
        boolean isMoved = !stage.is(load, Blocks.STONE);
        for (int i = -1; i < 4; i++) {
            stage.put(piston.relative(direction, i), Blocks.AIR);
        }
        return isMoved;
    }

    private static boolean pull(Stage stage, BlockPos piston) {
        BlockPos load = piston.east(2);
        stage.put(piston, Blocks.STICKY_PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST)
                .setValue(PistonBaseBlock.EXTENDED, true));
        stage.put(piston.east(), Blocks.PISTON_HEAD.defaultBlockState()
                .setValue(PistonHeadBlock.FACING, Direction.EAST)
                .setValue(PistonHeadBlock.TYPE, PistonType.STICKY));
        stage.put(load, Blocks.STONE);
        stage.level.getBlockState(piston).triggerEvent(stage.level, piston, 1, Direction.EAST.get3DDataValue());
        boolean isMoved = !stage.is(load, Blocks.STONE);
        for (int i = 0; i < 4; i++) {
            stage.put(piston.east(i), Blocks.AIR);
        }
        return isMoved;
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
            stage.access(base, access -> access.withList(AccessList.ENTITY_SPAWNS, Set.of("minecraft:zombie")));
            stage.check("or from the whitelist", spawns(stage, zombie, MobSpawnType.NATURAL));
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
