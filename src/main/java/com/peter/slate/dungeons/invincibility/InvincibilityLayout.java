package com.peter.slate.dungeons.invincibility;

/** Screen-space layout shared by the live HUD and its drag editor. */
public final class InvincibilityLayout {
    public record Bounds(int x, int y, int width, int height, float scale) {
        public boolean contains(double mouseX, double mouseY) { return mouseX >= x && mouseY >= y && mouseX < x + width && mouseY < y + height; }
    }
    private InvincibilityLayout() { }
    public static Bounds bounds(int screenWidth, int screenHeight, int unscaledWidth, int unscaledHeight,
                                float scale, int x, int y, boolean centered) {
        if (screenWidth <= 0 || screenHeight <= 0) return new Bounds(0, 0, 0, 0, 0);
        unscaledWidth = Math.max(1, unscaledWidth); unscaledHeight = Math.max(1, unscaledHeight);
        float safeScale = Float.isFinite(scale) ? Math.clamp(scale, 0.5f, 8f) : 1;
        safeScale = Math.min(safeScale, Math.min(screenWidth / (float) unscaledWidth, screenHeight / (float) unscaledHeight));
        int width = Math.max(1, (int) Math.ceil(unscaledWidth * safeScale));
        int height = Math.max(1, (int) Math.ceil(unscaledHeight * safeScale));
        int left = x < 0 && centered ? (screenWidth - width) / 2 : Math.max(0, x);
        int top = y < 0 && centered ? (screenHeight - height) / 2 : Math.max(0, y);
        return new Bounds(Math.clamp(left, 0, Math.max(0, screenWidth - width)), Math.clamp(top, 0, Math.max(0, screenHeight - height)), width, height, safeScale);
    }
}
