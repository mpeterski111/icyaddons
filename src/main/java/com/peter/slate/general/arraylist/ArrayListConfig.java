package com.peter.slate.general.arraylist;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.*;

public final class ArrayListConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static ArrayListConfig instance;
    public boolean enabled = true, background = true, shadow;
    public int rightX = -1, y = 8;
    public float scale = 1;
    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("slate-array-list.json"); }
    public static ArrayListConfig get() {
        if (instance == null) {
            try { if (Files.isRegularFile(file())) instance = GSON.fromJson(Files.readString(file()), ArrayListConfig.class); }
            catch (Exception error) { org.slf4j.LoggerFactory.getLogger("slate").warn("Could not read array list settings", error); }
            if (instance == null) instance = new ArrayListConfig();
            instance.normalize();
        }
        return instance;
    }
    void normalize() {
        rightX = Math.max(-1, rightX); y = Math.max(0, y);
        scale = Float.isFinite(scale) ? Math.clamp(scale, .5f, 3f) : 1;
    }
    public void save() {
        normalize();
        try { Files.createDirectories(file().getParent()); Files.writeString(file(), GSON.toJson(this)); }
        catch (Exception error) { org.slf4j.LoggerFactory.getLogger("slate").warn("Could not save array list settings", error); }
    }
}
