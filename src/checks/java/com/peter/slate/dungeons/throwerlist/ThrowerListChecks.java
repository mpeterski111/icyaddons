package com.peter.slate.dungeons.throwerlist;

import com.mojang.brigadier.CommandDispatcher;
import com.peter.slate.core.vendor.stl.ChatParsing;
import com.peter.slate.core.vendor.stl.data.*;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import java.nio.file.*;
import java.util.Comparator;

public final class ThrowerListChecks {
    public static void main(String[] args) throws Exception {
        var parser = ChatParsing.INSTANCE;
        check(parser.parseJoinEvent("Party Finder > [MVP+] Example joined the dungeon group! (Mage Level 40)").getUsername().equals("Example"), "original PF join parsing");
        check(parser.parseJoinEvent("[VIP] Example joined the party.").getUsername().equals("Example"), "original party join parsing");
        check(parser.parseJoinEvent("Party > Example: Someone joined the party.") == null, "ordinary party chat is not a server join");
        var share = parser.parseShareEvent("Party > [MVP+] Sender: [STL] > Thrower: \"Example\" - \"reason\"");
        check(share != null && share.getTarget().equals("Example") && share.getReason().equals("reason"), "original shared-list parsing");
        String safe = parser.buildSafeCommand("pc", "Example", "reason\n/party kick someone", 256);
        check(safe == null || !safe.contains("\n"), "original command sanitization");
        var dispatcher = new CommandDispatcher<FabricClientCommandSource>();
        ThrowerListIntegration.registerCommands(dispatcher);
        var stl = dispatcher.getRoot().getChild("stl"); var alias = dispatcher.getRoot().getChild("sl");
        check(stl != null && alias != null, "original /stl commands and /sl alias");
        for (String name : new String[]{"add", "remove", "edit", "list", "check", "share", "clear", "import", "export", "settings", "refresh"})
            check(stl.getChild(name) != null && alias.getChild(name) == stl.getChild(name), "original command preserved: " + name);
        Path config = Files.createTempDirectory("slate-stl-check-");
        try {
            ConfigFiles.INSTANCE.setConfigDirOverride$stl(config.toFile());
            ThrowerData.INSTANCE.setWatcherEnabled$stl(false);
            ThrowerData.INSTANCE.setAutoResolveOnLoad$stl(false);
            Files.writeString(config.resolve("slate-partykick.json"), "{\"enabled\":false}");
            check(!ThrowerListConfig.read(config).enabled, "old master switch is retained");
            ThrowerData.INSTANCE.load();
            ThrowerData.INSTANCE.addThrower("123456781234123412341234567890ab", "Existing", "native reason");
            ThrowerListMigration.backup(config);
            Files.createDirectories(config.resolve("slate"));
            String legacy = "{\"NewPlayer\":\"unicode \u2764 reason\",\"Existing\":\"old reason\"}";
            Files.writeString(config.resolve("slate/kicklist.json"), legacy);
            check(ThrowerListMigration.importLegacy(config) == 1, "imports legacy name-only entries without network lookup");
            check(ThrowerData.INSTANCE.findByName("newplayer").getReason().equals("unicode \u2764 reason"), "case-insensitive lookup and reasons retained");
            check(ThrowerData.INSTANCE.findByName("existing").getReason().equals("native reason"), "existing STL reason takes precedence");
            check(Files.readString(config.resolve("slate/kicklist.json")).equals(legacy), "old list is untouched");
            check(ThrowerListMigration.importLegacy(config) == 0 && ThrowerData.INSTANCE.getSize() == 2, "repeat migration cannot duplicate entries");
            ThrowerData.INSTANCE.load();
            check(ThrowerData.INSTANCE.getSize() == 2 && ThrowerData.INSTANCE.findByName("newplayer") != null, "original native JSON persists and reloads");
            check(ThrowerData.INSTANCE.findByUuid("12345678-1234-1234-1234-1234567890ab") != null, "original UUID storage survives migration");
            ConfigData.INSTANCE.setAutoKick(false); ConfigData.INSTANCE.setPfWarning(false); ConfigData.INSTANCE.save();
            ConfigData.INSTANCE.setAutoKick(true); ConfigData.INSTANCE.setPfWarning(true); ConfigData.INSTANCE.load();
            check(!ConfigData.INSTANCE.getAutoKick() && !ConfigData.INSTANCE.getPfWarning(), "original independent settings persist");
            try (var paths = Files.list(config)) {
                check(paths.anyMatch(p -> p.getFileName().toString().startsWith("SkyblockThrowerList.json.slate-backup-")), "native list backup created");
            }
        } finally {
            ConfigFiles.INSTANCE.setConfigDirOverride$stl(null);
            try (var paths = Files.walk(config)) { for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path); }
        }
        System.out.println("Original STL parsing, command tree/alias, UUID persistence, legacy migration, backup and settings checks passed.");
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
