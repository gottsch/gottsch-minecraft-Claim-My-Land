# Claim My Land — NeoForge 1.21.1 Project Knowledge

## Project Overview

**Claim My Land (CML)** is a NeoForge 1.21.1 land-claiming mod. Players place a Foundation
Stone, then commit a Deed to create a Parcel. Parcels are grouped into Estates. Estates control
ownership and whitelists. Parcels represent physical space. Full command suite under `/cml` (owner)
and `/cml-ops` (server ops).

**Current released version:** 2.9.0  
**Mod ID:** `claimmyland`  
**Requires:** GottschCore NeoForge v2.6+  
**Build:** `./gradlew build` → `build/libs/claimmyland-*.jar`

---

## Architecture at a Glance

### Core Data Model

```
Nation Estate  (1)──►(n) Nation Parcels
  └── Zone Estate    (1)──►(n) Zone Parcels
        └── Citizen Estate (1)──►(n) Citizen Parcels
Player Estate  (1)──►(n) Player Parcels  (standalone, outside Nations)
```

- **Parcel** — physical bounding box in world space + dimension string
- **Estate** — ownership, whitelists, flags (autoWhitelist, preventFireSpread, relinquished, etc.)
- **NationalizedParcel** — interface for Zone and Citizen parcels that belong to a Nation

### Key Server-Side Classes

| Class | Role |
|---|---|
| `ParcelRegistry` | BST-backed spatial index; all parcel lookups go through here |
| `EstateRegistry` | UUID → Estate map; `getAll()` iterates all estates |
| `ParcelChunkIndex` | O(1) pre-filter; chunk → claimed? check before touching BST |
| `ModEvents` | All game event handlers (block break/place/interact, entity, tick) |
| `CommandHelper` | Shared save/load, player UUID resolution, estate lookup helpers |
| `CMLNetwork` | All S→C packet sends (parcel sync, cache sync, border visibility) |

### Key Client-Side Classes

| Class | Role |
|---|---|
| `ClientParcelCache` | Volatile snapshot of the parcel the local player is currently in |
| `ClientParcelRegistry` | All parcels synced to this client; used for border rendering and JM |
| `ClientParcel` | Immutable record: parcel data as received from the server |
| `ParcelBorderRenderer` | Quad-tube wireframe borders, rendered via `RenderLevelStageEvent` |
| `ClientEvents` | Client-side event guards (block break/place instant cancel) |

### Networking

All packets are `CustomPacketPayload` with `StreamCodec`. Registered in `CMLNetwork` via
`RegisterPayloadHandlersEvent`.

| Packet | Direction | Purpose |
|---|---|---|
| `CacheSyncPacket` | S→C | Current parcel the player is standing in (drives HUD + client-side protection) |
| `SyncParcelPacket` | S→C | One parcel's full data (claim, rename, border toggle) |
| `SyncAllParcelsPacket` | S→C | Full registry resync on login / dimension change |
| `RemoveParcelPacket` | S→C | Demolish notification |
| `BorderVisibilityPacket` | S→C | Show/hide border wireframe for a parcel |
| `ServerConfigSyncPacket` | S→C | Selected server config values (buffer radii, flags) |

### Protection Flow

**Block interaction (server side):**
1. `ParcelChunkIndex.isChunkClaimed()` — O(1) exit if no parcels in chunk
2. Config / ops bypass check
3. Dimension guard
4. `ParcelRegistry.hasInteractAccess()` (or `hasAccess()`) — block-tag → block → item-tag → item → `grantsAccess` (owner + player whitelist)
5. Cancel event if denied

**Block interaction (client side):**
- `ClientEvents.onBlockBreak` / `onBlockPlace` — instant cancel via `ClientParcelCache.isProtected()` (pure bounds check, no ownership awareness) — eliminates break animation glitch
- **No** client-side cancel for `RightClickBlock` — removing that handler fixed modded doors (v2.8)

**`hasInteractAccess` vs `hasAccess`:**
- `hasInteractAccess(5-arg)` — block context: checks block-tag → block → item-tag → item → `grantsAccess`
- `hasInteractAccess(4-arg)` — item context (no BlockState): checks item-tag → item → `grantsAccess`
- `hasAccess` — ownership only: owner + player whitelist; used for break/place events

---

## Standing Rules

### NBT Backwards Compatibility
**Always** guard new NBT fields with `tag.contains("fieldName")`. New fields must never break
loading of existing saves that don't have them. This is non-negotiable.

### Debug Logging
Temporary `LOGGER.debug(...)` lines for investigations must be removed (or re-commented) before
shipping. Pattern: `ClaimMyLand.LOGGER.debug("[handlerName] ...")`.

### Event Side Guards
- Server handlers in `ModEvents`: always check `event.getLevel().isClientSide()` or
  `event.getEntity().level().isClientSide()` and return early.
- Client handlers in `ClientEvents`: always check `!event.getLevel().isClientSide()` and return.
- Mixin `@Inject` with `ci.cancel()`: **must** have `cancellable = true` on the annotation.

### Client-Side Interaction Handling
**Do not** cancel `PlayerInteractEvent.RightClickBlock` on the client. Doing so prevents
`ServerboundUseItemOnPacket` from being sent, breaking modded blocks that use `useItemOn()`
(ManyIdeasDoors, Create, etc.). Let the server-side handler in `ModEvents` do the protection.

