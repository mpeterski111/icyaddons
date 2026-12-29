package com.peter.slate.dungeons.partywhitelist;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;

final class PartyWhitelistConfig {
    private static final String FILE = "slate-party-whitelist.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Pattern IGN = Pattern.compile("[A-Za-z0-9_]{1,16}");
    private static PartyWhitelistConfig instance;
    boolean enabled = true;
    private List<String> players = new ArrayList<>();

    static PartyWhitelistConfig get() {
        if (instance == null) instance = read(FabricLoader.getInstance().getConfigDir());
        return instance;
    }

    static boolean valid(String name) {
        return name != null && IGN.matcher(name.strip()).matches();
    }

    boolean contains(String name) {
        return valid(name) && players.stream().anyMatch(player -> player.equalsIgnoreCase(name.strip()));
    }

    List<String> players() { return List.copyOf(players); }

    boolean add(String name) {
        if (!valid(name) || contains(name)) return false;
        players.add(name.strip());
        return true;
    }

    boolean remove(String name) {
        return valid(name) && players.removeIf(player -> player.equalsIgnoreCase(name.strip()));
    }

    void restore(List<String> names) { players = new ArrayList<>(names); }

    void normalize() {
        var unique = new LinkedHashMap<String, String>();
        if (players != null) for (String player : players) {
            if (valid(player)) unique.putIfAbsent(player.strip().toLowerCase(Locale.ROOT), player.strip());
        }
        players = new ArrayList<>(unique.values());
    }

    static PartyWhitelistConfig read(Path directory) {
        try {
            if (Files.isRegularFile(directory.resolve(FILE))) {
                var loaded = GSON.fromJson(Files.readString(directory.resolve(FILE)), PartyWhitelistConfig.class);
                if (loaded != null) { loaded.normalize(); return loaded; }
            }
        } catch (Exception error) {
            LoggerFactory.getLogger("slate").warn("Could not read party whitelist", error);
        }
        return new PartyWhitelistConfig();
    }

    boolean save() {
        try {
            write(FabricLoader.getInstance().getConfigDir());
            return true;
        } catch (IOException error) {
            LoggerFactory.getLogger("slate").error("Could not save party whitelist", error);
            return false;
        }
    }

    void write(Path directory) throws IOException {
        normalize();
        Files.createDirectories(directory);
        Path temporary = Files.createTempFile(directory, "slate-party-whitelist-", ".tmp");
        try {
            Files.writeString(temporary, GSON.toJson(this));
            try {
                Files.move(temporary, directory.resolve(FILE), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, directory.resolve(FILE), StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
