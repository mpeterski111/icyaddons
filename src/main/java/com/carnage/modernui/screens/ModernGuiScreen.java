package com.carnage.modernui.screens;

import com.carnage.modernui.core.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Compact category browser with an inspector in the same window. */
public final class ModernGuiScreen extends PortableScreen {
   private static final float HEADER = 24, ROW = 20;
   private static final float CATEGORY_ROW = 18;
   private final List<GuiModule> modules = new ArrayList<>(), visible = new ArrayList<>(), rowModules = new ArrayList<>();
   private final List<float[]> rowBoxes = new ArrayList<>(), categoryBoxes = new ArrayList<>();
   private final List<String> categoryNames = new ArrayList<>();
   private final List<String> availableCategories = new ArrayList<>();
   private GuiModule selected, styleSettings;
   private boolean styleSelected;
   private SettingsScreen inspector;
   private String query = "", selectedCategory = "";
   private boolean searchFocused, searchSelected;
   private float scroll, maxScroll, categoryScroll, categoryMaxScroll;
   private float panelX, panelY, panelW, panelH, sidebarW, modulesW, listTop, listBottom, searchX, searchW, themeX, styleX;

   public ModernGuiScreen(GuiHost host) { super(host); }
   @Override public void init() {
      modules.clear(); modules.addAll(host.adapter().modules());
      styleSettings = host.adapter().styleSettings();
      availableCategories.clear();
      availableCategories.addAll(buildCategories());
      List<String> categories = categories();
      String saved = host.adapter().preferences().get("category", "");
      selectedCategory = categories.stream().filter(category -> categoryKey(category).equals(categoryKey(saved)))
         .findFirst().orElse(categories.isEmpty() ? "" : categories.getFirst());
      layout();
      revealCategory();
   }
   private static String lower(String value) { return value.toLowerCase(Locale.ROOT); }
   private static String categoryKey(String value) {
      String key = lower(value);
      return key.equals("dungeon") ? "dungeons" : key;
   }
   private List<String> categories() { return availableCategories; }
   private List<String> buildCategories() {
      List<String> result = new ArrayList<>();
      List<String> candidates = new ArrayList<>(host.adapter().categories());
      for (GuiModule module : modules) candidates.add(module.category);
      for (String category : candidates) {
         String key = categoryKey(category);
         if (key.equals("all") || result.stream().anyMatch(existing -> categoryKey(existing).equals(key))) continue;
         if (modules.stream().anyMatch(module -> categoryKey(module.category).equals(key))) result.add(category);
      }
      return result;
   }
   private void revealCategory() {
      int index = categories().indexOf(selectedCategory);
      float available = listBottom - (panelY + HEADER + 4);
      if (index >= 0 && index * CATEGORY_ROW < categoryScroll) categoryScroll = index * CATEGORY_ROW;
      else if (index >= 0 && (index + 1) * CATEGORY_ROW > categoryScroll + available)
         categoryScroll = UiLayout.clamp((index + 1) * CATEGORY_ROW - available, 0, categoryMaxScroll);
      layout();
   }
   private void layout() {
      panelW = Math.max(1, Math.min(440, host.viewport().virtualWidth - 16));
      panelH = Math.max(1, Math.min(196, host.viewport().virtualHeight - 16));
      panelX = (host.viewport().virtualWidth - panelW) / 2;
      panelY = (host.viewport().virtualHeight - panelH) / 2;
      sidebarW = panelW < 370 ? 62 : 64; modulesW = panelW < 370 ? 112 : 150;
      themeX = panelX + panelW - 69; searchX = panelX + sidebarW + 10;
      styleX = themeX - 44;
      searchW = Math.max(20, Math.min(165, (styleSettings == null ? themeX : styleX) - searchX - 12));
      listTop = panelY + HEADER + 24; listBottom = panelY + panelH - 3;
      visible.clear();
      for (GuiModule module : modules) if (categoryKey(selectedCategory).equals(categoryKey(module.category)) && GuiFilter.matchesModule(module, query)) visible.add(module);
      if (!styleSelected && !visible.contains(selected)) select(visible.isEmpty() ? null : visible.getFirst());
      maxScroll = Math.max(0, visible.size() * ROW - (listBottom - listTop));
      scroll = UiLayout.clamp(scroll, 0, maxScroll); rowBoxes.clear(); rowModules.clear();
      for (int i = 0; i < visible.size(); i++) {
         float y = listTop + i * ROW - scroll;
         if (y + ROW > listTop && y < listBottom) { rowBoxes.add(new float[]{panelX + sidebarW + 1, y, modulesW - 1, ROW}); rowModules.add(visible.get(i)); }
      }
      categoryNames.clear(); categoryBoxes.clear();
      List<String> categories = categories();
      float top = panelY + HEADER + 4;
      categoryMaxScroll = Math.max(0, categories.size() * CATEGORY_ROW - (listBottom - top));
      categoryScroll = UiLayout.clamp(categoryScroll, 0, categoryMaxScroll);
      for (int i = 0; i < categories.size(); i++) {
         float y = top + i * CATEGORY_ROW - categoryScroll;
         if (y + CATEGORY_ROW > top && y < listBottom) { categoryNames.add(categories.get(i)); categoryBoxes.add(new float[]{panelX + 1, y, sidebarW - 1, CATEGORY_ROW}); }
      }
      if (inspector != null) inspector.embed(panelX + sidebarW + modulesW + 1, panelY + HEADER + 1, panelW - sidebarW - modulesW - 2, panelH - HEADER - 2);
   }
   public void selectModule(GuiModule module) {
      if (styleSettings != null && module != null && module.id.equals(styleSettings.id)) { select(styleSettings); layout(); return; }
      if (module != null) {
         query = "";
         selectedCategory = categories().stream().filter(category -> categoryKey(category).equals(categoryKey(module.category)))
            .findFirst().orElse(module.category);
         host.adapter().preferences().put("category", selectedCategory);
      }
      select(module);
      layout();
      int index = visible.indexOf(module);
      if (index >= 0) {
         scroll = UiLayout.clamp(index * ROW, 0, maxScroll);
         revealCategory();
      }
   }
   private void select(GuiModule module) {
      styleSelected = module != null && module == styleSettings;
      if (selected == module) return;
      if (inspector != null) inspector.onClosed();
      selected = module; inspector = module == null ? null : new SettingsScreen(host, module);
      if (inspector != null) { inspector.embed(panelX + sidebarW + modulesW + 1, panelY + HEADER + 1, panelW - sidebarW - modulesW - 2, panelH - HEADER - 2); inspector.init(); }
   }
   @Override public void render(GuiRenderContext context, float mouseX, float mouseY) {
      layout();
      GuiRenderer renderer = new CompactRenderer(context.renderer); var theme = context.theme;
      renderer.background(theme); renderer.beginFrame(context.viewport);
      renderer.roundedRect(panelX - 2, panelY - 2, panelW + 4, panelH + 4, 0, 0x55000000);
      renderer.roundedRect(panelX, panelY, panelW, panelH, 0, ColorUtil.mix(theme.dim, theme.panel, 0.65F));
      renderer.roundedRect(panelX + 1, panelY + 1, panelW - 2, panelH - 2, 0, theme.panel);
      renderer.panelBackground(panelX + 1, panelY + 1, panelW - 2, panelH - 2);
      renderer.roundedRect(panelX + 1, panelY + HEADER, panelW - 2, 0.5F, 0, lineColor(context));
      renderer.roundedRect(panelX + sidebarW, panelY + HEADER, 0.5F, panelH - HEADER - 1, 0, lineColor(context));
      renderer.roundedRect(panelX + sidebarW + modulesW, panelY + HEADER, 0.5F, panelH - HEADER - 1, 0, lineColor(context));
      drawBrand(renderer, lower(context.branding.title), panelX + 9, panelY + 8);
      renderer.roundedRect(searchX, panelY + 6, searchW, 14, 1, lineColor(context));
      renderer.roundedRect(searchX + 0.5F, panelY + 6.5F, searchW - 1, 13, 0, theme.panel);
      String search = query.isEmpty() ? (searchFocused ? "|" : "search modules") : query + (searchFocused ? "|" : "");
      renderer.text(renderer.trim(search, searchW - 10), searchX + 5, panelY + 9, query.isEmpty() ? theme.dim : theme.text);
      headerButton(renderer, context, themeX, 38, "theme", mouseX, mouseY);
      if (styleSettings != null) headerButton(renderer, context, styleX, 38, "style", mouseX, mouseY);
      headerButton(renderer, context, panelX + panelW - 21, 14, "x", mouseX, mouseY);
      drawCategories(renderer, context, mouseX, mouseY);
      renderer.text(renderer.trim(categoryKey(selectedCategory), modulesW - 16), panelX + sidebarW + 8, panelY + HEADER + 8, theme.text);
      drawRows(renderer, context, mouseX, mouseY);
      if (inspector != null) inspector.render(new GuiRenderContext(renderer, context.viewport, theme, context.branding, context.keyNames, context.deltaSeconds), mouseX, mouseY);
      else renderer.text("no modules match", panelX + sidebarW + modulesW + 9, panelY + HEADER + 10, theme.dim);
      renderer.endFrame();
   }
   private static int lineColor(GuiRenderContext context) { return ColorUtil.mix(context.theme.dim, context.theme.panel, 0.73F); }
   private static void drawBrand(GuiRenderer renderer, String text, float x, float y) {
      renderer.brandText(text, x, y);
   }
   private void headerButton(GuiRenderer renderer, GuiRenderContext context, float x, float width, String text, float mx, float my) {
      boolean hover = UiLayout.contains(mx, my, x, panelY + 6, width, 14);
      renderer.roundedRect(x, panelY + 6, width, 14, 1, lineColor(context));
      renderer.roundedRect(x + 0.5F, panelY + 6.5F, width - 1, 13, 0,
         text.equals("style") && styleSelected ? context.theme.rowActive : hover ? context.theme.rowHover : context.theme.panel);
      renderer.text(text, x + (width - renderer.textWidth(text)) / 2, panelY + 9, context.theme.text);
   }
   private void drawCategories(GuiRenderer renderer, GuiRenderContext context, float mx, float my) {
      float top = panelY + HEADER + 4;
      renderer.pushClip(panelX + 1, top, sidebarW - 1, listBottom - top);
      for (int i = 0; i < categoryBoxes.size(); i++) {
         float[] box = categoryBoxes.get(i); boolean active = categoryNames.get(i).equals(selectedCategory);
         if (active || UiLayout.contains(mx, my, box[0], box[1], box[2], box[3])) renderer.roundedRect(box[0], box[1], box[2], box[3], 0, active ? context.theme.rowActive : context.theme.rowHover);
         if (active) renderer.roundedRect(box[0], box[1], 1.5F, box[3], 0, context.theme.accent);
         renderer.text(renderer.trim(categoryKey(categoryNames.get(i)), box[2] - 15), box[0] + 8, box[1] + (CATEGORY_ROW - renderer.textHeight()) / 2, context.theme.text);
      }
      renderer.popClip(); scrollbar(renderer, panelX + sidebarW - 2, top, listBottom - top, categoryScroll, categoryMaxScroll, context);
   }
   private void drawRows(GuiRenderer renderer, GuiRenderContext context, float mx, float my) {
      renderer.pushClip(panelX + sidebarW + 1, listTop, modulesW - 1, listBottom - listTop);
      for (int i = 0; i < rowBoxes.size(); i++) {
         float[] box = rowBoxes.get(i); GuiModule module = rowModules.get(i);
         if (module == selected || UiLayout.contains(mx, my, box[0], box[1], box[2], box[3])) renderer.roundedRect(box[0], box[1], box[2], box[3], 0, module == selected ? context.theme.rowActive : context.theme.rowHover);
         renderer.roundedRect(box[0] + 3, box[1] + ROW - 0.5F, box[2] - 6, 0.5F, 0, lineColor(context));
         renderer.text(renderer.trim(lower(module.name), modulesW - 38), box[0] + 8, box[1] + (ROW - renderer.textHeight()) / 2, context.theme.text);
         if (module.canToggle()) toggle(renderer, box[0] + box[2] - 24, box[1] + 6, module.isEnabled(), context.theme.accent);
      }
      renderer.popClip(); scrollbar(renderer, panelX + sidebarW + modulesW - 2, listTop, listBottom - listTop, scroll, maxScroll, context);
   }
   static void toggle(GuiRenderer renderer, float x, float y, boolean enabled, int accent) {
      renderer.roundedRect(x, y, 16, 8, 4, enabled ? accent : 0xFF3B4248);
      renderer.circle(x + (enabled ? 12 : 4), y + 4, 2.75F, 0xFFF0F4F6);
   }
   private static void scrollbar(GuiRenderer renderer, float x, float y, float height, float value, float max, GuiRenderContext context) {
      if (max <= 0) return;
      float thumb = Math.min(height, Math.max(14, height * height / (height + max)));
      renderer.roundedRect(x, y + (height - thumb) * value / max, 1, thumb, 0, context.theme.dim);
   }
   @Override public boolean mouseClicked(float x, float y, int button) { return mouseClicked(x, y, button, false); }
   @Override public boolean mouseClicked(float x, float y, int button, boolean doubleClick) {
      layout();
      if (inspector != null && inspector.hasModalInput()) return inspector.mouseClicked(x, y, button, doubleClick);
      if (button != 0 && button != 1) return false;
      if (button == 0 && UiLayout.contains(x, y, searchX, panelY + 6, searchW, 14)) { if (inspector != null) inspector.commitPendingEdits(); styleSelected = false; searchFocused = true; return true; }
      searchFocused = false; searchSelected = false;
      if (button == 0 && UiLayout.contains(x, y, themeX, panelY + 6, 38, 14)) { if (inspector != null) inspector.commitPendingEdits(); host.openThemes(); return true; }
      if (button == 0 && styleSettings != null && UiLayout.contains(x, y, styleX, panelY + 6, 38, 14)) {
         if (inspector != null) inspector.commitPendingEdits(); select(styleSettings); layout(); return true;
      }
      if (button == 0 && UiLayout.contains(x, y, panelX + panelW - 21, panelY + 6, 14, 14)) { host.close(); return true; }
      if (button == 0 && UiLayout.contains(x, y, panelX + 5, panelY + 3, sidebarW - 8, 18)) { if (inspector != null) inspector.commitPendingEdits(); host.openClientInfo(); return true; }
      if (x < panelX + sidebarW && y >= panelY + HEADER + 4 && y < listBottom) for (int i = 0; i < categoryBoxes.size(); i++) {
         float[] box = categoryBoxes.get(i);
         if (UiLayout.contains(x, y, box[0], box[1], box[2], box[3])) {
            if (button == 1) host.copyText(lower(categoryNames.get(i)));
            else { styleSelected = false; selectedCategory = categoryNames.get(i); host.adapter().preferences().put("category", selectedCategory); host.save(); scroll = 0; layout(); }
            return true;
         }
      }
      if (y >= listTop && y < listBottom) for (int i = 0; i < rowBoxes.size(); i++) {
         float[] box = rowBoxes.get(i);
         if (!UiLayout.contains(x, y, box[0], box[1], box[2], box[3])) continue;
         GuiModule module = rowModules.get(i); select(module);
         if (button == 0 && module.canToggle() && x >= box[0] + box[2] - 28) { module.toggle(); host.save(); }
         layout(); return true;
      }
      if (inspector != null && x >= inspector.panelX() && x < inspector.panelX() + inspector.panelWidth() && y >= inspector.panelY() && y < inspector.panelY() + inspector.panelHeight()) return inspector.mouseClicked(x, y, button, doubleClick);
      if (inspector != null) inspector.commitPendingEdits();
      return button == 1 && host.copyTextAt(x, y);
   }
   @Override public void mouseDragged(float x, float y, int button) { if (inspector != null) inspector.mouseDragged(x, y, button); }
   @Override public void mouseReleased(float x, float y, int button) { if (inspector != null) inspector.mouseReleased(x, y, button); }
   @Override public void mouseScrolled(float x, float y, float delta) {
      layout();
      if (inspector != null && inspector.hasModalInput()) { inspector.mouseScrolled(delta); return; }
      if (y < panelY + HEADER || y > listBottom || x < panelX || x > panelX + panelW) return;
      if (x < panelX + sidebarW) categoryScroll = UiLayout.clamp(categoryScroll - delta / 8, 0, categoryMaxScroll);
      else if (x < panelX + sidebarW + modulesW) scroll = UiLayout.clamp(scroll - delta / 8, 0, maxScroll);
      else if (inspector != null) inspector.mouseScrolled(delta);
      layout();
   }
   @Override public void mouseScrolled(float delta) { mouseScrolled(panelX + sidebarW + 5, listTop + 5, delta); }
   @Override public boolean textCommand(TextCommand command, String clipboard) {
      if (!searchFocused) return inspector != null && inspector.textCommand(command, clipboard);
      switch (command) {
         case SELECT_ALL -> searchSelected = true;
         case COPY -> host.copyText(query);
         case CUT -> { host.copyText(query); query = ""; searchSelected = false; }
         case PASTE -> { query = (searchSelected ? "" : query) + ClipboardText.clean(clipboard, 80 - (searchSelected ? 0 : query.length()), value -> true); searchSelected = false; }
      }
      scroll = 0; layout(); return true;
   }
   @Override public boolean keyPressed(char character, int keyCode) { return keyPressed(character, keyCode, keyCode); }
   @Override public boolean keyPressed(char character, int keyCode, int bindingKey) {
      if (!searchFocused && inspector != null && inspector.hasKeyboardInput()) return inspector.keyPressed(character, keyCode, bindingKey);
      if (keyCode == 1) { if (searchFocused) { searchFocused = false; searchSelected = false; } else host.close(); return true; }
      if (!searchFocused) return false;
      if (keyCode == 14) {
         if (searchSelected) { query = ""; searchSelected = false; }
         else if (!query.isEmpty()) query = query.substring(0, query.offsetByCodePoints(query.length(), -1));
      } else if (keyCode == 28 || keyCode == 156) searchFocused = false;
      else if (character >= ' ' && (searchSelected || query.length() < 80)) { if (searchSelected) { query = ""; searchSelected = false; } query += character; }
      scroll = 0; layout(); return true;
   }
   @Override public void onClosed() { if (inspector != null) inspector.onClosed(); }
   public float panelX() { return panelX; }
   public float panelY() { return panelY; }
   public float panelWidth() { return panelW; }
   public float panelHeight() { return panelH; }
   public float listTop() { return listTop; }
   public float listBottom() { return listBottom; }
   public float searchX() { return searchX; }
   public float searchWidth() { return searchW; }
   public float themeX() { return themeX; }
    public float styleX() { return styleX; }
   public float clientX() { return panelX + 5; }
   public String query() { return query; }
   public String selectedCategory() { return selectedCategory; }
   public List<float[]> categoryHitboxes() { return categoryBoxes; }
   public List<float[]> rowHitboxes() { return rowBoxes; }
   public List<GuiModule> rowModules() { return rowModules; }
   public List<GuiModule> visibleModules() { return visible; }
   public SettingsScreen inspector() { return inspector; }
}