### Consumables (Food / Potions)
`onPlayerInteractItem` must never block items with `UseAnim.EAT` or `UseAnim.DRINK`.
Consumables only affect the consuming player — they are never parcel-relevant.

### Persistence
Always save via `CommandHelper.save(level)`. This resolves to the Overworld `ServerLevel`
internally, which is where `PersistedData` / `ParcelRegistry` NBT lives. Never pass the
calling player's current level directly to `PersistedData.get()`.

---

## Version History (brief)

| Version | Key Additions |
|---|---|
| 2.9.0 | Whitelist `clear` (all 7 types) with confirm prompt; `/cml-ops backup list/load`; backup persistence rewrite (world-specific path, GSON polymorphic adapters, `Box.save/load` key fix) |
| 2.8.0 | Auto-whitelist command; modded-door client-cancel fix; food/potion consumption fix |
| 2.7.0 | Parcel/estate rename (sign, iron/gold name tags); `/cml-ops opslist`; enderpearl protection; deed loot |
| 2.6.0 | JM fullscreen tooltip fix; Citizen deed Nation name tooltip; PlacementResult enum; misc conflict fixes |
| 2.5.1 | Cold-start red borders; overlapping sibling claim prevention; placement block preservation |
| 2.5.0 | Backup hot-reload; fireworks; Foundation Stone centering; farmland trample; chorus fruit; CML OpsList; deed loot |
| 2.4.0 | Multi-dimension; parcel entry title; Foundation Stone particles; celebration effects; nation blacklist |
| 2.3.0 | JM hover tooltip; JM buffer overlay; JM conflict colors; quad-tube wireframe; interactive chat buttons; on-demand backup |
| 2.2.0 | Visual border renderer; JM Foundation Stone preview; fire spread prevention; spaces in names |
| 2.1.0 | JourneyMap integration; parcel HUD; client-side caching; unique estate names; chunk-index pre-filter |
| 2.0.0 | Estate system; tag-based whitelists; rolling JSON backup |

---

## Backup Persistence

### File location
- Backups live under `<world>/data/claimmyland/parcels_<timestamp>.json`.
  Path is captured in `ServerStartingEvent` from `server.getWorldPath(LevelResource.ROOT)` and
  stored as `ClaimMyLand.serverDataPath`. Never hardcode `world/...` paths — single-player and
  dedicated server use different working directories.
- `RollingJsonSaver` is reconstructed in `ClaimMyLand.reinitBackup()` on startup and on
  `ModConfigEvent.Reloading`, so config changes take effect without a restart.

### Serialization (`ParcelGson`)
- All parcel JSON is written/read through the same `Gson` built by `ParcelGson.create()`.
- Registered TypeAdapters / Deserializers:
  - `UUID` → plain hyphenated string (matches GSON default; **don't** assume `{mostSigBits, leastSigBits}`).
  - `ICoords` → `{x, y, z}`; deserialized via `Coords.EMPTY.load(CompoundTag)`.
  - `Box` → `{min: {x,y,z}, max: {x,y,z}}`. **The keys must be `"min"` and `"max"`** — that's
    what `gottschcore.Box.save()` / `Box.load()` use. Using any other names causes
    `Box.load()` to return `Box.EMPTY = Box(Coords(0,-255,0), Coords(0,-255,0))`, which silently
    corrupts every restored coordinate by -255 on Y. The reader accepts the legacy
    `"minCoords"` / `"maxCoords"` keys for backups written before the fix.
  - `Parcel` (interface) → polymorphic on the `"type"` field via `ParcelTypeRegistry.create(...)`;
    re-dispatches via `context.deserialize(json, concrete.getClass())` so reflection handles all
    other fields automatically. Adding a new field to a `Parcel` subtype Just Works — no adapter
    update needed.
  - `Estate` (interface) → `NationEstateContext` if the JSON has `"accessType"`, else `EstateContext`.
  - `NationEstate` (interface) → always `NationEstateContext`.

### Restore order (`BackupSubCommand.executeLoadConfirmed`)
1. Clear `EstateRegistry` and `ParcelRegistry`.
2. Sort parcels with `NATION` first, so each Citizen/Zone parcel can resolve its
   estate against an already-registered `NationEstate`.
3. For each parcel:
   - Deduplicate `parcel.estate` against `EstateRegistry` (reuse existing if same id).
   - **Re-link** `NationalizedParcel.nationEstate` against `EstateRegistry` so all
     parcels in a Nation share the same `NationEstate` instance — this mirrors
     `NationalizedParcel.loadNationEstate(tag)` on the NBT load path and is required
     so live access-type changes propagate.
   - Register the parcel.
4. `CommandHelper.save(level)` to persist the restored state.
5. `CMLNetwork.syncAllParcelsToPlayer(...)` for every online player.

### Standing rule
**Don't assume GSON default reflection lines up with `gottschcore` NBT keys.** When adding a
`TypeAdapter` for a gottschcore class, decompile or read the class's `save()`/`load()` methods
to get the exact key names; the field name and the NBT key are usually different.

---

## Planned: v2.10.0

_(empty — capture upcoming work here as it's scoped)_
