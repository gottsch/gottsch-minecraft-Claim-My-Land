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

import com.mojang.brigadier.tree.ArgumentCommandNode;
import com.mojang.brigadier.tree.CommandNode;
import mod.gottsch.neo.claimmyland.ClaimMyLand;
import mod.gottsch.neo.claimmyland.core.claim.AccessGroup;
import mod.gottsch.neo.claimmyland.core.claim.AccessKind;
import mod.gottsch.neo.claimmyland.core.claim.AccessPolicy;
import mod.gottsch.neo.claimmyland.core.claim.BlockException;
import mod.gottsch.neo.claimmyland.core.claim.BlockSpot;
import mod.gottsch.neo.claimmyland.core.claim.ClaimRequest.Tool;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.EstateFlag;
import mod.gottsch.neo.claimmyland.core.claim.EstateType;
import mod.gottsch.neo.claimmyland.core.claim.NationAccess;
import mod.gottsch.neo.claimmyland.core.claim.Parcel;
import mod.gottsch.neo.claimmyland.core.claim.Visitors;
import mod.gottsch.neo.claimmyland.core.config.Config;
import mod.gottsch.neo.claimmyland.core.item.DeedFactory;
import mod.gottsch.neo.claimmyland.server.Claims;
import mod.gottsch.neo.claimmyland.server.service.Actor;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static mod.gottsch.neo.claimmyland.gametest.Stage.X;
import static mod.gottsch.neo.claimmyland.gametest.Stage.Y;
import static mod.gottsch.neo.claimmyland.gametest.Stage.Z;

/**
 * What the /cml and /cml-ops commands do to estates and parcels.
 *
 * @author Mark Gottschling on 12/22/2026
 */
@GameTestHolder(ClaimMyLand.MOD_ID)
@PrefixGameTestTemplate(false)
public class CommandTests {

    // ------------------------------------------------------------------ all of them

