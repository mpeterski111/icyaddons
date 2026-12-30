package com.carnage.modernui;

import com.carnage.modernui.core.*;
import com.carnage.modernui.screens.ModernGuiScreen;
import com.carnage.modernui.themes.Theme;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayDeque;
import javax.imageio.ImageIO;

/** Renders the real menu offscreen, without launching Minecraft. */
final class BrowserPreview extends BrowserChecks.Renderer {
    private final BufferedImage image = new BufferedImage(1920, 1080, BufferedImage.TYPE_INT_ARGB);
    private final Graphics2D graphics = image.createGraphics();
    private final java.util.Deque<Shape> clips = new java.util.LinkedList<>();
    private boolean compact;
    private BufferedImage wallpaper;

    private BrowserPreview() {
        String background = System.getenv("ICYADDONS_PREVIEW_BACKGROUND");
        if (background != null && !background.isBlank()) {
            try { wallpaper = ImageIO.read(Path.of(background).toFile()); }
            catch (java.io.IOException error) { throw new IllegalArgumentException("Cannot read preview background", error); }
        }
        graphics.scale(2, 2);
        graphics.setFont(SettingsTypeface.FONT);
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
    }

    static void write(String destination) throws Exception {
        var renderer = new BrowserPreview();
        var host = new BrowserChecks.Host(960, 540, renderer);
        host.style = new GuiModule("gui-style", "GUI Style", "", "GUI Style", false, () -> true, null);
        for (String category : new String[]{"Dungeons", "Floor 7", "Slayer", "General", "Render", "Cosmetics"}) {
            if (category.equals("Slayer")) continue;
            host.modules.add(new GuiModule(category, "Example", "", category, false, () -> false, value -> {}));
        }
        GuiModule selected = null;
        for (String name : new String[]{"Sven Helper", "Slayer Boss ESP", "Slayer Miniboss ESP", "Auto Blaze Daggers", "Shuriken Alert", "Slayer Boss Spawned"}) {
            boolean blaze = name.equals("Auto Blaze Daggers");
            var module = new GuiModule(name, name, "", "Slayer", false, () -> blaze, value -> {});
            if (blaze) {
                module.add(new GuiSetting.Toggle("own", "Only your boss", () -> true, value -> {}));
                module.add(new GuiSetting.Number("delay", "Swap delay", 0, 300, true, " ms", () -> 100, value -> {}));
                selected = module;
            }
            host.modules.add(module);
        }
        var screen = new ModernGuiScreen(host); screen.init(); screen.selectModule(selected); host.draw(screen);
        ImageIO.write(renderer.image, "png", Path.of(destination).toFile());
        renderer.graphics.dispose();
    }

    @Override public void background(Theme theme) {
        graphics.setColor(new Color(0xFF26313D, true)); graphics.fillRect(0, 0, 960, 540);
    }
    @Override public void panelBackground(float x, float y, float width, float height) {
        if (wallpaper == null) return;
        Shape clip = graphics.getClip();
        Composite composite = graphics.getComposite();
        graphics.clip(new Rectangle.Float(x, y, width, height));
        float scale = Math.max(width / wallpaper.getWidth(), height / wallpaper.getHeight());
        int drawWidth = Math.round(wallpaper.getWidth() * scale), drawHeight = Math.round(wallpaper.getHeight() * scale);
        graphics.setComposite(AlphaComposite.SrcOver.derive(0.85f));
        graphics.drawImage(wallpaper, Math.round(x + (width - drawWidth) / 2), Math.round(y + (height - drawHeight) / 2), drawWidth, drawHeight, null);
        graphics.setComposite(composite);
        graphics.setColor(new Color(0x66050A10, true));
        graphics.fill(new Rectangle.Float(x, y, width, height));
        graphics.setClip(clip);
    }
    @Override public void roundedRect(float x, float y, float w, float h, float radius, int color) {
        graphics.setColor(new Color(color, true)); graphics.fill(new RoundRectangle2D.Float(x, y, w, h, radius * 2, radius * 2));
    }
    @Override public void circle(float x, float y, float radius, int color) {
        roundedRect(x - radius, y - radius, radius * 2, radius * 2, radius, color);
    }
    @Override public void text(String value, float x, float y, int color) {
        graphics.setColor(new Color(color, true)); graphics.drawString(value, x, y + (compact ? SettingsTypeface.MENU_BASELINE : SettingsTypeface.BASELINE));
    }
    @Override public void scaledText(String value, float x, float y, float scale, int color) {
        var transform = graphics.getTransform();
        graphics.translate(x, y); graphics.scale(scale, scale); text(value, 0, 0, color); graphics.setTransform(transform);
    }
    @Override public int textWidth(String value) {
        return (int)Math.ceil((compact ? SettingsTypeface.MENU_FONT : SettingsTypeface.FONT).getStringBounds(value, SettingsTypeface.CONTEXT).getWidth());
    }
    @Override public float textHeight() { return compact ? SettingsTypeface.MENU_HEIGHT : SettingsTypeface.HEIGHT; }
    @Override public void compactFont() { compact = true; graphics.setFont(SettingsTypeface.MENU_FONT); }
    @Override public void pushClip(float x, float y, float w, float h) {
        clips.push(graphics.getClip()); graphics.clip(new Rectangle.Float(x, y, w, h));
    }
    @Override public void popClip() { graphics.setClip(clips.pop()); }
}
