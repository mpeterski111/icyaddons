package com.peter.slate.core.backend;

import com.peter.slate.core.compat.MinecraftGuiAccess;
import com.peter.slate.core.ui.screens.CopyableScreen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.List;
import java.util.ArrayList;

/** One menu for every original profit tracker. */
public final class ProfitTrackersScreen extends CopyableScreen {
    private final Screen parent;
    private record Control(BackendCatalog.Feature feature, SlayerTracker slayer) {
        String name() { return slayer == null ? feature.name() : slayer.displayName(); }
        boolean enabled() { return slayer == null ? BackendSettings.get().enabled(feature) : BackendSettings.get().slayerEnabled(slayer); }
        void toggle() {
            if (slayer == null) BackendSettings.get().setEnabled(feature, !enabled());
            else BackendSettings.get().setSlayerEnabled(slayer, !enabled());
        }
    }
    private final List<Control> trackers = controls();
    private static List<Control> controls() {
        List<Control> result = new ArrayList<>();
        for (var feature : BackendCatalog.features()) if (feature.tracker()) {
            if (feature.id().equals(SlayerTracker.GROUP_ID))
                for (var type : SlayerTracker.values()) result.add(new Control(feature, type));
            else result.add(new Control(feature, null));
        }
        return List.copyOf(result);
    }
    private int page, perPage;
    public ProfitTrackersScreen(Screen parent) { super(Component.literal("Profit Trackers")); this.parent = parent; }
    @Override protected void init() {
        int panel = Math.min(540, width - 20), left = (width - panel) / 2;
        perPage = Math.max(1, (height - 95) / 27);
        int pages = (trackers.size() + perPage - 1) / perPage;
        page = Math.clamp(page, 0, pages - 1);
        for (int index = page * perPage; index < Math.min(trackers.size(), (page + 1) * perPage); index++) {
            var control = trackers.get(index); int y = 49 + (index % perPage) * 27;
            addRenderableWidget(new BackendButton(left, y, Math.max(110, panel - 92), control.name() + (control.enabled() ? "  ON" : "  OFF"), () -> {
                control.toggle(); rebuildWidgets();
            }));
            addRenderableWidget(new BackendButton(left + panel - 84, y, 84, "Move / Size", () -> MinecraftGuiAccess.setScreen(minecraft, com.peter.slate.core.ui.screens.SlateHudScreen.backend(this, control.name()))));
        }
        addRenderableWidget(new BackendButton(left, height - 28, 52, "<", () -> { page--; rebuildWidgets(); }));
        addRenderableWidget(new BackendButton(left + 58, height - 28, 52, ">", () -> { page++; rebuildWidgets(); }));
        addRenderableWidget(new BackendButton(left + panel - 138, height - 28, 72, "All layouts", () -> MinecraftGuiAccess.setScreen(minecraft, new com.peter.slate.core.ui.screens.SlateHudScreen(this))));
        addRenderableWidget(new BackendButton(left + panel - 60, height - 28, 60, "Done", this::onClose));
    }
    @Override public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, 0xE0101519);
        graphics.centeredText(font, title, width / 2, 13, 0xFFFFFFFF);
        graphics.centeredText(font, "SkyHanni originals | enable only the trackers you use", width / 2, 29, 0xFF9EABB5);
        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }
    @Override public void onClose() { BackendSettings.get().save(); MinecraftGuiAccess.setScreen(minecraft, parent); }
    @Override public boolean isPauseScreen() { return false; }
}
