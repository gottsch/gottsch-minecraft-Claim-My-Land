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
package mod.gottsch.neo.claimmyland.core.registry;


import com.google.gson.Gson;
import com.mojang.authlib.minecraft.client.ObjectMapper;
import mod.gottsch.neo.claimmyland.ClaimMyLand;
import mod.gottsch.neo.claimmyland.core.cache.ParcelRegionCache;
import mod.gottsch.neo.claimmyland.core.config.Config;
import mod.gottsch.neo.claimmyland.core.estate.Estate;
import mod.gottsch.neo.claimmyland.core.estate.EstateTypeRegistry;
import mod.gottsch.neo.claimmyland.core.estate.NationEstate;
import mod.gottsch.neo.claimmyland.core.network.CMLNetwork;
import mod.gottsch.neo.claimmyland.core.parcel.*;
import mod.gottsch.neo.claimmyland.core.tags.ModTags;
import mod.gottsch.neo.claimmyland.core.util.ModUtil;
import mod.gottsch.neo.claimmyland.core.util.TagHelper;
import mod.gottsch.neo.gottschcore.bst.CoordsInterval;
import mod.gottsch.neo.gottschcore.bst.CoordsIntervalTree;
import mod.gottsch.neo.gottschcore.bst.IInterval;
import mod.gottsch.neo.gottschcore.spatial.Box;
import mod.gottsch.neo.gottschcore.spatial.ICoords;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.apache.commons.lang3.ObjectUtils;

import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 *
 * @author Mark Gottschling on Sep 14, 2024
 *
 */
public class ParcelRegistry {
    private static final String PARCELS_KEY = "parcels";

    /*
     * interval binary spanning tree. main data structure for searchable areas in 3 dimensions.
     * note - this bst does not contain parcels but only area (min coords -> max coords) of the parcel and the id of the parcel.
     */
    private static final CoordsIntervalTree<UUID> TREE = new CoordsIntervalTree<>();
    /*
     * supporting data structure for buffered parcels ie areas with a "buffer" zone around them.
     */
    private static final CoordsIntervalTree<UUID> BUFFER_TREE = new CoordsIntervalTree<>();
    /*
     * true when a parcel was removed after the trees were built.
     * CoordsIntervalTree.delete() (GottschCore 2.6 - 2.10) can leave a wrong min/max on the remaining nodes, which
     * hides parcels that are still registered. so nothing is deleted from the trees; they are rebuilt from
     * PARCELS_BY_ID before the next search.
     */
    private static volatile boolean treesStale = false;
    /*
     * map of parcels by owner id. convenience map
     */
    private static final Map<UUID, List<Parcel>> PARCELS_BY_OWNER = new HashMap<>();
    /*
     * map of parcels by friend's id. a friend is a player who is listed in a parcel's friends whitelist.
     */
    private static final Map<UUID, List<Parcel>> PARCELS_BY_FRIENDS = new HashMap<>();
    /*
     * map of parcels by parcel id. main storage of parcels.
     * note - coords can't be the key: nested parcels can share a corner, as can parcels in different dimensions.
     */
    private static final Map<UUID, Parcel> PARCELS_BY_ID = new HashMap<>();

    private static final Map<UUID, Set<Parcel>> PARCELS_BY_ESTATE_ID = new HashMap<>();

    public static final ParcelRegionCache REGION_CACHE = new ParcelRegionCache();

    // singleton
    private ParcelRegistry() {}

    /**
     * removes every parcel, and every estate as an estate can't exist without a parcel.
     */
    public static synchronized void clear() {
        PARCELS_BY_OWNER.clear();
        PARCELS_BY_FRIENDS.clear();
        PARCELS_BY_ID.clear();
        PARCELS_BY_ESTATE_ID.clear();
        TREE.clear();
        BUFFER_TREE.clear();
        treesStale = false;
        ParcelChunkIndex.clear();
        REGION_CACHE.invalidateAll();
        EstateRegistry.clear();
    }

    /**
     * registers a parcel and notifies nearby clients.
     * Use this overload from command and block entity code where ServerLevel
     * and the claiming player are available.
     */
    public static synchronized Optional<Parcel> register(ServerLevel level, Parcel parcel, String ownerName) {
        Optional<Parcel> result = register(parcel);
        result.ifPresent(p -> CMLNetwork.syncParcelToTrackingPlayers(level, p, ownerName));
        return result;
    }

    public static synchronized Optional<Parcel> register(ServerLevel level, Parcel parcel) {
        Optional<Parcel> result = register(parcel);
        result.ifPresent(p -> CMLNetwork.syncParcelToTrackingPlayers(level, p));
        return result;
    }


    /**
     *
     * @param tag
     * @return
     */
    public static synchronized CompoundTag save(CompoundTag tag) {
//        ClaimMyLand.LOGGER.debug("saving parcel registry...");

        ListTag list = new ListTag();
        PARCELS_BY_ID.values().forEach(parcel -> {
            if (ClaimMyLand.LOGGER.isDebugEnabled()) {
                ClaimMyLand.LOGGER.debug("registry saving parcel -> {}", parcel);
            }
            CompoundTag parcelTag = new CompoundTag();
            parcel.save(parcelTag);
            list.add(parcelTag);
        });
//        ClaimMyLand.LOGGER.debug("saving registry, size -> {}", list.size());
        tag.put(PARCELS_KEY, list);

        return tag;
    }

