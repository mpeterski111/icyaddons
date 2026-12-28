package com.peter.slate.general.witherimpact;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.*;

public final class WitherImpactConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static WitherImpactConfig instance;
    public boolean enabled = true, showLabel = true, showReady = true, milliseconds;
    public int x = 8, y = 140;
    public float scale = 1.2f;
    public int readyColor = 0x55FF55, cooldownColor = 0xFFAA00;
    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("slate-wither-impact.json"); }
    public static WitherImpactConfig get() {
        if (instance == null) {
            try { if (Files.isRegularFile(file())) instance = GSON.fromJson(Files.readString(file()), WitherImpactConfig.class); }
            catch (Exception error) { org.slf4j.LoggerFactory.getLogger("slate").warn("Could not read Wither Impact settings", error); }
            if (instance == null) instance = new WitherImpactConfig();
            instance.normalize();
        }
        return instance;
    }
    void normalize() {
        x = Math.max(0, x); y = Math.max(0, y);
        scale = Float.isFinite(scale) ? Math.clamp(scale, .5f, 4f) : 1.2f;
        readyColor &= 0xFFFFFF; cooldownColor &= 0xFFFFFF;
    }
    public void save() {
        normalize(); Path temporary = null;
        try {
            Files.createDirectories(file().getParent());
            temporary = Files.createTempFile(file().getParent(), "slate-wither-impact-", ".tmp");
            Files.writeString(temporary, GSON.toJson(this));
            Files.move(temporary, file(), StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception error) { org.slf4j.LoggerFactory.getLogger("slate").error("Could not save Wither Impact settings", error); }
        finally { if (temporary != null) try { Files.deleteIfExists(temporary); } catch (java.io.IOException ignored) { } }
    }
}
