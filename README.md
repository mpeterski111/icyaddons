# icyaddons

Compact three-column settings: categories on the left, modules in the middle,
and the selected module's settings on the right. Click a module name to inspect
it; use its switch to toggle it. Each column scrolls independently. GUI labels
are lowercase, while text fields keep the text and capitalization you enter.
The menu logo uses an ice-blue-to-blue fade, without brackets. The same fade
colors the whole chat prefix, including its brackets. A native small font avoids
scaling down larger glyphs. All nine categories fit in the standard compact menu.
The new dark icy theme is applied once on upgrade; other themes remain available.

The **style** button next to **theme** supports a local animated GIF background, with
opacity and dimming controls, clipped inside the menu panel. Set its path, enable it, then use **reload background**
after replacing the file. Relative paths start in Minecraft's `config` directory;
the default is `config/icyaddons/background.gif`. GIFs load away from the render
thread at client startup and reuse the decoded frames on every menu open. Playback
and texture uploads stop when the menu closes; its GPU texture is released. Only
one animation is cached (up to 48 MiB), cleared when disabled or explicitly reloaded.
Personal backgrounds stay local and are not included in release JARs.

**dungeons -> insta clear alert** uses ricedotwho's dtMap blood-rush rule:
after dungeon start, a rush room jumps from unopened/undiscovered directly to
cleared/green; Fairy rooms and ordinary discovered-to-cleared transitions are
excluded. Sends `[icyaddons] room insta cleared` to party chat. Credits and the
BSD license are included; dtMap itself is not required.

Cocoon Display enables both SkyHanni's contained-mob name and hatch timer.

**inventory -> craft material collector** shows SkyHanni's original ingredient
list and estimated prices in the recipe view, including its shopping-list button
and quantity multipliers. Move and resize it through the feature's Move / Size
button or the HUD editor. The original SkyHanni implementation is bundled unchanged.

**slayer esp** combines boss and miniboss highlights; **slayer spawn alerts**
combines both spawn titles. **floor 7 -> storm** combines the timer and alerts.
Each entry keeps independent feature toggles and original settings; use
**settings for** to select which feature to edit. The module switch toggles both.

**render -> array list** shows enabled modules with the same blue fade as the
icyaddons branding, sorted by rendered width. Move it in the HUD editor and scroll
to resize it, or use its size slider. Background and text shadow are optional.

Selected original SkyHanni features are bundled with source credits and licenses.
Use **Inventory** for attribute shards, inventory/chest highlights, item/chest
values and experiment alerts; **Render** for deployables and flares; and
**Slayer** for Slayer Items on Ground. **Trackers -> Profit Trackers** manages
all 24 original profit/drop trackers, with separate draggable displays and sizes.
Slayer profits have individual Revenant, Tarantula, Sven, Voidgloom, Inferno and
Vampire toggles and layouts in that menu. Each slayer keeps its tier-specific
loot data from the original backend; its tiers use the same slayer layout.
Slayer trackers appear and collect drops only in their original slayer areas,
not across the entire island.
Stronghold is excluded; Inferno tracking remains enabled in Smoldering Tomb and The Wasteland.
Confirmed local slayer pickups appear in the profit display before batched sack
reports arrive. The original backend still owns saved totals; early display
amounts merge with its inventory/sack updates. Drops without an earlier pickup
packet use the original reporting path.
Fresh ground loot around your own boss can appear as a display preview during the
fight, before delayed quest-complete chat. Each drop is attributed to the nearest
boss owner; ambiguous drops wait for pickup confirmation. Item metadata and pickup
packets are handled in order, including bundled packets. Partial pickups and
another player collecting the stack are reconciled without adding the loot twice.
All added HUDs are in `/slate hud`, including deployables, flares, both attribute
displays, item/chest values, the experiment display and every profit tracker.
Choose a display in the preview selector, drag to move, scroll to resize, and
press Esc to save. Each feature also has a direct Move / Size action.
Trackers start disabled so you can enable those you use. Invincibility timers
and their proc title also have independent position/size controls.

These releases require Fabric Loader **0.20.1+** and Fabric API
**0.161.0+26.2** / **0.168.0+26.3**. Kotlin and Hypixel Mod API are bundled.
See [the integration notes](third_party/skyhanni/README.md) for the full feature
list, source, credits and performance limits.

Client utilities for Hypixel SkyBlock on Minecraft **26.2 and 26.3**, using
Fabric and Java 25.

- `/icyaddons` opens module settings.
- `/icyaddons hud` edits HUD positions.
- `/icyaddons macros` edits chat macros and their bindings.
- `/icy`, `/slate`, `/pu` and `/pa` remain shortcuts for existing bindings.

**Dungeon -> Thrower List** replaces Party Kick with Skyblock Thrower List by
**ivyig**. Use `/stl` (or `/sl`) to manage, check, share, import and export entries.
Auto kick, announced reasons, Party Finder warnings/join confirmation and sounds
have their original individual controls. The previous Slate kick list is imported
once and kept on disk. See [credits](CREDITS.md).

**Dungeons -> Party Whitelist** adds and removes players from the GUI. Enter an
IGN and click **Add player**, or choose a **Whitelisted player** and click
**Remove selected player**. Names are matched without case sensitivity and saved
in `config/slate-party-whitelist.json`. Each whitelisted member is promoted once
per join while you are leader; existing moderators are skipped. Removing a name
or switching the module off cancels queued promotions.

**General -> Wither Impact Display** shows the healing cooldown after a confirmed
shield activation, then **Ready**. Move it in `/slate hud`; size, colors, label,
milliseconds and ready visibility are configurable. Teleporting during the
shield cooldown does not restart the countdown. Detection uses the shield sound
signature from the credited SkyHanni implementation.

Enable **Chat -> Shift + Right-click Copy**, open chat, then hold Shift and
right-click a message to copy its full text, including wrapped lines.

Chat messages use `[icyaddons]`, with an ice-blue-to-blue fade across the tag.
Each module keeps its existing settings and behavior.

**render -> cocoon display** uses SkyHanni's original cocoon names and hatch timer.
The flare display also rechecks existing nearby flare heads after enabling it,
using the original SkyHanni detector. Corner toggle notifications now use compact
cards with a lifetime bar and short fade/slide transitions.

The Fabric mod ID and existing `slate-*` config filenames remain unchanged so
saved settings, waypoints, tracker data and other integrations continue to load.

On the first launch after upgrading, Slate copies existing settings and the
party kick list into its new config filenames. Original files stay available
for rollback. Existing Slate settings take precedence. Keep only the new Slate
JAR in the mods folder; remove the previous mod JAR before launching.

Run `tools/build-supported.ps1` to build both supported versions without
launching Minecraft. The latest checked JAR for each version lives in `releases`.

Historical review notes describe the original release names and validation
results. See `THIRD_PARTY_NOTICES.md` and the packaged `third-party` notices for
upstream credits and license information.
