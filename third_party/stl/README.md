# Skyblock Thrower List by ivyig

Slate integrates the supplied `stl-1.1.0-mc26.3.jar`, version 1.1.0.
Author: **ivyig**. Original package: `xyz.ivyig.stl`.
Original project listing: <https://modrinth.com/project/skyblockthrowerlist>.
The listing identifies the project as MIT licensed. The supplied JAR has no
embedded source repository URL; no GitHub repository is claimed here.

Input SHA-256:
`d0b01483f779ba6dbd351677282901c1af48b7362f2a74fdf113f1976bbf43f9`.

`tools/backend/StlBuilder.java` verifies this input and relocates its classes to
`com.peter.slate.core.vendor.stl`. Original feature classes are packaged directly,
not reconstructed from decompiler output. The original initializer and mixin
registration are replaced by Slate's bridge and two equivalent container/tooltip
hooks. Each packaged class is checked against mechanically relocated input bytes.

Slate adds its own master switch and settings controls, retains `/stl`, aliases
`/sl`, and imports the old `config/slate/kicklist.json` without deleting it.
Existing STL entries take precedence during import; its native JSON storage,
UUID lookup, sharing, import/export, warnings and kick logic remain original.
The existing STL list is backed up before the first import. Native STL settings
remain in `stl_config.json`; Slate's master switch is in `slate-thrower-list.json`.
The old Party Kick callbacks and roster-hiding mixin are removed.

The credits and MIT notice are also shipped in Slate's binary JAR.
