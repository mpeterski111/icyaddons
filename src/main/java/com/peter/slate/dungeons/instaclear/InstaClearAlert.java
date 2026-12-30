package com.peter.slate.dungeons.instaclear;

import com.carnage.modernui.core.GuiModule;
import com.peter.slate.core.bootstrap.SlateClient;
import com.peter.slate.dungeons.highlight.HighlightRooms;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.scores.DisplaySlot;
import java.util.Locale;

/** dtMap by ricedotwho (rice.who), BSD-3-Clause. Native packet adapter; no dtMap installation required. */
public final class InstaClearAlert {
    static final String START = "[NPC] Mort: Here, I found this map when I first entered the dungeon.";
    static final String MESSAGE = "[icyaddons] room insta cleared";
    private static final BloodRushMap MAP = new BloodRushMap();
    private static Object world;
    private static boolean started;
    private static int pending, cooldown;
    private InstaClearAlert() { }
    private static void sync(Minecraft client) {
        if (world != client.level) { world = client.level; MAP.reset(); started = false; pending = cooldown = 0; }
    }
    public static void register() {
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> { world = null; MAP.reset(); started = false; pending = 0; });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            sync(client);
            if (!InstaClearConfig.get().enabled || !active(client)) { pending = 0; return; }
            if (cooldown > 0) cooldown--;
            if (pending > 0 && cooldown == 0) { client.getConnection().sendCommand("pc " + MESSAGE); pending--; cooldown = 20; }
        });
    }
    static boolean startMessage(String message) { return message != null && message.replaceAll("§.", "").strip().equals(START); }
    public static void chat(Minecraft client, String message) {
        if (!client.isSameThread()) return;
        sync(client);
        if (active(client) && startMessage(message)) { started = true; MAP.reset(); pending = 0; }
    }
    public static void mapUpdated(Minecraft client, MapId id) {
        if (!client.isSameThread()) return;
        sync(client);
        if (!active(client)) return;
        var items = client.player.getInventory().getNonEquipmentItems();
        if (items.size() <= 8 || !id.equals(items.get(8).get(DataComponents.MAP_ID))) return;
        var data = MapItem.getSavedData(id, client.level);
        if (data == null) return;
        int alerts = MAP.update(data.colors, floor(client), started && InstaClearConfig.get().enabled);
        pending = Math.min(36, pending + alerts);
    }
    private static boolean active(Minecraft client) {
        if (client.player == null || client.level == null || client.getConnection() == null || client.getCurrentServer() == null
            || SlateClient.isBossStarted() || !SlateClient.isInDungeon(client)) return false;
        String host = client.getCurrentServer().ip.toLowerCase(Locale.ROOT).split(":", 2)[0];
        return host.equals("hypixel.net") || host.endsWith(".hypixel.net");
    }
    private static int floor(Minecraft client) {
        var board = client.level.getScoreboard(); var objective = board.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (objective == null) return -1;
        for (var score : board.listPlayerScores(objective)) {
            var team = board.getPlayersTeam(score.owner());
            String found = HighlightRooms.floorFrom(score.display() == null ? score.owner() : score.display().getString());
            if (found == null && team != null) found = HighlightRooms.floorFrom(team.getPlayerPrefix().getString() + team.getPlayerSuffix().getString());
            if (found != null) return found.charAt(1) - '0';
        }
        return -1;
    }
    public static GuiModule module() {
        var config = InstaClearConfig.get();
        return new GuiModule("insta-clear-alert", "Insta Clear Alert", "dtMap blood-rush insta clear detection by ricedotwho. Sends party chat.",
            "Dungeon", false, () -> config.enabled, value -> { config.enabled = value; pending = 0; config.save(); });
    }
}
