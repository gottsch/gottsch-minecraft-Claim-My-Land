/*
 * This file is part of  Protect It.
 * Copyright (c) 2022 Mark Gottschling (gottsch)
 *
 * Protect It is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Protect It is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with Protect It.  If not, see <http://www.gnu.org/licenses/lgpl>.
 */
package mod.gottsch.neo.claimmyland.core.config;

import mod.gottsch.neo.claimmyland.ClaimMyLand;
import mod.gottsch.neo.claimmyland.core.claim.AccessGroup;
import mod.gottsch.neo.claimmyland.core.claim.AccessPolicy;
import mod.gottsch.neo.claimmyland.core.claim.EstateType;
import mod.gottsch.neo.claimmyland.core.claim.Visitors;
import mod.gottsch.neo.claimmyland.core.util.StructurePolicyFactory;
import mod.gottsch.neo.gottschcore.config.AbstractConfig;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * 
 * @author Mark Gottschling on Sep 14, 2024
 *
 */
@EventBusSubscriber(modid = ClaimMyLand.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public class Config extends AbstractConfig {
	public static final String GENERAL_CATEGORY = "general";
	public static final String PROTECTION_CATEGORY = "protection";
	public static final String UNDERLINE_DIV = "------------------------------";
	/** The names and descriptions in the settings screen are under this, followed by the name of the setting. */
	private static final String TEXT = ClaimMyLand.MOD_ID + ".configuration.";

	public static final ModConfigSpec COMMON_SPEC;
	public static final CommonConfig COMMON;

	public static final ModConfigSpec CLIENT_SPEC;
	public static final ClientConfig CLIENT;

	public static final ModConfigSpec SERVER_SPEC;
	public static final ServerConfig SERVER;

	// setup as a singleton
	public static Config instance = new Config();
	
	static {
		final Pair<CommonConfig, ModConfigSpec> commonSpecPair = new ModConfigSpec.Builder()
				.configure(CommonConfig::new);
		COMMON_SPEC = commonSpecPair.getRight();
		COMMON = commonSpecPair.getLeft();

		final Pair<ClientConfig, ModConfigSpec> clientSpecPair = new ModConfigSpec.Builder()
				.configure(ClientConfig::new);
		CLIENT_SPEC = clientSpecPair.getRight();
		CLIENT = clientSpecPair.getLeft();

		final Pair<ServerConfig, ModConfigSpec> serverSpecPair = new ModConfigSpec.Builder()
				.configure(ServerConfig::new);
		SERVER_SPEC = serverSpecPair.getRight();
		SERVER = serverSpecPair.getLeft();
	}

	@SubscribeEvent
	public static void onConfigReload(ModConfigEvent.Reloading event) {
		if (event.getConfig().getSpec() == SERVER_SPEC) {
			StructurePolicyFactory.invalidate();
			ClaimMyLand.reinitBackup();
		}
	}

	// ------------------------------------------------------------------ what may be in the lists

	private static boolean isId(Object value) {
		return value instanceof String text && !text.isBlank() && ResourceLocation.tryParse(text) != null;
	}

	/** The ID of a structure, or a tag, which starts with #. */
	private static boolean isStructure(Object value) {
		return value instanceof String text && isId(text.startsWith("#") ? text.substring(1) : text);
	}

	private static boolean isUuid(Object value) {
		try {
			return value instanceof String text && UUID.fromString(text).toString().equals(text);
		} catch (IllegalArgumentException e) {
			return false;
		}
	}

	/*
	 *
	 */
	public static class CommonConfig {
		public Logging logging;
		public CommonConfig(ModConfigSpec.Builder builder) {
			logging = new Logging(builder);
		}
	}

	public static class ClientConfig {
		public Gui gui;
		public Rendering rendering;

		public ClientConfig(ModConfigSpec.Builder builder) {

			gui = new Gui(builder);
			rendering = new Rendering(builder);
		}
	}

	public static class ServerConfig {
		public General general;
		public Borders borders;
		public Protection protection;
		public VisitorAccess visitorAccess;
		public Backup backup;
		public StructureProtection structureProtection;
		public Dimensions dimensions;
		public CelebrationConfig celebration;

        public ServerConfig(ModConfigSpec.Builder builder) {
			general = new General(builder);
			borders = new Borders(builder);
			protection = new Protection(builder);
			visitorAccess = new VisitorAccess(builder);
			backup = new Backup(builder);
			structureProtection = new StructureProtection(builder);
			dimensions = new Dimensions(builder);
			celebration = new CelebrationConfig(builder);
		}
	}

	@Override
	public String getLogsFolder() {
		return COMMON.logging.folder.get();
	}

	@Override
	public String getLogSize() {
		return COMMON.logging.size.get();
	}

	@Override
	public String getLoggingLevel() {
		return COMMON.logging.level.get();
	}

	/*
	 * 
	 */
	public static class Gui {
		public ModConfigSpec.BooleanValue enableParcelEntryTitle;
		public ModConfigSpec.IntValue parcelEntryCooldownSeconds;
		public ModConfigSpec.IntValue parcelEntryFadeInTicks;
		public ModConfigSpec.IntValue parcelEntryStayTicks;
		public ModConfigSpec.IntValue parcelEntryFadeOutTicks;
		public ModConfigSpec.BooleanValue showParcelHud;

		public Gui(final ModConfigSpec.Builder builder) {
			builder.comment(CATEGORY_DIV, " Client GUI properties for Claim My Land mod.", CATEGORY_DIV).push("GUI");
			enableParcelEntryTitle = builder
					.comment("If true, a title overlay is shown when entering a Nation, Citizen,",
							"or Player parcel. The server config enableParcelEntryTitle must also",
							"be true for this to have any effect.",
							"Default: true.")
					.define("enableParcelEntryTitle", true);

			parcelEntryCooldownSeconds = builder
					.comment("Seconds before the parcel entry title re-fires for the same parcel.",
							"Default: 30.")
					.defineInRange("parcelEntryCooldownSeconds", 30, 5, 300);

			parcelEntryFadeInTicks = builder
					.comment("Fade-in duration in ticks for the parcel entry title.",
							"Default: 10.")
					.defineInRange("parcelEntryFadeInTicks", 10, 0, 40);

			parcelEntryStayTicks = builder
					.comment("How long the parcel entry title stays on screen, in ticks.",
							"Default: 60.")
					.defineInRange("parcelEntryStayTicks", 60, 10, 200);

			parcelEntryFadeOutTicks = builder
					.comment("Fade-out duration in ticks for the parcel entry title.",
							"Default: 20.")
					.defineInRange("parcelEntryFadeOutTicks", 20, 0, 40);

			showParcelHud = builder
					.comment("Show the in-world parcel HUD overlay when standing inside a claimed parcel.",
							"Disable to hide the HUD without affecting gameplay or server behavior.")
					.define("showParcelHud", true);

			builder.pop();
		}		
	}
	
	/**
	 * 
	 * @author Mark Gottschling on Nov 3, 2021
	 *
	 */
	public static class General {
		public ModConfigSpec.IntValue parcelsPerPlayer;
		public ModConfigSpec.IntValue opsPermissionLevel;
		public ModConfigSpec.IntValue parcelBufferRadius;
		public ModConfigSpec.IntValue nationParcelBufferRadius;
		public ModConfigSpec.BooleanValue allowMojangNameCalls;
		public ModConfigSpec.BooleanValue enableParcelEntryTitle;
		public ModConfigSpec.BooleanValue foundationStoneCentered;
		public ModConfigSpec.BooleanValue enableDeedLoot;
		public final ModConfigSpec.ConfigValue<List<? extends String>> opsList;
		public final ModConfigSpec.BooleanValue nationOutposts;
		public final ModConfigSpec.IntValue nationReserveRadius;
		public final ModConfigSpec.IntValue maxParcelSide;
		public final ModConfigSpec.IntValue maxParcelsPerEstate;
		public final ModConfigSpec.IntValue maxNationArea;
		public final ModConfigSpec.IntValue maxAreaPerPlayer;

		General(final ModConfigSpec.Builder builder) {
			builder.comment(CATEGORY_DIV, " General properties for Claim My Land mod.", CATEGORY_DIV).push(GENERAL_CATEGORY);

			parcelsPerPlayer = builder
					.comment(" The number of estates each player can own per world. An estate is one or more parcels under one name.",
							" Zones and citizens in a player's own nation do not count.")
					.defineInRange("parcelsPerPlayer", 5, 1, 100);
			opsPermissionLevel = builder
					.comment(" The permission level required to be Ops within Claim My Land.","This is not the op-permission-level that is set in the server.propeties.",
							" This allows players who are not server-level ops, to have Claim My Land Ops permissions. ie protections don't protect against Ops.",
							" Ex. server-level ops = 4, but Claim My Land ops = 3 - a player with permission 3 would be considered an Ops within Claim My Land.")
					.defineInRange("opsPermissionLevel", 4, 0, 4);

			parcelBufferRadius = builder
					.comment(" A buffer between parcels. Another parcel cannot be built within this area.",
							" This is a radius beyond (or in addition to) the parcel border.",
							" Ex. parcel size = 10x10x10, with a buffer radius = 3. The total size = 16x16x16",
							" that another parcel cannot build within.",
							" Note that the buffer is between parcel borders, not other buffers, meaning if 2 parcels",
							" both have a buffer = 3, there is a buffer of 3 between the parcels, not 6.")
							.defineInRange("parcelBufferRadius", 3, 1, 10);

			nationParcelBufferRadius = builder
					.comment(" Like 'parcelBufferRadius', but for Nation parcels.")
							.defineInRange("nationParcelBufferRadius", 10, 1, 50);

			allowMojangNameCalls = builder
					.comment(" Allows external HTTP calls to Mojang's web API (ex. https://api.mojang.com/users/profiles/minecraft/)",
							" This is used to find offline player's UUID by name, or visa versa.")
					.define("allowMojangNameCalls", true);

			enableParcelEntryTitle = builder
					.comment("If true, clients receive a title overlay when crossing into a",
							"Nation, Citizen, or Player parcel. Server master switch —",
							"disabling this prevents all clients from seeing titles regardless",
							"of their individual client settings.",
							"Default: true.")
					// the client has a setting with the same name
					.translation(TEXT + "general.enableParcelEntryTitle")
					.define("enableParcelEntryTitle", true);

			foundationStoneCentered = builder
					.comment("If true, the Foundation Stone is placed at the XZ centre of the parcel.",
							"If false, the stone is placed at the min corner (legacy behaviour).",
							"Default: true.")
					.define("foundationStoneCentered", true);

			opsList = builder
					.comment("List of player UUIDs with CML ops-level permission.",
							"These players can use /cml-ops commands without being server operators.",
							"Format: UUID strings e.g. [\"550e8400-e29b-41d4-a716-446655440000\"]",
							"Default: empty list.")
					.defineListAllowEmpty("opsList", Collections.emptyList(), () -> new UUID(0, 0).toString(), Config::isUuid);

			nationOutposts = builder
					.comment("If true, a nation may have land that does not touch the rest of the nation.",
							"Outposts that exist already are kept when this is turned off.",
							"Default: true.")
					.define("nationOutposts", true);

			nationReserveRadius = builder
					.comment("Extra blocks that nations of different owners must leave between them, so that both can grow.",
							"Only used if it is larger than nationParcelBufferRadius.",
							"Default: 0.")
					.defineInRange("nationReserveRadius", 0, 0, 512);

			maxParcelSide = builder
					.comment("The widest and longest that any one parcel may be, in blocks, whatever its deed allows.",
							"Default: 2048.")
					.defineInRange("maxParcelSide", 2048, 16, 16384);

			maxParcelsPerEstate = builder
					.comment("The number of parcels that may share one estate name.",
							"Default: 64.")
					.defineInRange("maxParcelsPerEstate", 64, 1, 1024);

			maxNationArea = builder
					.comment("The most land one nation may have, in blocks of ground (length x width) of all its parcels together.",
							"0 means there is no limit.",
							"Default: 0.")
					.defineInRange("maxNationArea", 0, 0, Integer.MAX_VALUE);

			maxAreaPerPlayer = builder
					.comment("The most land one player may claim, in blocks of ground (length x width) of all estates together.",
							"0 means there is no limit.",
							"Default: 0.")
					.defineInRange("maxAreaPerPlayer", 0, 0, Integer.MAX_VALUE);

			enableDeedLoot = builder
					.comment("If true, deeds can appear in loot tables (chests, mob drops, fishing, etc.).",
							"Disable to prevent deeds from appearing in loot if you prefer admin-only distribution.",
							"Default: true.")
					.define("enableDeedLoot", true);

			builder.pop();
		}
	}

	public static class Borders {
		public ModConfigSpec.IntValue foundationStoneLifeSpan;

		Borders(final ModConfigSpec.Builder builder) {
			builder.comment(CATEGORY_DIV, " General properties for Claim My Land mod.", CATEGORY_DIV).push(GENERAL_CATEGORY);

			foundationStoneLifeSpan = builder
					.comment(" The life span of a foundation stone in ticks.")
					.defineInRange("foundationStoneLifeSpan", 6000, 1200, Integer.MAX_VALUE);

			builder.pop();
		}
	}

	public static class Protection {
		public ModConfigSpec.BooleanValue enableBlockBreakEvent;
		public ModConfigSpec.BooleanValue enableEntityPlaceEvent;
		public ModConfigSpec.BooleanValue enableEntityMultiPlaceEvent;
		public ModConfigSpec.BooleanValue enableBlockToolInteractEvent;
		public ModConfigSpec.BooleanValue enableRightClickBlockEvent;
		public ModConfigSpec.BooleanValue enableRightClickItemEvent;
		public ModConfigSpec.BooleanValue enableLivingDestroyBlockEvent;
		public ModConfigSpec.BooleanValue enablePistionEvent;
		public ModConfigSpec.BooleanValue enableExplosionDetonateEvent;
		public ModConfigSpec.BooleanValue preventFireSpread;
		public ModConfigSpec.BooleanValue enableFarmlandTrampleEvent;
		public ModConfigSpec.BooleanValue enableChorusFruitTeleport;
		public ModConfigSpec.BooleanValue enableEnderpearlTeleport;

		Protection(final ModConfigSpec.Builder builder) {
			builder.comment(CATEGORY_DIV, 
					" Protection properties for Claim My Land mod.",
					" Note: these config settings are for enabling the protections of the parcel, not for enabling the actions.",
					" ex. Block break protection = true, enables the PROTECTION AGAINST breaking blocks in the property,",
					" it does NOT enable the player TO BREAK a block.",
					CATEGORY_DIV).push(PROTECTION_CATEGORY);
			
			enableBlockBreakEvent = builder
					.comment(" Enables block break protection. If enabled, blocks in property are protected from being broken by others.")
					.define("enableBlockBreakProtection", true);
			
			enableEntityPlaceEvent = builder
					.comment(" Enables block placement protection. If enabled, blocks are not allowed to be placed in the property by others.")
					.define("enableBlockPlacementProtection", true);
			
			enableEntityMultiPlaceEvent = builder
					.comment(" Enables multi-block placement protection. If enabled, multi-blocks are not allowed to be placed in the property by others.")
					.define("enableMultiBlockPlacementProtection", true);

			enableBlockToolInteractEvent = builder					
					.comment(" Enables block tool interaction protection. If enabled, blocks in the property will not change state when right-clicked with tool. Ex. axe will not strip a log.")
					.define("enableBlockToolInteractProtection", true);
			
			enableRightClickBlockEvent = builder					
					.comment(" Enables right click block protection. If enabled, blocks in the property will not perform any action if right-clicked. Ex. chests will not open for others.")
					.define("enableRightClickBlockProtection", true);

			enableRightClickItemEvent = builder
					.comment(" Enables right click item protection. If enabled, item use in the property will not perform any action if right-clicked.")
					.define("enableRightClickItemProtection", true);

			enableLivingDestroyBlockEvent = builder
					.comment(" Enables block break protection from living entities. If enabled, blocks in the property  are protected from being broken for living entities (mobs).")
					.define("enableLivingDestroyBlockProtection", true);
			
			enablePistionEvent = builder
					.comment(" Enables piston movement protection. If enabled, pistons outside the property will not fire if their movement would move protected blocks.")
					.define("enablePistonMovementProtection", true);
			
			enableExplosionDetonateEvent = builder
					.comment(" Enables explosion protection. If enabled, explosions will not destory protected blocks.")
					.define("enableExplosionProtection", true);

			preventFireSpread = builder
					.comment(" Prevents fire from spreading within claimed parcels.",
							" Can be overridden per-estate.",
							" Default: true.")
					.define("preventFireSpread", true);

			enableFarmlandTrampleEvent = builder
					.comment("If true, prevents players and entities from trampling farmland inside protected parcels.",
							"Default: true.")
					.define("enableFarmlandTrampleEvent", true);

			enableChorusFruitTeleport = builder
					.comment("If true, prevents players from teleporting into protected parcels via chorus fruit.",
							"Default: true.")
					.define("enableChorusFruitTeleport", true);

			enableEnderpearlTeleport = builder
					.comment("If true, prevents players from teleporting into protected parcels via enderpearl.",
							"Nation-level parcels are never protected from teleport — Nations are",
							"public-transit by default. Embedded parcels (Zone, Citizen, Player) still",
							"honor this setting and block non-owners / non-whitelisted players.",
							"Default: false.")
					.define("enableEnderpearlTeleport", false);

			builder.pop();
		}
	}

	/**
	 * What visitors may do on newly claimed land, until its owner changes it. There is a section for each type of
	 * estate, with a setting for each group.
	 *
	 * @author Mark Gottschling on 12/23/2026
	 */
	public static class VisitorAccess {
		public final Map<EstateType, Map<AccessGroup, ModConfigSpec.EnumValue<Visitors>>> starting =
				new EnumMap<>(EstateType.class);

		VisitorAccess(final ModConfigSpec.Builder builder) {
			builder.comment(CATEGORY_DIV,
					" What visitors may use on newly claimed land. Owners can change it for each estate.",
					" Existing estates are not affected.",
					" Blocks:    doors, buttons, storage, crafting, seats, other",
					" Items:     vehicles (boats and minecarts)",
					" Creatures: animals, villagers, monsters (whether they may spawn)",
					" Citizens are those who own a citizen parcel in the nation. Only nations and zones have them.",
					CATEGORY_DIV).push("visitorAccess");
			for (EstateType type : EstateType.values()) {
				builder.push(type.name().toLowerCase(Locale.ROOT));
				Map<AccessGroup, ModConfigSpec.EnumValue<Visitors>> groups = new EnumMap<>(AccessGroup.class);
				for (AccessGroup group : AccessGroup.values()) {
					List<Visitors> choices = Arrays.stream(Visitors.values())
							.filter(visitors -> AccessPolicy.NONE.withGroup(group, visitors).isFitFor(type)).toList();
					groups.put(group, builder.defineEnum(group.name().toLowerCase(Locale.ROOT),
							AccessPolicy.startingFor(type).group(group), choices));
				}
				starting.put(type, groups);
				builder.pop();
			}
			builder.pop();
		}

		public AccessPolicy startingFor(EstateType type) {
			AccessPolicy policy = AccessPolicy.NONE;
			for (Map.Entry<AccessGroup, ModConfigSpec.EnumValue<Visitors>> setting : starting.get(type).entrySet()) {
				policy = policy.withGroup(setting.getKey(), setting.getValue().get());
			}
			return policy;
		}
	}

	public static class Backup {
		public final ModConfigSpec.BooleanValue enabled;
		public final ModConfigSpec.IntValue intervalMinutes;
		public final ModConfigSpec.IntValue maxFiles;

		Backup(final ModConfigSpec.Builder builder) {
			builder.comment(CATEGORY_DIV,
					" Backup properties for Claim My Land mod.",
					CATEGORY_DIV).push("backup");

			enabled = builder
					.comment(" Enable the rolling JSON backup system.",
							" Backups are written to data/claimmyland/ in the folder of the world.")
					.translation(TEXT + "backup.enabled")
					.define("enabled", true);

			intervalMinutes = builder
					.comment(" How often (in minutes) a backup is written.",
							" Minimum: 1. Default: 5.")
					.defineInRange("intervalMinutes", 5, 1, 1440);

			maxFiles = builder
					.comment(" Maximum number of backup files to keep.",
							" Oldest files are deleted automatically.",
							" Minimum: 1. Default: 20.")
					.defineInRange("maxFiles", 20, 1, 500);

			builder.pop();
		}
	}

	public static class StructureProtection {
		public final ModConfigSpec.BooleanValue enabled;
		public final ModConfigSpec.ConfigValue<List<? extends String>> denyStructures;
		public final ModConfigSpec.ConfigValue<List<? extends String>> warnStructures;

		StructureProtection(final ModConfigSpec.Builder builder) {
			builder.comment(CATEGORY_DIV,
					" Structure protection properties for Claim My Land mod.",
					CATEGORY_DIV).push("structureProtection");

			enabled = builder
					.comment(" When true, players cannot claim land that overlaps certain structures.",
							" See denyStructures and warnStructures to customise which ones.")
					.translation(TEXT + "structureProtection.enabled")
					.define("enabled", true);

			denyStructures = builder
					.comment(" Structures that cannot be claimed over. Claim is hard-rejected.",
							" Use Minecraft resource location format.",
							" Prefix with # for a structure tag.",
							" Default: Stronghold, Nether Fortress, Bastion Remnant, End City.",
							" Example: [\"#minecraft:eye_of_ender_located\", \"minecraft:fortress\"]")
					.defineListAllowEmpty("denyStructures",
							List.of(
									"#minecraft:eye_of_ender_located",
									"minecraft:fortress",
									"minecraft:bastion_remnant",
									"minecraft:end_city"
							),
							() -> "minecraft:village_plains", Config::isStructure);

			warnStructures = builder
					.comment(" Structures that trigger a warning but still allow the claim.",
							" Default: Village, Woodland Mansion, Ocean Monument.",
							" Example: [\"#minecraft:village\", \"minecraft:mansion\"]")
					.defineListAllowEmpty("warnStructures",
							List.of(
									"#minecraft:village",
									"#minecraft:on_woodland_explorer_maps",
									"#minecraft:on_ocean_explorer_maps"
							),
							() -> "minecraft:village_plains", Config::isStructure);

			builder.pop();
		}
	}

	public static class Dimensions {
		public final ModConfigSpec.ConfigValue<List<? extends String>> excludedDimensions;

		Dimensions(final ModConfigSpec.Builder builder) {
			builder.comment(CATEGORY_DIV,
					" Dimension properties for Claim My Land mod.",
					CATEGORY_DIV).push("dimensions");

			excludedDimensions = builder
					.comment(" Dimensions where land claiming is completely disabled.",
							" Use Minecraft resource location format.",
							" Default is empty — all dimensions are claimable.",
							" Example: [\"minecraft:the_nether\", \"minecraft:the_end\"]")
					.defineListAllowEmpty("excludedDimensions",
							List.of(),
							() -> "minecraft:the_nether", Config::isId);

			builder.pop();
		}
	}

	public static class CelebrationConfig {
		public final ModConfigSpec.BooleanValue fireworksEnabled;

		CelebrationConfig(ModConfigSpec.Builder builder) {
			builder.push("celebration");
			fireworksEnabled = builder
					.comment("If true, fireworks are launched at the parcel centre on claim commit.",
							"Default: true.")
					.define("fireworksEnabled", true);
			builder.pop();
		}
	}

	public static class Rendering {
		public ModConfigSpec.IntValue borderRenderRadius;
		public final ModConfigSpec.BooleanValue showDashedLines;
		public final ModConfigSpec.BooleanValue showMapLabels;

		Rendering(final ModConfigSpec.Builder builder) {
			builder.comment(CATEGORY_DIV,
					" Rendering properties for Claim My Land mod.",
					CATEGORY_DIV).push("rendering");

			borderRenderRadius = builder
					.comment(" Maximum radius (in blocks) within which parcel borders are rendered.",
							" Parcels whose buffer boundary is entirely outside this radius are skipped.",
							" Default: 256.")
					.defineInRange("borderRenderRadius", 256, 64, 2048);

			showDashedLines = builder
					.comment(" Whether borders have dashed lines where blocks are in the way: down the corners, and around",
							" the bottom. They show how deep the land goes, also that which you are about to claim.",
							" If false, only the lines that you can see are drawn.",
							" Default: true.")
					.define("showDashedLines", true);

			showMapLabels = builder
					.comment(" Whether JourneyMap shows the names of estates on the map. The colours stay either way,",
							" and the full map still shows the name of what is under the mouse.",
							" Default: true.")
					.define("showMapLabels", true);

			builder.pop();
		}
	}
}
