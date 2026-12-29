package com.carnage.modernui.core;

import com.carnage.modernui.themes.Theme;

/** Uses the existing smooth typeface at the compact menu's text size. */
public final class CompactRenderer implements GuiRenderer {
   private final GuiRenderer delegate;

   public CompactRenderer(GuiRenderer delegate) {
      this.delegate = delegate;
      delegate.compactFont();
   }

   public void background(Theme theme) { delegate.background(theme); }
   public void panelBackground(float x, float y, float width, float height) { delegate.panelBackground(x, y, width, height); }
   public void beginFrame(GuiViewport viewport) { delegate.beginFrame(viewport); }
   public void endFrame() { delegate.endFrame(); }
   public void roundedRect(float x, float y, float w, float h, float radius, int color) {
      delegate.roundedRect(x, y, w, h, radius, color);
   }
   public void circle(float x, float y, float radius, int color) { delegate.circle(x, y, radius, color); }
   public void text(String value, float x, float y, int color) { delegate.text(value, x, y, color); }
   public void brandText(String text, float x, float y) { delegate.brandText(text, x, y); }
   public void scaledText(String value, float x, float y, float scale, int color) {
      delegate.scaledText(value, x, y, scale, color);
   }
   public int textWidth(String value) { return delegate.textWidth(value); }
   public float textHeight() { return delegate.textHeight(); }
   public void settingsFont() { delegate.compactFont(); }
   public void compactFont() { delegate.compactFont(); }
   public void pushClip(float x, float y, float w, float h) { delegate.pushClip(x, y, w, h); }
   public void popClip() { delegate.popClip(); }
   public void texture(String key, float x, float y, float w, float h, int tint) {
      delegate.texture(key, x, y, w, h, tint);
   }
}
