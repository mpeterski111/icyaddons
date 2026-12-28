package com.peter.slate.core.backend;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;
import java.nio.file.*;
import java.util.*;

/** Slate's controls only. Loot, prices and tracker storage remain owned by the original backend. */
public final class BackendSettings {
    public static final class Layout {
        public int x = 20, y = 40;
        public float scale = 1;
        public void normalize() {
            x = Math.max(0, x); y = Math.max(0, y);
            scale = Float.isFinite(scale) ? Math.clamp(scale, .5f, 3f) : 1;
        }
    }
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final class Holder { private static final BackendSettings INSTANCE = read(path()); }
    public Map<String, Boolean> enabled = new LinkedHashMap<>();
    public Map<String, Layout> layouts = new LinkedHashMap<>();
    public boolean slayerQuestIsland = true;
    public Integer slayerGroundMinimumPrice;
    public static BackendSettings get() { return Holder.INSTANCE; }
    private static Path path() { return FabricLoader.getInstance().getConfigDir().resolve("slate-skyhanni.json"); }
    static BackendSettings read(Path file) {
        BackendSettings settings = null;
        try { if (Files.isRegularFile(file)) settings = GSON.fromJson(Files.readString(file), BackendSettings.class); }
        catch (Exception error) { LoggerFactory.getLogger("slate").warn("Could not load backend controls; retaining the original file", error); }
        if (settings == null) settings = new BackendSettings();
        if (settings.enabled == null) settings.enabled = new LinkedHashMap<>();
        settings.enabled.values().removeIf(Objects::isNull);
        if (settings.layouts == null) settings.layouts = new LinkedHashMap<>();
        settings.layouts.values().removeIf(Objects::isNull);
        settings.layouts.values().forEach(Layout::normalize);
        if (settings.slayerGroundMinimumPrice != null) settings.slayerGroundMinimumPrice = Math.clamp(settings.slayerGroundMinimumPrice, 0, 1_000_000);
        settings.migrateSlayerLayouts();
        return settings;
    }
    public boolean enabled(BackendCatalog.Feature feature) {
        if (feature.id().equals(SlayerTracker.GROUP_ID)) {
            for (var type : SlayerTracker.values()) if (slayerEnabled(type)) return true;
            return false;
        }
        return enabled.getOrDefault(feature.id(), !feature.tracker());
    }
    public boolean slayerEnabled(SlayerTracker type) {
        return enabled.getOrDefault(type.id(), enabled.getOrDefault(SlayerTracker.GROUP_ID, false));
    }
    public void setSlayerEnabled(SlayerTracker type, boolean value) {
        enabled.put(type.id(), value);
        BackendHooks.applyControls();
        save();
    }
    public void setEnabled(BackendCatalog.Feature feature, boolean value) {
        enabled.put(feature.id(), value);
        if (feature.id().equals(SlayerTracker.GROUP_ID))
            for (var type : SlayerTracker.values()) enabled.put(type.id(), value);
        BackendHooks.applyControls();
        save();
    }
    private void migrateSlayerLayouts() {
        for (var type : SlayerTracker.values()) {
            if (layouts.containsKey(type.displayName())) continue;
            Layout previous = layouts.entrySet().stream()
                .filter(entry -> SlayerTracker.fromName(entry.getKey()) == type)
                .map(Map.Entry::getValue).findFirst().orElse(layouts.get("Slayer Profit Tracker"));
            Layout individual = new Layout();
            if (previous != null) {
                individual.x = previous.x; individual.y = previous.y; individual.scale = previous.scale;
            }
            layouts.put(type.displayName(), individual);
        }
    }
    public Layout layout(String name) { return layouts.computeIfAbsent(name, ignored -> new Layout()); }
    public void save() { save(path()); }
    void save(Path file) {
        Path temporary = null;
        try {
            layouts.values().forEach(Layout::normalize);
            Files.createDirectories(file.getParent());
            temporary = Files.createTempFile(file.getParent(), "slate-backend-", ".tmp");
            Files.writeString(temporary, GSON.toJson(this));
            try { Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException ignored) { Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING); }
        } catch (Exception error) { LoggerFactory.getLogger("slate").error("Could not save backend controls", error); }
        finally { if (temporary != null) try { Files.deleteIfExists(temporary); } catch (java.io.IOException ignored) { } }
    }
}
