package com.peter.slate.dungeons.throwerlist;

import com.google.gson.Gson;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;
import java.nio.file.*;

/** Slate's master switch; all STL feature settings remain in ivyig's original ConfigData. */
public final class ThrowerListConfig {
    private static final Gson GSON = new Gson();
    private static ThrowerListConfig instance;
    public boolean enabled = true;
    public boolean legacyImported;
    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("slate-thrower-list.json"); }
    public static ThrowerListConfig get() {
        if (instance == null) instance = read(FabricLoader.getInstance().getConfigDir());
        return instance;
    }
    static ThrowerListConfig read(Path config) {
        try {
            Path current = config.resolve("slate-thrower-list.json");
            Path source = Files.exists(current) ? current : config.resolve("slate-partykick.json");
            if (Files.isRegularFile(source)) {
                var loaded = GSON.fromJson(Files.readString(source), ThrowerListConfig.class);
                if (loaded != null) return loaded;
            }
        } catch (Exception error) { LoggerFactory.getLogger("slate").warn("Could not read thrower-list settings", error); }
        return new ThrowerListConfig();
    }
    public void save() {
        Path temporary = null;
        try {
            Files.createDirectories(file().getParent());
            temporary = Files.createTempFile(file().getParent(), "slate-throwers-", ".tmp");
            Files.writeString(temporary, GSON.toJson(this));
            Files.move(temporary, file(), StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception error) { LoggerFactory.getLogger("slate").error("Could not save thrower-list settings", error); }
        finally { if (temporary != null) try { Files.deleteIfExists(temporary); } catch (java.io.IOException ignored) { } }
    }
}
