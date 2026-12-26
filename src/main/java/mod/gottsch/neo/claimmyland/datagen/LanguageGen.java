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

    private static final String SETTINGS = ClaimMyLand.MOD_ID + ".configuration.";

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
        add(LangUtil.chat("claim.refused.no_citizens_here"), "Citizens can only be chosen for blocks and items on the land of a nation or a zone.");
        add(LangUtil.chat("claim.refused.not_on_the_land"), "The block is not on the land of this estate.");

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

        // what visitors may use
        add(LangUtil.chat("estate.access.title"), "VISITORS - %s");
        add(LangUtil.chat("estate.access.friends"), "The owner and friends may use everything. For all others:");
        add(LangUtil.chat("estate.access.kind.block"), "Blocks they may use");
        add(LangUtil.chat("estate.access.kind.item"), "Items they may use here");
        add(LangUtil.chat("estate.access.kind.creature"), "Creatures that may spawn");
        add(LangUtil.chat("estate.access.group.doors"), "Doors and gates");
        add(LangUtil.chat("estate.access.group.buttons"), "Buttons and levers");
        add(LangUtil.chat("estate.access.group.storage"), "Chests and storage");
        add(LangUtil.chat("estate.access.group.crafting"), "Crafting stations");
        add(LangUtil.chat("estate.access.group.seats"), "Beds and seats");
        add(LangUtil.chat("estate.access.group.other"), "Everything else");
        add(LangUtil.chat("estate.access.group.vehicles"), "Boats and minecarts");
        add(LangUtil.chat("estate.access.group.animals"), "Animals");
        add(LangUtil.chat("estate.access.group.villagers"), "Villagers and golems");
        add(LangUtil.chat("estate.access.group.monsters"), "Monsters");
        add(LangUtil.chat("estate.access.nobody"), "Nobody");
        add(LangUtil.chat("estate.access.citizens"), "Citizens");
        add(LangUtil.chat("estate.access.everyone"), "Everyone");
        add(LangUtil.chat("estate.access.set"), "Set %s to %s");
        add(LangUtil.chat("estate.access.exceptions"), "Exceptions (%s)");
        add(LangUtil.chat("estate.access.remove_exception"), "Remove this exception");
        add(LangUtil.chat("estate.access.block_at"), "%s at %s");
        add(LangUtil.chat("estate.access.success"), "Visitor access updated.");
        add(LangUtil.chat("estate.access.success.body"), "%s: %s is now set to %s.");
        add(LangUtil.chat("estate.access.reset.body"), "%s: %s no longer has an exception.");
        add(LangUtil.chat("estate.access.failure"), "Unable to change visitor access.");
        add(LangUtil.chat("estate.access.no_block"), "There is no block there.");
        add(LangUtil.chat("estate.access.no_exception"), "There is no exception for %s.");

        // lists of players, and the access type
        add(LangUtil.chat("estate.whitelist.unknown_id"), "There is no %s.");
        add(LangUtil.chat("estate.whitelist.not_listed"), "%s is not on the list.");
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

        addSettings();
    }

    /** What the settings screen shows. ConfigTest checks that no setting is left out. */
    private void addSettings() {
        add(SETTINGS + "title", "Claim My Land Settings");
        addScreen("client", "Borders, HUD and map");
        addScreen("server", "Rules for claiming land");
        addScreen("common", "Logging");

        // client
        addSetting("GUI", "Titles and HUD",
                "What you see on the screen when you are on claimed land.");
        addSetting("enableParcelEntryTitle", "Title on entering land",
                "Shows the name of an estate in large letters when you walk onto its land. A server can switch this off for everyone.");
        addSetting("parcelEntryCooldownSeconds", "Title cooldown (seconds)",
                "How long it takes until the title of the same land is shown again.");
        addSetting("parcelEntryFadeInTicks", "Title fade-in (ticks)",
                "How long the title takes to appear. 20 ticks are one second.");
        addSetting("parcelEntryStayTicks", "Title duration (ticks)",
                "How long the title stays on the screen. 20 ticks are one second.");
        addSetting("parcelEntryFadeOutTicks", "Title fade-out (ticks)",
                "How long the title takes to disappear. 20 ticks are one second.");
        addSetting("showParcelHud", "Land info on screen",
                "Shows the estate, the parcel and the owner of the land you are standing on, at the lower left of the screen.");
        addSetting("rendering", "Borders and map",
                "How the borders of land look in the world and on JourneyMap.");
        addSetting("borderRenderRadius", "Border distance (blocks)",
                "How far away from you borders are drawn.");
        addSetting("showDashedLines", "Dashed lines",
                "Borders go on as dashed lines where blocks are in the way: down the corners, and around the bottom. They show how deep the land goes.");
        addSetting("showMapLabels", "Names on the map",
                "Shows the names of estates on JourneyMap. The colours stay either way.");

        // server: general
        addSetting("general", "General",
                "Limits, buffers and who is an op.");
        addSetting("parcelsPerPlayer", "Estates per player",
                "How many estates each player can own. An estate is one or more parcels under one name. Zones and citizens in a player's own nation do not count.");
        addSetting("opsPermissionLevel", "Permission level of ops",
                "Players with this permission level or higher are ops of Claim My Land. They can use /cml-ops, and no land is protected against them.");
        addSetting("parcelBufferRadius", "Buffer around parcels",
                "How many blocks of land around a parcel other players cannot claim.");
        addSetting("nationParcelBufferRadius", "Buffer around nations",
                "How many blocks of land around a nation other players cannot claim.");
        addSetting("allowMojangNameCalls", "Look up names online",
                "Asks Mojang's web service for players who are not online, by name or by UUID.");
        addSetting("general.enableParcelEntryTitle", "Titles on entering land",
                "Whether players can see a title when they walk onto claimed land. If this is off, nobody sees one, whatever their own settings are.");
        addSetting("foundationStoneCentered", "Stone in the middle",
                "Puts the foundation stone in the middle of a parcel. If this is off, it is in the corner.");
        addSetting("opsList", "Extra ops",
                "The UUIDs of players who are ops of Claim My Land without being operators of the server. With /cml-ops opslist, you can use their names instead.");
        addSetting("nationOutposts", "Nation outposts",
                "Whether a nation can have land that does not touch the rest of it. Outposts that exist already stay when this is turned off.");
        addSetting("nationReserveRadius", "Room between nations",
                "How many blocks nations of different owners must leave between them, so that both can grow. Only used if it is more than the buffer around nations.");
        addSetting("maxParcelSide", "Longest parcel side",
                "The widest and longest that one parcel can be, in blocks, whatever its deed allows.");
        addSetting("maxParcelsPerEstate", "Parcels per estate",
                "How many parcels can share one name.");
        addSetting("maxNationArea", "Land per nation",
                "The most land one nation can have, in blocks of ground (length x width) of all its parcels together. 0 means there is no limit.");
        addSetting("maxAreaPerPlayer", "Land per player",
                "The most land one player can claim, in blocks of ground (length x width) of all estates together. 0 means there is no limit.");
        addSetting("enableDeedLoot", "Deeds as loot",
                "Whether deeds can be found in chests and other loot.");
        addSetting("foundationStoneLifeSpan", "Stone duration (ticks)",
                "How long a foundation stone stays if the land is not claimed. 1200 ticks are one minute.");

        // server: protection
        addSetting("protection", "Protected against",
                "What claimed land is protected against. If one of these is OFF, it can happen on all claimed land.");
        addSetting("enableBlockBreakProtection", "Breaking blocks",
                "Protects blocks from being broken by others.");
        addSetting("enableBlockPlacementProtection", "Placing blocks",
                "Keeps others from placing blocks.");
        addSetting("enableMultiBlockPlacementProtection", "Placing larger blocks",
                "Keeps others from placing what takes up more than one block, such as doors and beds.");
        addSetting("enableBlockToolInteractProtection", "Using tools on blocks",
                "Keeps others from stripping logs, making paths and tilling soil.");
        addSetting("enableRightClickBlockProtection", "Using blocks",
                "Keeps others from using doors, chests and other blocks, unless the owner lets visitors use them.");
        addSetting("enableRightClickItemProtection", "Using items",
                "Keeps others from using items on the land, unless the owner lets visitors use them.");
        addSetting("enableLivingDestroyBlockProtection", "Mobs breaking blocks",
                "Protects blocks from being broken by mobs.");
        addSetting("enablePistonMovementProtection", "Pistons",
                "Keeps pistons outside from moving blocks into or out of the land.");
        addSetting("enableExplosionProtection", "Explosions",
                "Protects blocks from explosions.");
        addSetting("preventFireSpread", "Fire",
                "Keeps fire from spreading and from burning blocks. Owners can turn this off for each estate.");
        addSetting("enableFarmlandTrampleEvent", "Trampling farmland",
                "Protects farmland from being trampled by players and mobs.");
        addSetting("enableChorusFruitTeleport", "Chorus fruit",
                "Keeps others from teleporting onto the land with chorus fruit.");
        addSetting("enableEnderpearlTeleport", "Ender pearls",
                "Keeps others from teleporting onto the land with ender pearls. Nations stay open to travellers, unless their owner says otherwise.");

        // server: what visitors may use. The groups are the same for every type of estate
        addSetting("visitorAccess", "Visitor access",
                "What visitors may use on newly claimed land. Estates that exist already stay as they are, and owners can change it for each estate.");
        addSetting("personal", "Personal estates",
                "What visitors may use on a new Personal estate.");
        addSetting("nation", "Nations",
                "What visitors may use in a new nation. Citizens are those who own a citizen parcel in it.");
        addSetting("zone", "Zones",
                "What visitors may use in a zone that has a new owner. A new zone starts with the settings of its nation.");
        addSetting("citizen", "Citizens",
                "What visitors may use on land in a nation that is claimed with a deed. What the owner of the nation marks out for a citizen starts with the settings of the nation.");
        addSetting("park", "Parks",
                "What visitors may use in a new park.");
        addSetting("doors", "Doors and gates",
                "Who may use doors, trapdoors and gates.");
        addSetting("buttons", "Buttons and levers",
                "Who may use buttons and levers.");
        addSetting("storage", "Chests and storage",
                "Who may open chests and everything else that has an inventory.");
        addSetting("crafting", "Crafting stations",
                "Who may use crafting tables, furnaces and the like.");
        addSetting("seats", "Beds and seats",
                "Who may use beds and seats.");
        addSetting("other", "Everything else",
                "Who may use blocks that are in none of the other groups.");
        addSetting("vehicles", "Boats and minecarts",
                "Who may place boats and minecarts.");
        addSetting("animals", "Animals",
                "EVERYONE lets animals spawn on the land. NOBODY keeps them from spawning.");
        addSetting("villagers", "Villagers and golems",
                "EVERYONE lets villagers and golems spawn on the land. NOBODY keeps them from spawning.");
        addSetting("monsters", "Monsters",
                "EVERYONE lets monsters spawn on the land. NOBODY keeps them from spawning.");

        // server: the rest
        addSetting("backup", "Backups",
                "Copies of all claims, which /cml-ops backup can bring back.");
        addSetting("backup.enabled", "Make backups",
                "Whether backups are made. They are in the folder data/claimmyland of the world.");
        addSetting("intervalMinutes", "Every (minutes)",
                "How often a backup is made.");
        addSetting("maxFiles", "Backups to keep",
                "When there are more, the oldest ones are deleted.");
        addSetting("structureProtection", "Structures",
                "Which structures of the world players cannot claim.");
        addSetting("structureProtection.enabled", "Protect structures",
                "Whether the two lists below are used.");
        addSetting("denyStructures", "Cannot be claimed",
                "Land with one of these structures cannot be claimed. Use the ID of a structure, or a tag, which starts with #.");
        addSetting("warnStructures", "Claimed with a warning",
                "Land with one of these structures can be claimed, but the player is warned. Use the ID of a structure, or a tag, which starts with #.");
        addSetting("dimensions", "Dimensions",
                "Where players can claim land.");
        addSetting("excludedDimensions", "Without claims",
                "Nobody can claim land in these dimensions, and land there is not protected. Use the ID, such as minecraft:the_end.");
        addSetting("celebration", "Celebration",
                "What happens when land is claimed.");
        addSetting("fireworksEnabled", "Fireworks",
                "Launches fireworks in the middle of a parcel when it is claimed.");

        // common
        addSetting("logging", "Log file",
                "The log file of Claim My Land. Changes count from the next start of the game.");
        addSetting("level", "Level",
                "How much is logged: trace, debug, info, warn, error or off.");
        addSetting("size", "Largest size",
                "How large the log file can get before a new one is started, such as 1000K.");
        addSetting("folder", "Folder",
                "Where the log file is, seen from the game's folder.");
    }

    /** One of the config files. */
    private void addScreen(String type, String name) {
        String key = SETTINGS + "section." + ClaimMyLand.MOD_ID + "." + type + ".toml";
        add(key, name);
        add(key + ".title", name);
    }

    private void addSetting(String key, String name, String description) {
        add(SETTINGS + key, name);
        add(SETTINGS + key + ".tooltip", description);
    }
}
