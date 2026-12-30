package com.peter.slate.general.arraylist;

import com.carnage.modernui.core.GuiModule;
import com.carnage.modernui.core.GuiSetting;
import com.carnage.modernui.core.SettingsTypeface;
import com.peter.slate.core.branding.ClientBrand;
import com.peter.slate.core.compat.MinecraftGuiAccess;
import com.peter.slate.core.ui.settings.SlateConfigScreen;
import com.peter.slate.core.ui.screens.SlateHudScreen;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import java.util.*;

/** Live enabled-module names; catalog and glyph styling are cached instead of rebuilt each frame. */
public final class ArrayListHud {
    private static final FontDescription FONT = new FontDescription.Resource(Identifier.parse("slate:menu"));
    private static final int ROW = SettingsTypeface.MENU_HEIGHT + 3;
    private static List<GuiModule> catalog;
    private static List<String> names = List.of(), sorted = List.of();
    private static final Map<String, Component> TEXT = new HashMap<>();
    private static final Map<String, Integer> WIDTHS = new HashMap<>();
    private static final List<String> PREVIEW = List.of("slayer miniboss esp", "star mob esp", "autoclicker", "fullbright");
    private static int ticks, retryTicks;
    private static boolean warned;
    private ArrayListHud() { }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!ArrayListConfig.get().enabled || client.player == null) return;
            if (retryTicks > 0) { retryTicks--; return; }
            if (ticks++ % 2 != 0) return;
            try {
                if (catalog == null) catalog = SlateConfigScreen.modulesForHud();
                var current = ArrayListModel.enabled(catalog);
                if (!current.equals(names)) {
                    names = current; TEXT.clear(); WIDTHS.clear();
                    sorted = ArrayListModel.sorted(names, name -> width(client.font, name));
                }
            } catch (RuntimeException error) {
                catalog = null; names = sorted = List.of(); TEXT.clear(); WIDTHS.clear(); retryTicks = 20;
                if (!warned) org.slf4j.LoggerFactory.getLogger("slate").warn("Could not initialize enabled-module display; will retry", error);
                warned = true;
            }
        });
    }
    private static int width(Font font, String name) { return WIDTHS.computeIfAbsent(name, value -> font.width(text(value))); }
    static Component text(String name) {
        return TEXT.computeIfAbsent(name, value -> {
            var result = Component.empty().withStyle(style -> style.withFont(FONT));
            for (int i = 0; i < value.length(); i++) result.append(Component.literal(value.substring(i, i + 1))
                .withColor(ClientBrand.colorAt((float)i / Math.max(1, value.length() - 1))));
            return result;
        });
    }
    private static List<String> rows(int screenHeight, boolean preview) {
        List<String> source = preview && sorted.isEmpty() ? PREVIEW : sorted;
        var config = ArrayListConfig.get();
        int limit = Math.max(1, (int)((screenHeight - 6) / (ROW * config.scale)));
        if (source.size() <= limit) return source;
        var result = new ArrayList<>(source.subList(0, Math.max(0, limit - 1)));
        result.add("+" + (source.size() - result.size()) + " more");
        return result;
    }
    public static ArrayListModel.Bounds bounds(Font font, int width, int height) { return bounds(font, width, height, true); }
    private static ArrayListModel.Bounds bounds(Font font, int width, int height, boolean preview) {
        var rows = rows(height, preview); var config = ArrayListConfig.get();
        int textWidth = rows.stream().mapToInt(name -> width(font, name)).max().orElse(0);
        return ArrayListModel.bounds(textWidth + 12, rows.size() * ROW + 4, config.rightX, config.y, config.scale, width, height);
    }
    public static void render(GuiGraphicsExtractor graphics, Minecraft client) {
        if (!ArrayListConfig.get().enabled || sorted.isEmpty() || client.player == null || MinecraftGuiAccess.hudHidden(client)
            || MinecraftGuiAccess.screen(client) instanceof SlateHudScreen) return;
        draw(graphics, client.font, graphics.guiWidth(), graphics.guiHeight(), false);
    }
    public static void drawPreview(GuiGraphicsExtractor graphics, Font font, int width, int height) { draw(graphics, font, width, height, true); }
    private static void draw(GuiGraphicsExtractor graphics, Font font, int width, int height, boolean preview) {
        var config = ArrayListConfig.get(); var rows = rows(height, preview); var box = bounds(font, width, height, preview);
        graphics.enableScissor(box.x(), box.y(), box.x() + box.width(), box.y() + box.height());
        graphics.pose().pushMatrix(); graphics.pose().translate(box.x(), box.y()); graphics.pose().scale(config.scale, config.scale);
        int right = Math.round(box.width() / config.scale);
        for (int i = 0; i < rows.size(); i++) {
            var line = text(rows.get(i)); int lineWidth = width(font, rows.get(i)), y = 2 + i * ROW;
            if (config.background) graphics.fill(right - lineWidth - 12, y - 1, right, y + ROW - 1, 0xB010151D);
            graphics.fill(right - 2, y - 1, right, y + ROW - 1, 0xFF000000 | ClientBrand.colorAt((float)i / Math.max(1, rows.size() - 1)));
            graphics.text(font, line, right - lineWidth - 6, y + SettingsTypeface.MENU_BASELINE - 7, 0xFFFFFFFF, config.shadow);
        }
        graphics.pose().popMatrix(); graphics.disableScissor();
    }
    public static void move(Font font, int width, int height, int x, int y) {
        var config = ArrayListConfig.get(); var box = bounds(font, width, height);
        config.rightX = Math.clamp(x, 0, Math.max(0, width - box.width())) + box.width();
        config.y = Math.clamp(y, 0, Math.max(0, height - box.height()));
    }
    public static void reset() {
        var config = ArrayListConfig.get(); config.rightX = -1; config.y = 8; config.scale = 1; config.save();
    }
    public static GuiModule module(Screen parent) {
        var config = ArrayListConfig.get();
        var module = new GuiModule("array-list", "Array List", "Lists enabled modules with the icyaddons blue fade.",
            "Render", false, () -> config.enabled, value -> { config.enabled = value; config.save(); });
        module.add(new GuiSetting.Toggle("background", "Background", () -> config.background, value -> { config.background = value; config.save(); }));
        module.add(new GuiSetting.Toggle("shadow", "Text shadow", () -> config.shadow, value -> { config.shadow = value; config.save(); }));
        module.add(new GuiSetting.Number("scale", "Size", .5, 3, false, "x", () -> config.scale, value -> { config.scale = (float)value; config.save(); }));
        module.add(new GuiSetting.Action("move", "Move array list", () -> MinecraftGuiAccess.setScreen(Minecraft.getInstance(), SlateHudScreen.arrayList(parent))));
        return module;
    }
}
