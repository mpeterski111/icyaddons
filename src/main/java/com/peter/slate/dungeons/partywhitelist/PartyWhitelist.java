package com.peter.slate.dungeons.partywhitelist;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;

import java.util.*;
import java.util.regex.Pattern;

public final class PartyWhitelist {
    private static final Set<String> WHITELIST = Set.of(
            "friend_one",
            "friend_two"
    );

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
    private static int cooldown;
    private static int listTimeout;

    private PartyWhitelist() {
    }

    public static void register() {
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

            if (WHITELIST.contains(name) && !attempted.contains(name)) {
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
        if (client.player == null || client.getConnection() == null) return;

        if (readingList && --listTimeout <= 0) {
            readingList = false;
            pending.clear();
        }

        if (cooldown > 0) {
            cooldown--;
            return;
        }

        if (!ready.isEmpty()) {
            String name = ready.iterator().next();
            ready.remove(name);

            if (leader.equals(key(client.player.getGameProfile().name()))
                    && WHITELIST.contains(name)
                    && attempted.add(name)) {
                client.getConnection().sendCommand("party promote " + name);
                cooldown = 20;
            }

            return;
        }

        if (!readingList && !pending.isEmpty()) {
            leader = "";
            readingList = true;
            listTimeout = 100;
            cooldown = 20;
            client.getConnection().sendCommand("party list");
        }
    }

    private static void reset() {
        pending.clear();
        ready.clear();
        attempted.clear();
        leader = "";
        readingList = false;
        cooldown = 0;
        listTimeout = 0;
    }
}
