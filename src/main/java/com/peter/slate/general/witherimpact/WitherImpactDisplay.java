package com.peter.slate.general.witherimpact;

import com.carnage.modernui.core.GuiModule;
import com.carnage.modernui.core.GuiSetting;
import com.peter.slate.core.compat.MinecraftGuiAccess;
import com.peter.slate.core.ui.screens.SlateHudScreen;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.*;
import net.minecraft.world.scores.DisplaySlot;
import java.util.HashSet;
import java.util.Set;
import java.util.Locale;

public final class WitherImpactDisplay {
    private static final WitherImpactState STATE = new WitherImpactState(System::nanoTime);
    private static Object level;
    private static final Set<String> BLADES = Set.of("HYPERION", "SCYLLA", "ASTRAEA", "VALKYRIE");
    private WitherImpactDisplay() { }
    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.level != level || client.player == null || client.player.isDeadOrDying() || !WitherImpactConfig.get().enabled) {
                STATE.clear(); level = client.level;
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> { STATE.clear(); level = null; });
    }
    static boolean item(CompoundTag tag) {
        if (tag == null) return false;
        var extra = tag.getCompound("ExtraAttributes").orElse(tag);
        if (!BLADES.contains(extra.getStringOr("id", ""))) return false;
        var list = extra.getListOrEmpty("ability_scroll");
        Set<String> scrolls = new HashSet<>();
        for (int i = 0; i < list.size(); i++) scrolls.add(list.getStringOr(i, ""));
        return scrolls.contains("ULTIMATE_WITHER_SCROLL") || scrolls.containsAll(Set.of("IMPLOSION_SCROLL", "SHADOW_WARP_SCROLL", "WITHER_SHIELD_SCROLL"));
    }
    private static boolean holding(Minecraft client) {
        if (client.player == null) return false;
        var data = client.player.getMainHandItem().get(DataComponents.CUSTOM_DATA);
        return data != null && item(data.copyTag());
    }
    private static boolean skyblock(Minecraft client) {
        if (client.level == null || client.player == null || client.player.isDeadOrDying()) return false;
        var sidebar = client.level.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR);
        return sidebar != null && sidebar.getDisplayName().getString().replaceAll("§.", "").toUpperCase(Locale.ROOT).contains("SKYBLOCK");
    }
    public static void onUse() {
        var client = Minecraft.getInstance();
        if (WitherImpactConfig.get().enabled && client.isWindowActive() && MinecraftGuiAccess.screen(client) == null
            && skyblock(client) && !client.player.isSpectator() && holding(client)) {
            if (level != client.level) { STATE.clear(); level = client.level; }
            STATE.attempt();
        }
    }
    // Same shield sound signature as the pinned SkyHanni ItemAbilityCooldown implementation.
    static boolean shieldSound(String name, float pitch, float volume, double distanceSquared) {
        return name.equals("minecraft:entity.zombie_villager.cure") && Float.isFinite(pitch) && Math.abs(pitch - .6984127f) < .0001f
            && Float.isFinite(volume) && Math.abs(volume - 1f) < .0001f && Double.isFinite(distanceSquared) && distanceSquared >= 0 && distanceSquared <= 6.25;
    }
    public static void onGamePacket(Minecraft client, Packet<?> packet) {
        if (!WitherImpactConfig.get().enabled || client.player == null) return;
        if (packet instanceof ClientboundSoundPacket sound) {
            double dx = sound.getX() - client.player.getX(), dy = sound.getY() - client.player.getY(), dz = sound.getZ() - client.player.getZ();
            if (shieldSound(sound.getSound().value().location().toString(), sound.getPitch(), sound.getVolume(), dx * dx + dy * dy + dz * dz) && skyblock(client)) STATE.confirm();
        } else if (packet instanceof ClientboundSoundEntityPacket sound && sound.getId() == client.player.getId()) {
            if (shieldSound(sound.getSound().value().location().toString(), sound.getPitch(), sound.getVolume(), 0) && skyblock(client)) STATE.confirm();
        } else if (packet instanceof ClientboundSystemChatPacket chat) {
            String text = chat.content().getString().replaceAll("§.", "").strip().toLowerCase(Locale.ROOT);
            if (text.startsWith("you do not have enough mana") || text.startsWith("not enough mana")
                || text.startsWith("you do not have enough vitality") || text.startsWith("not enough vitality")) STATE.reject();
        }
    }
    public record Bounds(int x, int y, int width, int height, float scale) {
        public boolean contains(double px, double py) { return px >= x - 1 && py >= y - 1 && px < x + width + 1 && py < y + height + 1; }
    }
    static Bounds layout(int width, int height, int textWidth, int lineHeight, WitherImpactConfig config) {
        if (width <= 0 || height <= 0 || lineHeight <= 0) return new Bounds(0, 0, 0, 0, 0);
        float scale = Math.min(config.scale, Math.min(Math.max(1, width) / (float) Math.max(1, textWidth), Math.max(1, height) / (float) Math.max(1, lineHeight)));
        int w = Math.min(width, (int) Math.ceil(textWidth * scale)), h = Math.min(height, (int) Math.ceil(lineHeight * scale));
        return new Bounds(Math.clamp(config.x, 0, Math.max(0, width - w)), Math.clamp(config.y, 0, Math.max(0, height - h)), w, h, scale);
    }
    public static String preview() { var c = WitherImpactConfig.get(); return WitherImpactState.text(3200, c.showLabel, c.milliseconds); }
    public static Bounds bounds(Font font, String text, int width, int height) { return layout(width, height, font.width(text), font.lineHeight, WitherImpactConfig.get()); }
    public static void draw(GuiGraphicsExtractor graphics, Font font, String text, int width, int height, boolean ready) {
        var c = WitherImpactConfig.get(); var box = bounds(font, text, width, height);
        if (box.scale() <= 0) return;
        graphics.pose().pushMatrix(); graphics.pose().translate(box.x(), box.y()); graphics.pose().scale(box.scale(), box.scale());
        graphics.text(font, text, 0, 0, 0xFF000000 | (ready ? c.readyColor : c.cooldownColor), true); graphics.pose().popMatrix();
    }
    public static void render(GuiGraphicsExtractor graphics, Minecraft client) {
        var c = WitherImpactConfig.get();
        if (!c.enabled || !STATE.seen() || client.player == null || client.level != level || MinecraftGuiAccess.hudHidden(client)
            || MinecraftGuiAccess.screen(client) instanceof SlateHudScreen) return;
        long remaining = STATE.remainingMillis(); if (remaining == 0 && !c.showReady) return;
        draw(graphics, client.font, WitherImpactState.text(remaining, c.showLabel, c.milliseconds), graphics.guiWidth(), graphics.guiHeight(), remaining == 0);
    }
    public static GuiModule module(Screen parent) {
        var c = WitherImpactConfig.get();
        var module = new GuiModule("wither-impact-display", "Wither Impact Display", "Shows the healing cooldown after a confirmed Wither Shield activation.", "General", false,
            () -> c.enabled, value -> { c.enabled = value; STATE.clear(); c.save(); });
        module.add(new GuiSetting.Toggle("ready", "Show when ready", () -> c.showReady, value -> { c.showReady = value; c.save(); }));
        module.add(new GuiSetting.Toggle("label", "Show label", () -> c.showLabel, value -> { c.showLabel = value; c.save(); }));
        module.add(new GuiSetting.Toggle("ms", "Milliseconds", () -> c.milliseconds, value -> { c.milliseconds = value; c.save(); }));
        module.add(new GuiSetting.Number("size", "Size", .5, 4, false, "x", () -> c.scale, value -> { c.scale = (float) value; c.save(); }));
        module.add(new GuiSetting.Color("ready-color", "Ready color", () -> 0xFF000000 | c.readyColor, value -> { c.readyColor = value; c.save(); }));
        module.add(new GuiSetting.Color("cooldown-color", "Cooldown color", () -> 0xFF000000 | c.cooldownColor, value -> { c.cooldownColor = value; c.save(); }));
        module.add(new GuiSetting.Action("position", "Position / Size", () -> MinecraftGuiAccess.setScreen(Minecraft.getInstance(), SlateHudScreen.witherImpact(parent))));
        return module;
    }
}
