package com.peter.slate.dungeons.partywhitelist;

import com.carnage.modernui.core.*;
import java.nio.file.*;
import java.lang.reflect.Field;
import java.util.*;

public final class PartyWhitelistChecks {
    public static void main(String[] args) throws Exception {
        Path directory = Files.createTempDirectory("slate-party-whitelist-check-");
        try {
            var config = PartyWhitelistConfig.read(directory);
            check(config.enabled && config.players().isEmpty(), "fresh list has no placeholder players");
            check(config.add("  Alice_One  ") && config.add("BobTwo"), "multiple names");
            check(config.contains("ALICE_ONE") && config.contains("bobtwo"), "case-insensitive membership");
            check(!config.add("alice_one") && config.players().size() == 2, "case-insensitive duplicate");
            for (String invalid : new String[]{"", " ", "/party promote someone", "name\nother", "two names", "x".repeat(17), "üser"})
                check(!config.add(invalid), "invalid name: " + invalid);
            config.enabled = false;
            config.write(directory);
            var loaded = PartyWhitelistConfig.read(directory);
            check(!loaded.enabled && loaded.players().equals(List.of("Alice_One", "BobTwo")), "names/case/switch survive restart");
            check(loaded.remove("ALICE_ONE") && !loaded.contains("alice_one") && loaded.contains("BobTwo"), "individual removal");
            loaded.write(directory);
            check(PartyWhitelistConfig.read(directory).players().equals(List.of("BobTwo")), "removal survives restart");
            check(!loaded.remove("not_listed"), "missing removal is safe");
            Files.writeString(directory.resolve("slate-party-whitelist.json"),
                "{\"players\":[null,\" Bad Name\",\"ALICE\",\"alice\",\"Bob_2\",\"\"]}");
            check(PartyWhitelistConfig.read(directory).players().equals(List.of("ALICE", "Bob_2")), "loaded names are validated and deduplicated");
            Files.writeString(directory.resolve("slate-party-whitelist.json"), "{\"enabled\":false,\"players\":null}");
            check(PartyWhitelistConfig.read(directory).players().isEmpty(), "missing list");
            try (var files = Files.list(directory)) {
                check(files.noneMatch(path -> path.getFileName().toString().endsWith(".tmp")), "no leftover temporary saves");
            }
            gui(directory);
            promotions();
        } finally {
            Path temporaryRoot = Path.of(System.getProperty("java.io.tmpdir")).toRealPath();
            check(directory.toRealPath().startsWith(temporaryRoot)
                && directory.getFileName().toString().startsWith("slate-party-whitelist-check-"), "cleanup stays in the test directory");
            try (var files = Files.walk(directory)) {
                for (Path file : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(file);
            }
        }
        System.out.println("Party whitelist persistence, GUI editing, cancellation, immediate multi-player promotion and role checks passed.");
    }

    private static void gui(Path directory) throws Exception {
        var config = new PartyWhitelistConfig();
        List<String> feedback = new ArrayList<>();
        var module = PartyWhitelist.module(config, () -> {
            try { config.write(directory); return true; }
            catch (java.io.IOException error) { throw new AssertionError(error); }
        }, feedback::add);
        check(module.category.equals("Dungeons") && module.name.equals("Party Whitelist"), "module placement");
        var input = (GuiSetting.Text) setting(module, "player");
        var add = (GuiSetting.Action) setting(module, "add");
        var selected = (GuiSetting.Mode) setting(module, "selected");
        var remove = (GuiSetting.Action) setting(module, "remove");
        check(!remove.isVisible() && selected.options().equals(List.of("No players")), "empty list controls");
        input.set("Alice"); add.run();
        input.set("Bob"); add.run();
        check(config.players().equals(List.of("Alice", "Bob")) && input.get().isEmpty(), "GUI adds and clears input");
        check(PartyWhitelistConfig.read(directory).players().equals(config.players()), "GUI writes the saved list");
        check(queue("pending").containsAll(Set.of("alice", "bob")), "each added IGN has its own role check");
        input.set("ALICE"); add.run();
        check(config.players().size() == 2 && feedback.getLast().contains("already"), "GUI rejects duplicate");
        input.set("bad name"); add.run();
        check(config.players().size() == 2 && feedback.getLast().contains("valid IGN"), "GUI reports invalid input");
        selected.set("Alice"); remove.run();
        check(!config.contains("Alice") && config.contains("Bob") && !queue("pending").contains("alice"), "removal cancels a pending role check");
        queue("ready").add("bob");
        selected.set("Bob"); remove.run();
        check(config.players().isEmpty() && !queue("ready").contains("bob") && !remove.isVisible(), "removal cancels a queued promotion");
        input.set("Alice"); add.run();
        queue("ready").add("alice");
        module.setEnabled(false);
        check(!config.enabled && queue("pending").isEmpty() && queue("ready").isEmpty(), "disable clears queued work");
        check(!PartyWhitelistConfig.read(directory).enabled, "switch persists");

        var failed = PartyWhitelist.module(config, () -> false, feedback::add);
        ((GuiSetting.Text) setting(failed, "player")).set("Charlie");
        ((GuiSetting.Action) setting(failed, "add")).run();
        check(!config.contains("Charlie") && feedback.getLast().contains("not added"), "failed save rolls back add");
        ((GuiSetting.Action) setting(failed, "remove")).run();
        check(config.contains("Alice") && feedback.getLast().contains("not removed"), "failed save rolls back removal");
    }

    private static GuiSetting setting(GuiModule module, String id) {
        return module.settings.stream().filter(setting -> setting.id.equals(id)).findFirst().orElseThrow();
    }
    private static void promotions() throws Exception {
        queue("ready").clear(); queue("attempted").clear(); queue("pending").clear();
        Field leader = PartyWhitelist.class.getDeclaredField("leader");
        leader.setAccessible(true);
        leader.set(null, "owner");
        var sent = new ArrayList<String>();
        queue("ready").addAll(List.of("alice", "bob", "removed"));
        PartyWhitelist.flushPromotions("Owner", Set.of("alice", "bob")::contains, sent::add);
        check(sent.equals(List.of("party promote alice", "party promote bob")), "both verified names promote immediately in one flush");
        check(queue("ready").isEmpty(), "flush consumes every candidate");
        queue("ready").addAll(List.of("alice", "bob"));
        PartyWhitelist.flushPromotions("owner", name -> true, sent::add);
        check(sent.size() == 2, "repeated events do not promote either name twice");
        queue("ready").add("charlie");
        PartyWhitelist.flushPromotions("someone_else", name -> true, sent::add);
        check(sent.size() == 2 && !queue("attempted").contains("charlie"), "non-leaders cannot promote");
        queue("ready").clear(); queue("attempted").clear(); leader.set(null, "");
    }
    @SuppressWarnings("unchecked")
    private static Set<String> queue(String name) throws Exception {
        Field field = PartyWhitelist.class.getDeclaredField(name);
        field.setAccessible(true);
        return (Set<String>) field.get(null);
    }
    private static void check(boolean value, String name) { if (!value) throw new AssertionError(name); }
}