    /**
     * Runs every command there is, in every form, on a world in which it has something to do. Each must
     * answer in words, and none may fail: a wrong argument name only shows when the command runs.
     */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void everyCommand(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            stage.joinServer(stage.alice);
            stage.joinServer(stage.bob);
            stage.set(Config.SERVER.general.opsList, List.of());
            // the opslist commands save the config, so what they did to it has to be saved over
            stage.onCleanup(Config.SERVER_SPEC::save);
            var root = stage.level.getServer().getCommands().getDispatcher().getRoot();
            int count = 0;
            for (String name : List.of("cml", "cml-ops")) {
                List<String> commands = new ArrayList<>();
                collect(root.getChild(name), name, commands);
                for (String command : commands) {
                    count++;
                    prepareFor(stage, command);
                    stage.run(stage.alice, command);
                    stage.check(command + " answers", !stage.chat.isEmpty() || command.contains(" give ")
                            || command.contains(" deed "));
                    stage.check(command + " works: " + stage.chat, !stage.heard(".claimmyland.")
                            && !stage.heard("Unable")
                            && !stage.heard("unexpected") && !stage.heard("Incorrect") && !stage.heard("no such")
                            && !stage.heard("There is no"));
                    suggest(stage, command);
                }
            }
            stage.check("there are many: " + count, count > 90);
        });
    }

    private static void collect(CommandNode<CommandSourceStack> node, String path, List<String> commands) {
        if (node.getCommand() != null) {
            commands.add(path);
        }
        for (CommandNode<CommandSourceStack> child : node.getChildren()) {
            String word = child instanceof ArgumentCommandNode<?, ?> argument ? sample(path, argument.getName())
                    : child.getName();
            collect(child, path + " " + word, commands);
        }
    }

    /** A block on the land of the nation. */
    private static final BlockPos LOOKED_AT = new BlockPos(X + 580, Y, Z + 80);

    /** Something that makes sense in {@link #prepareFor}. */
    private static String sample(String path, String argument) {
        boolean isNationCommand = path.contains("blacklist") || path.contains("access");
        boolean isZoneRemoval = path.startsWith("cml-ops estate remove");
        return switch (argument) {
            case "owner_name" -> "alice";
            case "estate_name" -> isNationCommand ? "Gar" : isZoneRemoval ? "market" : "base";
            case "nation_name", "nation_estate_name" -> "Gar";
            case "zone_estate_name" -> "market";
            case "citizen_estate_name" -> "stall";
            case "other_estate_name" -> "camp";
            case "parcel_name" -> path.contains("relinquish") ? "c1" : "p2";
            case "new_name" -> "fresh";
            case "new_owner_name", "player_name" -> "bob";
            case "pos" -> path.contains("access") ? LOOKED_AT.getX() + " " + LOOKED_AT.getY() + " " + LOOKED_AT.getZ()
                    : X + " " + Y + " " + Z;
            case "give_item" -> "marker";
            case "filename" -> "nothing.json";
            case "value" -> path.contains(" creature") ? "minecraft:zombie" : path.contains(" item") ? "minecraft:stick"
                    : "#minecraft:doors";
            default -> argument.contains("size") ? "10" : argument.contains("access") ? "OPEN" : "true";
        };
    }

    private static void prepareFor(Stage stage, String command) {
        if (command.contains("opslist remove")) {
            Config.SERVER.general.opsList.set(List.of(stage.bob.getUUID().toString()));
        } else {
            Config.SERVER.general.opsList.set(List.of());
        }
        stage.reset();
        stage.alice.setPos(X + 5, Y + 1, Z + 5);
        Estate base = stage.personal(stage.alice, "base", X, Y, Z, 10, 10, 10);
        stage.more(base, "p2", X + 20, Y, Z, 10, 10, 10);
        stage.personal(stage.alice, "camp", X + 40, Y, Z, 10, 10, 10);
        Estate gar = stage.nation(stage.alice, "Gar", X + 500, Z);
        stage.zone(stage.alice, "market", X + 510, Y, Z + 10, 40, 30, 40);
        Estate stall = stage.citizen(stage.alice, gar, "stall", X + 512, Y, Z + 12, 10, 10, 10);
        stage.more(stall, "c2", X + 530, Y, Z + 12, 10, 10, 10);
        stage.access(gar, access -> access.withBlacklist(Set.of(stage.bob.getUUID())));
        if (command.contains(" access ")) {
            stage.put(LOOKED_AT, Blocks.BARREL);
            stage.alice.setPos(LOOKED_AT.getX() + 0.5, LOOKED_AT.getY() + 1, LOOKED_AT.getZ() + 0.5);
            stage.alice.setXRot(90);
            // for those that remove one
            stage.access(gar, access -> access.withException(AccessKind.BLOCK, "#minecraft:doors", Visitors.CITIZENS)
                    .withException(AccessKind.ITEM, "minecraft:stick", Visitors.CITIZENS)
                    .withException(AccessKind.CREATURE, "minecraft:zombie", Visitors.EVERYONE)
                    .withBlock(new BlockSpot(Stage.OVERWORLD, LOOKED_AT.getX(), LOOKED_AT.getY(), LOOKED_AT.getZ()),
                            new BlockException("minecraft:barrel", AccessGroup.STORAGE, Visitors.CITIZENS)));
        }
        if (!command.contains("add")) {
            stage.access(base, access -> access.withPlayers(Set.of(stage.bob.getUUID())));
        }
    }

    /** Asks for the suggestions of every word of a command. They must not fail either. */
    private static void suggest(Stage stage, String command) {
        var dispatcher = stage.level.getServer().getCommands().getDispatcher();
        CommandSourceStack source = stage.alice.createCommandSourceStack().withPermission(4);
        for (int i = command.indexOf(' '); i >= 0; i = command.indexOf(' ', i + 1)) {
            String start = command.substring(0, i + 1);
            try {
                dispatcher.getCompletionSuggestions(dispatcher.parse(start, source)).join();
            } catch (RuntimeException e) {
                stage.check("suggestions for '" + start + "': " + e, false);
            }
        }
    }

    // ------------------------------------------------------------------ owners

    @GameTest(template = "empty")
    public static void transferring(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Estate base = stage.personal(stage.alice, "base", X, Y, Z, 16, 16, 16);
            stage.more(base, "p2", X + 40, Y, Z, 20, 16, 16);
            stage.more(base, "p3", X + 80, Y, Z, 24, 16, 16);
            stage.run(stage.alice, "cml estate transfer base bob");
            for (int x : new int[] {X + 5, X + 45, X + 85}) {
                stage.checkEquals("all three parcels", "PERSONAL bob", Stage.at(x, Y + 5, Z + 5));
            }
            stage.check("only bob builds there now", !stage.canBreak(stage.alice, X + 45, Y + 5, Z + 5)
                    && stage.canBreak(stage.bob, X + 45, Y + 5, Z + 5));

            stage.reset();
            Estate gar = stage.nation(stage.alice, "Gar", X, Z);
            stage.access(gar, access -> access.withNationAccess(NationAccess.OPEN)
                    .withPlayers(Set.of(stage.carol.getUUID())));
            stage.zone(stage.alice, "market", X + 10, Y, Z + 10, 40, 30, 40);
            stage.citizen(stage.carol, gar, "stall", X + 10, Y, Z + 10, 10, 10, 10);
            stage.run(stage.alice, "cml parcel transfer Gar n1 bob");
            stage.checkEquals("the nation", "NATION bob", Stage.at(X + 90, Y + 5, Z + 90));
            stage.checkEquals("its zone", "ZONE bob", Stage.at(X + 45, Y + 5, Z + 45));
            stage.checkEquals("but not its citizen", "CITIZEN carol", Stage.at(X + 12, Y + 5, Z + 12));
            stage.check("still open, without the old friends",
                    Stage.now(gar).access().nationAccess() == NationAccess.OPEN
                    && Stage.now(gar).access().players().isEmpty());

            stage.reset();
            base = stage.personal(stage.bob, "base", X, Y, Z, 16, 16, 16);
            stage.run(stage.alice, "cml estate transfer base carol");
            stage.checkEquals("not of someone else", "PERSONAL bob", Stage.at(X, Y, Z));
            stage.run(stage.alice, "cml-ops estate transfer bob base carol");
            stage.checkEquals("unless by an op", "PERSONAL carol", Stage.at(X, Y, Z));
        });
    }

    // ------------------------------------------------------------------ demolishing

    @GameTest(template = "empty")
    public static void demolishing(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Estate base = stage.personal(stage.alice, "base", X, Y, Z, 10, 16, 16);
            stage.more(base, "p2", X + 40, Y, Z, 20, 18, 16);
            stage.more(base, "p3", X + 80, Y, Z, 24, 16, 28);
            stage.run(stage.alice, "cml estate whitelist friends add base carol");
            stage.check("carol is a friend", Stage.now(base).access().players().contains(stage.carol.getUUID()));
            stage.run(stage.alice, "cml estate demolish base");
            stage.checkEquals("nothing is left", 0, Stage.parcels());
            stage.checkEquals("a deed for each parcel",
                    List.of("player_deed 10x16x16", "player_deed 20x18x16", "player_deed 24x16x28"),
                    Stage.deeds(stage.alice));

            stage.reset();
            base = stage.personal(stage.alice, "base", X, Y, Z, 10, 16, 16);
            stage.more(base, "p2", X + 40, Y, Z, 20, 18, 16);
            stage.alice.getInventory().items.replaceAll(empty -> new ItemStack(Items.DIRT, 64));
            Estate two = base;
            stage.checkEquals("with a full inventory, the deeds are dropped", 2,
                    Stage.entitiesFrom(ItemEntity.class, () -> {
                        stage.run(stage.alice, "cml parcel demolish base p1");
                        stage.check("one parcel of two", Stage.parcels() == 1 && Stage.exists(two));
                        stage.run(stage.alice, "cml estate demolish base");
                    }));
        });
    }

    /** Otherwise a nation could be used to turn cheap citizen parcels into personal deeds. */
    @GameTest(template = "empty")
    public static void citizensNeverBecomePersonal(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Estate gar = stage.nation(stage.alice, "Gar", X, Z);
            stage.zone(stage.alice, "market", X + 10, Y, Z + 10, 40, 30, 40);
            Estate stall = stage.citizen(stage.carol, gar, "stall", X + 12, Y, Z + 12, 10, 11, 12);
            stage.run(stage.carol, "cml estate demolish stall");
            stage.checkEquals("a citizen gets a citizen deed", List.of("citizen_deed 10x11x12 Gar"),
                    Stage.deeds(stage.carol));

            stage.reset();
            gar = stage.nation(stage.alice, "Gar", X, Z);
            stage.zone(stage.alice, "market", X + 10, Y, Z + 10, 40, 30, 40);
            stage.citizen(stage.carol, gar, "stall", X + 12, Y, Z + 12, 10, 11, 12);
            stage.run(stage.alice, "cml estate demolish Gar");
            stage.checkEquals("demolishing a nation takes everything in it", 0, Stage.parcels());
            stage.checkEquals("the owner gets the nation's deed", 1, Stage.deeds(stage.alice).size());
            stage.checkEquals("the citizen gets nothing", List.of(), Stage.deeds(stage.carol));

            stage.reset();
            gar = stage.nation(stage.alice, "Gar", X, Z);
            stall = stage.claim(stage.alice, Tool.CITIZEN_MARKER, null, "stall",
                    Stage.land("c1", X + 12, Y, Z + 12, 10, 11, 12));
            stage.personal(stage.alice, "base", X - 200, Y, Z, 16, 16, 16);
            stage.run(stage.alice, "cml estate join base stall");
            stage.check("the two cannot be joined", stage.heard("different types") && Stage.exists(stall));
            stage.run(stage.alice, "cml estate transfer stall bob");
            stage.checkEquals("a transfer keeps the type", EstateType.CITIZEN, Stage.now(stall).type());
        });
    }

    // ------------------------------------------------------------------ joining and splitting

    @GameTest(template = "empty")
    public static void joiningAndSplitting(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Estate base = stage.personal(stage.alice, "base", X, Y, Z, 16, 16, 16);
            stage.more(base, "p2", X + 40, Y, Z, 16, 16, 16);
            stage.run(stage.alice, "cml estate split base p2");
            List<Estate> owned = Claims.store().ownedBy(stage.alice.getUUID());
            stage.check("two estates of one parcel", owned.size() == 2
                    && owned.stream().allMatch(estate -> estate.parcels().size() == 1));
            String other = owned.stream().map(Estate::name).filter(name -> !name.equals("base")).findFirst()
                    .orElse("?");
            stage.run(stage.alice, "cml estate join base \"" + other + "\"");
            stage.check("one estate of two", Claims.store().ownedBy(stage.alice.getUUID()).size() == 1
                    && Stage.now(base).parcels().size() == 2);

            // 2.x always refused this
            stage.reset();
            Estate gar = stage.nation(stage.alice, "Gar", X, Z);
            Estate mor = stage.nation(stage.alice, "Mor", X + 100, Z);
            Estate market = stage.zone(stage.alice, "market", X + 110, Y, Z + 10, 60, 30, 40);
            Estate hut = stage.citizen(stage.bob, mor, "hut", X + 112, Y, Z + 12, 8, 10, 8);
            ItemStack unused = DeedFactory.createCitizenDeed(Stage.size(6, 6, 6), mor.id(), mor.name());
            stage.run(stage.alice, "cml estate join Gar Mor");
            stage.check("two nations become one: " + stage.chat, !Stage.exists(mor)
                    && Stage.now(gar).parcels().size() == 2);
            stage.check("with everything in them", gar.id().equals(Stage.now(market).nationId())
                    && gar.id().equals(Stage.now(hut).nationId()));
            stage.checkEquals("and its unused deeds are still good", "CITIZEN carol",
                    stage.useDeed(stage.carol, unused, X + 150, Y + 5, Z + 30));

            stage.reset();
            base = stage.personal(stage.alice, "base", X, Y, Z, 16, 16, 16);
            Parcel land = Stage.land("p1", X, Y, Z, 16, 16, 16);
            Estate below = stage.claim(stage.alice, Tool.PERSONAL_DEED, null, "below", new Parcel(land.id(), "p1",
                    "minecraft:the_nether", land.footprint(), land.minY(), land.maxY(), land.budget()));
            stage.run(stage.alice, "cml estate join base below");
            stage.check("not across dimensions", stage.heard("different dimensions") && Stage.exists(below));
        });
    }

    @GameTest(template = "empty")
    public static void relinquishingAndRemoving(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Estate gar = stage.nation(stage.alice, "Gar", X, Z);
            Estate market = stage.zone(stage.alice, "market", X + 10, Y, Z + 10, 60, 30, 40);
            Estate stall = stage.citizen(stage.carol, gar, "stall", X + 12, Y, Z + 12, 10, 10, 10);
            stage.more(stall, "c2", X + 30, Y, Z + 12, 10, 10, 10);
            stage.run(stage.alice, "cml estate remove Gar market");
            stage.check("a zone goes, its citizens stay", !Stage.exists(market) && Stage.exists(stall));
            stage.run(stage.carol, "cml estate relinquish Gar stall");
            List<Estate> given = Claims.store().tenants(gar.id());
            stage.check("each parcel can be taken over by itself: " + given.stream().map(Estate::name).toList(),
                    given.size() == 2 && given.stream().allMatch(Estate::relinquished)
                            && !given.get(0).name().equals(given.get(1).name()));
        });
    }

    // ------------------------------------------------------------------ settings

    @GameTest(template = "empty")
    public static void namesAndLists(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Estate base = stage.personal(stage.alice, "base", X, Y, Z, 16, 16, 16);
            stage.run(stage.alice, "cml estate rename base \"My Home\"");
            stage.checkEquals("an estate's name", "My Home", Stage.now(base).name());
            stage.run(stage.alice, "cml parcel rename \"My Home\" p1 Kitchen");
            stage.checkEquals("a parcel's name", "Kitchen", Stage.now(base).parcels().get(0).name());
            stage.personal(stage.alice, "other", X + 50, Y, Z, 16, 16, 16);
            stage.run(stage.alice, "cml estate rename other \"my home\"");
            stage.check("one that is taken", stage.heard("already in use"));

            String list = "cml estate whitelist friends ";
            stage.joinServer(stage.bob);
            stage.run(stage.alice, list + "add \"My Home\" bob");
            stage.checkEquals("added", Set.of(stage.bob.getUUID()), Stage.now(base).access().players());
            stage.run(stage.alice, list + "remove \"My Home\" carol");
            stage.check("not listed", stage.heard("not on the list"));
            stage.run(stage.alice, list + "clear \"My Home\"");
            stage.check("clearing asks first", stage.heard("remove all 1 entries")
                    && !Stage.now(base).access().players().isEmpty());
            stage.run(stage.alice, list + "clear \"My Home\" confirm");
            stage.check("cleared", Stage.now(base).access().players().isEmpty());
            stage.run(stage.alice, "cml estate whitelist auto \"My Home\" true");
            stage.checkEquals("everyone is a friend", true,
                    Stage.now(base).access().flag(EstateFlag.AUTO_WHITELIST).orElse(false));
        });
    }

    // ------------------------------------------------------------------ backups

    @GameTest(template = "empty")
    public static void backups(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            Estate gar = stage.nation(stage.alice, "Gar", X, Z);
            stage.more(gar, "east", X + 100, stage.level.getMinBuildHeight(), Z, 50, stage.level.getHeight(), 100);
            stage.zone(stage.alice, "market", X + 90, Y, Z + 10, 40, 30, 40);
            stage.citizen(stage.carol, gar, "stall", X + 95, Y, Z + 12, 10, 10, 10);
            List<Estate> before = List.copyOf(Claims.store().all());
            stage.run(stage.alice, "cml-ops backup");
            String file = stage.chat.get(stage.chat.size() - 1).strip();
            stage.check("there is a file: " + file, file.endsWith(".json"));
            Claims.service().clear(null);
            stage.run(stage.alice, "cml-ops backup load \"" + file + "\"");
            stage.check("loading asks first", stage.heard("replace ALL parcel data") && Stage.parcels() == 0);
            stage.run(stage.alice, "cml-ops backup load \"" + file + "\" confirm");
            stage.check("and says how much it loaded", stage.heard("Loaded 4 parcels"));
            stage.checkEquals("everything is back", Set.copyOf(before), Set.copyOf(Claims.store().all()));
        });
    }

    @GameTest(template = "empty")
    public static void whoMayUseTheOpsCommands(GameTestHelper helper) {
        Stage.play(helper, stage -> {
            var ops = stage.level.getServer().getCommands().getDispatcher().getRoot().getChild("cml-ops");
            stage.check("not everyone", !ops.canUse(stage.bob.createCommandSourceStack()));
            stage.set(Config.SERVER.general.opsList, List.of(stage.bob.getUUID().toString()));
            for (CommandNode<CommandSourceStack> node : ops.getChildren()) {
                stage.check("those on the ops list can use " + node.getName(),
                        ops.canUse(stage.bob.createCommandSourceStack())
                                && node.canUse(stage.bob.createCommandSourceStack()));
            }
            Estate base = stage.personal(stage.alice, "base", X, Y, Z, 16, 16, 16);
            Claims.service().editAccess(Actor.player(stage.bob.getUUID()), base.id(), access -> AccessPolicy.NONE);
            stage.checkEquals("others cannot edit an estate", AccessPolicy.startingFor(EstateType.PERSONAL), Stage.now(base).access());
        });
    }
}
