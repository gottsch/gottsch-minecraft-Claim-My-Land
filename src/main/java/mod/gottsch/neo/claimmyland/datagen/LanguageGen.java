/*
 * This file is part of  Claim My Land.
 * Copyright (c) 2024 Mark Gottschling (gottsch)
 *
 * All rights reserved.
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
 */
package mod.gottsch.neo.claimmyland.datagen;

import mod.gottsch.neo.claimmyland.ClaimMyLand;
import mod.gottsch.neo.claimmyland.core.block.ModBlocks;
import mod.gottsch.neo.claimmyland.core.item.ModItems;
import mod.gottsch.neo.claimmyland.core.util.LangUtil;
import net.minecraft.data.PackOutput;
import net.neoforged.neoforge.common.data.LanguageProvider;

/**
 * 
 * @author Mark Gottschling on Sep 18, 2024
 *
 */
public class LanguageGen extends LanguageProvider {

    public LanguageGen(PackOutput gen, String locale) {
        super(gen, ClaimMyLand.MOD_ID, locale);
    }
    
    @Override
    protected void addTranslations() {
        // deeds
        add(ModItems.PLAYER_DEED.get(), "Player Deed");
        add(ModItems.NATION_DEED.get(), "Nation Deed");
        add(ModItems.CITIZEN_DEED.get(), "Citizen Deed");

        add(ModItems.PLAYER_DEED_10.get(), "Player Deed 10x20x10");
        add(ModItems.PLAYER_DEED_16.get(), "Player Deed 16x32x16");
        add(ModItems.PLAYER_DEED_32.get(), "Player Deed 32x64x32");
        add(ModItems.NATION_DEED_100.get(), "Nation Deed 100x100");

        // blocks
        add(ModBlocks.PLAYER_FOUNDATION_STONE.get(), "Player Foundation Stone");
        add(ModBlocks.CITIZEN_FOUNDATION_STONE.get(), "Citizen Foundation Stone");
        add(ModBlocks.NATION_FOUNDATION_STONE.get(), "Nation Foundation Stone");

        add(ModBlocks.ZONE_PLACEMENT_BLOCK.get(), "Zone Corner");
        add(ModBlocks.CITIZEN_PLACEMENT_BLOCK.get(), "Citizen Corner");
        add(ModItems.MARKER.get(), "Marker");
        add(ModItems.MARKER.get().getDescriptionId() + ".zone", "Marker (Zone)");
        add(ModItems.MARKER.get().getDescriptionId() + ".citizen", "Marker (Citizen)");

        add(ModBlocks.BORDER_STONE.get(), "Border Stone");

        // Item display names
        add(ModItems.GOLD_NAME_TAG.get(), "Rename Estate");
        add(ModItems.IRON_NAME_TAG.get(), "Rename Parcel");

        /*
         * Util.chats
         */
        // exceptions / errors
        add(LangUtil.chat("unable_locate_player"), "Unable to locate the player -> %s");
        add(LangUtil.chat("unexpected_error"), "An unexpected error occurred.");

        // estates
        add(LangUtil.chat("estate.list"), "%s's Estates");
        add(LangUtil.chat("estate.list.relinquished"), "Relinquished Estates");
        add(LangUtil.chat("estate.list.empty"), "[Empty]");

        add(LangUtil.chat("estate.join.success"), "Estates have been joined.");
        add(LangUtil.chat("estate.join.failure"), "Unable to join estates.");
        add(LangUtil.chat("estate.join.not_like.failure"), "Cannot join estates that are of the different types, nor relinquished estates.");
        add(LangUtil.chat("estate.join.same_estate.failure"), "Cannot join estate to itself.");

        add(LangUtil.chat("estate.split.success"), "Estate has been split.");
        add(LangUtil.chat("estate.split.failure"), "Unable to split estate.");

        add(LangUtil.chat("estate.demolish.success"), "The estate has been demolished.");
        add(LangUtil.chat("estate.demolish.failure"), "Unable to demolish the estate.");
        add(LangUtil.chat("estate.demolish.zone_cannot_demolish"), "A Zone parcel (in the estate) cannot be demolished. Use 'remove' instead.");

        add(LangUtil.chat("estate.remove.success"), "The estate has been removed.");
        add(LangUtil.chat("estate.remove.failure"), "Unable to remove the estate.");
        add(LangUtil.chat("estate.remove.not_zone.failure"), "Only zone estates can be removed by players");
        
        add(LangUtil.chat("estate.rename.success"), "The estate has been renamed.");
        add(LangUtil.chat("estate.rename.failure"), "Unable to rename the estate.");
        add(LangUtil.chat("estate.rename.nation_parcel_exists.failure"), "Unable to rename. Duplicate parcel name within the nation.");

        add(LangUtil.chat("estate.relinquish.success"), "The estate has been relinquished.");
        add(LangUtil.chat("estate.relinquish.failure"), "Unable to relinquish the estate.");

        add(LangUtil.chat("estate.transfer.success"), "The estate has been transferred.");
        add(LangUtil.chat("estate.transfer.failure"), "Unable to transfer the estate.");

        add(LangUtil.chat("estate.whitelist.add.success"), "Friend was added to the whitelist.");
        add(LangUtil.chat("estate.whitelist.add.failure"), "Unable to add friend to the whitelist.");
        add(LangUtil.chat("estate.whitelist.add.same_name.failure"), "Cannot add owner as a friend.");
        add(LangUtil.chat("estate.whitelist.remove.success"), "Friend was removed from the whitelist.");
        add(LangUtil.chat("estate.whitelist.remove.failure"), "Unable to remove friend from the whitelist.");

        // blacklist command responses
        add(LangUtil.chat("estate.blacklist.add.success"), "Friend was added to the blacklist.");
        add(LangUtil.chat("estate.blacklist.add.failure"), "Unable to add friend to the blacklist.");
        add(LangUtil.chat("estate.blacklist.add.same_name.failure"), "Cannot add owner as a friend.");
        add(LangUtil.chat("estate.blacklist.remove.success"), "Friend was removed from the blacklist.");
        add(LangUtil.chat("estate.blacklist.remove.failure"), "Unable to remove friend from the blacklist.");
        add(LangUtil.chat("estate.blacklist.list"), "Blacklist for nation estate ");
        add(LangUtil.chat("estate.blacklist.unable_to_locate"), "A nation with that name does not exist.");

        add(LangUtil.chat("estate.block_tag.add.success"), "A block tag was added to the block tag whitelist.");
        add(LangUtil.chat("estate.block_tag.add.failure"), "Unable to add block tag to the block tag whitelist.");
        add(LangUtil.chat("estate.block_tag.remove.success"), "A block tag was removed from the block tag whitelist.");
        add(LangUtil.chat("estate.block_tag.remove.failure"), "Unable to remove block tag from the block tag whitelist.");

        add(LangUtil.chat("estate.block.add.success"), "A block was added to the block whitelist.");
        add(LangUtil.chat("estate.block.add.failure"), "Unable to add block to the block whitelist.");
        add(LangUtil.chat("estate.block.remove.success"), "A block was removed from the block whitelist.");
        add(LangUtil.chat("estate.block.remove.failure"), "Unable to remove block from the block whitelist.");

        add(LangUtil.chat("estate.item_tag.add.success"), "An item tag was added to the item tag whitelist.");
        add(LangUtil.chat("estate.item_tag.add.failure"), "Unable to add item tag to the item tag whitelist.");
        add(LangUtil.chat("estate.item_tag.remove.success"), "An item tag was removed from the item tag whitelist.");
        add(LangUtil.chat("estate.item_tag.remove.failure"), "Unable to remove item tag from the item tag whitelist.");

        add(LangUtil.chat("estate.item.add.success"), "A item was added to the item whitelist.");
        add(LangUtil.chat("estate.item.add.failure"), "Unable to add item to the item whitelist.");
        add(LangUtil.chat("estate.item.remove.success"), "A item was removed from the item whitelist.");
        add(LangUtil.chat("estate.item.remove.failure"), "Unable to remove item from the item whitelist.");

        add(LangUtil.chat("estate.block_tag.list"), "Block Tag Whitelist for estate ");
        add(LangUtil.chat("estate.block.list"), "Block Whitelist for estate ");
        add(LangUtil.chat("estate.item_tag.list"), "Item Tag Whitelist for estate ");
        add(LangUtil.chat("estate.item.list"), "Item Whitelist for estate ");

        add(LangUtil.chat("estate.nation.not_owner"), "You are not the owner of the nation.");

        add(LangUtil.chat("estate.prevent_fire_spread.success"), "The prevent fire spread setting was updated.");

        add(LangUtil.chat("estate.whitelist.auto.success"), "Auto-whitelist updated.");
        add(LangUtil.chat("estate.whitelist.auto.success.body"), "Auto-whitelist for estate '%s' is now %s.");
        add(LangUtil.chat("estate.whitelist.auto.no_change"), "No change.");
        add(LangUtil.chat("estate.whitelist.auto.no_change.body"), "Auto-whitelist for estate '%s' is already %s.");

        add(LangUtil.chat("estate.whitelist.clear.confirm"), "Clear Whitelist?");
        add(LangUtil.chat("estate.whitelist.clear.confirm.body"), "This will remove all %s entries from estate '%s'.");
        add(LangUtil.chat("estate.whitelist.clear.no_change"), "No change.");
        add(LangUtil.chat("estate.whitelist.clear.no_change.body"), "The whitelist for estate '%s' is already empty.");
        add(LangUtil.chat("estate.friends.clear.success"), "Friends whitelist cleared.");
        add(LangUtil.chat("estate.friends.clear.success.body"), "All friends removed from whitelist for estate '%s'.");
        add(LangUtil.chat("estate.block.clear.success"), "Block whitelist cleared.");
        add(LangUtil.chat("estate.block.clear.success.body"), "All blocks removed from whitelist for estate '%s'.");
        add(LangUtil.chat("estate.block_tag.clear.success"), "Block tag whitelist cleared.");
        add(LangUtil.chat("estate.block_tag.clear.success.body"), "All block tags removed from whitelist for estate '%s'.");
        add(LangUtil.chat("estate.item.clear.success"), "Item whitelist cleared.");
        add(LangUtil.chat("estate.item.clear.success.body"), "All items removed from whitelist for estate '%s'.");
        add(LangUtil.chat("estate.item_tag.clear.success"), "Item tag whitelist cleared.");
        add(LangUtil.chat("estate.item_tag.clear.success.body"), "All item tags removed from whitelist for estate '%s'.");
        add(LangUtil.chat("estate.entity.clear.success"), "Entity spawn whitelist cleared.");
        add(LangUtil.chat("estate.entity.clear.success.body"), "All entity types removed from whitelist for estate '%s'.");
        add(LangUtil.chat("estate.entity_tag.clear.success"), "Entity spawn tag whitelist cleared.");
        add(LangUtil.chat("estate.entity_tag.clear.success.body"), "All entity spawn tags removed from whitelist for estate '%s'.");

        // parcels
        add(LangUtil.chat("parcel.block_protected"),"Block is protected.");
        add(LangUtil.chat("parcel.place_block.block_claimed"), "You cannot place a block there. It is already claimed.");

        add(LangUtil.chat("parcel.list"), "%s's Parcels");
        add(LangUtil.chat("parcel.list.relinquished"), "Relinquished Parcels");
        add(LangUtil.chat("parcel.list.empty"), "[Empty]");

        add(LangUtil.chat("parcel.relinquish.success"), "The parcel has been relinquished.");
        add(LangUtil.chat("parcel.relinquish.failure"), "Unable to relinquish the parcel.");
        add(LangUtil.chat("parcel.relinquish.disallowed.failure"), "This parcel can not be relinquished:");
        add(LangUtil.chat("parcel.relinquish.disallowed.reasons"), "Not a citizen parcel.~Parcel already relinquished.");


        add(LangUtil.chat("parcel.add.success"), "The parcel has been added.");
        add(LangUtil.chat("parcel.add.failure"), "Unable to add the parcel.");
        add(LangUtil.chat("parcel.add.failure_too_small"), "Unable to add the parcel. The dimension(s) are too small (< 2).");
        add(LangUtil.chat("parcel.add.structure_warning"), "Claim registered — warning: parcel overlaps a shared vanilla structure.");
        add(LangUtil.chat("parcel.add.structure_denied"), "Claim denied — parcel overlaps a protected vanilla structure.");


        add(LangUtil.chat("parcel.demolish.success"), "The parcel has been demolished.");
        add(LangUtil.chat("parcel.demolish.failure"), "Unable to demolish the parcel.");
        add(LangUtil.chat("parcel.demolish.zone_cannot_demolish"), "A Zone parcel cannot be demolished. Use 'remove' instead.");

        add(LangUtil.chat("parcel.remove.success"), "The parcel has been removed.");
        add(LangUtil.chat("parcel.remove.failure"), "Unable to remove the parcel.");

        add(LangUtil.chat("parcel.clear.success"), "The estates/parcels have been removed.");

        add(LangUtil.chat("parcel.rename.success"), "The parcel has been renamed.");
        add(LangUtil.chat("parcel.rename.failure"), "Unable to rename the parcel.");
        add(LangUtil.chat("parcel.rename.sign.no_space"),   "No room to place sign — clear a block adjacent to the Border Stone.");
        add(LangUtil.chat("parcel.rename.sign.not_owner"),  "You do not own this parcel.");
        add(LangUtil.chat("parcel.rename.sign.success"),    "Parcel renamed to '%s'.");

        add(LangUtil.chat("parcel.transfer.success"), "The parcel has been transferred.");
        add(LangUtil.chat("parcel.transfer.failure"), "Unable to transfer the parcel.");

        add(LangUtil.chat("parcel.whitelist.add.success"), "Friend was added to the whitelist.");
        add(LangUtil.chat("parcel.whitelist.add.failure"), "Unable to add friend to the whitelist.");
        add(LangUtil.chat("parcel.whitelist.remove.success"), "Friend was removed from the whitelist.");
        add(LangUtil.chat("parcel.whitelist.remove.failure"), "Unable to remove friend from the whitelist.");
        add(LangUtil.chat("parcel.whitelist.list"), "Friends Whitelist for parcel ");

        add(LangUtil.chat("parcel.block_tag.add.success"), "A block tag was added to the block tag whitelist.");
        add(LangUtil.chat("parcel.block_tag.add.failure"), "Unable to add block tag to the block tag whitelist.");
        add(LangUtil.chat("parcel.block_tag.remove.success"), "A block tag was removed from the block tag whitelist.");
        add(LangUtil.chat("parcel.block_tag.remove.failure"), "Unable to remove block tag from the block tag whitelist.");

        add(LangUtil.chat("parcel.block.add.success"), "A block was added to the block whitelist.");
        add(LangUtil.chat("parcel.block.add.failure"), "Unable to add block to the block whitelist.");
        add(LangUtil.chat("parcel.block.remove.success"), "A block was removed from the block whitelist.");
        add(LangUtil.chat("parcel.block.remove.failure"), "Unable to remove block from the block whitelist.");

        add(LangUtil.chat("parcel.item_tag.add.success"), "An item tag was added to the item tag whitelist.");
        add(LangUtil.chat("parcel.item_tag.add.failure"), "Unable to add item tag to the item tag whitelist.");
        add(LangUtil.chat("parcel.item_tag.remove.success"), "An item tag was removed from the item tag whitelist.");
        add(LangUtil.chat("parcel.item_tag.remove.failure"), "Unable to remove item tag from the item tag whitelist.");

        add(LangUtil.chat("parcel.item.add.success"), "A item was added to the item whitelist.");
        add(LangUtil.chat("parcel.item.add.failure"), "Unable to add item to the item whitelist.");
        add(LangUtil.chat("parcel.item.remove.success"), "A item was removed from the item whitelist.");
        add(LangUtil.chat("parcel.item.remove.failure"), "Unable to remove item from the item whitelist.");

        add(LangUtil.chat("parcel.block_tag.list"), "Block Tag Whitelist for parcel ");
        add(LangUtil.chat("parcel.block.list"), "Block Whitelist for parcel ");
        add(LangUtil.chat("parcel.item_tag.list"), "Item Tag Whitelist for parcel ");
        add(LangUtil.chat("parcel.item.list"), "Item Whitelist for parcel ");

        add(LangUtil.chat("parcel.citizen.nationId_required"), "A nation name is required to add a citizen parcel.");
        add(LangUtil.chat("parcel.nation.nationName_already_exists"), "A nation with that name already exists.");
        add(LangUtil.chat("parcel.nation.unable_to_locate"), "A nation with that name does not exist.");
        add(LangUtil.chat("parcel.nation.not_owner"), "You are not the owner of the nation.");

        add(LangUtil.chat("parcel.unknown_type"), "Unknown parcel type.");

        // Iron Name Tag — parcel rename
        add(LangUtil.chat("parcel.rename.tag.not_named"),  "Name the tag in an anvil first.");
        add(LangUtil.chat("parcel.rename.tag.not_owner"),  "You do not own this parcel.");
        add(LangUtil.chat("parcel.rename.tag.success"),    "Parcel renamed to '%s'.");

        // Gold Name Tag — estate rename
        add(LangUtil.chat("estate.rename.tag.not_named"),  "Name the tag in an anvil first.");
        add(LangUtil.chat("estate.rename.tag.not_owner"),  "You do not own this estate.");
        add(LangUtil.chat("estate.rename.tag.success"),    "Estate renamed to '%s'.");

        // /cml-ops opslist — success
        add(LangUtil.chat("opslist.add.success"),         "Op Added");
        add(LangUtil.chat("opslist.add.success.body"),    "Added %s to the CML ops list.");
        add(LangUtil.chat("opslist.remove.success"),      "Op Removed");
        add(LangUtil.chat("opslist.remove.success.body"), "Removed %s from the CML ops list.");

        // /cml-ops opslist — failure
        add(LangUtil.chat("opslist.add.already_op"),      "Already an Op");
        add(LangUtil.chat("opslist.add.already_op.body"), "%s is already a CML op.");
        add(LangUtil.chat("opslist.remove.not_op"),       "Not an Op");
        add(LangUtil.chat("opslist.remove.not_op.body"),  "%s is not a CML op.");

        // deeds
        add(LangUtil.chat("deed.claim.success"), "Parcel claimed!");
        add(LangUtil.chat("deed.claim.success.detail"), "You claimed a parcel at [%s] of size [%s].");
        add(LangUtil.chat("deed.claim.insufficient_size"), "Unable to claim.");
        add(LangUtil.chat("deed.claim.insufficient_size.detail"), "The deed's size [%s] is insufficient to claim parcel of size [%s].");
        add(LangUtil.chat("deed.claim.structure_warning"), "Claim registered — warning: parcel overlaps a shared vanilla structure.");
        add(LangUtil.chat("deed.claim.structure_denied"), "Claim denied — parcel overlaps a protected vanilla structure.");

        add(LangUtil.chat("deed.claim.unable_to_claim"), "Unable to claim.");

        add(LangUtil.chat("deed.generate.failure"), "Unable to generate deed.");
        add(LangUtil.chat("deed.not_owner"), "You are not the owner of this deed.");
        add(LangUtil.chat("deed.too_small"), "One of the Deed's dimensions is too small.");
        add(LangUtil.chat("deed.outside_world_boundaries"), "The parcel would extend beyond the world boundaries.");
        add(LangUtil.chat("deed.invalid_type"), "Invalid deed type. The accepted values are: PLAYER, CITIZEN, or NATION.");
        add(LangUtil.chat("citizen_deed.invalid"), "Invalid deed.");
        add(LangUtil.chat("deed.nation"), "Nation: %s");

        add(LangUtil.chat("deed.cannot_place_here"), "You cannot place a deed here.");

        // foundation stones
        add(LangUtil.chat("foundation_stone.unable_to_location"), "Unable to locate foundation stone block entity.");
        add(LangUtil.chat("foundation_stone.incorrect_deed"), "Only the deed used to place the foundation stone can be used here.");

        // citizen placement

        // zone placement
        add(LangUtil.chat("zone_placement.not_owner"), "You are not the owner of this nation.");
        add(LangUtil.chat("zone_placement.not_same_nation"), "That block is not within the same nation parcel as the start block.");

        // teleport
        // Enderpearl teleport protection
        add(LangUtil.chat("teleport.enderpearl.blocked"), "Cannot teleport into this parcel.");

        // info
        add(LangUtil.chat("parcel.claimed_by"), "The block at %s is claimed by %s:");
        add(LangUtil.chat("parcel.name"), "Name: %s");
        add(LangUtil.chat("parcel.type"), "Type: %s");
        add(LangUtil.chat("parcel.coords"), "Pos: %s");
        add(LangUtil.chat("parcel.start"), "Start: %s");
        add(LangUtil.chat("parcel.end"), "End: %s");
        add(LangUtil.chat("parcel.size"), "Size: %s");
        add(LangUtil.chat("parcel.area"), "Area: %s m^2");
        add(LangUtil.chat("parcel.volume"), "Volume: %s m^3");
        add(LangUtil.chat("parcel.border"), "Border: %s");
        add(LangUtil.chat("parcel.claimed_by.not_claimed"), "The block at %s is not claimed.");
        add(LangUtil.chat("parcel.claimed_by.relinquished"), "None (relinquished)");

        add(LangUtil.chat("estate.player.whitelist"), "Player Whitelist: ");
        add(LangUtil.chat("estate.player.blacklist"), "Blacklisted Players: ");
        add(LangUtil.chat("estate.block.whitelist"), "Block Whitelist: ");
        add(LangUtil.chat("estate.block_tag.whitelist"), "Block Tag Whitelist: ");
        add(LangUtil.chat("estate.item.whitelist"), "Item Whitelist: ");
        add(LangUtil.chat("estate.item_tag.whitelist"), "Item Tag Whitelist: ");
        add(LangUtil.chat("estate.entity_spawn.whitelist"), "Entity Spawn Whitelist: ");
        add(LangUtil.chat("estate.entity_spawn_tag.whitelist"), "Entity Spawn Tag Whitelist: ");

        add(LangUtil.chat("estate.tenants"), "Tenant Estates:");


        add(LangUtil.chat("backup.success"),"Backup saved:");
        add(LangUtil.chat("backup.failure"), "Backup failed. Check server logs for details.");
        add(LangUtil.chat("backup.disabled"), "Backup system is disabled. Enable it in claimmyland-server.toml.");
        add(LangUtil.chat("backup.list"), "Available backups:");
        add(LangUtil.chat("backup.list.empty"), "No backup files found.");
        add(LangUtil.chat("backup.load.confirm"), "Load Backup?");
        add(LangUtil.chat("backup.load.confirm.body"), "This will replace ALL parcel data with '%s'. This cannot be undone.");
        add(LangUtil.chat("backup.load.not_found"), "Backup file not found.");
        add(LangUtil.chat("backup.load.failure"), "Failed to load backup. Check server logs for details.");
        add(LangUtil.chat("backup.load.success"), "Backup restored.");
        add(LangUtil.chat("backup.load.success.body"), "Loaded %s parcels from '%s'.");

        // why a claim or a change was refused, see Refusal
        add(LangUtil.chat("claim.refused.rules"), "The rules do not allow it.");
        add(LangUtil.chat("claim.refused.no_such_estate"), "There is no such estate.");
        add(LangUtil.chat("claim.refused.no_such_parcel"), "There is no such parcel.");
        add(LangUtil.chat("claim.refused.not_owner"), "You are not the owner.");
        add(LangUtil.chat("claim.refused.not_welcome"), "You are not permitted to claim land here.");
        add(LangUtil.chat("claim.refused.excluded_dimension"), "Land cannot be claimed in this dimension.");
        add(LangUtil.chat("claim.refused.structure"), "It overlaps a protected vanilla structure.");
        add(LangUtil.chat("claim.refused.too_many_estates"), "You have already reached your max. number of estates.");
        add(LangUtil.chat("claim.refused.too_much_land"), "You would own more land than this server allows.");
        add(LangUtil.chat("claim.refused.name_empty"), "The name cannot be empty.");
        add(LangUtil.chat("claim.refused.name_taken"), "That name is already in use.");
        add(LangUtil.chat("claim.refused.same_estate"), "It is the same estate.");
        add(LangUtil.chat("claim.refused.different_owners"), "The estates have different owners.");
        add(LangUtil.chat("claim.refused.different_types"), "The estates are of different types.");
        add(LangUtil.chat("claim.refused.different_nations"), "The estates are in different nations.");
        add(LangUtil.chat("claim.refused.different_dimensions"), "The estates are in different dimensions.");
        add(LangUtil.chat("claim.refused.relinquished"), "It has been relinquished.");
        add(LangUtil.chat("claim.refused.only_parcel"), "It is the only parcel of its estate.");
        add(LangUtil.chat("claim.refused.not_a_citizen"), "Only citizen estates and parcels can be relinquished.");
        add(LangUtil.chat("claim.refused.not_a_nation"), "It is not a nation.");

        // what is wrong with the land, see Reason. %s = the estates in the way
        add(LangUtil.chat("claim.problem.not_in_nation"), "It must be inside a Nation.");
        add(LangUtil.chat("claim.problem.nation_closed"), "This Nation is not accepting foreign claims.");
        add(LangUtil.chat("claim.problem.outside_zone"), "Citizen claims must be placed inside a Zone, not directly in a Nation.");
        add(LangUtil.chat("claim.problem.not_nation_owner"), "You are not the owner of this Nation.");
        add(LangUtil.chat("claim.problem.ops_only"), "Only ops can do that.");
        add(LangUtil.chat("claim.problem.cannot_reclaim"), "This deed cannot take over the parcel.");
        add(LangUtil.chat("claim.problem.deed_too_small"), "The deed is too small for the parcel.");
        add(LangUtil.chat("claim.problem.too_wide"), "It is wider than this server allows.");
        add(LangUtil.chat("claim.problem.over_budget"), "It is larger than the deed allows.");
        add(LangUtil.chat("claim.problem.outside_world"), "The parcel extends beyond the world boundaries.");
        add(LangUtil.chat("claim.problem.too_many_parcels"), "The estate would have too many parcels.");
        add(LangUtil.chat("claim.problem.too_much_area"), "The estate would be larger than this server allows.");
        add(LangUtil.chat("claim.problem.other_dimension"), "An estate cannot grow into another dimension.");
        add(LangUtil.chat("claim.problem.no_outposts"), "The land of a Nation must stay connected on this server.");
        add(LangUtil.chat("claim.problem.not_covered"), "Part of it lies outside %s.");
        add(LangUtil.chat("claim.problem.half_in_zone"), "It must lie wholly inside one Zone, or outside all of them.");
        add(LangUtil.chat("claim.problem.zone_split"), "A Zone cannot be spread over parts of a Nation that do not touch.");
        add(LangUtil.chat("claim.problem.overlaps"), "It overlaps %s.");
        add(LangUtil.chat("claim.problem.too_close"), "It is too close to %s.");
        add(LangUtil.chat("claim.problem.land_in_use"), "%s still needs this land. Remove it first.");

        // access lists
        add(LangUtil.chat("estate.whitelist.unknown_id"), "There is no %s.");
        add(LangUtil.chat("estate.whitelist.not_listed"), "%s is not on the list.");
        add(LangUtil.chat("estate.entity.add.success"), "An entity was added to the entity spawn whitelist.");
        add(LangUtil.chat("estate.entity.add.failure"), "Unable to add entity to the entity spawn whitelist.");
        add(LangUtil.chat("estate.entity.remove.success"), "An entity was removed from the entity spawn whitelist.");
        add(LangUtil.chat("estate.entity.remove.failure"), "Unable to remove entity from the entity spawn whitelist.");
        add(LangUtil.chat("estate.entity_tag.add.success"), "An entity tag was added to the entity spawn tag whitelist.");
        add(LangUtil.chat("estate.entity_tag.add.failure"), "Unable to add entity tag to the entity spawn tag whitelist.");
        add(LangUtil.chat("estate.entity_tag.remove.success"), "An entity tag was removed from the entity spawn tag whitelist.");
        add(LangUtil.chat("estate.entity_tag.remove.failure"), "Unable to remove entity tag from the entity spawn tag whitelist.");
        add(LangUtil.chat("estate.access_type.success"), "The access type was updated.");
        add(LangUtil.chat("estate.access_type.failure"), "Unable to update the access type.");
        add(LangUtil.chat("estate.access_type.unknown"), "The access type is either OPEN or CLOSED.");
        add(LangUtil.chat("estate.details.failure"), "Unable to show the estate.");
        add(LangUtil.chat("estate.unable_to_locate"), "Unable to find the estate.");
        add(LangUtil.chat("estate.not_found"), "Estate Not Found");
        add(LangUtil.chat("estate.not_found.detail"), "There is no estate named %s.");
        add(LangUtil.chat("deed.citizen.nation_not_found"), "A nation with that name does not exist.");
        add(LangUtil.chat("unable_locate_player.body"), "There is no player named %s.");
        add(LangUtil.chat("give.unknown_item"), "There is no such item.");

        // worlds of 2.x
        add(LangUtil.chat("import.none"), "This world was not imported from version 2.");
        add(LangUtil.chat("import.report"), "Import from version 2");
        add(LangUtil.chat("import.report.body"), "%s of %s parcels imported, as %s estates, from %s.");
        add(LangUtil.chat("import.report.more"), "...and %s more. See the server log.");

        // marker
        add(LangUtil.chat("zone_placement.begin_end_required"), "Mark both corners first.");

        /*
         *  Util.tooltips
         */
        // general
        add(LangUtil.tooltip("hold_shift"), "Hold [SHIFT] to expand");

        // deed
        add(LangUtil.tooltip("deed.howto"), "Use the deed to place a foundation stone at desired location. Then, use the deed again on the foundation stone to accept location.");
        add(LangUtil.tooltip("deed.type"), "Type: %s");
        add(LangUtil.tooltip("deed.size"), "Size: (%s)");
        add(LangUtil.tooltip("deed.id"), "ID: %s");
        add(LangUtil.tooltip("deed.nation"), "Nation: %s");
        add(LangUtil.tooltip("deed.nation_id"), "Nation ID: %s");

        add(LangUtil.tooltip("player_deed.usage"), "Can be used on any unclaimed land and within nations with OPEN borders.");
        add(LangUtil.tooltip("citizen_deed.usage"), "Can be used on any unclaimed land within parent nation and within nations with OPEN borders.");
        add(LangUtil.tooltip("nation_deed.usage"), "Can be used on any unclaimed land.");

        // marker
        add(LangUtil.tooltip("marker.corners"), "Use it on two blocks to mark the corners.");
        add(LangUtil.tooltip("marker.claim"), "Use it on a corner to claim what lies between.");
        add(LangUtil.tooltip("marker.switch"), "Sneak and use it to switch between Zone and Citizen.");

        // estate
        add(LangUtil.tooltip("estate.details"), "Click to view estate details");

        // parcel
//        add(LangUtil.tooltip("parcel.howto.remove"), "Place cornerstone block inside parcel boundaries.\\nUse cornerstone block to open GUI.\nClick Remove button.");

    }
}
