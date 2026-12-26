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
import mod.gottsch.neo.claimmyland.core.claim.AccessGroup;
import mod.gottsch.neo.claimmyland.core.claim.AccessKind;
import mod.gottsch.neo.claimmyland.core.claim.AccessPolicy;
import mod.gottsch.neo.claimmyland.core.claim.ClaimRequest;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.EstateType;
import mod.gottsch.neo.claimmyland.core.claim.Visitors;
import mod.gottsch.neo.claimmyland.core.command.helper.AccessFormatter;
import mod.gottsch.neo.claimmyland.core.config.Config;
import mod.gottsch.neo.claimmyland.server.AccessGroups;
import mod.gottsch.neo.claimmyland.server.Protection;
import mod.gottsch.neo.claimmyland.server.VisitorAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static mod.gottsch.neo.claimmyland.gametest.Stage.X;
import static mod.gottsch.neo.claimmyland.gametest.Stage.Y;
import static mod.gottsch.neo.claimmyland.gametest.Stage.Z;

/**
 * What visitors may use: the switches, the exceptions, and the commands for both.
 *
 * @author Mark Gottschling on 12/23/2026
 */
@GameTestHolder(ClaimMyLand.MOD_ID)
@PrefixGameTestTemplate(false)
public class AccessTests {

    private static final BlockPos SPOT = new BlockPos(X + 5, Y + 5, Z + 5);

    /** Whether a visitor may use the block that is there, whatever it is. */
    private static boolean mayUse(Stage stage, Stage.Actress player, BlockPos pos) {
        return Protection.allows(Protection.Action.USE_BLOCK, player, stage.level, pos,
                stage.level.getBlockState(pos), ItemStack.EMPTY);
    }

    private static void except(Stage stage, Estate estate, BlockPos pos, Visitors visitors) {
        stage.access(estate, access -> VisitorAccess.withException(access, stage.level, pos,
                stage.level.getBlockState(pos), visitors));
    }

    private static int exceptions(Estate estate) {
        return Stage.now(estate).access().blocks().size();
    }

    // ------------------------------------------------------------------ groups

