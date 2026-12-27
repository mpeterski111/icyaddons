package com.peter.slate.core.backend;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

final class BackendButton extends AbstractButton {
    private final Runnable action;
    BackendButton(int x, int y, int width, String label, Runnable action) {
        super(x, y, width, 20, Component.literal(label)); this.action = action;
    }
    @Override public void onPress(InputWithModifiers input) { action.run(); }
    @Override protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(getX(), getY(), getRight(), getBottom(), isHovered() ? 0xFF34434E : 0xFF222A30);
        graphics.centeredText(Minecraft.getInstance().font, getMessage(), getX() + getWidth() / 2, getY() + 6, 0xFFE5EDF1);
    }
    @Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }
}
