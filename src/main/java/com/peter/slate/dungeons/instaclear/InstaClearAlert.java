package com.peter.slate.dungeons.instaclear;

import com.carnage.modernui.core.GuiModule;
import com.peter.slate.core.bootstrap.SlateClient;
import com.peter.slate.dungeons.highlight.HighlightRooms;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.scores.DisplaySlot;
import java.util.*;
import java.util.regex.Pattern;

public final class InstaClearAlert {
    public static final String MESSAGE = "[icyaddons] room insta cleared";
    private static final DungeonClearMap MAP = new DungeonClearMap();
    private static final InstaClearState STATE = new InstaClearState();
    private static final Set<UUID> KEY_ENTITIES = new HashSet<>();
    private static final Pattern FORMATTING = Pattern.compile("§.");
    private static Object world;
    private static int tick;
    private static boolean running;
    private InstaClearAlert() { }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(InstaClearAlert::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> { reset(); world = null; });
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
            if (!overlay && HighlightRooms.isRunEntry(message.getString())) reset();
            return true;
        });
    }
    private static void reset() { STATE.reset(); MAP.reset(); KEY_ENTITIES.clear(); tick = 0; running = false; }
    private static boolean active(Minecraft client) {
        if (!InstaClearConfig.get().enabled || client.player == null || client.level == null
            || client.getConnection() == null || client.getCurrentServer() == null || SlateClient.isBossStarted()) return false;
        String host = client.getCurrentServer().ip.toLowerCase(Locale.ROOT).split(":", 2)[0];
        return (host.equals("hypixel.net") || host.endsWith(".hypixel.net")) && SlateClient.isInDungeon(client)
            && HighlightRooms.Cell.at(client.player.getX(), client.player.getZ()).inGrid();
    }
    private static void tick(Minecraft client) {
        if (world != client.level) { reset(); world = client.level; }
        if (!active(client)) { if (running) reset(); return; }
        running = true;
        long now = System.nanoTime();
        if (tick++ % 4 == 0) {
            // Keys are remembered for the whole run, including a key picked up before the map updates.
            for (Entity entity : client.level.entitiesForRendering()) observeKey(entity);
            var items = client.player.getInventory().getNonEquipmentItems();
            if (items.size() > 8) {
                var id = items.get(8).get(DataComponents.MAP_ID);
                var data = id == null ? null : MapItem.getSavedData(id, client.level);
                if (data != null) {
                    var snapshot = MAP.read(data.colors, floor(client));
                    var cell = HighlightRooms.Cell.at(client.player.getX(), client.player.getZ());
                    STATE.sample(snapshot, MAP.roomCells(data.colors, cell.z() * 6 + cell.x(), snapshot), now);
                }
            }
        }
        if (STATE.poll(now)) client.getConnection().sendCommand("pc " + MESSAGE);
    }
    private static int floor(Minecraft client) {
        var scoreboard = client.level.getScoreboard();
        var objective = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (objective == null) return -1;
        for (var score : scoreboard.listPlayerScores(objective)) {
            var team = scoreboard.getPlayersTeam(score.owner());
            String text = score.display() == null ? score.owner() : score.display().getString();
            String found = HighlightRooms.floorFrom(text);
            if (found == null && team != null) found = HighlightRooms.floorFrom(team.getPlayerPrefix().getString() + team.getPlayerSuffix().getString());
            if (found != null) return found.charAt(1) - '0';
        }
        return -1;
    }
    /** Called after key metadata is applied and before a pickup removes the item, even inside bundles. */
    public static void entityUpdated(Minecraft client, int id) {
        if (!client.isSameThread() || client.level == null || !InstaClearConfig.get().enabled) return;
        Entity entity = client.level.getEntity(id);
        if (entity == null || !key(entity) || !active(client)) return;
        if (world != client.level) { reset(); world = client.level; }
        observeKey(entity);
    }
    private static void observeKey(Entity entity) {
        if (entity.isRemoved() || KEY_ENTITIES.contains(entity.getUUID()) || !key(entity)) return;
        var cell = HighlightRooms.Cell.at(entity.getX(), entity.getZ());
        if (cell.inGrid()) { KEY_ENTITIES.add(entity.getUUID()); STATE.keyDropped(cell.z() * 6 + cell.x()); }
    }
    private static boolean key(Entity entity) {
        return entity instanceof ItemEntity item && key(item.getItem())
            || entity.getCustomName() != null && keyName(entity.getCustomName().getString());
    }
    static boolean keyName(String name) {
        return name != null && FORMATTING.matcher(name).replaceAll("").strip().equalsIgnoreCase("Wither Key");
    }
    static boolean key(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (keyName(stack.getHoverName().getString())) return true;
        var custom = stack.get(DataComponents.CUSTOM_DATA);
        if (custom == null) return false;
        var tag = custom.copyTag();
        String id = tag.getString("id").orElseGet(() -> tag.getCompound("ExtraAttributes")
            .flatMap(extra -> extra.getString("id")).orElse(""));
        return id.equals("WITHER_KEY") || id.equals("DUNGEON_WITHER_KEY");
    }
    public static GuiModule module() {
        var config = InstaClearConfig.get();
        return new GuiModule("insta-clear-alert", "Insta Clear Alert",
            "Sends party chat once when your room clears without a Wither Key drop. Waits one second for delayed key packets.",
            "Dungeon", false, () -> config.enabled, enabled -> { config.enabled = enabled; reset(); config.save(); });
    }
}