    @GameTest(template = "empty")
    public static void whichGroupThingsAreIn(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Map<AccessGroup, List<Block>> blocks = new LinkedHashMap<>();
            blocks.put(AccessGroup.DOORS, List.of(Blocks.OAK_DOOR, Blocks.IRON_DOOR, Blocks.WAXED_EXPOSED_COPPER_DOOR,
                    Blocks.BAMBOO_TRAPDOOR, Blocks.COPPER_TRAPDOOR, Blocks.CHERRY_FENCE_GATE));
            blocks.put(AccessGroup.BUTTONS, List.of(Blocks.LEVER, Blocks.STONE_BUTTON, Blocks.WARPED_BUTTON));
            blocks.put(AccessGroup.STORAGE, List.of(Blocks.CHEST, Blocks.TRAPPED_CHEST, Blocks.ENDER_CHEST,
                    Blocks.BARREL, Blocks.SHULKER_BOX, Blocks.LIME_SHULKER_BOX, Blocks.HOPPER, Blocks.DISPENSER,
                    Blocks.DROPPER, Blocks.CHISELED_BOOKSHELF, Blocks.DECORATED_POT));
            blocks.put(AccessGroup.CRAFTING, List.of(Blocks.CRAFTING_TABLE, Blocks.FURNACE, Blocks.BLAST_FURNACE,
                    Blocks.SMOKER, Blocks.BREWING_STAND, Blocks.ANVIL, Blocks.DAMAGED_ANVIL, Blocks.LOOM,
                    Blocks.STONECUTTER, Blocks.GRINDSTONE, Blocks.SMITHING_TABLE, Blocks.CARTOGRAPHY_TABLE,
                    Blocks.ENCHANTING_TABLE));
            blocks.put(AccessGroup.SEATS, List.of(Blocks.WHITE_BED, Blocks.RED_BED));
            blocks.put(AccessGroup.OTHER, List.of(Blocks.JUKEBOX, Blocks.COMPOSTER, Blocks.LECTERN, Blocks.OAK_SIGN,
                    Blocks.FLOWER_POT, Blocks.REPEATER, Blocks.CANDLE, Blocks.NOTE_BLOCK, Blocks.STONE,
                    Blocks.OAK_FENCE));
            blocks.forEach((group, all) -> all.forEach(block -> {
                stage.put(SPOT, block);
                stage.checkEquals(block.getDescriptionId(), group,
                        AccessGroups.of(stage.level, SPOT, stage.level.getBlockState(SPOT)));
            }));
            stage.put(SPOT, Blocks.AIR);
            for (Item item : List.of(Items.OAK_BOAT, Items.BAMBOO_CHEST_RAFT, Items.MINECART, Items.HOPPER_MINECART)) {
                stage.checkEquals(item + "", AccessGroup.VEHICLES, AccessGroups.of(new ItemStack(item)).orElse(null));
            }
            stage.check("most items are in none", AccessGroups.of(new ItemStack(Items.STICK)).isEmpty());
            Map<EntityType<?>, AccessGroup> creatures = Map.of(EntityType.COW, AccessGroup.ANIMALS,
                    EntityType.BAT, AccessGroup.ANIMALS, EntityType.SALMON, AccessGroup.ANIMALS,
                    EntityType.VILLAGER, AccessGroup.VILLAGERS, EntityType.IRON_GOLEM, AccessGroup.VILLAGERS,
                    EntityType.SNOW_GOLEM, AccessGroup.VILLAGERS, EntityType.ZOMBIE, AccessGroup.MONSTERS,
                    EntityType.PHANTOM, AccessGroup.MONSTERS);
            creatures.forEach((type, group) -> stage.checkEquals(type + "", group, AccessGroups.of(type)));
        });
    }

    // ------------------------------------------------------------------ who

    @GameTest(template = "empty")
    public static void citizensAndStrangers(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Estate gar = stage.nation(stage.alice, "Gar", X, Z);
            stage.access(gar, access -> access.withGroup(AccessGroup.BUTTONS, Visitors.CITIZENS));
            stage.zone(stage.alice, "market", X + 10, Y, Z + 10, 40, 30, 40);
            stage.citizen(stage.carol, gar, "stall", X + 12, Y, Z + 12, 10, 10, 10);
            Estate marked = stage.claim(stage.alice, ClaimRequest.Tool.CITIZEN_MARKER, null, "shop",
                    Stage.land("s1", X + 30, Y, Z + 12, 10, 10, 10));
            Estate other = stage.nation(stage.bob, "Other", X + 200, Z);
            stage.access(other, access -> access.withGroup(AccessGroup.BUTTONS, Visitors.CITIZENS));

            BlockPos inNation = new BlockPos(X + 80, Y + 3, Z + 80);
            BlockPos inZone = new BlockPos(X + 45, Y + 3, Z + 45);
            BlockPos inOther = new BlockPos(X + 280, Y + 3, Z + 80);
            BlockPos inShop = new BlockPos(X + 33, Y + 3, Z + 15);
            for (BlockPos lever : List.of(inNation, inZone, inOther, inShop)) {
                stage.put(lever.below(), Blocks.STONE);
                stage.put(lever, Blocks.LEVER);
            }
            stage.check("a citizen on the nation's land", flip(stage, stage.carol, inNation));
            stage.check("and in a zone, which started with the nation's switches", flip(stage, stage.carol, inZone));
            stage.check("but not in another nation", !flip(stage, stage.carol, inOther));
            stage.check("nor at another citizen's", !flip(stage, stage.carol, inShop));
            stage.checkEquals("which has no citizens to choose", Visitors.NOBODY,
                    Stage.now(marked).access().group(AccessGroup.BUTTONS));
            stage.check("a stranger may not", !flip(stage, stage.bob, inNation) && !flip(stage, stage.bob, inZone));
            stage.check("the owner may", flip(stage, stage.alice, inNation));

            stage.access(gar, access -> access.withGroup(AccessGroup.BUTTONS, Visitors.EVERYONE));
            stage.check("until everyone may", flip(stage, stage.bob, inNation));
            stage.check("which the zone does not follow", !flip(stage, stage.bob, inZone));

            stage.access(gar, access -> access.withGroup(AccessGroup.BUTTONS, Visitors.NOBODY)
                    .withException(AccessKind.BLOCK, "minecraft:lever", Visitors.NOBODY)
                    .withPlayers(Set.of(stage.bob.getUUID())));
            except(stage, gar, inNation, Visitors.NOBODY);
            stage.check("nothing stops a friend", flip(stage, stage.bob, inNation));
            stage.check("or the owner", flip(stage, stage.alice, inNation));
            stage.check("but it stops the citizen", !flip(stage, stage.carol, inNation));
            for (BlockPos lever : List.of(inNation, inZone, inOther, inShop)) {
                stage.fill(lever.below(), lever, Blocks.AIR);
            }
        });
    }

    /** Clicks a lever with an empty hand. */
    private static boolean flip(Stage stage, Stage.Actress player, BlockPos lever) {
        boolean before = stage.level.getBlockState(lever).getValue(LeverBlock.POWERED);
        stage.click(player, ItemStack.EMPTY, lever, Direction.UP);
        return stage.level.getBlockState(lever).getValue(LeverBlock.POWERED) != before;
    }

    // ------------------------------------------------------------------ exceptions

    @GameTest(template = "empty")
    public static void oneChestOrAllOfThem(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Estate base = stage.personal(stage.alice, "base", X, Y, Z, 16, 16, 16);
            BlockPos shared = SPOT;
            BlockPos secret = SPOT.east(3);
            BlockPos barrel = SPOT.east(6);
            stage.put(shared, Blocks.CHEST);
            stage.put(secret, Blocks.CHEST);
            stage.put(barrel, Blocks.BARREL);
            except(stage, base, shared, Visitors.EVERYONE);
            stage.check("only the shared one", mayUse(stage, stage.bob, shared) && !mayUse(stage, stage.bob, secret));
            stage.access(base, access -> access.withException(AccessKind.BLOCK, "minecraft:chest", Visitors.EVERYONE));
            stage.check("every chest", mayUse(stage, stage.bob, secret) && !mayUse(stage, stage.bob, barrel));
            except(stage, base, secret, Visitors.NOBODY);
            stage.check("every chest but one", mayUse(stage, stage.bob, shared) && !mayUse(stage, stage.bob, secret));
            stage.access(base, access -> access.withException(AccessKind.BLOCK, "minecraft:chest", null)
                    .withGroup(AccessGroup.STORAGE, Visitors.EVERYONE));
            stage.check("all storage but one", mayUse(stage, stage.bob, barrel) && !mayUse(stage, stage.bob, secret));
            except(stage, base, secret, null);
            stage.check("no exceptions for that one", mayUse(stage, stage.bob, secret));
            stage.fill(shared, barrel, Blocks.AIR);
        });
    }

    @GameTest(template = "empty")
    public static void bothHalvesAreOne(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Estate base = stage.personal(stage.alice, "base", X, Y, Z, 16, 16, 16);
            stage.put(SPOT.below(), Blocks.STONE);
            BlockState door = Blocks.OAK_DOOR.defaultBlockState();
            BlockState bed = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH);
            BlockState chest = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH);
            Map<String, BlockPos> others = Map.of("door", SPOT.above(), "bed", SPOT.north(), "chest", SPOT.east());
            Map<String, List<BlockState>> halves = Map.of(
                    "door", List.of(door, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER)),
                    "bed", List.of(bed.setValue(BedBlock.PART, BedPart.FOOT), bed.setValue(BedBlock.PART, BedPart.HEAD)),
                    "chest", List.of(chest.setValue(ChestBlock.TYPE, ChestType.LEFT),
                            chest.setValue(ChestBlock.TYPE, ChestType.RIGHT)));
            others.forEach((name, other) -> {
                stage.put(SPOT, halves.get(name).get(0));
                stage.put(other, halves.get(name).get(1));
                except(stage, base, SPOT, Visitors.EVERYONE);
                stage.check(name + ": both halves", mayUse(stage, stage.bob, SPOT) && mayUse(stage, stage.bob, other));
                except(stage, base, other, Visitors.NOBODY);
                stage.check(name + ": from the other side",
                        !mayUse(stage, stage.bob, SPOT) && !mayUse(stage, stage.bob, other));
                stage.checkEquals(name + ": still one exception", 1, exceptions(base));
                except(stage, base, SPOT, null);
                stage.checkEquals(name + ": taken back from the first", 0, exceptions(base));

                except(stage, base, other, Visitors.EVERYONE);
                breakBlock(stage, SPOT);
                if (name.equals("chest")) {
                    stage.check("half of a chest stays what it was", mayUse(stage, stage.bob, other));
                    breakBlock(stage, other);
                }
                stage.checkEquals(name + ": broken, and the exception with it", 0, exceptions(base));
                stage.fill(SPOT, other, Blocks.AIR);
            });
            stage.put(SPOT.below(), Blocks.AIR);
        });
    }

    private static void breakBlock(Stage stage, BlockPos pos) {
        stage.alice.setPos(Vec3.atCenterOf(pos.south(2)));
        stage.alice.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        stage.alice.gameMode.destroyBlock(pos);
        stage.check("broken at " + pos.toShortString(), stage.level.getBlockState(pos).isAir());
    }

    @GameTest(template = "empty")
    public static void anExceptionGoesWithItsBlock(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Estate base = stage.personal(stage.alice, "base", X, Y, Z, 16, 16, 16);
            stage.put(SPOT.below(), Blocks.STONE);
            // a visitor who may not break it does not remove the exception either
            stage.put(SPOT, Blocks.CHEST);
            except(stage, base, SPOT, Visitors.EVERYONE);
            stage.bob.setPos(Vec3.atCenterOf(SPOT.south(2)));
            stage.bob.gameMode.destroyBlock(SPOT);
            stage.checkEquals("bob cannot break it", 1, exceptions(base));
            breakBlock(stage, SPOT);
            stage.checkEquals("alice can", 0, exceptions(base));

            // gone without anyone breaking it, and then there is a new one
            stage.put(SPOT, Blocks.CHEST);
            except(stage, base, SPOT, Visitors.EVERYONE);
            stage.put(SPOT, Blocks.LEVER);
            stage.check("it is not for a lever", !mayUse(stage, stage.bob, SPOT));
            stage.put(SPOT, Blocks.AIR);
            stage.click(stage.alice, new ItemStack(Items.CHEST), SPOT.below(), Direction.UP);
            stage.check("a new chest is there", stage.is(SPOT, Blocks.CHEST));
            stage.checkEquals("without the exception of the old one", 0, exceptions(base));

            // a copper door changes into other blocks, and stays the same door
            BlockState upper = Blocks.COPPER_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER);
            stage.put(SPOT, Blocks.COPPER_DOOR);
            stage.put(SPOT.above(), upper);
            except(stage, base, SPOT, Visitors.EVERYONE);
            stage.alice.setShiftKeyDown(true);
            stage.click(stage.alice, new ItemStack(Items.HONEYCOMB), SPOT, Direction.SOUTH);
            stage.alice.setShiftKeyDown(false);
            stage.check("the door is waxed", stage.is(SPOT, Blocks.WAXED_COPPER_DOOR));
            stage.check("and still open to all", exceptions(base) == 1 && mayUse(stage, stage.bob, SPOT));
            stage.put(SPOT, Blocks.OXIDIZED_COPPER_DOOR);
            stage.check("also once it has weathered", mayUse(stage, stage.bob, SPOT));
            stage.fill(SPOT.below(), SPOT.above(), Blocks.AIR);
        });
    }

    // ------------------------------------------------------------------ items and creatures

    @GameTest(template = "empty")
    public static void boatsActWhereThePlayerLooks(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Estate base = stage.personal(stage.alice, "base", X + 8, Y, Z, 16, 16, 16);
            BlockPos from = new BlockPos(X + 2, Y - 1, Z + 5);
            BlockPos to = from.east(11);
            stage.fill(from, to, Blocks.STONE);
            Vec3 inside = new Vec3(X + 9.5, Y, Z + 5.5);
            Vec3 outside = new Vec3(X + 5.5, Y, Z + 5.5);
            stage.check("bob, onto alice's land", !putsBoat(stage, stage.bob, outside, inside));
            stage.check("bob, from there to land that is free", putsBoat(stage, stage.bob, inside, outside));
            stage.check("alice", putsBoat(stage, stage.alice, outside, inside));
            stage.access(base, access -> access.withGroup(AccessGroup.VEHICLES, Visitors.EVERYONE));
            stage.check("bob, once boats are allowed", putsBoat(stage, stage.bob, outside, inside));
            stage.access(base, access -> access.withException(AccessKind.ITEM, "#minecraft:boats", Visitors.NOBODY));
            stage.check("bob, once only minecarts are", !putsBoat(stage, stage.bob, outside, inside));
            stage.fill(from, to, Blocks.AIR);
        });
    }

    private static boolean putsBoat(Stage stage, Stage.Actress player, Vec3 feet, Vec3 target) {
        return Stage.entitiesFrom(Boat.class, () -> stage.use(player, feet, target, InteractionHand.MAIN_HAND,
                new ItemStack(Items.OAK_BOAT))) == 1;
    }

    @GameTest(template = "empty")
    public static void whatHarmsNothingAlwaysWorks(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Estate base = stage.personal(stage.alice, "base", X, Y, Z, 16, 16, 16);
            Vec3 feet = Vec3.atBottomCenterOf(SPOT);
            for (Item item : List.of(Items.SHIELD, Items.SPYGLASS)) {
                stage.use(stage.bob, feet, feet.add(0, 0, 3), InteractionHand.MAIN_HAND, new ItemStack(item));
                stage.check("bob can use a " + item, stage.bob.isUsingItem());
            }
            stage.bob.stopUsingItem();
            for (Item item : List.of(Items.WRITTEN_BOOK, Items.WRITABLE_BOOK, Items.MAP, Items.FILLED_MAP,
                    Items.COMPASS, Items.CLOCK, Items.GOAT_HORN)) {
                stage.check(item + " is allowed", Protection.allows(Protection.Action.USE_ITEM, stage.bob, stage.level,
                        SPOT, null, new ItemStack(item)));
            }
            for (Item item : List.of(Items.STICK, Items.BOW, Items.FLINT_AND_STEEL, Items.EGG, Items.OAK_BOAT)) {
                stage.check(item + " is not", !Protection.allows(Protection.Action.USE_ITEM, stage.bob, stage.level,
                        SPOT, null, new ItemStack(item)));
            }
            stage.access(base, access -> access.withException(AccessKind.ITEM, "minecraft:bow", Visitors.EVERYONE));
            stage.check("until there is an exception", Protection.allows(Protection.Action.USE_ITEM, stage.bob,
                    stage.level, SPOT, null, new ItemStack(Items.BOW)));
        });
    }

    @GameTest(template = "empty")
    public static void whichCreaturesSpawn(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Estate base = stage.personal(stage.alice, "base", X, Y, Z, 16, 16, 16);
            checkSpawns(stage, "at first", List.of(EntityType.COW, EntityType.VILLAGER, EntityType.IRON_GOLEM),
                    List.of(EntityType.ZOMBIE, EntityType.PHANTOM));
            stage.access(base, access -> access.withGroup(AccessGroup.MONSTERS, Visitors.EVERYONE)
                    .withGroup(AccessGroup.ANIMALS, Visitors.NOBODY)
                    .withException(AccessKind.CREATURE, "minecraft:bat", Visitors.EVERYONE)
                    .withException(AccessKind.CREATURE, "minecraft:creeper", Visitors.NOBODY));
            checkSpawns(stage, "the other way round", List.of(EntityType.ZOMBIE, EntityType.VILLAGER, EntityType.BAT),
                    List.of(EntityType.COW, EntityType.CREEPER));
            // what an estate from 2.x has
            stage.access(base, access -> AccessPolicy.NONE.withException(AccessKind.CREATURE,
                    "#claimmyland:entity_spawn_whitelist", Visitors.EVERYONE));
            checkSpawns(stage, "with the list from 2.x", List.of(EntityType.COW, EntityType.WOLF, EntityType.IRON_GOLEM),
                    List.of(EntityType.ZOMBIE, EntityType.VILLAGER));
        });
    }

    private static void checkSpawns(Stage stage, String when, List<EntityType<?>> may, List<EntityType<?>> mayNot) {
        may.forEach(type -> stage.check(when + ": " + type, Protection.allowsSpawn(type, stage.level, SPOT)));
        mayNot.forEach(type -> stage.check(when + ": no " + type, !Protection.allowsSpawn(type, stage.level, SPOT)));
    }

    // ------------------------------------------------------------------ settings and commands

    @GameTest(template = "empty")
    public static void theServerChoosesWhatNewEstatesStartWith(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Estate before = stage.personal(stage.alice, "before", X, Y, Z, 16, 16, 16);
            var starting = Config.SERVER.visitorAccess.starting.get(EstateType.PERSONAL);
            stage.set(starting.get(AccessGroup.DOORS), Visitors.EVERYONE);
            stage.set(starting.get(AccessGroup.MONSTERS), Visitors.EVERYONE);
            stage.set(starting.get(AccessGroup.ANIMALS), Visitors.NOBODY);
            stage.set(starting.get(AccessGroup.VILLAGERS), Visitors.NOBODY);
            Estate after = stage.personal(stage.alice, "after", X + 50, Y, Z, 16, 16, 16);
            stage.checkEquals("a new one", AccessPolicy.NONE.withGroup(AccessGroup.DOORS, Visitors.EVERYONE)
                    .withGroup(AccessGroup.MONSTERS, Visitors.EVERYONE), after.access());
            stage.checkEquals("an old one keeps what it had", AccessPolicy.startingFor(EstateType.PERSONAL),
                    Stage.now(before).access());
        });
    }

    @GameTest(template = "empty")
    public static void theCommands(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Estate home = stage.personal(stage.alice, "My Home", X, Y, Z, 16, 16, 16);
            String access = "cml estate access \"My Home\"";
            stage.put(SPOT, Blocks.BARREL);
            stage.run(stage.alice, access);
            stage.check("the list", stage.heard("Doors and gates") && stage.heard("Monsters")
                    && stage.heard("Exceptions (0)") && !stage.heard("Citizens"));
            stage.run(stage.alice, access + " storage everyone");
            stage.check("a switch", stage.heard("Chests and storage is now set to Everyone")
                    && mayUse(stage, stage.bob, SPOT));
            stage.run(stage.alice, access + " storage citizens");
            stage.check("there are none here", stage.heard("Citizens can only be chosen") && mayUse(stage, stage.bob, SPOT));
            stage.run(stage.alice, access + " block #c:barrels nobody");
            stage.check("a tag", stage.heard("#c:barrels is now set to Nobody") && !mayUse(stage, stage.bob, SPOT));
            stage.run(stage.alice, access + " block minecraft:barrel everyone");
            stage.check("a block", mayUse(stage, stage.bob, SPOT));
            stage.run(stage.alice, access + " block minecraft:barel everyone");
            stage.check("a typo", stage.heard("There is no minecraft:barel"));
            stage.run(stage.alice, access + " block #minecraft:barels everyone");
            stage.check("a typo in a tag", stage.heard("There is no #minecraft:barels"));
            stage.checkEquals("neither is saved", 2, Stage.now(home).access().exceptions(AccessKind.BLOCK).size());

            stage.alice.setPos(Vec3.atBottomCenterOf(SPOT.above()));
            stage.alice.setXRot(90);
            stage.run(stage.alice, access + " here nobody");
            stage.check("the block that alice looks at", stage.heard("Barrel at " + SPOT.toShortString())
                    && !mayUse(stage, stage.bob, SPOT));
            stage.run(stage.alice, access);
            stage.check("the list has it", stage.heard("Exceptions (3)") && stage.heard("Barrel at"));
            stage.run(stage.alice, access + " here default");
            stage.check("no longer", stage.heard("no longer has an exception") && mayUse(stage, stage.bob, SPOT));
            stage.run(stage.alice, access + " here default");
            stage.check("not twice", stage.heard("There is no exception for " + SPOT.toShortString()));
            stage.run(stage.alice, access + " block minecraft:chest default");
            stage.check("never had one", stage.heard("There is no exception for minecraft:chest"));
            stage.alice.setXRot(-90);
            stage.run(stage.alice, access + " here nobody");
            stage.check("only sky", stage.heard("There is no block"));
            stage.run(stage.alice, access + " at " + (X + 3) + " " + (Y + 3) + " " + (Z + 3) + " nobody");
            stage.check("only air", stage.heard("There is no block"));
            stage.run(stage.alice, access + " at " + (X + 30) + " " + Y + " " + Z + " nobody");
            stage.check("somewhere else", stage.heard("not on the land"));

            AccessPolicy before = Stage.now(home).access();
            stage.run(stage.bob, access + " doors everyone");
            stage.check("bob has no such estate", stage.heard("no such estate"));
            stage.checkEquals("nothing changed", before, Stage.now(home).access());
            stage.joinServer(stage.alice);
            stage.run(stage.bob, "cml-ops estate access alice \"My Home\" doors everyone");
            stage.checkEquals("an op can", Visitors.EVERYONE, Stage.now(home).access().group(AccessGroup.DOORS));
            stage.put(SPOT, Blocks.AIR);
        });
    }

    /** Presses everything that can be pressed in the list. */
    @GameTest(template = "empty")
    public static void theButtonsInTheList(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            stage.joinServer(stage.alice);
            Estate gar = stage.nation(stage.alice, "Gar the \"Great\"", X, Z);
            stage.put(SPOT, Blocks.CHEST);
            for (String owner : new String[] {null, "alice"}) {
                stage.access(gar, access -> access.withException(AccessKind.BLOCK, "#minecraft:doors", Visitors.NOBODY)
                        .withException(AccessKind.ITEM, "minecraft:bow", Visitors.CITIZENS)
                        .withException(AccessKind.CREATURE, "minecraft:bat", Visitors.NOBODY));
                except(stage, gar, SPOT, Visitors.CITIZENS);
                List<String> commands = new ArrayList<>();
                AccessFormatter.formatAccess(Stage.now(gar), owner).forEach(line -> collect(line, commands));
                // two others for each of 7 groups, one other for each of 3 kinds of creature, and 4 exceptions
                stage.checkEquals("buttons for " + owner, 21, commands.size());
                for (String command : commands) {
                    stage.run(owner == null ? stage.alice : stage.bob, command.substring(1));
                    stage.check(command, stage.heard("Visitor access updated"));
                }
                stage.check("no exception is left", exceptions(gar) == 0 && Stage.now(gar).access().kinds().isEmpty());
            }
            stage.put(SPOT, Blocks.AIR);
        });
    }

    private static void collect(Component component, List<String> commands) {
        ClickEvent click = component.getStyle().getClickEvent();
        if (click != null && click.getAction() == ClickEvent.Action.RUN_COMMAND) {
            commands.add(click.getValue());
        }
        component.getSiblings().forEach(sibling -> collect(sibling, commands));
    }
}
