package com.peter.slate.core.backend;

import java.nio.file.*;
import java.util.*;

public final class BackendChecks {
    public static void main(String[] args) throws Exception {
        var features = BackendCatalog.features();
        var cocoonFeature = features.stream().filter(f -> f.id().equals("cocoon-display")).findFirst().orElseThrow();
        var cocoon = new com.peter.slate.backend.skyhanni.config.features.CocoonControls();
        BackendHooks.applyFeatureControls(cocoon, cocoonFeature, true);
        check(cocoon.showCocoonTimerTillHatch && cocoon.showCocoonContainedMobName, "cocoon enables timer and mob name together");
        BackendHooks.applyFeatureControls(cocoon, cocoonFeature, false);
        check(!cocoon.showCocoonTimerTillHatch && !cocoon.showCocoonContainedMobName, "cocoon disable hides both overlays");
        check(features.stream().map(BackendCatalog.Feature::id).distinct().count() == features.size(), "unique controls");
        check(features.stream().filter(BackendCatalog.Feature::tracker).count() == 24, "all 24 original money/drop trackers listed");
        check(BackendHud.utilities().size() == 9, "all nine original utility HUD positions exposed");
        check(BackendHud.utility("Deployable Display") != null && BackendHud.utility("Flare Display") != null, "deployable and flare editor entries");
        check(BackendHud.utilities().stream().map(BackendHud.Display::positionPath).distinct().count() == 9, "every utility has an independent original position");
        var craftingFeature = features.stream().filter(feature -> feature.id().equals("craft-material-collector")).findFirst().orElseThrow();
        check(craftingFeature.config().equals("inventory.bazaar") && craftingFeature.enabledField().equals("craftMaterialsFromBazaar"), "original craft material toggle exposed");
        check(BackendHud.utility("Craft Material Collector").positionPath().equals("inventory.bazaar.craftMaterialsFromBazaarPosition"), "craft materials edits its original independent position");
        for (var display : BackendHud.utilities())
            check(features.stream().anyMatch(feature -> feature.id().equals(display.featureId())), "HUD entry belongs to a selected feature");
        var edge = new BackendSettings.Layout(); edge.x = 900; edge.y = -40; edge.scale = 2;
        var bounds = BackendHud.bounds(edge, 120, 26, 400, 240);
        check(bounds.x() == 160 && bounds.y() == 0 && bounds.width() == 240 && bounds.height() == 52, "HUD bounds clamp scaled previews");
        check(bounds.contains(161, 1) && !bounds.contains(100, 100), "HUD hit testing matches drawn preview");
        for (String command : List.of("sh", "skyhanni", "slate_backend"))
            check(!BackendHooks.allowBackendCommand(command), "full backend menu command removed: " + command);
        check(BackendHooks.allowBackendCommand("shresetslayerprofits"), "tracker reset command retained");
        var prefix = BackendHooks.chatPrefix(null);
        check(prefix.getString().equals("[icyaddons] "), "bundled features use the icyaddons prefix");
        check(prefix.getStyle().getColor().getValue() == 0xFFFF55, "original default message-body color retained");
        check(BackendHooks.chatPrefix(0x123456).getStyle().getColor().getValue() == 0x123456, "custom body color retained");
        var body = net.minecraft.network.chat.Component.literal("SOS Flare expires in: 2s");
        prefix.append(body);
        check(prefix.getString().equals("[icyaddons] SOS Flare expires in: 2s") && prefix.getSiblings().contains(body), "message body component preserved");
        check(!BackendHooks.slayerAreaAllowed(true, "Stronghold"), "Stronghold cannot activate slayer tracking");
        for (String area : List.of("Smoldering Tomb", "The Wasteland", "Burning Desert", "Soul Cave", "Void Sepulture")) {
            check(BackendHooks.slayerAreaAllowed(true, area), "other original allowed areas preserved: " + area);
            check(!BackendHooks.slayerAreaAllowed(false, area), "area exclusion cannot enable an originally rejected slayer");
        }
        check(!BackendHooks.slayerAreaAllowed(false, null), "unknown area cannot enable tracking");
        check(SlayerTracker.values().length == 6, "all six original slayer families exposed");
        for (var slayer : SlayerTracker.values()) {
            check(BackendHooks.layoutKey(slayer.displayName()).equals(slayer.displayName()), "stable slayer layout key");
            check(BackendHooks.layoutKey(slayer.displayName().replace(" Profit", " IV Profit")).equals(slayer.displayName()), "roman tiers share their family layout");
            check(BackendHooks.layoutKey(slayer.displayName().replace(" Profit", " 5 Profit")).equals(slayer.displayName()), "numeric tiers share their family layout");
        }
        check(BackendHooks.layoutKey("\u00a7eBloodfiend IV Profit Tracker").equals(SlayerTracker.VAMPIRE.displayName()), "current vampire tracker name recognized");
        check(BackendHooks.layoutKey("Riftstalker Bloodfiend V Profit Tracker").equals(SlayerTracker.VAMPIRE.displayName()), "legacy vampire tracker name recognized");
        check(SlayerTracker.fromName("Atoned Horror V Profit Tracker") == SlayerTracker.REVENANT, "revenant alternate boss name");
        check(SlayerTracker.fromName("Conjoined Brood V Profit Tracker") == SlayerTracker.TARANTULA, "tarantula alternate boss name");
        check(SlayerTracker.fromName("Packmaster Soul V Profit Tracker") == SlayerTracker.SVEN, "sven alternate boss name");
        check(BackendHooks.layoutKey("Fossil Excavation Profit Tracker").equals("Fossil Excavation Profit Tracker"), "native tracker name preserved");
        for (String event : List.of("RepositoryReloadEvent", "ConfigLoadEvent", "InitFinishedEvent", "WorldChangeEvent", "ProfileJoinEvent", "InventoryCloseEvent", "SlayerChangeEvent"))
            check(!BackendHooks.hotEvent("events." + event), "disabled features still receive lifecycle: " + event);
        for (String event : List.of("SkyHanniTickEvent", "GuiRenderEvent", "InventoryUpdatedEvent", "PacketReceivedEvent"))
            check(BackendHooks.hotEvent("events." + event), "disabled features skip hot events: " + event);
        Path dir = Files.createTempDirectory("slate-backend-check"), file = dir.resolve("controls.json");
        try {
            var settings = BackendSettings.read(file);
            check(features.stream().filter(BackendCatalog.Feature::tracker).noneMatch(settings::enabled), "trackers opt in");
            var first = settings.layout(SlayerTracker.SVEN.displayName()); first.x = 145; first.y = 71; first.scale = 1.75f;
            var second = settings.layout(SlayerTracker.REVENANT.displayName()); second.x = 33;
            settings.layout("Deployable Display").x = 75; settings.layout("Deployable Display").scale = 1.4f;
            settings.layout("Flare Display").x = 275; settings.layout("Flare Display").scale = 0.8f;
            settings.enabled.put(SlayerTracker.SVEN.id(), true);
            settings.slayerGroundMinimumPrice = 0;
            settings.save(file);
            var loaded = BackendSettings.read(file);
            check(loaded.slayerGroundMinimumPrice == 0, "cheap-drop threshold persists");
            check(loaded.layout(SlayerTracker.SVEN.displayName()).x == 145 && loaded.layout(SlayerTracker.SVEN.displayName()).scale == 1.75f, "position and scale persist");
            check(loaded.layout(SlayerTracker.REVENANT.displayName()).x == 33, "layouts independent");
            check(loaded.layout("Deployable Display").x == 75 && loaded.layout("Deployable Display").scale == 1.4f, "deployable position and size persist");
            check(loaded.layout("Flare Display").x == 275 && loaded.layout("Flare Display").scale == .8f, "flare position and size persist separately");
            check(loaded.slayerEnabled(SlayerTracker.SVEN) && !loaded.slayerEnabled(SlayerTracker.REVENANT), "individual toggles persist independently");
            var group = features.stream().filter(feature -> feature.id().equals(SlayerTracker.GROUP_ID)).findFirst().orElseThrow();
            check(loaded.enabled(group), "one enabled slayer keeps upstream backend active");
            loaded.enabled.put(SlayerTracker.SVEN.id(), false);
            check(!loaded.enabled(group), "all disabled slayers stop upstream hot callbacks");
            second.scale = Float.NaN; second.x = -100; second.normalize();
            check(second.scale == 1 && second.x == 0, "invalid layout sanitized");
            Files.writeString(file, "{\"enabled\":null,\"layouts\":{\"bad\":null}}");
            check(!BackendSettings.read(file).layouts.containsKey("bad"), "null entries repaired");
            Files.writeString(file, "{\"slayerQuestIsland\":true,\"slayerGroundMinimumPrice\":0,\"enabled\":{\"inferno-profit-tracker\":true}}");
            var legacyIsland = BackendSettings.read(file);
            check(legacyIsland.slayerEnabled(SlayerTracker.INFERNO), "old island-mode config keeps tracker toggle");
            legacyIsland.save(file);
            check(!Files.readString(file).contains("slayerQuestIsland"), "old island-wide override removed on save");
            Files.writeString(file, "{\"enabled\":{\"slayer-profit-tracker\":true},\"layouts\":{\"Slayer Profit Tracker\":{\"x\":60,\"y\":70,\"scale\":1.2},\"Sven Packmaster V Profit Tracker\":{\"x\":180,\"y\":90,\"scale\":2}}}");
            var migrated = BackendSettings.read(file);
            for (var type : SlayerTracker.values()) check(migrated.slayerEnabled(type), "old shared toggle migrated: " + type);
            check(migrated.layout(SlayerTracker.SVEN.displayName()).x == 180, "existing individual layout takes priority");
            check(migrated.layout(SlayerTracker.REVENANT.displayName()).x == 60, "shared layout used as fallback");
            migrated.layout(SlayerTracker.SVEN.displayName()).x = 200;
            check(migrated.layout(SlayerTracker.TARANTULA.displayName()).x == 60, "migrated layouts do not share mutable objects");
            migrated.enabled.put(SlayerTracker.SVEN.id(), false);
            check(!migrated.slayerEnabled(SlayerTracker.SVEN) && migrated.slayerEnabled(SlayerTracker.TARANTULA), "individual override wins over legacy toggle");
            for (var type : SlayerTracker.values()) migrated.enabled.put(type.id(), false);
            check(!migrated.enabled(group), "legacy true cannot override all individual off toggles");
            try (var files = Files.list(dir)) { check(files.count() == 1, "no temporary saves left over"); }
        } finally { Files.deleteIfExists(file); Files.deleteIfExists(dir); }
        System.out.println("Backend catalog, six individual slayer controls, layout migration, disabled-event gating and persistence checks passed.");
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
