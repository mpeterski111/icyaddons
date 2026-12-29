package com.carnage.modernui.screens;

import com.carnage.modernui.core.GuiHost;
import com.carnage.modernui.core.GuiRenderContext;
import com.carnage.modernui.core.GuiRenderer;
import com.carnage.modernui.core.CompactRenderer;
import com.carnage.modernui.core.PortableScreen;
import com.carnage.modernui.core.UiLayout;
import com.carnage.modernui.themes.Theme;
import com.carnage.modernui.themes.ThemeCatalog;
import java.util.ArrayList;
import java.util.List;

/** Compact theme browser, retaining the original palettes. */
public final class ThemeBrowserScreen extends PortableScreen {
   private float panelX;
   private float panelY;
   private float panelW;
   private float panelH;
   private float rowTop;
   private final float rowHeight = 22.0F;
   private final List<float[]> rowBoxes = new ArrayList<float[]>();

   public ThemeBrowserScreen(GuiHost host) {
      super(host);
   }

   public void init() {
      this.layout();
   }

   private void layout() {
      float width = this.host.viewport().virtualWidth;
      float height = this.host.viewport().virtualHeight;
      this.panelW = Math.min(width - 16.0F, 280.0F);
      this.panelH = Math.min(height - 16.0F, 202.0F);
      this.panelX = (width - this.panelW) / 2.0F;
      this.panelY = (height - this.panelH) / 2.0F;
      this.rowTop = this.panelY + 30.0F;
      this.rowBoxes.clear();
      for (int index = 0; index < this.host.adapter().themes().size(); index++) {
         float y = this.rowTop + index * this.rowHeight;
         this.rowBoxes.add(new float[]{this.panelX + 8.0F, y, this.panelW - 16.0F,
            this.rowHeight - 3.0F});
      }
   }

   public void render(GuiRenderContext context, float mouseX, float mouseY) {
      this.layout();
      Theme theme = context.theme;
      GuiRenderer renderer = new CompactRenderer(context.renderer);
      renderer.background(theme);
      renderer.beginFrame(context.viewport);
      renderer.roundedRect(this.panelX, this.panelY, this.panelW, this.panelH, 6.0F, theme.panel);
      renderer.roundedRect(this.panelX, this.panelY, this.panelW, 22.0F, 6.0F, theme.header);
      renderer.text("themes", this.panelX + 8.0F, this.panelY + 7.0F, theme.text);
      renderer.text("click to apply", this.panelX + 54.0F, this.panelY + 7.0F, theme.dim);

      List<Theme> themes = this.host.adapter().themes();
      for (int index = 0; index < themes.size(); index++) {
         Theme candidate = themes.get(index);
         float y = this.rowTop + index * this.rowHeight;
         boolean selected = candidate.name.equals(theme.name);
         boolean hover = UiLayout.contains(mouseX, mouseY, this.panelX + 8.0F, y,
            this.panelW - 16.0F, this.rowHeight - 3.0F);
         renderer.roundedRect(this.panelX + 8.0F, y, this.panelW - 16.0F, this.rowHeight - 3.0F,
            3.0F, selected ? theme.rowActive : (hover ? theme.rowHover : theme.row));
         if (selected) {
            renderer.roundedRect(this.panelX + 8.0F, y, 2.0F, this.rowHeight - 3.0F, 1.0F, theme.accent);
         }

         renderer.text(candidate.name.toLowerCase(java.util.Locale.ROOT), this.panelX + 16.0F, y + 6.0F,
            selected ? theme.text : theme.dim);
         renderer.roundedRect(this.panelX + this.panelW - 76.0F, y + 5.0F, 18.0F, 9.0F,
            2.0F, candidate.accent);
         renderer.roundedRect(this.panelX + this.panelW - 54.0F, y + 5.0F, 18.0F, 9.0F,
            2.0F, candidate.panel);
         renderer.roundedRect(this.panelX + this.panelW - 32.0F, y + 5.0F, 18.0F, 9.0F,
            2.0F, candidate.text);
      }

      float buttonY = this.panelY + this.panelH - 28.0F;
      boolean restoreHover = UiLayout.contains(mouseX, mouseY, this.panelX + 8.0F, buttonY,
         92.0F, 16.0F);
      renderer.roundedRect(this.panelX + 8.0F, buttonY, 92.0F, 16.0F, 3.0F,
         restoreHover ? theme.rowHover : theme.row);
      renderer.text("restore default", this.panelX + 15.0F, buttonY + 4.0F, theme.text);
      renderer.text("esc back", this.panelX + this.panelW - 52.0F, buttonY + 4.0F, theme.dim);

      renderer.endFrame();
   }

   public boolean mouseClicked(float mouseX, float mouseY, int button) {
      if (button == 1) return this.host.copyTextAt(mouseX, mouseY);
      if (button != 0) return false;
      this.layout();
      List<Theme> themes = this.host.adapter().themes();
      for (int index = 0; index < this.rowBoxes.size() && index < themes.size(); index++) {
         float[] box = this.rowBoxes.get(index);
         if (UiLayout.contains(mouseX, mouseY, box[0], box[1], box[2], box[3])) {
            this.host.applyTheme(themes.get(index));
            this.host.adapter().preferences().put("theme", themes.get(index).name);
            this.host.save();
            this.host.status("theme: " + themes.get(index).name.toLowerCase(java.util.Locale.ROOT));
            return true;
         }
      }

      float buttonY = this.panelY + this.panelH - 28.0F;
      if (UiLayout.contains(mouseX, mouseY, this.panelX + 8.0F, buttonY, 92.0F, 16.0F)) {
         Theme fallback = this.host.adapter().defaultTheme();
         if (fallback == null) { fallback = ThemeCatalog.defaultTheme(); }
         this.host.applyTheme(fallback);
         this.host.adapter().preferences().put("theme", fallback.name);
         this.host.save();
         this.host.status("theme restored");
         return true;
      }

      return true;
   }

   public boolean keyPressed(char typedChar, int keyCode) {
      if (keyCode == 1) {
         this.host.back();
         return true;
      }

      return false;
   }

   public List<float[]> rowHitboxes() { return this.rowBoxes; }
}
