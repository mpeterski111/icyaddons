package com.peter.slate.dungeons.instaclear;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;
import java.nio.file.*;

final class InstaClearConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static InstaClearConfig instance;
    boolean enabled = true;
    private static Path path() { return FabricLoader.getInstance().getConfigDir().resolve("slate-insta-clear.json"); }
    static InstaClearConfig get() {
        if (instance == null) {
            try { if (Files.isRegularFile(path())) instance = GSON.fromJson(Files.readString(path()), InstaClearConfig.class); }
            catch (Exception error) { LoggerFactory.getLogger("slate").warn("Could not read insta clear settings", error); }
            if (instance == null) instance = new InstaClearConfig();
        }
        return instance;
    }
    void save() {
        try { Files.createDirectories(path().getParent()); Files.writeString(path(), GSON.toJson(this)); }
        catch (Exception error) { LoggerFactory.getLogger("slate").warn("Could not save insta clear settings", error); }
    }
}
