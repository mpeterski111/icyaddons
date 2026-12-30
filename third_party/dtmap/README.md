# dtMap blood-rush insta clear

Original author: **ricedotwho / rice.who**, BSD-3-Clause.
Pinned revision: `0e146e0081d886d8a7c5b918a784ba834eb46033`.

[Original implementation](https://github.com/ricedotwho/dtMap/blob/0e146e0081d886d8a7c5b918a784ba834eb46033/src/main/kotlin/com/ricedotwho/dtmap/features/BloodRushInstaClear.kt).

The Java port keeps the original notification predicate: dungeon started,
blood-rush room, not Fairy, UNOPENED/UNDISCOVERED -> CLEARED/GREEN.
Its small native map adapter follows DungeonMap's center-color states, connected
tiles, calibration and Wither/Blood-door rush flags. It processes each map packet
after vanilla applies it. It does not install dtMap or its rendering/scanning backend.

Requested changes: send `[icyaddons] room insta cleared` in party chat instead of
dtMap's local message; do not include dtMap's siren audio; deduplicate each room
and rate-limit queued party messages. No Wither-Key absence heuristic is used.
The complete BSD notice is included in the release JAR as `third-party/dtMap.txt`.