    /**
     *
     * @param tag
     */
    public static synchronized void load(CompoundTag tag) {
        ClaimMyLand.LOGGER.debug("loading registry...");
        clear();


        if (tag.contains(PARCELS_KEY)) {
            ListTag list = tag.getList(PARCELS_KEY, Tag.TAG_COMPOUND);
//            ClaimMyLand.LOGGER.debug("loading registry, size -> {}", list.size());

            list.stream()
                    .map(element -> (CompoundTag) element)
                    .peek(e -> ClaimMyLand.LOGGER.debug("processing parcel element..."))
                    .forEach(e -> {
                        ParcelType type = e.contains(Parcel.TYPE)
                                ? ParcelType.fromString(e.getString(Parcel.TYPE))
                                : ParcelType.NONE;

                        ParcelTypeRegistry.create(type).ifPresent(parcel -> {
                            // load the parcel
                            parcel.load(e);
                            if (ClaimMyLand.LOGGER.isDebugEnabled()) {
                                ClaimMyLand.LOGGER.debug("loaded parcel -> {}", parcel);
                            }
                            ParcelRegistry.register(parcel);
                        });
                    });
        }
    }

    /**
     * inserts the inflated buffer box into the buffer BST with the parcel's dimension.
     * NOTE even if buffer size == 0, the parcel must be added to teh buffer tree.
     */
    public static synchronized void registerBuffer(Parcel parcel) {
        Box inflatedBox = parcel.getBufferSize() > 0
                ? inflateParcelBox(parcel)
                : parcel.getBox();

        String dim = effectiveDimension(parcel.getDimension());
        BUFFER_TREE.insert(new CoordsInterval<>(
                inflatedBox.getMinCoords(), inflatedBox.getMaxCoords(),
                parcel.getId(), dim));
    }

    /**
     * registers parcel in the chunk pre-filter index.
     * called as part of the full registration sequence in {@link #register}.
     */
    public static synchronized void registerChunk(Parcel parcel) {
        String dimension = parcel.getDimension() != null
                ? parcel.getDimension()
                : "minecraft:overworld";
        ParcelChunkIndex.index(parcel, dimension);
    }

    public static String toJson() {
        Gson gson = new Gson();
        ObjectMapper mapper = new ObjectMapper(gson);
        return mapper.writeValueAsString(PARCELS_BY_ID);
    }

    /*
     * determines if parcel name exists within an estate.
     */
    public static boolean hasName(Parcel parcel, String newName) {
        return hasName(parcel.getEstate().findParcels(), parcel, newName);
    }

    public static boolean hasName(Set<Parcel> parcels, Parcel parcel, String newName) {
        return parcels.stream()
                .anyMatch(p -> p.getName().equalsIgnoreCase(newName));
    }

    // TODO
    public List<Parcel> fromJson() {
        return null;
    }

    /**
     * add the parcel to the registries/maps
     * @param parcel
     * @return
     */
    public static synchronized Optional<Parcel> register(Parcel parcel) {
        ClaimMyLand.LOGGER.debug("adding parcel to registry -> {}", parcel);

        try {
            // a parcel without a position or size throws here, before anything is stored
            parcel.getBox();

            replaceExisting(parcel);

            // add to the main storage
            registerParcel(parcel);

            registerOwner(parcel);

            registerFriends(parcel);

            // add to tree
            registerTree(parcel);

            // add to the buffer tree
            registerBuffer(parcel);

            registerChunk(parcel);
            // add to nations map
//            registerNation(parcel);

            //register estate
            EstateRegistry.register(parcel.getEstate());

        } catch(Exception e) {
            ClaimMyLand.LOGGER.error("error attempting to register parcel {}", parcel.getId(), e);
            return Optional.empty();
        }
        return Optional.of(parcel);
    }

    /**
     * ensures that registering a parcel neither adds a second entry for it nor overwrites a different parcel.
     */
    private static void replaceExisting(Parcel parcel) {
        Parcel existing = PARCELS_BY_ID.get(parcel.getId());
        if (existing == null) {
            return;
        }
        boolean isSameLand = existing.getMinCoords().equals(parcel.getMinCoords())
                && existing.getMaxCoords().equals(parcel.getMaxCoords())
                && effectiveDimension(existing.getDimension()).equals(effectiveDimension(parcel.getDimension()));
        if (existing == parcel || isSameLand) {
            removeFromMaps(existing);
        } else {
            // ex. both were claimed with copies of the same deed
            UUID newId = UUID.randomUUID();
            ClaimMyLand.LOGGER.warn("parcel id {} is already used by a parcel at {}. the parcel at {} now has id {}.",
                    parcel.getId(), existing.getMinCoords().toShortString(),
                    parcel.getMinCoords().toShortString(), newId);
            parcel.setId(newId);
        }
    }

//    public static synchronized void registerNation(Parcel parcel) {
//        if (parcel.getType() == ParcelType.NATION) {
//            NATIONS_BY_ID.put(((NationParcel)parcel).getEstate().getId(), parcel);
//        }
//    }

    /**
     * inserts the parcel into the primary BST with its dimension.
     */
    public static synchronized void registerTree(Parcel parcel) {
        String dim = effectiveDimension(parcel.getDimension());
        TREE.insert(new CoordsInterval<>(
                parcel.getMinCoords(), parcel.getMaxCoords(),
                parcel.getId(), dim));
    }

    /**
     * rebuilds both trees if a parcel was removed since they were built.
     */
    private static void ensureTreesCurrent() {
        if (!treesStale) {
            return;
        }
        synchronized (ParcelRegistry.class) {
            if (!treesStale) {
                return;
            }
            TREE.clear();
            BUFFER_TREE.clear();
            PARCELS_BY_ID.values().forEach(parcel -> {
                registerTree(parcel);
                registerBuffer(parcel);
            });
            treesStale = false;
        }
    }

    private static void registerParcel(Parcel parcel) {
        PARCELS_BY_ID.put(parcel.getId(), parcel);
        PARCELS_BY_ESTATE_ID.computeIfAbsent(parcel.getEstate().getId(), k -> new HashSet<>())
                .add(parcel);
    }

    /**
     * removes a parcel from the registries/maps
     * @param parcel
     */
    public static synchronized void unregisterParcel(Parcel parcel) {
        // also removes ability of Estate finding parcel ie Estate.findParcels()
        removeFromMaps(parcel);

        // if nation remove from special map/registry
//        unregisterNation(parcel);

        //remove the estate if no more parcels
        if (parcel.getEstate().findParcels().isEmpty()) {
            EstateRegistry.unregister(parcel.getEstate());
        }
    }

