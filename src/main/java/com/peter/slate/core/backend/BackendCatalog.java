package com.peter.slate.core.backend;

import com.google.gson.Gson;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** The allowlist for the pinned original implementations and their upstream config paths. */
public final class BackendCatalog {
    public record Feature(String id, String name, String kind, List<String> modules,
                          String config, String enabledField, String position) {
        public boolean tracker() { return "tracker".equals(kind); }
    }
    private record Catalog(List<Feature> features) { }
    private static final List<Feature> FEATURES = load();
    private BackendCatalog() { }
    public static List<Feature> features() { return FEATURES; }
    private static List<Feature> load() {
        var stream = BackendCatalog.class.getResourceAsStream("/skyhanni-features.json");
        if (stream == null) throw new IllegalStateException("Missing SkyHanni feature catalog");
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return List.copyOf(new Gson().fromJson(reader, Catalog.class).features());
        } catch (java.io.IOException error) { throw new IllegalStateException(error); }
    }
}
