package com.peter.slate.dungeons.partywhitelist;

import com.carnage.modernui.core.GuiModule;
import com.carnage.modernui.core.GuiSetting;
import com.peter.slate.general.chat.ChatMessages;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;

import java.util.*;
import java.util.regex.Pattern;

public final class PartyWhitelist {
    private static final Pattern JOIN =
            Pattern.compile("^([a-zA-Z0-9_]{1,16}) joined the party\\.$");

    private static final Pattern LEAVE =
            Pattern.compile("^([a-zA-Z0-9_]{1,16}) (?:has left|has been removed from) the party\\.$");

    private static final Pattern PROMOTED =
            Pattern.compile("^.+ has promoted ([a-zA-Z0-9_]{1,16}) to Party Moderator[.!]?$");

    private static final Set<String> pending = new LinkedHashSet<>();
    private static final Set<String> ready = new LinkedHashSet<>();
    private static final Set<String> attempted = new HashSet<>();

    private static String leader = "";
    private static boolean readingList;
    private static int listTimeout;

    private PartyWhitelist() {
    }

    public static void register() {
        PartyWhitelistConfig.get();
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) onChat(message.getString());
        });

        ClientTickEvents.END_CLIENT_TICK.register(PartyWhitelist::tick);

        ClientPlayConnectionEvents.DISCONNECT.register(
                (handler, client) -> reset()
        );
    }

    private static String clean(String text) {
        return text.replaceAll("§.", "")
                .replaceAll("\\[[^\\]]*]\\s*", "")
                .strip();
    }

    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    private static Set<String> names(String text) {
        Set<String> names = new HashSet<>();

        for (String part : text.split("●")) {
            String name = part.strip();

            if (name.matches("[a-zA-Z0-9_]{1,16}")) {
                names.add(key(name));
            }
        }

        return names;
    }

    private static void onChat(String raw) {
        if (!PartyWhitelistConfig.get().enabled) return;
        String text = clean(raw);

        if (text.equals("You left the party.")
                || text.equals("You are not currently in a party.")
                || text.equals("You are not in a party.")
                || text.startsWith("You have been kicked from the party")
                || text.contains("has disbanded the party")
                || text.startsWith("The party was disbanded")) {
            reset();
            return;
        }

        if (text.contains(" to Party Leader")
                || text.startsWith("The party was transferred")) {
            pending.clear();
            ready.clear();
            leader = "";
            readingList = false;
            return;
        }

        var join = JOIN.matcher(text);

        if (join.matches()) {
            String name = key(join.group(1));

            if (PartyWhitelistConfig.get().contains(name) && !attempted.contains(name)) {
                pending.add(name);
            }
        }

        var leave = LEAVE.matcher(text);

        if (leave.matches()) {
            String name = key(leave.group(1));
            pending.remove(name);
            ready.remove(name);
            attempted.remove(name);
        }

        var promoted = PROMOTED.matcher(text);

        if (promoted.matches()) {
            String name = key(promoted.group(1));
            pending.remove(name);
            ready.remove(name);
            attempted.add(name);
        }

        if (!readingList) return;

        if (text.startsWith("Party Leader:")) {
            leader = names(text.substring("Party Leader:".length()))
                    .stream().findFirst().orElse("");
        } else if (text.startsWith("Party Moderators:")) {
            for (String name : names(text.substring("Party Moderators:".length()))) {
                pending.remove(name);
                ready.remove(name);
                attempted.add(name);
            }
        } else if (text.startsWith("Party Members:")) {
            var client = Minecraft.getInstance();
            var members = names(text.substring("Party Members:".length()));

            if (client.player != null
                    && leader.equals(key(client.player.getGameProfile().name()))) {
                for (String name : pending) {
                    if (members.contains(name) && !attempted.contains(name)) {
                        ready.add(name);
                    }
                }
            }

            pending.clear();
            readingList = false;
        }
    }

    private static void tick(Minecraft client) {
        if (!PartyWhitelistConfig.get().enabled) { reset(); return; }
        if (client.player == null || client.getConnection() == null) return;
        pending.removeIf(name -> !PartyWhitelistConfig.get().contains(name));
        ready.removeIf(name -> !PartyWhitelistConfig.get().contains(name));

        if (readingList && --listTimeout <= 0) {
            readingList = false;
            pending.clear();
        }

        if (!ready.isEmpty()) {
            flushPromotions(key(client.player.getGameProfile().name()), PartyWhitelistConfig.get()::contains,
                client.getConnection()::sendCommand);
            return;
        }

        if (!readingList && !pending.isEmpty()) {
            leader = "";
            readingList = true;
            listTimeout = 100;
            client.getConnection().sendCommand("party list");
        }
    }

    /** Flush every verified member together, without a timer between names. */
    static void flushPromotions(String localName, java.util.function.Predicate<String> whitelisted,
                                java.util.function.Consumer<String> send) {
        var iterator = ready.iterator();
        while (iterator.hasNext()) {
            String name = iterator.next();
            iterator.remove();
            if (leader.equals(key(localName)) && whitelisted.test(name) && attempted.add(name))
                send.accept("party promote " + name);
        }
    }

    private static void reset() {
        pending.clear();
        ready.clear();
        attempted.clear();
        leader = "";
        readingList = false;
        listTimeout = 0;
    }

    private static void notice(String message) {
        var client = Minecraft.getInstance();
        if (client.player != null) client.player.sendSystemMessage(ChatMessages.prefix()
            .append(net.minecraft.network.chat.Component.literal(message).withColor(0xFFFFFF)));
    }

    public static GuiModule module() {
        return module(PartyWhitelistConfig.get(), () -> PartyWhitelistConfig.get().save(), PartyWhitelist::notice);
    }

    static GuiModule module(PartyWhitelistConfig config, java.util.function.BooleanSupplier save,
                            java.util.function.Consumer<String> feedback) {
        String[] entry = {""}, selected = {config.players().isEmpty() ? "" : config.players().getFirst()};
        var module = new GuiModule("party-whitelist", "Party Whitelist",
            "Promotes each whitelisted party member once per join while you are leader.", "Dungeons", false,
            () -> config.enabled, value -> {
                config.enabled = value;
                reset();
                if (!save.getAsBoolean()) feedback.accept("Could not save the whitelist switch; it changed for this session.");
            });
        module.add(new GuiSetting.Text("player", "Player IGN", false, 16, () -> entry[0], value -> entry[0] = value)
            .description("Enter an IGN using letters, numbers or underscores. Names are matched without case sensitivity."));
        module.add(new GuiSetting.Action("add", "Add player", () -> {
            if (!PartyWhitelistConfig.valid(entry[0])) {
                feedback.accept("Enter a valid IGN: 1–16 letters, numbers or underscores.");
                return;
            }
            var previous = config.players();
            if (!config.add(entry[0])) { feedback.accept("That player is already whitelisted."); return; }
            if (!save.getAsBoolean()) {
                config.restore(previous);
                feedback.accept("Could not save the whitelist. The player was not added.");
                return;
            }
            selected[0] = entry[0].strip();
            entry[0] = "";
            // Adding a current party member also checks their role before promotion.
            if (config.enabled && !attempted.contains(key(selected[0]))) pending.add(key(selected[0]));
            feedback.accept("Whitelisted " + selected[0] + ".");
        }));
        module.add(new GuiSetting.Mode("selected", "Whitelisted player",
            () -> config.players().isEmpty() ? List.of("No players") : config.players(),
            () -> config.contains(selected[0]) ? selected[0] : config.players().isEmpty() ? "No players" : config.players().getFirst(),
            value -> selected[0] = value).visibleWhen(() -> !config.players().isEmpty()));
        module.add(new GuiSetting.Action("remove", "Remove selected player", () -> {
            String player = config.contains(selected[0]) ? selected[0] : config.players().isEmpty() ? "" : config.players().getFirst();
            var previous = config.players();
            if (!config.remove(player)) return;
            if (!save.getAsBoolean()) {
                config.restore(previous);
                feedback.accept("Could not save the whitelist. The player was not removed.");
                return;
            }
            pending.remove(key(player));
            ready.remove(key(player));
            selected[0] = config.players().isEmpty() ? "" : config.players().getFirst();
            feedback.accept("Removed " + player + " from the whitelist.");
        }).visibleWhen(() -> !config.players().isEmpty()));
        return module;
    }
}