    /**
     * removes a parcel from every map, index and cache.
     * the maps are searched by parcel id, because the parcel's owner, friends or estate may have changed
     * since it was registered.
     */
    private static void removeFromMaps(Parcel parcel) {
        UUID id = parcel.getId();
        PARCELS_BY_ID.remove(id);
        PARCELS_BY_OWNER.values().forEach(parcels -> parcels.removeIf(p -> p.getId().equals(id)));
        PARCELS_BY_FRIENDS.values().forEach(parcels -> parcels.removeIf(p -> p.getId().equals(id)));
        PARCELS_BY_ESTATE_ID.values().forEach(parcels -> parcels.removeIf(p -> p.getId().equals(id)));
        PARCELS_BY_ESTATE_ID.values().removeIf(Set::isEmpty);

        // unindex the parcel
        ParcelChunkIndex.unindex(parcel, effectiveDimension(parcel.getDimension()));

        REGION_CACHE.invalidateByParcel(id);

        treesStale = true;
    }

    /**
     * Unregisters a parcel and notifies nearby clients.
     * Use this overload from command and block entity code where ServerLevel
     * is available.
     */
    public static synchronized void unregisterParcel(ServerLevel level, Parcel parcel) {
        unregisterParcel(parcel);
        CMLNetwork.removeParcelFromTracking(level, parcel);
    }

//    public static synchronized void unregisterNation(Parcel parcel) {
//        if (parcel.getType() == ParcelType.NATION) {
//            NATIONS_BY_ID.remove(((NationParcel)parcel).getNationId(), parcel);
//
//            ParcelRegistry.findChildrenByNationId(parcel.getNationId())
//                    .forEach(p -> {
//                        // TODO calling this may cause Concurrent operation exceptions.
//                        if (p.getType() == ParcelType.ZONE) {
//                            ParcelRegistry.unregisterParcel(p);
//                        } else {
//                            p.setType(ParcelType.PLAYER);
//                            p.setNationId(null);
//                            // TODO remove borders if any this would have to be able to call the Border Entity Block - how?!
//                        }
//                    });
//        }
//    }

    /**
     * removes all parcels by player
     * @param ownerId
     */
    public static synchronized void removeParcel(ServerLevel level, UUID ownerId) {

        // get all parcels excluding zones as they will be handled when handling nations
        List<Parcel> parcels = Optional.ofNullable(PARCELS_BY_OWNER.get(ownerId))
                .orElseGet(Collections::emptyList)
                .stream()
                .filter(p -> p.getType() != ParcelType.ZONE).toList();

        if (!parcels.isEmpty()) {
            for (Parcel parcel : parcels) {
                unregisterParcel(level, parcel);
            }
        }
    }

    /**
     * inflates the parcels dimensions by the config buffer radius setting
     */
    public static Box inflateParcelBox(final Parcel parcel) {
        return switch(parcel.getType()) {
            case PLAYER, CITIZEN -> ModUtil.inflate(parcel.getBox(), Config.SERVER.general.parcelBufferRadius.get());
            case NATION -> ModUtil.inflate(parcel.getBox(), Config.SERVER.general.nationParcelBufferRadius.get());
            case ZONE -> parcel.getBox();
            default -> parcel.getBox();
        };
    }

    /**
     * retrieves a list of all parcels by player/owner
     * @param id
     * @return
     */
    public static List<Parcel> findByOwner(UUID id) {
        List<Parcel> parcels = PARCELS_BY_OWNER.get(id);
        if (parcels == null) {
            parcels = new ArrayList<>();
        }
        return parcels;
    }

    /**
     * retrieves a list of all parcels by friend
     */
    public static List<Parcel> findByFriend(UUID id) {
        List<Parcel> parcels = PARCELS_BY_FRIENDS.get(id);
        return parcels == null ? new ArrayList<>() : parcels;
    }

    /**
     * returns a parcel by id
     */
//    public static Optional<Parcel> findByParcelId(UUID id) {
//        List<Parcel> parcels = new ArrayList<>(1);
//        for (Parcel parcel : PARCELS_BY_COORDS.values()) {
//            if (parcel.getId().equals(id)) {
//                parcels.add(parcel);
//                break;
//            }
//        }
//        return parcels.isEmpty() ? Optional.empty() : Optional.of(parcels.get(0));
//    }
    // old findByParcelId() — O(n), new findByParcelId() → O(1):
    public static Optional<Parcel> findByParcelId(UUID id) {
        return Optional.ofNullable(PARCELS_BY_ID.get(id));
    }

    /**
     * returns a parcel by a predicate
     */
    public static List<Parcel> findByParcel(Predicate<Parcel> predicate) {
        List<Parcel> parcels = new ArrayList<>();
        PARCELS_BY_ID.values().forEach(parcel -> {
            if (predicate.test(parcel)) {
                parcels.add(parcel);
            }
        });
        return parcels;
    }

    public static List<Parcel> findByNationName(String nationName) {
        return PARCELS_BY_ID.values().stream()
                .filter(p -> (p instanceof NationParcel))
                .filter(p -> (nationName.equals((p.getName()))))
                .toList();
    }

    public static List<Parcel> findChildrenByNationId(UUID nationId) {
        return PARCELS_BY_ID.values().stream()
                .filter(p -> ((p instanceof CitizenParcel || p instanceof ZoneParcel)))
                .map(p -> (NationalizedParcel) p)
                .filter(nationalizedParcel -> nationalizedParcel.getNationEstate().getId().equals(nationId))
                .collect(Collectors.toList());
    }

//    public static Set<Parcel> findAllByEstateId(UUID estateId) {
//        return PARCELS_BY_COORDS.values().stream()
//                .filter(parcel -> parcel.getEstate().getId().equals(estateId))
//                .collect(Collectors.toSet());
//    }

