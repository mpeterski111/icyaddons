package com.peter.slate.core.backend;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Every screen-space display from the bundled features, exposed in Slate's HUD editor. */
public final class BackendHud {
    public record Display(String name, String positionPath, String featureId, List<String> preview) { }
    public record Bounds(int x, int y, int width, int height) {
        public boolean contains(double px, double py) {
            return px >= x - 2 && py >= y - 2 && px < x + width + 2 && py < y + height + 2;
        }
    }
    private static final List<Display> UTILITIES = List.of(
        display("Craft Material Collector", "inventory.bazaar.craftMaterialsFromBazaarPosition", "craft-material-collector",
            "Craft Wolfhound Chestplate", "32x Enchanted Gold Block", "80x Golden Tooth", "Add to craft material collector!"),
        display("Deployable Display", "combat.deployable.position", "deployable-display", "Overflux Power Orb: 28s"),
        display("Deployable Reminder", "combat.deployable.deployableReminder.warningPosition", "deployable-display", "Your Overflux has expired"),
        display("Flare Display", "combat.flare.position", "flare-display", "SOS Flare: 2m 40s"),
        display("Attribute Shard Helper", "inventory.attributeShards.displayPosition", "attribute-shard-helper", "Attribute Shards", "Shard value: 125,000 coins"),
        display("Hunting Box Value", "inventory.attributeShards.huntingBoxValuePosition", "attribute-shard-helper", "Hunting Box: 1,250,000 coins"),
        display("Estimated Chest Value", "inventory.chestValueConfig.position", "estimated-chest-value", "Chest Value: 1,250,000 coins"),
        display("Estimated Item Value", "inventory.estimatedItemValues.position", "estimated-item-value", "Estimated Item Value", "Total: 1,250,000 coins"),
        display("Experiment Display", "inventory.experimentationTable.superpairs.displayPosition", "experiment-notifier", "Superpairs", "Pairs found: 3")
    );
    private BackendHud() { }
    private static Display display(String name, String path, String feature, String... preview) {
        return new Display(name, path, feature, List.of(preview));
    }
    public static List<Display> utilities() { return UTILITIES; }
    public static Display utility(String name) { return UTILITIES.stream().filter(d -> d.name().equals(name)).findFirst().orElse(null); }
    public static List<Display> displays() {
        List<Display> result = new ArrayList<>(UTILITIES);
        for (String name : BackendHooks.trackerNames())
            result.add(display(name, null, null, name, "Drops: 5x Wolf Tooth  1,250 coins", "Total profit: 125,000 coins"));
        return List.copyOf(result);
    }
    public static boolean enabled(Display display) {
        if (display.positionPath() == null) return BackendHooks.trackerEnabled(display.name());
        return BackendCatalog.features().stream().filter(f -> f.id().equals(display.featureId())).anyMatch(BackendHooks::enabled);
    }
    public static int unscaledWidth(Display display, Font font) {
        return Math.max(100, display.preview().stream().mapToInt(font::width).max().orElse(100));
    }
    public static BackendSettings.Layout layout(Display display, Font font, int width, int height) {
        var saved = BackendSettings.get().layouts.get(display.name());
        return saved != null ? saved : BackendHooks.utilityLayout(display.name(), width, height,
            unscaledWidth(display, font), display.preview().size() * 13);
    }
    public static Bounds bounds(Display display, Font font, int width, int height) {
        var layout = layout(display, font, width, height);
        return bounds(layout, unscaledWidth(display, font), display.preview().size() * 13, width, height);
    }
    static Bounds bounds(BackendSettings.Layout layout, int contentWidth, int contentHeight, int width, int height) {
        int w = (int) Math.ceil(contentWidth * layout.scale), h = (int) Math.ceil(contentHeight * layout.scale);
        return new Bounds(Math.clamp(layout.x, 0, Math.max(0, width - w)), Math.clamp(layout.y, 0, Math.max(0, height - h)), w, h);
    }
    public static void move(Display display, Font font, int width, int height, int x, int y) {
        var value = layout(display, font, width, height);
        var saved = new BackendSettings.Layout(); saved.x = x; saved.y = y; saved.scale = value.scale;
        var box = bounds(saved, unscaledWidth(display, font), display.preview().size() * 13, width, height);
        saved.x = box.x(); saved.y = box.y();
        BackendSettings.get().layouts.put(display.name(), saved); BackendHooks.updateLayout(display.name());
    }
    public static void resize(Display display, Font font, int width, int height, float amount) {
        var value = layout(display, font, width, height);
        var saved = new BackendSettings.Layout(); saved.x = value.x; saved.y = value.y; saved.scale = value.scale + amount; saved.normalize();
        BackendSettings.get().layouts.put(display.name(), saved);
        move(display, font, width, height, saved.x, saved.y);
    }
    public static void draw(Display display, GuiGraphicsExtractor graphics, Font font, int width, int height) {
        var layout = layout(display, font, width, height); var box = bounds(display, font, width, height);
        graphics.pose().pushMatrix(); graphics.pose().translate(box.x(), box.y()); graphics.pose().scale(layout.scale, layout.scale);
        for (int line = 0; line < display.preview().size(); line++)
            graphics.text(font, display.preview().get(line), 0, line * 13, line == 0 ? 0xFF79CAE8 : 0xFFFFFFFF, true);
        graphics.pose().popMatrix();
        graphics.outline(box.x() - 2, box.y() - 2, box.width() + 4, box.height() + 4, 0xFFFFFFFF);
    }
}
