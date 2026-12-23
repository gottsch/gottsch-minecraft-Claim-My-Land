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

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import mod.gottsch.neo.claimmyland.core.config.Config;
import mod.gottsch.neo.claimmyland.core.claim.AccessPolicy;
import mod.gottsch.neo.claimmyland.core.claim.ClaimRequest;
import mod.gottsch.neo.claimmyland.core.claim.ClaimRequest.Tool;
import mod.gottsch.neo.claimmyland.core.claim.DeedBudget;
import mod.gottsch.neo.claimmyland.core.claim.Estate;
import mod.gottsch.neo.claimmyland.core.claim.Holding;
import mod.gottsch.neo.claimmyland.core.claim.Parcel;
import mod.gottsch.neo.claimmyland.core.claim.RectFootprint;
import mod.gottsch.neo.claimmyland.core.item.Deed;
import mod.gottsch.neo.claimmyland.core.registry.PlayerRegistry;
import mod.gottsch.neo.claimmyland.core.util.ModUtil;
import mod.gottsch.neo.claimmyland.server.Claims;
import mod.gottsch.neo.claimmyland.server.service.Actor;
import mod.gottsch.neo.claimmyland.server.service.Outcome;
import mod.gottsch.neo.gottschcore.spatial.Box;
import mod.gottsch.neo.gottschcore.spatial.Coords;
import mod.gottsch.neo.gottschcore.spatial.ICoords;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

/**
 * What a test of the claims plays on: an empty world, three players, and quick ways to claim land and
 * to use things. The land is far away from the structures that the test framework places.
 *
 * @author Mark Gottschling on 12/22/2026
 */
final class Stage {

    static final int X = 2000;
    static final int Y = 100;
    static final int Z = 2000;
    static final String OVERWORLD = "minecraft:overworld";

    private static final Logger LOGGER = LogUtils.getLogger();

    final ServerLevel level;
    final Actress alice;
    final Actress bob;
    final Actress carol;
    /** What the commands and the players were told. */
    final List<String> chat = new ArrayList<>();

    private final List<String> failures = new ArrayList<>();
    private final List<Runnable> cleanups = new ArrayList<>();
    private int checks;

    /**
     * A player without a client, who writes down what they are told.
     *
     * @author Mark Gottschling on 12/22/2026
     */
    final class Actress extends FakePlayer {
        /** What the client would have received, oldest first. */
        final List<CustomPacketPayload> received = new ArrayList<>();

        private Actress(String name, long number) {
            super(level, new GameProfile(new UUID(9, number), name));
            PlayerRegistry.update(getUUID(), name);
            connection = new ServerGamePacketListenerImpl(level.getServer(), connection.getConnection(), this,
                    CommonListenerCookie.createInitial(getGameProfile(), false)) {
                @Override
                public void send(Packet<?> packet) {
                    send(packet, null);
                }

                @Override
                public void send(Packet<?> packet, PacketSendListener listener) {
                    if (packet instanceof ClientboundCustomPayloadPacket payload) {
                        received.add(payload.payload());
                    }
                }
            };
        }

        <T extends CustomPacketPayload> List<T> received(Class<T> type) {
            return received.stream().filter(type::isInstance).map(type::cast).toList();
        }

        @Override
        public void sendSystemMessage(Component message, boolean overlay) {
            chat.add(message.getString());
        }

        @Override
        public void displayClientMessage(Component message, boolean overlay) {
            chat.add(message.getString());
        }
    }

    private Stage(GameTestHelper helper) {
        level = helper.getLevel().getServer().overworld();
        alice = new Actress("alice", 1);
        bob = new Actress("bob", 2);
        carol = new Actress("carol", 3);
        reset();
    }

    /** Does something that a later {@link #play} builds on. Only blocks and items last until then. */
    static void prepare(GameTestHelper helper, Consumer<Stage> preparation) {
        Stage stage = new Stage(helper);
        try {
            preparation.accept(stage);
        } finally {
            stage.cleanUp();
            stage.reset();
        }
    }

    /** Plays a whole test at once. A failed check does not stop it, so that one run shows all of them. */
    static void play(GameTestHelper helper, Consumer<Stage> test) {
        Stage stage = new Stage(helper);
        try {
            stage.set(Config.SERVER.general.opsList, List.of());
            test.accept(stage);
        } catch (RuntimeException | AssertionError e) {
            LOGGER.error("the test stopped", e);
            stage.failures.add("stopped by " + e);
        } finally {
            stage.cleanUp();
            stage.reset();
        }
        LOGGER.info("CLAIMTEST {}: {} checks, {} failed", helper.testInfo.getTestName(), stage.checks,
                stage.failures.size());
        stage.failures.forEach(failure -> LOGGER.info("CLAIMTEST   FAILED {}", failure));
        if (stage.failures.isEmpty()) {
            helper.succeed();
        } else {
            helper.fail(String.join("; ", stage.failures));
        }
    }