    /** returns a detached set ie it is safe to register and unregister parcels while looping over it. */
    public static Set<Parcel> findAllByEstateId(UUID estateId) {
        return new HashSet<>(PARCELS_BY_ESTATE_ID.getOrDefault(estateId, Collections.emptySet()));
    }

    public static Set<Parcel> findAllByNationEstateId(UUID nationEstateId) {
        return PARCELS_BY_ID.values().stream()
                .filter(parcel -> parcel instanceof NationalizedParcel)
                .map(parcel -> (NationalizedParcel)parcel)
                .filter(parcel -> parcel.getNationEstate().getId().equals(nationEstateId))
                .collect(Collectors.toSet());
    }

    /**
     * returns a nation parcel by the player/owner
     * @param id
     * @return
     */
    public static List<Parcel> findNationsByOwner(UUID id) {
        return findByOwner(id).stream().filter(p -> (p instanceof NationParcel)).toList();
    }

    /**
     * returns all parcels that have been abandoned ie ownerId is empty
     * @return
     */
    public static List<Parcel> findAbandoned() {
        return PARCELS_BY_ID.values().stream()
                .filter(p -> (p.getOwnerId() == null))
                .toList();
    }

    /**
     * find()/findBuffer() variants are slower versions of findRaw() since it requires looking up the parcel from the internal map.
     * @param coords
     * @return
     */
    public static List<Parcel> find(ICoords coords, String dimension) {
        return find(coords, coords, dimension);
    }

    /** @author Mark Gottschling on March 23, 2026 */
    public static List<Parcel> find(Box box, String dimension) {
        return find(box.getMinCoords(), box.getMaxCoords(), dimension);
    }

    /** @author Mark Gottschling on March 23, 2026 */
    public static List<Parcel> find(ICoords coords1, ICoords coords2, String dimension) {
        return find(coords1, coords2, false, true, dimension);
    }

    /** @author Mark Gottschling on March 23, 2026 */
    public static List<Parcel> find(ICoords coords1, ICoords coords2,
                                    boolean findFast, boolean includeBorder,
                                    String dimension) {
        return getAsParcels(findRaw(coords1, coords2, findFast, includeBorder, dimension));
    }

    public static List<Parcel> findBuffer(ICoords coords, String dimension) {
        return findBuffer(coords, coords, dimension);
    }

    /** @author Mark Gottschling on March 23, 2026 */
    public static List<Parcel> findBuffer(Box box, String dimension) {
        return findBuffer(box.getMinCoords(), box.getMaxCoords(), dimension);
    }

    /** @author Mark Gottschling on March 23, 2026 */
    public static List<Parcel> findBuffer(ICoords coords1, ICoords coords2, String dimension) {
        return findBuffer(coords1, coords2, false, true, dimension);
    }

    /** @author Mark Gottschling on March 23, 2026 */
    public static List<Parcel> findBuffer(ICoords coords1, ICoords coords2,
                                          boolean findFast, boolean includeBorder,
                                          String dimension) {
        return getAsParcels(
                findBufferRaw(coords1, coords2, findFast, includeBorder, dimension));
    }

    /**
     * returns a parcel list from the given interval list
     * @param intervals
     * @return
     */
    private static List<Parcel> getAsParcels(List<IInterval<UUID>> intervals) {
        List<Parcel> parcels = new ArrayList<>();
        intervals.forEach(i -> {
            // find the parcel from the map
            Parcel p = PARCELS_BY_ID.get(i.getData());
            if (p != null) {
                parcels.add(p);
            }
        });
        return parcels;
    }

    public static List<Box> findBoxes(ICoords coords, String dimension) {
        return findBoxes(coords, coords, dimension);
    }

    public static List<Box> findBoxes(Box box, String dimension) {
        return findBoxes(box.getMinCoords(), box.getMaxCoords(), dimension);
    }

    public static List<Box> findBoxes(ICoords coords1, ICoords coords2, String dimension) {
        return findBoxes(coords1, coords2, false, true, dimension);
    }

    public static List<Box> findBoxes(ICoords coords1, ICoords coords2,
                                      boolean findFast, boolean includeBorder,
                                      String dimension) {
        List<IInterval<UUID>> intervals =
                findRaw(coords1, coords2, findFast, includeBorder, dimension);
        List<Box> boxes = new ArrayList<>();
        intervals.forEach(i -> {
            Parcel p = PARCELS_BY_ID.get(i.getData());
            if (p != null) {
                boxes.add(new Box(
                        ((CoordsInterval<UUID>) i).getCoords1(),
                        ((CoordsInterval<UUID>) i).getCoords2()));
            }
        });
        return boxes;
    }

    /**
     * the findRaw() interrogates the interval tree directly.
     * this is the fastest search as it does not have to convert to any other object.
     * @param coords1
     * @param coords2
     * @param findFast
     * @param includeBorder
     * @return
     */
    private static List<IInterval<UUID>> findRaw(ICoords coords1, ICoords coords2,
                                                 boolean findFast, boolean includeBorder,
                                                 String dimension) {
        CoordsInterval<UUID> test = new CoordsInterval<>(coords1, coords2);
        test.setDimension(effectiveDimension(dimension));
        ensureTreesCurrent();
        return TREE.getOverlapping(TREE.getRoot(), test, findFast, includeBorder);
    }

    private static List<IInterval<UUID>> findBufferRaw(ICoords coords1, ICoords coords2,
                                                       boolean findFast, boolean includeBorder,
                                                       String dimension) {
        CoordsInterval<UUID> test = new CoordsInterval<>(coords1, coords2);
        test.setDimension(effectiveDimension(dimension));
        ensureTreesCurrent();
        return BUFFER_TREE.getOverlapping(BUFFER_TREE.getRoot(), test, findFast, includeBorder);
    }

