package com.peter.slate.general.notifications;

import com.peter.slate.core.branding.ClientBrand;
import com.peter.slate.core.compat.MinecraftGuiAccess;
import com.peter.slate.core.ui.screens.SlateHudScreen;
import java.util.Locale;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;

/** Compact corner cards, with readable text and a short enter/exit transition. */
public final class ToggleNotifications {
    private static final NotificationQueue QUEUE = new NotificationQueue(System::nanoTime);
    private static final FontDescription FONT = new FontDescription.Resource(Identifier.parse("slate:menu"));
    private ToggleNotifications() { }

    public static void register() {
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> QUEUE.clear());
    }
    public static void toggle(String module, boolean enabled) { QUEUE.toggle(module, enabled); }
    private static Component text(String value) { return Component.literal(value).withStyle(style -> style.withFont(FONT)); }

    public static void render(GuiGraphicsExtractor graphics, Minecraft client) {
        if (client.player == null || MinecraftGuiAccess.hudHidden(client)
            || MinecraftGuiAccess.screen(client) instanceof SlateHudScreen) return;
        int margin = 8, maxWidth = Math.min(190, graphics.guiWidth() - 2 * margin), height = 31;
        if (maxWidth < 80) return;
        int index = 0;
        long now = System.nanoTime();
        for (var entry : QUEUE.visible().reversed()) {
            float opacity = NotificationQueue.opacity(entry, now);
            int width = Math.min(maxWidth, Math.max(128, client.font.width(text(entry.module())) + 32));
            int x = graphics.guiWidth() - margin - width + Math.round(10 * (1 - opacity));
            int y = graphics.guiHeight() - margin - height - index++ * (height + 5);
            if (y < margin) break;
            int stateColor = entry.enabled() ? ClientBrand.MIDDLE_BLUE : 0xE58D9D;
            rounded(graphics, x - 1, y - 1, width + 2, height + 2, alpha(0xB0000000, opacity));
            rounded(graphics, x, y, width, height, alpha(0xFF35404D, opacity));
            rounded(graphics, x + 1, y + 1, width - 2, height - 2, alpha(0xF2161C25, opacity));
            String name = entry.module().toLowerCase(Locale.ROOT);
            while (name.length() > 1 && client.font.width(text(name)) > width - 24) name = name.substring(0, name.length() - 1);
            graphics.text(client.font, text(name), x + 10, y + 6, alpha(0xFFEAF0F5, opacity), false);
            graphics.text(client.font, text(entry.enabled() ? "enabled" : "disabled"), x + 10, y + 18,
                alpha(0xFF000000 | stateColor, opacity), false);
            int remaining = Math.round((width - 8) * NotificationQueue.remaining(entry, now));
            for (int piece = 0; piece < 6; piece++) {
                int start = remaining * piece / 6, end = remaining * (piece + 1) / 6;
                if (end > start) graphics.fill(x + 4 + start, y + height - 3, x + 4 + end, y + height - 2,
                    alpha(0xFF000000 | ClientBrand.colorAt(piece / 5F), opacity));
            }
        }
    }

    private static int alpha(int color, float opacity) {
        return Math.round((color >>> 24) * opacity) << 24 | color & 0xFFFFFF;
    }
    private static void rounded(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int color) {
        graphics.fill(x + 2, y, x + width - 2, y + 1, color);
        graphics.fill(x + 1, y + 1, x + width - 1, y + 3, color);
        graphics.fill(x, y + 3, x + width, y + height - 3, color);
        graphics.fill(x + 1, y + height - 3, x + width - 1, y + height - 1, color);
        graphics.fill(x + 2, y + height - 1, x + width - 2, y + height, color);
    }
}
