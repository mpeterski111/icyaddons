# SkyHanni integration review for 1.18

The original feature classes alone did not guarantee a working integration.
The runtime investigation found an active Inferno IV quest and loaded profile,
repository and item lists, but a blank graph area and false slayer-area state.
The restricted registry had excluded IslandAreaBackend, which produces that
state. A one-time call to its original update method populated the graph area;
the current Courtyard location was still outside the original named-area list.

Changes:

- Resolve helper dependencies through called data/util methods and Kotlin
  callbacks, including their state-producing event handlers. Keep registry,
  config and dispatch hubs out of that traversal. Shared area detection is now
  retained for both the slayer tracker and dropped-item labels.
- Accept an active slayer quest on its matching island by default. Each of the
  six slayer types has an island policy check; unrelated islands and missing
  quest types remain rejected. Original named-area behavior remains available
  by disabling Track Anywhere on Quest Island.
- Expose the original dropped-item minimum-price filter in Slate. The original
  default is 50,000 coins and scan radius is 15 blocks. This feature draws item
  names/prices at world positions, rather than an independently movable HUD.
- Put all eight original utility HUD positions and 29 tracker displays into
  /slate hud, with direct module/menu shortcuts. Position edits mutate each
  original Position object so captured renderer references remain valid.
  Inventory highlights remain attached to slots; world highlights to entities.
- Give /pu and /pa explicit HUD/macro children, so an existing command root
  cannot discard redirect-only aliases during Brigadier merging.

Automated coverage on both supported Minecraft versions includes all existing
project checks plus command merging, all utility position paths, edits to real
upstream Position objects, independent saving/scaling, slayer island policies,
required data-service registration, original feature byte comparison, nested
dependencies, reflective config/property access and all shader imports.

These checks do not establish gameplay parity for every activity, server
message, drop, price endpoint or FPS scenario. Minecraft was not launched for
testing; live inspection used the already-running 1.17 instance. Full activity
coverage requires observations after installing the new build.