    public static boolean intersectsParcel(ICoords coords, String dimension) {
        return intersectsParcel(coords, coords, true, dimension);
    }

    /** @author Mark Gottschling on March 23, 2026 */
    public static boolean intersectsParcel(ICoords coords1, ICoords coords2, String dimension) {
        return intersectsParcel(coords1, coords2, true, dimension);
    }

    /** @author Mark Gottschling on March 23, 2026 */
    public static boolean intersectsParcel(ICoords coords1, ICoords coords2,
                                           boolean includeBorders, String dimension) {
        return !findBoxes(coords1, coords2, true, includeBorders, dimension).isEmpty();
    }

    public static boolean hasAccess(ServerPlayer player, ICoords coords, String dimension) {
        return resolveParcelCached(player, coords, dimension)
                .map(parcel -> parcel.grantsAccess(player.getUUID()))
                .orElse(true);
    }

    // main access check
    public static boolean hasAccess(ServerPlayer player, ICoords coords, String dimension, ItemStack itemStack) {
//        ClaimMyLand.LOGGER.debug("player checking access...");
        return resolveParcelCached(player, coords, dimension)
                .map(parcel -> (itemStack != null && !itemStack.isEmpty())
                        ? parcel.grantsAccess(player.getUUID(), itemStack)
                        : parcel.grantsAccess(player.getUUID()))
                .orElse(true);
    }

    public static boolean hasInteractAccess(ServerPlayer player, ICoords coords, String dimension, ItemStack itemStack) {
        return resolveParcelCached(player, coords, dimension)
                .map(parcel -> {
                    if (itemStack != null && !itemStack.isEmpty()) {
                        for (String tagName : parcel.getEstate().getItemTagWhitelist()) {
                            if (TagHelper.doesItemBelongToTag(itemStack.getItem(), ResourceLocation.parse(tagName))) return true;
                        }
                        for (String itemName : parcel.getEstate().getItemWhitelist()) {
                            if (ModUtil.getName(itemStack.getItem()).equals(ResourceLocation.parse(itemName))) return true;
                        }
                    }
                    return (itemStack != null && !itemStack.isEmpty())
                            ? parcel.grantsAccess(player.getUUID(), itemStack)
                            : parcel.grantsAccess(player.getUUID());
                })
                .orElse(true);
    }

    public static boolean hasInteractAccess(UUID playerId, ICoords coords, String dimension, ItemStack itemStack) {
        return resolveParcelCached(playerId, coords, dimension)
                .map(parcel -> {
                    if (itemStack != null && !itemStack.isEmpty()) {
                        for (String tagName : parcel.getEstate().getItemTagWhitelist()) {
                            ResourceLocation location = ResourceLocation.parse(tagName);
                            if (TagHelper.doesItemBelongToTag(itemStack.getItem(), location)) return true;
                        }
                        for (String itemName : parcel.getEstate().getItemWhitelist()) {
                            if (ModUtil.getName(itemStack.getItem()).equals(ResourceLocation.parse(itemName))) return true;
                        }
                    }
                    return (itemStack != null && !itemStack.isEmpty())
                            ? parcel.grantsAccess(playerId, itemStack)
                            : parcel.grantsAccess(playerId);
                })
                .orElse(true);
    }

    /**
     * Whether the player may use the block itself, ex. open a door. What the player holds does not matter:
     * a deed or a whitelisted item may be used on the land, but it does not open anything.
     */
    public static boolean hasInteractAccess(ServerPlayer player, ICoords coords, String dimension,
                                            BlockState state) {
        return resolveParcelCached(player, coords, dimension)
                .map(parcel -> {
                    ClaimMyLand.LOGGER.debug("[hasInteractAccess] block={}, coords={}, parcel={}, blockWhitelist={}",
                            ModUtil.getName(state.getBlock()), coords.toShortString(),
                            parcel.getName(), parcel.getEstate().getBlockWhitelist());

                    for (String tagName : parcel.getEstate().getBlockTagWhitelist()) {
                        if (TagHelper.doesBlockBelongToTag(state.getBlock(), ResourceLocation.parse(tagName))) {
                            ClaimMyLand.LOGGER.debug("[hasInteractAccess] ALLOWED via block-tag: {}", tagName);
                            return true;
                        }
                    }
                    for (String blockName : parcel.getEstate().getBlockWhitelist()) {
                        ClaimMyLand.LOGGER.debug("[hasInteractAccess] comparing block={} vs whitelist={}  match={}",
                                ModUtil.getName(state.getBlock()), blockName,
                                ModUtil.getName(state.getBlock()).equals(ResourceLocation.parse(blockName)));
                        if (ModUtil.getName(state.getBlock()).equals(ResourceLocation.parse(blockName))) {
                            ClaimMyLand.LOGGER.debug("[hasInteractAccess] ALLOWED via block-whitelist: {}", blockName);
                            return true;
                        }
                    }
                    return parcel.grantsAccess(player.getUUID());
                })
                .orElse(true);

    }

    /**
     * Returns true if the given player is blacklisted from claiming land within
     * the nation that encloses the given coordinates.
     * <p>
     * If no enclosing nation exists at the coordinates, returns false — there is
     * nothing to blacklist against.
     * </p>
     *
     * @param coords    the coordinates to check (typically the Foundation Stone position)
     * @param playerId  the claiming player's UUID
     * @param dimension the dimension string
     */
    public static boolean isBlacklistedFromNation(ICoords coords, UUID playerId,
                                                  String dimension) {
        return find(coords, dimension).stream()
                .filter(Parcel::isNation)
                .findFirst()
                .map(nation -> nation.getEstate() instanceof NationEstate ne
                        && ne.isBlacklisted(playerId))
                .orElse(false);
    }

