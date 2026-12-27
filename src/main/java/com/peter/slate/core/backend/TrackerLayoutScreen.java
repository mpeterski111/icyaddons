package com.peter.slate.core.backend;

import com.peter.slate.core.compat.MinecraftGuiAccess;
import com.peter.slate.core.ui.screens.CopyableScreen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import java.util.List;

/** Preview one independently saved display at a time, including discovered Slayer tiers. */
public final class TrackerLayoutScreen extends CopyableScreen {
    private final Screen parent;
    private String selected;
    private int offsetX, offsetY;
    private boolean dragging;
    public TrackerLayoutScreen(Screen parent, String selected) { super(Component.literal("Tracker Layouts")); this.parent = parent; this.selected = selected; }
    @Override protected void init() {
        List<String> names = BackendHooks.trackerNames();
        if (selected == null || !names.contains(selected)) selected = names.getFirst();
        addRenderableWidget(CycleButton.builder(Component::literal, selected).withValues(names)
            .create(Math.max(4, (width - 300) / 2), 34, Math.min(300, width - 8), 20, Component.literal("Display"),
                (button, value) -> { selected = value; dragging = false; }));
        addRenderableWidget(new BackendButton(width / 2 - 88, height - 27, 84, "Reset", () -> {
            BackendSettings.get().layouts.put(selected, new BackendSettings.Layout()); BackendHooks.updateLayout(selected);
        }));
        addRenderableWidget(new BackendButton(width / 2 + 4, height - 27, 84, "Done", this::onClose));
    }
    private int boxWidth() { return (int) Math.ceil(Math.max(font.width(selected), 130) * BackendSettings.get().layout(selected).scale) + 8; }
    private int boxHeight() { return (int) Math.ceil(40 * BackendSettings.get().layout(selected).scale) + 8; }
    private void clamp() {
        var layout = BackendSettings.get().layout(selected); layout.normalize();
        layout.x = Math.clamp(layout.x, 0, Math.max(0, width - boxWidth()));
        layout.y = Math.clamp(layout.y, 0, Math.max(0, height - boxHeight()));
        BackendHooks.updateLayout(selected);
    }
    @Override public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, 0x60101519);
        graphics.centeredText(font, "Left + drag to move | Scroll to resize | Preview values", width / 2, 15, 0xFFFFFFFF);
        var layout = BackendSettings.get().layout(selected);
        int x = layout.x, y = layout.y;
        graphics.fill(x - 3, y - 3, x + boxWidth(), y + boxHeight(), 0x60252D34);
        graphics.fill(x - 3, y - 3, x + boxWidth(), y - 2, 0xFF79CAE8);
        graphics.pose().pushMatrix(); graphics.pose().translate(x, y); graphics.pose().scale(layout.scale, layout.scale);
        graphics.text(font, selected, 0, 0, 0xFF79CAE8, true);
        graphics.text(font, "Total profit: 0 coins", 0, 14, 0xFFFFFFFF, true);
        graphics.text(font, "Items tracked: 0", 0, 27, 0xFFACBAC4, true);
        graphics.pose().popMatrix();
        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }
    private boolean inside(double x, double y) {
        var layout = BackendSettings.get().layout(selected);
        return x >= layout.x - 3 && y >= layout.y - 3 && x < layout.x + boxWidth() && y < layout.y + boxHeight();
    }
    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        if (event.button() == 0 && inside(event.x(), event.y())) {
            var layout = BackendSettings.get().layout(selected);
            offsetX = (int) event.x() - layout.x; offsetY = (int) event.y() - layout.y; dragging = true; return true;
        }
        return false;
    }
    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (!dragging) return super.mouseDragged(event, dx, dy);
        var layout = BackendSettings.get().layout(selected);
        layout.x = (int) event.x() - offsetX; layout.y = (int) event.y() - offsetY; clamp(); return true;
    }
    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (dragging) { dragging = false; BackendSettings.get().save(); return true; }
        return super.mouseReleased(event);
    }
    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (!inside(x, y)) return super.mouseScrolled(x, y, dx, dy);
        var layout = BackendSettings.get().layout(selected); layout.scale += (float) Math.signum(dy) * .05f;
        clamp(); return true;
    }
    @Override public void onClose() { BackendSettings.get().save(); MinecraftGuiAccess.setScreen(minecraft, parent); }
    @Override public boolean isPauseScreen() { return false; }
}
