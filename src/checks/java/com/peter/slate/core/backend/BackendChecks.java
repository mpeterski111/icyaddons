package com.peter.slate.core.backend;

import java.nio.file.*;
import java.util.*;

public final class BackendChecks {
    public static void main(String[] args) throws Exception {
        var features = BackendCatalog.features();
        check(features.stream().map(BackendCatalog.Feature::id).distinct().count() == features.size(), "unique controls");
        check(features.stream().filter(BackendCatalog.Feature::tracker).count() == 24, "all 24 original money/drop trackers listed");
        for (String name : List.of("Sven Packmaster V Profit Tracker", "Revenant Horror IV Profit Tracker", "Inferno Demonlord IV Profit Tracker"))
            check(BackendHooks.layoutKey(name).equals(name), "Slayer types keep separate positions");
        check(BackendHooks.layoutKey("Fossil Excavation Profit Tracker").equals("Fossil Excavation Profit Tracker"), "native tracker name preserved");
        for (String event : List.of("RepositoryReloadEvent", "ConfigLoadEvent", "InitFinishedEvent", "WorldChangeEvent", "ProfileJoinEvent", "InventoryCloseEvent", "SlayerChangeEvent"))
            check(!BackendHooks.hotEvent("events." + event), "disabled features still receive lifecycle: " + event);
        for (String event : List.of("SkyHanniTickEvent", "GuiRenderEvent", "InventoryUpdatedEvent", "PacketReceivedEvent"))
            check(BackendHooks.hotEvent("events." + event), "disabled features skip hot events: " + event);
        Path dir = Files.createTempDirectory("slate-backend-check"), file = dir.resolve("controls.json");
        try {
            var settings = BackendSettings.read(file);
            check(features.stream().filter(BackendCatalog.Feature::tracker).noneMatch(settings::enabled), "trackers opt in");
            var first = settings.layout("Sven Packmaster V Profit Tracker"); first.x = 145; first.y = 71; first.scale = 1.75f;
            var second = settings.layout("Revenant Horror IV Profit Tracker"); second.x = 33;
            settings.enabled.put("slayer-profit-tracker", true);
            settings.save(file);
            var loaded = BackendSettings.read(file);
            check(loaded.layout("Sven Packmaster V Profit Tracker").x == 145 && loaded.layout("Sven Packmaster V Profit Tracker").scale == 1.75f, "position and scale persist");
            check(loaded.layout("Revenant Horror IV Profit Tracker").x == 33, "layouts independent");
            check(loaded.enabled.get("slayer-profit-tracker"), "toggle persists");
            second.scale = Float.NaN; second.x = -100; second.normalize();
            check(second.scale == 1 && second.x == 0, "invalid layout sanitized");
            Files.writeString(file, "{\"enabled\":null,\"layouts\":{\"bad\":null}}");
            check(BackendSettings.read(file).layouts.isEmpty(), "null entries repaired");
            try (var files = Files.list(dir)) { check(files.count() == 1, "no temporary saves left over"); }
        } finally { Files.deleteIfExists(file); Files.deleteIfExists(dir); }
        System.out.println("Backend catalog, disabled-event gating, independent layouts and persistence checks passed.");
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
