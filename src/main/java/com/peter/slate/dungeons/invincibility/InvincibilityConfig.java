package com.peter.slate.dungeons.invincibility;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

public final class InvincibilityConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("slate-invincibility.json");
    private static InvincibilityConfig instance;

    public boolean enabled = true;
    public boolean showSpirit = true;
    public boolean showBonzo = true;
    public boolean showPhoenix = true;
    public boolean showReady = true;
    public boolean showTitle = true;
    public int hudX = 3;
    public int hudY = 48;
    public float scale = 1f;
    public float titleScale = 3f;
    public int titleX = -1;
    public int titleY = -1;

    public static InvincibilityConfig get() {
        if (instance == null) {
            try (Reader reader = Files.newBufferedReader(FILE)) {
                instance = GSON.fromJson(reader, InvincibilityConfig.class);
            } catch (Exception ignored) { }
            if (instance == null) instance = new InvincibilityConfig();
            instance.normalize();
        }
        return instance;
    }

    public void save() {
        normalize();
        Path temporary = null;
        try {
            Files.createDirectories(FILE.getParent());
            temporary = Files.createTempFile(FILE.getParent(), "slate-invincibility-", ".tmp");
            try (Writer writer = Files.newBufferedWriter(temporary)) { GSON.toJson(this, writer); }
            Files.move(temporary, FILE, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            com.peter.slate.core.bootstrap.SlateClient.LOGGER.error("Failed to save invincibility timer config", e);
        }
        finally { if (temporary != null) try { Files.deleteIfExists(temporary); } catch (Exception ignored) { } }
    }
    public void normalize() {
        scale = Float.isFinite(scale) ? Math.clamp(scale, 0.5f, 3f) : 1f;
        titleScale = Float.isFinite(titleScale) ? Math.clamp(titleScale, 0.5f, 8f) : 3f;
        hudX = Math.max(0, hudX); hudY = Math.max(0, hudY);
        titleX = Math.max(-1, titleX); titleY = Math.max(-1, titleY);
    }
}
