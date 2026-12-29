package com.peter.slate.dungeons.throwerlist;

import com.google.gson.*;
import com.google.gson.reflect.TypeToken;
import com.peter.slate.core.vendor.stl.data.ThrowerData;
import com.peter.slate.core.vendor.stl.data.ThrowerImportParser;
import java.nio.file.*;
import java.time.Instant;
import java.util.Map;

/** One-time import. Existing STL entries win; the old Slate list remains available for rollback. */
final class ThrowerListMigration {
    private ThrowerListMigration() { }
    static void backup(Path config) throws java.io.IOException {
        for (String name : new String[]{"SkyblockThrowerList.json", "configs/SkyblockThrowerList.json"}) {
            Path file = config.resolve(name);
            if (Files.isRegularFile(file)) Files.copy(file, file.resolveSibling(file.getFileName() + ".slate-backup-" + Instant.now().toEpochMilli()));
        }
    }
    static int importLegacy(Path config) throws Exception {
        Path legacy = config.resolve("slate/kicklist.json");
        if (!Files.isRegularFile(legacy)) return 0;
        Map<String, String> entries = new Gson().fromJson(Files.readString(legacy), new TypeToken<Map<String, String>>() { }.getType());
        if (entries == null) return 0;
        var pending = new java.util.ArrayList<ThrowerImportParser.RawEntry>();
        for (var entry : entries.entrySet()) {
            String name = entry.getKey();
            if (name == null || !name.matches("[A-Za-z0-9_]{1,16}") || ThrowerData.INSTANCE.findByName(name) != null) continue;
            pending.add(new ThrowerImportParser.RawEntry(name, entry.getValue() == null ? "No reason given" : entry.getValue(), name));
        }
        int added = pending.size();
        if (added > 0) {
            ThrowerData.INSTANCE.importEntries(pending);
            ThrowerData.INSTANCE.save();
            var serialize = ThrowerData.class.getDeclaredMethod("serializeNativeJson"); serialize.setAccessible(true);
            var expected = JsonParser.parseString((String) serialize.invoke(ThrowerData.INSTANCE));
            var actual = JsonParser.parseString(Files.readString(ThrowerData.INSTANCE.activeFile$stl().toPath()));
            if (!expected.equals(actual)) throw new java.io.IOException("Imported thrower list was not saved completely");
        }
        return added;
    }
}