    /** Newest first, so that what was changed twice ends up as it was before the first time. */
    private void cleanUp() {
        for (int i = cleanups.size() - 1; i >= 0; i--) {
            cleanups.get(i).run();
        }
    }

    /** Starts over without any claims. */
    void reset() {
        Claims.service().clear(null);
        chat.clear();
        for (Actress player : List.of(alice, bob, carol)) {
            player.getInventory().clearContent();
            player.received.clear();
        }
    }

    // ------------------------------------------------------------------ checking

    void check(String what, boolean isTrue) {
        checks++;
        if (!isTrue) {
            failures.add(what + " (chat: " + chat + ")");
        }
    }

    void checkEquals(String what, Object expected, Object actual) {
        check(what + ": expected " + expected + " but was " + actual, expected.equals(actual));
    }

    /** Whether anything like this was said since the chat was last cleared. */
    boolean heard(String text) {
        return chat.toString().contains(text);
    }

    /** Changes a setting for this test only. */
    <T> void set(ModConfigSpec.ConfigValue<T> setting, T value) {
        T before = setting.get();
        cleanups.add(() -> setting.set(before));
        setting.set(value);
    }

    void onCleanup(Runnable cleanup) {
        cleanups.add(cleanup);
    }

    /** Puts a player on the server's list, so that commands can name them and changes are sent to them. */
    void joinServer(Actress player) {
        PlayerList list = level.getServer().getPlayerList();
        List<ServerPlayer> players = ObfuscationReflectionHelper.getPrivateValue(PlayerList.class, list, "players");
        Map<UUID, ServerPlayer> byId = ObfuscationReflectionHelper.getPrivateValue(PlayerList.class, list,
                "playersByUUID");
        players.add(player);
        byId.put(player.getUUID(), player);
        cleanups.add(() -> {
            players.remove(player);
            byId.remove(player.getUUID());
        });
    }

    // ------------------------------------------------------------------ land

    static Parcel land(String name, int x, int y, int z, int width, int height, int length) {
        return new Parcel(UUID.randomUUID(), name, OVERWORLD, new RectFootprint(x, z, width, length),
                y, y + height - 1, DeedBudget.fixed(width, height, length));
    }

    /** Claims with the same rules as a player would, but without a limit on how much. */
    Estate claim(Actress player, Tool tool, UUID nationId, String name, Parcel land) {
        Outcome outcome = Claims.service().claim(new ClaimRequest(player.getUUID(), tool, nationId, true, land));
        if (!outcome.isOk()) {
            throw new AssertionError("cannot claim " + name + ": " + outcome);
        }
        return done(Claims.service().rename(Actor.player(outcome.estate().ownerId()), outcome.estate().id(), name));
    }

    Estate personal(Actress player, String name, int x, int y, int z, int width, int height, int length) {
        return claim(player, Tool.PERSONAL_DEED, null, name, land("p1", x, y, z, width, height, length));
    }

    /** A nation of 100 x 100, from the bottom of the world to the top. */
    Estate nation(Actress player, String name, int x, int z) {
        return claim(player, Tool.NATION_DEED, null, name,
                land("n1", x, level.getMinBuildHeight(), z, 100, level.getHeight(), 100));
    }

    Estate zone(Actress player, String name, int x, int y, int z, int width, int height, int length) {
        return claim(player, Tool.ZONE_MARKER, null, name, land("z1", x, y, z, width, height, length));
    }

    Estate citizen(Actress player, Estate nation, String name, int x, int y, int z, int width, int height,
                   int length) {
        return claim(player, Tool.CITIZEN_DEED, nation.id(), name, land("c1", x, y, z, width, height, length));
    }

    Estate more(Estate estate, String name, int x, int y, int z, int width, int height, int length) {
        return done(Claims.service().addParcel(new Actor(estate.ownerId(), true), estate.id(),
                land(name, x, y, z, width, height, length)));
    }

    void access(Estate estate, UnaryOperator<AccessPolicy> change) {
        done(Claims.service().editAccess(Actor.player(estate.ownerId()), estate.id(), change));
    }

    static Estate done(Outcome outcome) {
        if (!outcome.isOk()) {
            throw new AssertionError("refused: " + outcome);
        }
        return outcome.estate();
    }

    static Estate now(Estate estate) {
        return Claims.store().get(estate.id()).orElseThrow();
    }

    static boolean exists(Estate estate) {
        return Claims.store().get(estate.id()).isPresent();
    }

    static int parcels() {
        return Claims.store().all().stream().mapToInt(estate -> estate.parcels().size()).sum();
    }

    /** What lies at a block and whose it is, such as "CITIZEN carol", or "none". */
    static String at(int x, int y, int z) {
        return Claims.store().find(OVERWORLD, x, y, z).map(Holding::estate)
                .map(estate -> estate.type() + " " + Claims.playerName(estate.ownerId())).orElse("none");
    }

