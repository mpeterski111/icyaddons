package com.peter.slate.core.backend;

import com.peter.slate.core.compat.MinecraftGuiAccess;
import com.peter.slate.core.ui.screens.CopyableScreen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.List;

/** One menu for every original profit tracker. */
public final class ProfitTrackersScreen extends CopyableScreen {
    private final Screen parent;
    private final List<BackendCatalog.Feature> trackers = BackendCatalog.features().stream().filter(BackendCatalog.Feature::tracker).toList();
    private int page, perPage;
    public ProfitTrackersScreen(Screen parent) { super(Component.literal("Profit Trackers")); this.parent = parent; }
    @Override protected void init() {
        int panel = Math.min(540, width - 20), left = (width - panel) / 2;
        perPage = Math.max(1, (height - 95) / 27);
        int pages = (trackers.size() + perPage - 1) / perPage;
        page = Math.clamp(page, 0, pages - 1);
        for (int index = page * perPage; index < Math.min(trackers.size(), (page + 1) * perPage); index++) {
            var feature = trackers.get(index); int y = 49 + (index % perPage) * 27;
            addRenderableWidget(new BackendButton(left, y, Math.max(110, panel - 162), feature.name() + (BackendSettings.get().enabled(feature) ? "  ON" : "  OFF"), () -> {
                BackendSettings.get().setEnabled(feature, !BackendSettings.get().enabled(feature)); rebuildWidgets();
            }));
            addRenderableWidget(new BackendButton(left + panel - 154, y, 70, "Move / Size", () -> MinecraftGuiAccess.setScreen(minecraft, new TrackerLayoutScreen(this, feature.name()))));
            addRenderableWidget(new BackendButton(left + panel - 78, y, 78, "Settings", () -> BackendHooks.openOriginalSettings(feature)));
        }
        addRenderableWidget(new BackendButton(left, height - 28, 52, "<", () -> { page--; rebuildWidgets(); }));
        addRenderableWidget(new BackendButton(left + 58, height - 28, 52, ">", () -> { page++; rebuildWidgets(); }));
        addRenderableWidget(new BackendButton(left + panel - 138, height - 28, 72, "All layouts", () -> MinecraftGuiAccess.setScreen(minecraft, new TrackerLayoutScreen(this, null))));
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