    /**
     * Overload for call sites that already have the enclosing nation parcel resolved.
     * Avoids a redundant registry lookup.
     *
     * @param nationParcel  the enclosing nation parcel
     * @param playerId      the claiming player's UUID
     */
    public static boolean isBlacklistedFromNation(Parcel nationParcel, UUID playerId) {
        if (nationParcel == null || !nationParcel.isNation()) return false;
        return nationParcel.getEstate() instanceof NationEstate ne
                && ne.isBlacklisted(playerId);
    }

    /**
     * UUID-keyed variant — passes dimension through to {@link #resolveParcelAt}.
     *
     * @author Mark Gottschling on March 23, 2026
     */
    public static Optional<Parcel> resolveParcelCached(UUID playerId, ICoords coords,
                                                       String dimension) {
        Optional<ParcelRegionCache.CacheEntry> cached =
                REGION_CACHE.getIfContains(playerId, coords, dimension);
        if (cached.isPresent()) {
            Parcel cachedParcel = cached.get().getParcel();
            if (cachedParcel.getType().isLeaf()) {
                return Optional.of(cachedParcel);
            }
            return resolveParcelAt(coords, coords, dimension);
        }

        Optional<Parcel> resolved = resolveParcelAt(coords, coords, dimension);
        if (resolved.isPresent()) {
            REGION_CACHE.update(playerId, resolved.get());
        } else {
            REGION_CACHE.invalidatePlayer(playerId);
        }
        return resolved;
    }

    /**
     * ServerPlayer-keyed variant — passes dimension through to {@link #resolveParcelAt}
     * and syncs cache/wilderness packets.
     *
     * @author Mark Gottschling on March 23, 2026
     */
    public static Optional<Parcel> resolveParcelCached(ServerPlayer player, ICoords coords,
                                                       String dimension) {
        UUID playerId = player.getUUID();
        Optional<ParcelRegionCache.CacheEntry> cached =
                REGION_CACHE.getIfContains(playerId, coords, dimension);
        if (cached.isPresent()) {
            Parcel cachedParcel = cached.get().getParcel();
            if (cachedParcel.getType().isLeaf()) {
                return Optional.of(cachedParcel);
            }
            return resolveParcelAt(coords, coords, dimension);
        }

        Optional<Parcel> resolved = resolveParcelAt(coords, coords, dimension);
        if (resolved.isPresent()) {
            REGION_CACHE.update(playerId, resolved.get());
            CMLNetwork.syncCacheToPlayer(player, resolved.get());
        } else {
            REGION_CACHE.invalidatePlayer(playerId);
            CMLNetwork.syncWildernessToPlayer(player);
        }
        return resolved;
    }

    /**
     * Tick-path variant used exclusively by the HUD sync in ModEvents.onPlayerTick().
     *
     * Unlike resolveParcelCached(), this always goes to the BST to ensure the
     * least-significant (innermost) parcel is returned when the player is standing
     * inside nested parcels (e.g. a citizen parcel inside a nation).
     *
     * Sends CacheSyncPacket only when the resolved parcel changes, using the
     * parcel ID stored in REGION_CACHE as the change-detector.
     */
    public static void syncParcelToClient(ServerPlayer player, ICoords coords,
                                          String dimension) {
        UUID playerId = player.getUUID();
        Optional<ParcelRegionCache.CacheEntry> cached = REGION_CACHE.get(playerId);

        if (cached.isPresent() && cached.get().contains(coords, dimension)) {
            ParcelType cachedType = cached.get().getParcel().getType();
            if (cachedType == ParcelType.CITIZEN || cachedType == ParcelType.PLAYER) {
                return;
            }
        }

        Optional<Parcel> resolved = resolveParcelAt(coords, coords, dimension);
        UUID newId    = resolved.map(Parcel::getId).orElse(null);
        UUID cachedId = cached.map(e -> e.getParcel().getId()).orElse(null);

        if (!Objects.equals(newId, cachedId)) {
            if (resolved.isPresent()) {
                REGION_CACHE.update(playerId, resolved.get());
                CMLNetwork.syncCacheToPlayer(player, resolved.get());
            } else {
                REGION_CACHE.invalidatePlayer(playerId);
                CMLNetwork.syncWildernessToPlayer(player);
            }
        }
    }

    /**
     * Returns the parcel with the smallest area at the given coords in the given
     * dimension. Uses the BST directly rather than post-filtering.
     */
    public static Optional<Parcel> findLeastSignificant(ICoords coords, String dimension) {
        return findLeastSignificant(find(coords, dimension));
    }

    private static Optional<Parcel> findLeastSignificant(List<Parcel> parcels) {
        Parcel parcel = null;
        if (parcels.isEmpty()) {
            return Optional.empty();
        }
        else if (parcels.size() == 1) {
            parcel = parcels.get(0);
        } else {
            parcel = parcels.get(0);
            for (Parcel p : parcels) {
                if (p != parcel) {
                    // equal areas ie a citizen that fills its zone: the nested parcel wins
                    if (p.getArea() < parcel.getArea()
                            || (p.getArea() == parcel.getArea()
                            && ParcelType.isAllowedAncestor(parcel.getType(), p.getType()))) {
                        parcel = p;
                    }
                }
            }
        }
        return Optional.ofNullable(parcel);
    }

    /**
     * returns the most significant (largest area) parcel at coords,
     * optionally filtered by type. used to find the containing nation/zone parcel.
     */
    public static Optional<Parcel> findMostSignificant(ICoords coords, String dimension,
                                                       ParcelType... types) {
        return findMostSignificant(find(coords, dimension), types);
    }

    public static Optional<Parcel> findMostSignificant(List<Parcel> parcels, String dimension, ParcelType... types) {
        List<Parcel> filteredParcels = parcels.stream()
                .filter(p -> dimension.equals(p.getDimension()))
                .toList();
        return findMostSignificant(filteredParcels, types);
    }

    private static Optional<Parcel> findMostSignificant(List<Parcel> parcels, ParcelType... types) {
        Set<ParcelType> typeSet = Set.of(types);
        return parcels.stream()
                .filter(p -> typeSet.isEmpty() || typeSet.contains(p.getType()))
                .max(Comparator.comparingLong(Parcel::getArea));
    }

