package com.peter.slate.core.backend;

import java.util.List;
import java.util.Locale;

/** Individual controls for the original backend's six slayer families. Loot stays separated by tier upstream. */
public enum SlayerTracker {
    REVENANT("revenant", "Revenant Horror", "revenant", "atoned horror"),
    TARANTULA("tarantula", "Tarantula Broodfather", "tarantula", "conjoined brood"),
    SVEN("sven", "Sven Packmaster", "sven", "packmaster"),
    VOIDGLOOM("voidgloom", "Voidgloom Seraph", "voidgloom"),
    INFERNO("inferno", "Inferno Demonlord", "inferno"),
    VAMPIRE("vampire", "Vampire", "bloodfiend", "vampire");

    public static final String GROUP_ID = "slayer-profit-tracker";
    private final String id, name;
    private final List<String> aliases;

    SlayerTracker(String id, String name, String... aliases) {
        this.id = id + "-profit-tracker";
        this.name = name + " Profit Tracker";
        this.aliases = List.of(aliases);
    }

    public String id() { return id; }
    public String displayName() { return name; }

    public static SlayerTracker fromName(String name) {
        String clean = name.replaceAll("\u00a7.", "").toLowerCase(Locale.ROOT);
        for (var type : values()) for (String alias : type.aliases)
            if (clean.contains(alias)) return type;
        return null;
    }
}
