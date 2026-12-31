# Original SkyHanni backend

SkyHanni 9.10.0, commit `d7b54f35f2b73673e173a33a7d4aa4d4162bed30`.
Copyright SkyHanni contributors. [Original source](https://github.com/SkyHanniStudios/SkyHanni/tree/d7b54f35f2b73673e173a33a7d4aa4d4162bed30).

`upstream-source-9.10.0.zip` contains the complete, unmodified corresponding source and build
files. File-level copyright and license notices remain intact. The root
upstream license is LGPL 2.1. Slate's sources JAR includes this directory and
the integration builder; binary JARs include the licenses and notices.

`tools/backend/BackendBuilder.java` packages the official Minecraft-specific
release binary, verifies its SHA-256 checksum, and relocates its namespace,
resources and mod ID. The backend uses `config/slate_backend` and its own data
directory. It retains the original pricing services, profile storage and loot
logic. Original feature classes are checked against mechanically relocated
input bytes. Nine framework/data classes receive integration hooks: LoadedModules,
EventListeners.Listener, SkyHanniTracker, ConfigManager, CommandRegistrationEvent,
ConfigGuiManager, SlayerApi, ChatUtils and SkyHanniItemTracker. The tracker framework
also supports early display-only receipts from confirmed local item-pickup packets.
Original saved data and loot events remain unchanged; later inventory/sack reports
replace those early display amounts. Receipts expire after 30 seconds and are cleared
on profile/world changes. No pickup is inferred from an item merely disappearing.
Bundled feature messages use Slate's
chat prefix; source credits, licenses and upstream references remain intact.
SlayerApi preserves the original slayer-area filters
with the user-requested Stronghold exclusion; the rest is byte-verified against
upstream after relocation. The full upstream settings command is removed, and
incidental attempts to open it return to Slate's settings instead.

The allowlist is `src/main/resources/skyhanni-features.json`. The build verifies
every selected module and config toggle against the pinned binary.
`slate-backend-audit.json` in the nested backend records its input checksum
and included/excluded registry. The original updater is excluded; Slate
releases provide backend updates.

## Rebuilding

Use Java 25 and `tools/build-supported.ps1`. `prepareSkyHanniBackend` downloads
the pinned official binary if absent from `.gradle/slate-backend-cache`, checks
its hash and applies the integration. To modify original feature logic, build
the corresponding source archive for your Minecraft target and update the
input/checksum in the builder. The nested backend JAR is separately replaceable.
Slate adds no restriction on debugging modifications to the LGPL component.

## Controls

**Inventory** controls attribute shards, including disabled-shard highlights;
item/chest values, including chest-hover slot highlights; and Superpairs
rare-book alerts/highlights. Craft Material Collector uses the original recipe
ingredient aggregation, prices, shopping-list controls and quantity multipliers;
its independent `inventory.bazaar.craftMaterialsFromBazaarPosition` is editable
through the HUD editor. **Render** includes Deployable Display and Flare
Display. **Slayer** includes Slayer Items on Ground.

**Trackers -> Profit Trackers -> Manage Trackers** contains all 24 original
money/drop trackers: Corpse, Crop Fever, Crystal Nucleus, Dark Monolith, Diana,
Draconic Sacrifice, Dragon, Ender Node, Experiments, Fishing, Foraging, Fossil
Excavation, Frozen Treasure, Ghost, Gifts, Hunting, Inferno Minions, Pests,
Powder, Rare Crop, Shiny Orbs, Slayer, Timite and Vermin. Pure counters such as
Sea Creature count and Beach Ball count are outside this profit-tracker list.
Each tracker has a separate HUD position and scale. Slayer has six individual
controls (Revenant, Tarantula, Sven, Voidgloom, Inferno and Vampire), all available
before discovery. Each slayer has its own layout across tiers; the original
tier-specific loot storage is retained. Existing shared toggles and layouts
are migrated without discarding the original values.
Slayer tracking and dropped-item labels use the original named slayer areas,
rather than the whole island. The 1.18 island-wide override is removed, including
from saved configurations. Slayer Items on Ground exposes the original minimum
value filter (50,000 coins by default; set zero to include cheap drops).
Stronghold is excluded from both tracking and ground labels. Smoldering Tomb
and The Wasteland remain valid Inferno areas; other slayer-area rules are retained.
All utility and tracker HUDs are available in `/slate hud` before discovery.
Deployable Display, Deployable Reminder, Flare Display, Attribute Shard Helper,
Hunting Box Value, Estimated Chest Value, Estimated Item Value, Craft Material Collector and Experiment
Display each edit their own original config Position. Saved layouts are reapplied
at startup without replacing captured Position references. Inventory/world
highlights remain attached to their slots/entities rather than screen coordinates.

Trackers start disabled; enable those you use. Selected utility displays start
enabled. Unrequested feature toggles are disabled and unrelated feature modules
are not registered. Disabled selected features skip hot event callbacks while
repository/configuration/world reset events continue. Shared original services
remain available for pricing and persistence. Actual FPS improvements require
in-game profiling and cannot be established by headless checks.
Dependency selection follows called methods through data/utilities and Kotlin
callbacks, including the event handlers that produce a helper's state. It stops
at registry/config/event-dispatch hubs instead of pulling in the full feature set.

Runtime requirements: Java 25, Fabric Loader >=0.20.1 and Fabric API
>=0.161.0+26.2 or >=0.168.0+26.3. The backend, Fabric Language Kotlin, Hypixel
Mod API and original render-chest dependency are nested in Slate.