    public static List<UUID> getOwnerIds() {
        return PARCELS_BY_OWNER.keySet().stream().toList();
    }

    public static int size() {
        return PARCELS_BY_ID.size();
    }

    /**
     * not case-sensitive
     * @param name
     * @return
     */
    public static Optional<Parcel> findByName(String name) {
        return PARCELS_BY_ID.values().stream().filter(p -> p.getName().equalsIgnoreCase(name)).findFirst();
    }

    public static void transferParcelOwnership(ServerLevel level, Parcel parcel, UUID newOwnerUuid) {
        // a nation's zones, citizens and unused citizen deeds refer to the id of its estate, so that estate must be kept
        if (parcel.isNation() && parcel.getEstate().findParcels().size() == 1) {
            EstateRegistry.transfer(level, parcel.getEstate(), newOwnerUuid);
            return;
        }

        // unregister parcel
        ParcelRegistry.unregisterParcel(level, parcel);

        // save old estate
        Estate oldEstate = parcel.getEstate();
        // create new estate and update parcel
        Estate estate = EstateTypeRegistry.create(parcel.isNation() ? EstateTypeRegistry.NATION_ESTATE_TYPE : EstateTypeRegistry.ESTATE_TYPE);
        estate.setOwnerId(newOwnerUuid);
//        estate.setName(oldEstate.getName());
        // NOTE do NOT setName() to the oldEstate name. that can cause duplicates in the EstateRegistry.
        // generate a unique name for the split-off estate. Suggestion providers key on
        // estate name, so reusing the old name causes two estates to collapse to one
        // entry in command suggestions. defaultName(ownerId) uses the authoritative
        // PlayerRegistry counter and is collision-free by construction.
        estate.setName(estate.defaultName(level, estate.getOwnerId()));
        estate.setParcelType(oldEstate.getParcelType());
        estate.setRelinquished(false);

        parcel.setEstate(estate);

        // re-register parcel
        ParcelRegistry.register(level, parcel);
    }

    /**
     * returns true if fire spread should be cancelled at the given coords.
     * checks the server-wide config first, then the estate-level property.
     */
    public static boolean isFireSpreadPrevented(ICoords coords, BlockState state,
                                                String dimension) {
        if (!Config.SERVER.protection.preventFireSpread.get()) return false;
        if (!state.is(ModTags.Blocks.FIRE_BLOCKS)) return false;
        return findLeastSignificant(coords, dimension)
                .map(parcel -> parcel.getEstate().isPreventFireSpread())
                .orElse(false);
    }

    /**
     * Whether a piston may move a block from or to a position, or put its arm there. It acts for the owner
     * of the land it stands on. On open land it has no owner, so it may not touch any parcel.
     */
    public static boolean isPistonAllowed(ICoords piston, ICoords moved, String dimension) {
        Optional<Parcel> target = findLeastSignificant(moved, dimension);
        if (target.isEmpty()) return true;
        return findLeastSignificant(piston, dimension)
                .map(own -> own.getId().equals(target.get().getId())
                        || target.get().grantsAccess(own.getOwnerId()))
                .orElse(false);
    }

    // new methods should replace repeated code elsewhere
    public static void registerOwner(Parcel parcel) {
        PARCELS_BY_OWNER.computeIfAbsent(parcel.getOwnerId(), k -> new ArrayList<>())
                .add(parcel);
    }

    public static void registerFriends(Parcel parcel) {
        if (ObjectUtils.isNotEmpty(parcel.getEstate().getPlayerWhitelist())) {
            // add to parcels_by_friends
            parcel.getEstate().getPlayerWhitelist().forEach(friend ->
                    PARCELS_BY_FRIENDS.computeIfAbsent(friend, k -> new ArrayList<>())
                            .add(parcel)
            );
        }
    }

    /**
     * Resolves the least-significant parcel at the given coordinates within the
     * specified dimension.
     */
    private static Optional<Parcel> resolveParcelAt(ICoords coords1, ICoords coords2,
                                                    String dimension) {
        List<IInterval<UUID>> intervals =
                findRaw(coords1, coords2, false, true, dimension);
        if (intervals.isEmpty()) return Optional.empty();
        return findLeastSignificant(getAsParcels(intervals));
    }