    // ------------------------------------------------------------------ doing things

    void run(Actress player, String command) {
        chat.clear();
        CommandSourceStack source = player.createCommandSourceStack().withPermission(4).withSource(new CommandSource() {
            @Override
            public void sendSystemMessage(Component message) {
                chat.add(message.getString());
            }

            @Override
            public boolean acceptsSuccess() {
                return true;
            }

            @Override
            public boolean acceptsFailure() {
                return true;
            }

            @Override
            public boolean shouldInformAdmins() {
                return false;
            }
        });
        level.getServer().getCommands().performPrefixedCommand(source, command);
    }

    void put(BlockPos pos, Block block) {
        put(pos, block.defaultBlockState());
    }

    /** Without telling the neighbours, so that nothing else happens. */
    void put(BlockPos pos, BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    boolean is(BlockPos pos, Block block) {
        return level.getBlockState(pos).is(block);
    }

    void fill(BlockPos from, BlockPos to, Block block) {
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            put(pos, block);
        }
    }

    boolean canBreak(Actress player, int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        put(pos, Blocks.STONE);
        player.setPos(x + 0.5, y + 2, z + 0.5);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.gameMode.destroyBlock(pos);
        boolean isGone = level.getBlockState(pos).isAir();
        put(pos, Blocks.AIR);
        return isGone;
    }

    /** Right-clicks a block, standing next to it. */
    InteractionResult click(Actress player, ItemStack held, BlockPos pos, Direction face) {
        player.setPos(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 2.5);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        return player.gameMode.useItemOn(player, level, held, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos).relative(face, 0.5), face, pos, false));
    }

    /** Stands somewhere, looks somewhere, and right-clicks. Returns what is left in the hand. */
    ItemStack use(Actress player, Vec3 feet, Vec3 target, InteractionHand hand, ItemStack held) {
        player.getInventory().clearContent();
        player.stopUsingItem();
        player.setPos(feet);
        player.setItemInHand(hand, held);
        Vec3 look = target.subtract(player.getEyePosition());
        player.setYRot((float) Math.toDegrees(Math.atan2(look.z, look.x)) - 90);
        player.setXRot((float) -Math.toDegrees(Math.atan2(look.y, Math.hypot(look.x, look.z))));
        player.gameMode.useItem(player, level, player.getItemInHand(hand), hand);
        return player.getItemInHand(hand);
    }

    // ------------------------------------------------------------------ deeds

    static Box size(int width, int height, int length) {
        return new Box(Coords.of(0, 0, 0), Coords.of(width - 1, height - 1, length - 1));
    }

    /** Uses a deed on the ground, and then on its stone. Returns what lies there afterwards. */
    String useDeed(Actress player, ItemStack deed, int x, int y, int z) {
        return useDeed(player, deed, x, y, z, () -> { });
    }

    String useDeed(Actress player, ItemStack deed, int x, int y, int z, Runnable betweenClicks) {
        BlockPos ground = new BlockPos(x, y - 1, z);
        chat.clear();
        placeStone(player, deed, ground);
        if (!level.getBlockState(ground.above()).isAir()) {
            betweenClicks.run();
            click(player, deed, ground.above(), Direction.UP);
        }
        put(ground.above(), Blocks.AIR);
        put(ground, Blocks.AIR);
        return at(x, y, z);
    }

    /** The first use of a deed. */
    void placeStone(Actress player, ItemStack deed, BlockPos ground) {
        put(ground, Blocks.STONE);
        put(ground.above(), Blocks.AIR);
        click(player, deed, ground, Direction.UP);
    }

    /** The deeds that a player holds, such as "citizen_deed 10x11x12 Gar", in alphabetical order. */
    static List<String> deeds(Actress player) {
        return player.getInventory().items.stream().filter(stack -> stack.getItem() instanceof Deed).map(stack -> {
            ICoords size = ModUtil.getSize(((Deed) stack.getItem()).getSize(stack));
            CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
            String nation = tag.getString(Deed.NATION_ESTATE_NAME);
            return stack.getItemHolder().unwrapKey().orElseThrow().location().getPath() + " " + size.getX() + "x"
                    + size.getY() + "x" + size.getZ() + (nation.isEmpty() ? "" : " " + nation);
        }).sorted().toList();
    }

    // ------------------------------------------------------------------ entities

    /**
     * How many entities of a type would have come into the world. They are kept out of it. Looking for them
     * afterwards would not do: the game only finds entities in chunks that tick already.
     */
    static int entitiesFrom(Class<? extends Entity> type, Runnable action) {
        AtomicInteger count = new AtomicInteger();
        Consumer<EntityJoinLevelEvent> listener = event -> {
            if (type.isInstance(event.getEntity())) {
                count.incrementAndGet();
                event.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, listener);
        try {
            action.run();
        } finally {
            NeoForge.EVENT_BUS.unregister(listener);
        }
        return count.get();
    }
}
