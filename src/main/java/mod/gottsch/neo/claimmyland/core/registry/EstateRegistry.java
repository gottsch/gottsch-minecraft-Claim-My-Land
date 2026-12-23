package mod.gottsch.neo.claimmyland.core.registry;

import mod.gottsch.neo.claimmyland.core.estate.Estate;
import mod.gottsch.neo.claimmyland.core.network.CMLNetwork;
import mod.gottsch.neo.claimmyland.core.parcel.Parcel;
import net.minecraft.server.level.ServerLevel;

import java.util.*;
import java.util.stream.Collectors;

/**
 * @author by Mark Gottschling on 1/28/2026
 */
public class EstateRegistry {
    /*
     * map of estates by id
     */
    private static final Map<UUID, Estate> ESTATES_BY_ID = new HashMap<>();
    /*
     * map of estates by owner id. convenience map
     */
    private static final Map<UUID, Set<Estate>> ESTATES_BY_OWNER = new HashMap<>();
    /*
     * map of estates by friend's id. a friend is a player who is listed in a estate's friends (player) whitelist.
     */
    private static final Map<UUID, Set<Estate>> ESTATES_BY_FRIENDS = new HashMap<>();

    public EstateRegistry() {

    }

    public static synchronized void clear() {
        ESTATES_BY_ID.clear();
        ESTATES_BY_OWNER.clear();
        ESTATES_BY_FRIENDS.clear();
    }

    public static synchronized void register(Estate estate) {
        ESTATES_BY_ID.put(estate.getId(), estate);
        if (estate.getOwnerId() != null) {
            ESTATES_BY_OWNER.computeIfAbsent(estate.getOwnerId(), mapper -> new HashSet<>()).add(estate);
        }
        estate.getPlayerWhitelist().forEach(friend -> {
            ESTATES_BY_FRIENDS.computeIfAbsent(friend, mapper -> new HashSet<>()).add(estate);
        });
    }

    /**
     * removes an estate from all registries.
     * the owner and friends maps are searched by estate id, because the estate's owner or friends may have changed
     * since it was registered.
     */
    public static synchronized void unregister(Estate estate) {
        ESTATES_BY_OWNER.values().forEach(estates -> estates.removeIf(e -> e.getId().equals(estate.getId())));
        ESTATES_BY_FRIENDS.values().forEach(estates -> estates.removeIf(e -> e.getId().equals(estate.getId())));
        ESTATES_BY_ID.remove(estate.getId());
    }

    public static Optional<Estate> get(UUID estateId) {
        return Optional.ofNullable(ESTATES_BY_ID.get(estateId));
    }

    /** returns a cloned set ie changes to the set will not update the registry. */
    public static Set<Estate> getAll() {
        return new HashSet<>(ESTATES_BY_ID.values());
    }

    public static Set<Estate> findByOwner(UUID ownerId) {
        return ESTATES_BY_OWNER.getOrDefault(ownerId, Collections.emptySet());
    }

    /**
     * retrieves a set of all estates by friend
     */
    public static Set<Estate> findByFriend(UUID id) {
        Set<Estate> estates = ESTATES_BY_FRIENDS.get(id);
        return estates == null ? Collections.emptySet() : estates;
    }

    public static List<UUID> getOwnerIds() {
        return ESTATES_BY_OWNER.keySet().stream().toList();
    }

    /**
     * transfers an estate with all its parcels to a new owner, and notifies nearby clients.
     */
    public static void transfer(ServerLevel level, Estate estate, UUID newOwnerUuid) {
        transfer(estate, newOwnerUuid).forEach(parcel -> CMLNetwork.syncParcelToTrackingPlayers(level, parcel));
    }

    /**
     * transfers an estate with all its parcels to a new owner.
     * the estate keeps its id, name and access type; the whitelists, blacklist and flags of the previous owner are
     * reset. the zones of a nation always belong to the nation's owner, so they are transferred too.
     *
     * @return all the parcels that changed owner
     */
    public static synchronized Set<Parcel> transfer(Estate estate, UUID newOwnerUuid) {
        UUID oldOwnerUuid = estate.getOwnerId();
        Set<Parcel> parcels = estate.findParcels();

        parcels.forEach(ParcelRegistry::unregisterParcel);
        estate.changeOwner(newOwnerUuid);
        parcels.forEach(ParcelRegistry::register);

        Set<Parcel> transferred = new HashSet<>(parcels);
        if (estate.isNation()) {
            ParcelRegistry.findAllByNationEstateId(estate.getId()).stream()
                    .map(Parcel::getEstate)
                    .filter(tenant -> tenant.isZone() && Objects.equals(tenant.getOwnerId(), oldOwnerUuid))
                    .collect(Collectors.toSet())
                    .forEach(zone -> transferred.addAll(transfer(zone, newOwnerUuid)));
        }
        return transferred;
    }

    public static boolean hasName(String name) {
        return ESTATES_BY_ID.values().stream()
                .anyMatch(estate -> estate.getName().equalsIgnoreCase(name));
    }

    public static Optional<Estate> findByName(String name) {
        return ESTATES_BY_ID.values().stream()
                .filter(estate -> estate.getName().equalsIgnoreCase(name))
                .findFirst();
    }

    /**
     * returns all Nation estates, derived directly from the primary estate store.
     */
    public static List<Estate> findNations() {
        return ESTATES_BY_ID.values().stream()
                .filter(Estate::isNation)
                .collect(Collectors.toList());
    }

    /**
     * convenience overload - get a single nation estate by its ID.
     */
    public Optional<Estate> findNationById(UUID estateId) {
        Estate estate = ESTATES_BY_ID.get(estateId);
        if (estate != null && estate.isNation()) {
            return Optional.of(estate);
        }
        return Optional.empty();
    }

    public static Optional<Estate> findNationByName(String name) {
        return ESTATES_BY_ID.values().stream()
                .filter(Estate::isNation)
                .filter(estate -> estate.getName().equalsIgnoreCase(name))
                .findFirst();
    }
}