    /**
     * Determines the visual conflict state for a proposed parcel placement.
     * Returns 1 (conflict) or 0 (no conflict). Used client-side for border colour.
     *
     * Mirrors the rules in Parcel.handleClaim() so the preview border always
     * matches the actual claim outcome.
     *
     * Rule 1  — Direct box overlap:
     *   Hierarchical overlaps (ancestor/descendant) are only valid when fully
     *   contained — failing containment counts as a conflict.
     *   Same-owner same-type siblings may touch but not overlap.
     *   All other overlaps are conflicts.
     *
     * Rule 2  — Bidirectional buffer conflict (siblings exempt):
     *   2a. Existing parcel's buffer zone reaches into the proposed box.
     *   2b. Proposed parcel's own buffer zone reaches into existing parcel boxes.
     *
     * @param proposedBox     the box of the parcel being evaluated
     * @param ownerId         the owner of the parcel being evaluated
     * @param excludeParcelId parcel id to exclude from results (the parcel itself)
     * @param placingType     the type of the parcel being evaluated
     * @param dimension       the dimension string
     * @return 1 if in conflict, 0 if clear
     */
    public static int resolveConflictState(Box proposedBox, UUID ownerId,
                                           UUID excludeParcelId, ParcelType placingType,
                                           String dimension) {

        // Reclaim exemption: if the proposed box exactly matches an existing
        // relinquished Citizen, this is a reclaim — not a new claim. The reclaim
        // re-uses the existing geometry verbatim via transferParcelOwnership(),
        // which means no overlap or buffer state can change. canPlaceAt has
        // already validated the placing player's eligibility at Foundation Stone
        // placement time, so we can return 0 (no conflict) unconditionally.
        //
        // Without this exemption, the buffer/inflated checks below would
        // incorrectly flag adjacent same-owner siblings of the relinquished
        // Citizen as conflicts (because the placing player is now a different
        // owner, breaking the same-owner sibling exception). The result was a
        // red preview followed by a successful commit — a misleading lie.
        if (excludeParcelId != null) {
            Optional<Parcel> excluded = findByParcelId(excludeParcelId);
            if (excluded.isPresent()
                    && excluded.get().isCitizen()
                    && excluded.get().getEstate().isRelinquished()
                    && excluded.get().getMinCoords().equals(proposedBox.getMinCoords())
                    && excluded.get().getMaxCoords().equals(proposedBox.getMaxCoords())) {
                return 0;
            }
        }

        // ── Rule 1: direct box overlap ────────────────────────────────────────
        List<Parcel> directOverlaps = find(proposedBox, dimension).stream()
                .filter(p -> !p.getId().equals(excludeParcelId))
                .toList();

        ClaimMyLand.LOGGER.debug("resolveConflictState: parcelId={} type={} proposedBox={} dimension={} directOverlaps={}",
                excludeParcelId,
                placingType,
                proposedBox,
                dimension,
                directOverlaps.stream()
                        .map(p -> p.getId() + ":" + p.getType() + ":" + p.getOwnerId())
                        .toList());

        for (Parcel existing : directOverlaps) {
            boolean hierarchical = ParcelType.isAllowedAncestor(existing.getType(), placingType)
                    || ParcelType.isAllowedDescendant(existing.getType(), placingType);

//            if (hierarchical) {
//                // valid only when fully contained
//                if (!ModUtil.contains(existing.getBox(), proposedBox)) return 1;
//                continue;
//            }
            if (hierarchical) {
                boolean ancestorContainsPlacing =
                        ParcelType.isAllowedAncestor(existing.getType(), placingType)
                                && ModUtil.contains(existing.getBox(), proposedBox);
                boolean placingContainsDescendant =
                        ParcelType.isAllowedDescendant(existing.getType(), placingType)
                                && ModUtil.contains(proposedBox, existing.getBox());
                if (!ancestorContainsPlacing && !placingContainsDescendant) return 1;
                continue;
            }

            if (ParcelConflictResolver.isConflict(placingType, existing.getType(),
                    ownerId, existing.getOwnerId())) {
                return 1;
            }

            // same-owner same-type sibling: touching ok, overlap is a conflict
            if (ModUtil.overlaps(proposedBox, existing.getBox())) return 1;
        }

        // ── Rule 2: bidirectional buffer conflict ─────────────────────────────
        // Rule 2a: existing parcels whose buffer zones reach into the proposed box
        List<Parcel> bufferOverlaps = findBuffer(proposedBox, dimension).stream()
                .filter(p -> !p.getId().equals(excludeParcelId))
                .toList();

        // Rule 2b: proposed parcel's own buffer zone reaches into existing parcel boxes
        int placingBuffer = getBufferSizeForType(placingType);
        List<Parcel> inflatedOverlaps = placingBuffer > 0
                ? find(ModUtil.inflate(proposedBox, placingBuffer), dimension).stream()
                  .filter(p -> !p.getId().equals(excludeParcelId))
                  .toList()
                : List.of();

        ClaimMyLand.LOGGER.debug("resolveConflictState: bufferOverlaps={} inflatedOverlaps={}",
                bufferOverlaps.stream()
                        .map(p -> p.getId() + ":" + p.getType())
                        .toList(),
                inflatedOverlaps.stream()
                        .map(p -> p.getId() + ":" + p.getType())
                        .toList());

        boolean bufferConflict =
                bufferOverlaps.stream().anyMatch(p ->
                        ParcelConflictResolver.isConflict(placingType, p.getType(),
                                ownerId, p.getOwnerId()))
                        || inflatedOverlaps.stream().anyMatch(p ->
                        ParcelConflictResolver.isConflict(placingType, p.getType(),
                                ownerId, p.getOwnerId()));

        ClaimMyLand.LOGGER.debug("resolveConflictState: parcelId={} bufferConflict={} detail_buffer={} detail_inflated={}",
                excludeParcelId,
                bufferConflict,
                bufferOverlaps.stream()
                        .map(p -> p.getId() + ":" + p.getType() + ":conflict=" +
                                ParcelConflictResolver.isConflict(placingType, p.getType(),
                                        ownerId, p.getOwnerId()))
                        .toList(),
                inflatedOverlaps.stream()
                        .map(p -> p.getId() + ":" + p.getType() + ":conflict=" +
                                ParcelConflictResolver.isConflict(placingType, p.getType(),
                                        ownerId, p.getOwnerId()))
                        .toList());

        return bufferConflict ? 1 : 0;
    }


    private static int getBufferSizeForType(ParcelType type) {
        return switch (type) {
            case NATION -> Config.SERVER.general.nationParcelBufferRadius.get();
            case PLAYER, CITIZEN -> Config.SERVER.general.parcelBufferRadius.get();
            default -> 0;
        };
    }

    // -------------------------------------------------------------------------
    // Private helper — normalise null dimension to DEFAULT_DIMENSION
    // -------------------------------------------------------------------------

    /**
     * Returns {@code dim} if non-null, otherwise {@link CoordsInterval#DEFAULT_DIMENSION}.
     * Mirrors {@link CoordsInterval#effectiveDimension(String)} for use inside
     * ParcelRegistry before constructing intervals.
     */
    private static String effectiveDimension(String dim) {
        return CoordsInterval.effectiveDimension(dim);
    }

    // expose a detached parcel list
    public static List<Parcel> getParcels() {
        return new ArrayList<>(PARCELS_BY_ID.values());
    }
}
