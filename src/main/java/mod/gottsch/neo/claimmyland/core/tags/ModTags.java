package mod.gottsch.neo.claimmyland.core.tags;

import mod.gottsch.neo.claimmyland.ClaimMyLand;
import mod.gottsch.neo.claimmyland.core.claim.AccessGroup;
import mod.gottsch.neo.claimmyland.core.claim.AccessKind;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * 
 * @author Mark Gottschling Feb 23, 2025
 *
 */
public class ModTags {

	/** The folder of the tags for what visitors may use, such as claimmyland:access/doors. */
	private static final String ACCESS = "access/";

	private static <T> Map<AccessGroup, TagKey<T>> accessTags(AccessKind kind, Function<String, TagKey<T>> create) {
		Map<AccessGroup, TagKey<T>> tags = new EnumMap<>(AccessGroup.class);
		Arrays.stream(AccessGroup.values()).filter(group -> group.kind() == kind)
				.forEach(group -> tags.put(group, create.apply(ACCESS + group.name().toLowerCase(Locale.ROOT))));
		return tags;
	}

	public static class Items {
		public static final TagKey<Item> COMMON_NATION_WHITELIST = mod(ClaimMyLand.MOD_ID, "common_nation_item_whitelist");
		public static final TagKey<Item> MAGEFLAME_SCROLLS_WHITELIST = mod(ClaimMyLand.MOD_ID, "mageflame_scrolls_whitelist");
		public static final TagKey<Item> TREASURE2_KEYS_WHITELIST = mod(ClaimMyLand.MOD_ID, "treasure2_keys_whitelist");

		/** Items that visitors may always use, since they do nothing to the land. */
		public static final TagKey<Item> ACCESS_ALWAYS = mod(ClaimMyLand.MOD_ID, ACCESS + "always");

		private static final Map<AccessGroup, TagKey<Item>> ACCESS_GROUPS =
				accessTags(AccessKind.ITEM, path -> mod(ClaimMyLand.MOD_ID, path));

		/** The tag that puts an item in a group that owners switch on and off. */
		public static TagKey<Item> access(AccessGroup group) {
			return ACCESS_GROUPS.get(group);
		}

		public static TagKey<Item> mod(String domain, String path) {
			return ItemTags.create(ResourceLocation.fromNamespaceAndPath(domain, path));
		}
	}

	/*
	 *
	 */
	public static class Blocks {
		public static final TagKey<Block> COMMON_NATION_WHITELIST = mod(ClaimMyLand.MOD_ID, "common_nation_block_whitelist");
		public static final TagKey<Block> CHEST_BARREL_WHITELIST = mod(ClaimMyLand.MOD_ID, "chest_barrel_whitelist");
		public static final TagKey<Block> CRAFTING_WHITELIST = mod(ClaimMyLand.MOD_ID, "crafting_whitelist");
		public static final TagKey<Block> DOOR_GATE_WHITELIST = mod(ClaimMyLand.MOD_ID, "door_gate_whitelist");

		// integration tags
		public static final TagKey<Block> TREASURE2_CHEST_WHITELIST = mod(ClaimMyLand.MOD_ID, "treasure2_chest_whitelist");
		public static final TagKey<Block> LEGACY_VAULT_WHITELIST = mod(ClaimMyLand.MOD_ID, "legacy_vault_whitelist");
		public static final TagKey<Block> MACAWS_FURNITURE_WHITELIST = mod(ClaimMyLand.MOD_ID, "macaws_furniture_whitelist");

		private static final Map<AccessGroup, TagKey<Block>> ACCESS_GROUPS =
				accessTags(AccessKind.BLOCK, path -> mod(ClaimMyLand.MOD_ID, path));

		/** The tag that puts a block in a group that owners switch on and off. */
		public static TagKey<Block> access(AccessGroup group) {
			return ACCESS_GROUPS.get(group);
		}

		public static TagKey<Block> mod(String domain, String path) {
			return BlockTags.create(ResourceLocation.fromNamespaceAndPath(domain, path));
		}
	}

	public static class Entities {
		public static final TagKey<EntityType<?>> FARM_ENTITIES = mod(ClaimMyLand.MOD_ID, "farm_entities");
		public static final TagKey<EntityType<?>> NEUTRAL_ENTITIES = mod(ClaimMyLand.MOD_ID, "neutral_entities");
		public static final TagKey<EntityType<?>> ENTITY_SPAWN_WHITELIST = mod(ClaimMyLand.MOD_ID, "entity_spawn_whitelist");

		private static final Map<AccessGroup, TagKey<EntityType<?>>> ACCESS_GROUPS =
				accessTags(AccessKind.CREATURE, path -> mod(ClaimMyLand.MOD_ID, path));

		/** The tag that puts a creature in a group that owners switch on and off. */
		public static TagKey<EntityType<?>> access(AccessGroup group) {
			return ACCESS_GROUPS.get(group);
		}

		public static TagKey<EntityType<?>> mod(String domain, String path) {
			return TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(domain, path));
		}
	}
}
