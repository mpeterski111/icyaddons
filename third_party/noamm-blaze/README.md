# Noamm blaze daggers

Upstream: Noamm9/NoammAddons, revision
`3b373571f4dfdca32e6bb389753cfe7065d0f33f`, CC0 1.0 Universal.

https://github.com/Noamm9/NoammAddons/tree/3b373571f4dfdca32e6bb389753cfe7065d0f33f/src/main/kotlin/com/github/noamm9/features/impl/misc/shit

The Kotlin files here are unchanged upstream references. Slate ports the
six-block, wall-limited raycast, configurable swap delay, dagger families,
optimistic attunement update and subtitle-confirmation latch to Java.
Inventory lore initializes the state normally supplied by Noamm's Dagger HUD.

Integration differences:

- Slate's existing Slayer Boss ESP supplies a fresh body/nameplate/owner scan.
  Shield labels are associated with one named body instead of choosing the
  first armor stand within squared distance 42.
- Only Your Boss defaults on. Unknown/conflicting ownership does not trigger
  swapping. The ESP's ownership toggle independently controls its highlights.
- IMMUNE labels and each owner's split demons choose the vulnerable target.
  Ambiguous shield/target observations stop actions rather than guessing.
- The held dagger family is retained if already correct, avoiding repeated
  hotbar switches when duplicate daggers of the same family are present.
- Screen/focus/death checks stop automation; world changes reset its state.
  Recognized SkyBlock boss nameplates gate operation, rather than Noamm's
  separate Crimson Isle location service. Random debug actions are omitted.
- Slate reuses its config file and existing through-wall box renderer.
  No new HUD, custom render pipeline or bundled backend is added for this port.

The license and attribution are included in
`src/main/resources/third-party/Noamm-BlazeDaggers.txt`.
