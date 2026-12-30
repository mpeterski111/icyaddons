package com.carnage.modernui;

import com.carnage.modernui.core.*;
import com.carnage.modernui.input.KeyNames;
import com.carnage.modernui.input.Keybinds;
import com.carnage.modernui.screens.ModernGuiScreen;
import com.carnage.modernui.screens.SettingsScreen;
import com.carnage.modernui.screens.ThemeBrowserScreen;
import com.carnage.modernui.themes.*;
import java.util.*;

/** Exercises the actual embedded controls, including focus and independent column scrolling. */
public final class BrowserChecks {
    public static void main(String[] args) throws Exception {
        for (int width : new int[]{320, 640, 960}) checkControls(width);
        checkScrolling();
        checkCategoryAliases();
        checkCategoryVisibility();
        checkStyleHeader();
        checkRangesAndActions();
        checkMergedModules();
        checkThemes();
        if (args.length == 1) BrowserPreview.write(args[0]);
        System.out.println("Compact browser selection, controls, scrolling and branding checks passed.");
    }

    private static void checkMergedModules() {
        boolean[] enabled = {true, false}, visible = {false};
        double[] sizes = {1, 2};
        int[] color = {0}, actions = {0};
        var boss = new GuiModule("boss", "Boss", "", "Slayer", false, () -> enabled[0], value -> enabled[0] = value);
        var mini = new GuiModule("mini", "Mini", "", "Slayer", false, () -> enabled[1], value -> enabled[1] = value);
        boss.add(new GuiSetting.Number("size", "Size", .5, 4, false, "x", () -> sizes[0], value -> sizes[0] = value));
        mini.add(new GuiSetting.Number("size", "Size", .5, 4, false, "x", () -> sizes[1], value -> sizes[1] = value));
        mini.add(new GuiSetting.Toggle("conditional", "Conditional", () -> false, value -> {}).visibleWhen(() -> visible[0]));
        mini.add(new GuiSetting.Color("color", "Color", () -> color[0], value -> color[0] = value).withPicker(() -> actions[0]++));
        var merged = com.peter.slate.core.ui.settings.MergedModules.merge("slayer", "Slayer", "", boss, "Bosses", mini, "Minibosses");
        check(merged.isEnabled() && !enabled[1], "merge preserves independent saved toggles");
        merged.setEnabled(false);
        check(!enabled[0] && !enabled[1] && !merged.isEnabled(), "master disables both");
        ((GuiSetting.Toggle)merged.settings.get(1)).set(true);
        check(!enabled[0] && enabled[1] && merged.isEnabled(), "individual toggle affects only its feature");
        var select = (GuiSetting.Mode)merged.settings.get(2);
        var bossSize = (GuiSetting.Number)merged.settings.get(3);
        var miniSize = (GuiSetting.Number)merged.settings.get(4);
        check(bossSize.isVisible() && !miniSize.isVisible(), "one section shown at a time");
        select.set("Minibosses"); miniSize.set(3);
        check(!bossSize.isVisible() && miniSize.isVisible() && sizes[0] == 1 && sizes[1] == 3, "section edits original config independently");
        check(!merged.settings.get(5).isVisible(), "original visibility retained");
        visible[0] = true;
        check(merged.settings.get(5).isVisible(), "conditional visibility stays live");
        ((GuiSetting.Color)merged.settings.get(6)).activate();
        check(actions[0] == 1, "original color picker retained");
        check(merged.settings.stream().map(setting -> setting.id).distinct().count() == merged.settings.size(), "merged setting ids are unique");
    }

    private static void checkControls(int width) {
        Host host = new Host(width, 300);
        boolean[] enabled = {false}, own = {true};
        double[] delay = {100};
        String[] text = {"KeepThisCase"}, mode = {"First"};
        int[] key = {Keybinds.NONE};
        var module = new GuiModule("blaze", "Auto Blaze Daggers", "", "Slayer", false,
            () -> enabled[0], value -> enabled[0] = value);
        module.add(new GuiSetting.Toggle("own", "Only Your Boss", () -> own[0], value -> own[0] = value));
        module.add(new GuiSetting.Number("delay", "Swap Delay", 0, 300, true, " ms", () -> delay[0], value -> delay[0] = value));
        module.add(new GuiSetting.Text("text", "Custom Text", false, 100, () -> text[0], value -> text[0] = value));
        module.add(new GuiSetting.Keybind("key", "Keybind", () -> key[0], value -> key[0] = value));
        module.add(new GuiSetting.Mode("mode", "Style", List.of("First", "Second"), () -> mode[0], value -> mode[0] = value));
        host.modules.add(module);
        var other = new GuiModule("other", "Other Module", "", "Slayer", false, () -> false, value -> {});
        host.modules.add(other);
        host.preferences.put("category", "All");
        var browser = new ModernGuiScreen(host); browser.init(); host.draw(browser);
        check(!browser.selectedCategory().equalsIgnoreCase("all") && host.renderer.texts.stream().noneMatch(t -> t.value().equals("all")), "the browser has no all category");
        check(browser.panelWidth() <= 460 && browser.panelHeight() <= 220, "menu stays compact");
        check(host.renderer.frames == 1 && host.renderer.ends == 1, "inspector shares the browser frame");
        check(host.renderer.clips == 0, "column clips balance");
        check(browser.inspector().panelX() > browser.rowHitboxes().getFirst()[0], "settings are in the right column");
        check(host.renderer.texts.stream().anyMatch(t -> t.value().equals("only your boss")), "setting labels are lowercase");
        check(host.renderer.texts.stream().anyMatch(t -> t.value().equals("KeepThisCase")), "editable content keeps its original case");
        var inspector = browser.inspector();
        browser.mouseClicked(inspector.panelX() + 15, inspector.panelY() + 32, 0);
        check(enabled[0], "embedded enabled switch changes the module");
        browser.mouseClicked(inspector.panelX() + 15, inspector.panelY() + 10, 0);
        check(!enabled[0], "the selected module title also toggles the module");
        host.draw(browser);
        float[] row = inspector.rowHitboxes().getFirst();
        browser.mouseClicked(row[0] + 12, row[1] + 10, 0);
        check(!own[0] && !enabled[0], "setting switches do not change the master switch");
        host.draw(browser);
        row = inspector.rowHitboxes().get(1);
        float right = inspector.panelX() + inspector.panelWidth();
        float barStart = inspector.panelX() + Math.max(55, inspector.panelWidth() * 0.43F);
        float barWidth = inspector.panelWidth() - (barStart - inspector.panelX()) - 54;
        browser.mouseClicked(barStart + barWidth / 2, row[1] + 10, 0);
        browser.mouseDragged(barStart + barWidth, row[1] + 10, 0);
        browser.mouseReleased(barStart + barWidth, row[1] + 10, 0);
        check(delay[0] == 300, "inline slider reaches its maximum");
        host.draw(browser);
        browser.mouseClicked(right - 15, row[1] + 10, 0, true);
        browser.textCommand(TextCommand.PASTE, "75 ms"); browser.keyPressed('\0', 28);
        check(delay[0] == 75, "numeric paste works through the browser");
        host.draw(browser);
        row = inspector.rowHitboxes().get(2);
        browser.mouseClicked(row[0] + 15, row[1] + 25, 0);
        browser.textCommand(TextCommand.SELECT_ALL, ""); browser.textCommand(TextCommand.PASTE, "MixedCaseValue");
        float[] otherRow = browser.rowHitboxes().get(1);
        browser.mouseClicked(otherRow[0] + 10, otherRow[1] + 10, 0);
        check(text[0].equals("MixedCaseValue") && browser.inspector().module() == other, "changing modules commits text without changing its case");
        check(!enabled[0], "selecting module names never toggles them");
        browser.selectModule(module); host.draw(browser); inspector = browser.inspector();
        row = inspector.rowHitboxes().get(3);
        browser.mouseClicked(row[0] + row[2] - 14, row[1] + 10, 0);
        browser.mouseClicked(browser.panelX() + 5, browser.panelY() + 10, 3);
        check(key[0] == Keybinds.mouse(3), "mouse binds capture before browser navigation");
        host.draw(browser);
        row = inspector.rowHitboxes().get(4);
        browser.mouseClicked(row[0] + 12, row[1] + 10, 0); host.draw(browser);
        check(inspector.modeOptionHitboxes().size() == 2, "embedded dropdown opens");
        float[] option = inspector.modeOptionHitboxes().get(1);
        browser.mouseClicked(option[0] + 8, option[1] + 10, 0);
        check(mode[0].equals("Second"), "lowercase mode labels retain the original option values");
        browser.mouseClicked(browser.searchX() + 4, browser.panelY() + 10, 0);
        browser.textCommand(TextCommand.PASTE, "other"); host.draw(browser);
        check(browser.visibleModules().equals(List.of(other)), "search narrows the list and inspector together");
    }

    private static void checkScrolling() {
        Host host = new Host(640, 240);
        for (int i = 0; i < 40; i++) {
            var module = new GuiModule("m" + i, "Module " + i, "", "Slayer", false, () -> true, value -> {});
            for (int j = 0; j < 30; j++) module.add(new GuiSetting.Toggle("t" + j, "Toggle " + j, () -> true, value -> {}));
            host.modules.add(module);
        }
        var browser = new ModernGuiScreen(host); browser.init(); host.draw(browser);
        SettingsScreen inspector = browser.inspector();
        float inspectorY = inspector.rowHitboxes().getFirst()[1];
        browser.mouseScrolled(browser.rowHitboxes().getFirst()[0] + 10, browser.listTop() + 5, -12000);
        host.draw(browser);
        check(browser.rowModules().getLast().id.equals("m39"), "last module remains reachable");
        check(inspector.rowHitboxes().getFirst()[1] == inspectorY, "list scrolling does not scroll the inspector");
        GuiModule first = inspector.module();
        browser.mouseScrolled(inspector.panelX() + 12, inspector.bodyTop() + 10, -12000); host.draw(browser);
        check(inspector.visibleRows().getLast().id.equals("t29"), "settings retain all rows");
        check(inspector.rowHitboxes().getLast()[1] + 20 <= inspector.bodyBottom() + .1F, "last setting is reachable");
        check(inspector.module() == first && browser.rowModules().getLast().id.equals("m39"), "inspector scroll leaves selection and module scroll intact");
    }

    private static void checkThemes() {
        Host host = new Host(320, 240);
        var screen = new ThemeBrowserScreen(host); screen.init(); host.draw(screen);
        List<float[]> boxes = screen.rowHitboxes();
        float[] last = boxes.getLast();
        check(last[1] + last[3] < host.viewport.virtualHeight - 20, "all themes fit above the footer at a small window size");
        screen.mouseClicked(last[0] + 10, last[1] + 8, 0);
        check(host.current.name.equals("Icy"), "the new theme can be selected");
    }

    private static void checkRangesAndActions() {
        Host host = new Host(640, 300);
        double[] values = {8, 14};
        int[] actions = {0};
        boolean[] advanced = {false};
        var module = new GuiModule("range", "Range", "", "General", false, () -> true, value -> {});
        module.add(new GuiSetting.Number("min", "Min CPS", 1, 20, false, " CPS", () -> values[0], value -> values[0] = value));
        module.add(new GuiSetting.Number("max", "Max CPS", 1, 20, false, " CPS", () -> values[1], value -> values[1] = value));
        module.add(new GuiSetting.Action("action", "Reset", () -> actions[0]++));
        module.add(new GuiSetting.Color("color", "Color", () -> 0xFFFFFFFF, value -> actions[0]++));
        module.add(new GuiSetting.Toggle("advanced", "Extra", () -> advanced[0], value -> advanced[0] = value).advanced());
        host.modules.add(module);
        var screen = new ModernGuiScreen(host); screen.init(); host.draw(screen);
        SettingsScreen inspector = screen.inspector();
        check(inspector.visibleRows().getFirst() instanceof GuiSetting.Range, "paired sliders remain paired in the inspector");
        float[] row = inspector.rowHitboxes().getFirst();
        float left = inspector.panelX() + 12, width = inspector.panelWidth() - 24;
        screen.mouseClicked(left + width * 7 / 19, row[1] + 27, 0);
        screen.mouseDragged(left + width, row[1] + 27, 0); screen.mouseReleased(left + width, row[1] + 27, 0);
        check(values[0] == 14 && values[1] == 14, "compact range handles cannot cross");
        host.draw(screen);
        float right = inspector.panelX() + inspector.panelWidth() - 8;
        screen.mouseClicked(right - 65, row[1] + 10, 0, true);
        screen.textCommand(TextCommand.PASTE, "9.5"); screen.keyPressed('\0', 28);
        check(values[0] == 9.5 && values[1] == 14, "range value edits target the selected endpoint");
        row = inspector.rowHitboxes().get(1);
        screen.mouseClicked(row[0] + 15, row[1] + 10, 0);
        row = inspector.rowHitboxes().get(2);
        screen.mouseClicked(row[0] + row[2] - 15, row[1] + 10, 0);
        check(actions[0] == 2, "actions and color pickers still call their original callbacks");
        host.draw(screen);
        screen.mouseClicked(inspector.panelX() + 25, inspector.advancedHeaderY() + 7, 0); host.draw(screen);
        check(inspector.advancedOpen(), "advanced settings expand inside the inspector");
        row = inspector.rowHitboxes().getLast();
        screen.mouseClicked(row[0] + 15, row[1] + 10, 0);
        check(advanced[0], "expanded advanced controls work");
    }

    private static void checkCategoryAliases() {
        Host host = new Host(640, 240);
        host.modules.add(new GuiModule("old", "Existing dungeon module", "", "Dungeon", false, () -> false, value -> {}));
        var added = new GuiModule("new", "New dungeon module", "", "Dungeons", false, () -> false, value -> {});
        host.modules.add(added);
        var screen = new ModernGuiScreen(host); screen.init(); host.draw(screen);
        check(screen.visibleModules().size() == 2 && screen.categoryHitboxes().size() == 1,
            "singular and plural dungeon categories stay together without an all category");
        screen.selectModule(added); host.draw(screen);
        check(screen.visibleModules().size() == 2 && screen.selectedCategory().equals("Dungeon"),
            "direct module selection uses the existing sidebar category");
    }

    private static void checkCategoryVisibility() {
        Host host = new Host(640, 240);
        for (String category : List.of("Dungeons", "Floor 7", "Slayer", "General", "Render", "Cosmetics", "Inventory", "Trackers", "GUI Style"))
            host.modules.add(new GuiModule(category, category, "", category, false, () -> false, value -> {}));
        host.preferences.put("category", "Slayer");
        var screen = new ModernGuiScreen(host); screen.init(); host.draw(screen);
        check(screen.categoryHitboxes().size() == 9, "all categories fit in the normal compact window");
        check(screen.categoryHitboxes().getFirst()[1] >= screen.panelY() + 24,
            "restoring the selected category does not scroll dungeons out of view");
        check(host.renderer.backgrounds == 1 && host.renderer.panels == 1,
            "the wallpaper is drawn once inside the panel instead of as a full-screen background");
    }

    private static void checkStyleHeader() {
        for (int width : new int[]{320, 640, 960}) {
            Host host = new Host(width, 300);
            var module = new GuiModule("normal", "Normal", "", "General", false, () -> true, value -> {});
            host.modules.add(module);
            boolean[] animated = {false};
            host.style = new GuiModule("gui-style", "GUI Style", "", "GUI Style", false, () -> true, null);
            host.style.add(new GuiSetting.Toggle("animated", "Animated Background", () -> animated[0], value -> animated[0] = value));
            var screen = new ModernGuiScreen(host); screen.init(); host.draw(screen);
            check(screen.searchX() + screen.searchWidth() < screen.styleX() && screen.styleX() + 38 < screen.themeX(), "search, style and theme never overlap");
            check(screen.categoryHitboxes().size() == 1, "style settings do not create a sidebar category");
            screen.mouseClicked(screen.styleX() + 10, screen.panelY() + 10, 0); host.draw(screen);
            check(screen.inspector().module() == host.style, "header style button opens the compact style inspector");
            var row = screen.inspector().rowHitboxes().getFirst();
            screen.mouseClicked(row[0] + 12, row[1] + 10, 0);
            check(animated[0], "style controls remain editable after the move");
            float[] normal = screen.rowHitboxes().getFirst();
            screen.mouseClicked(normal[0] + 8, normal[1] + 10, 0); host.draw(screen);
            check(screen.inspector().module() == module, "normal module navigation works after editing style");
        }
    }

    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }

    static class Renderer extends SettingsLayoutChecks.Renderer {
        int frames, ends, clips, backgrounds, panels;
        Renderer() { super(13); }
        @Override public void background(Theme theme) { super.background(theme); frames = ends = clips = panels = 0; backgrounds = 1; }
        @Override public void panelBackground(float x, float y, float w, float h) { panels++; }
        @Override public void beginFrame(GuiViewport viewport) { frames++; }
        @Override public void endFrame() { ends++; }
        @Override public void pushClip(float x, float y, float w, float h) { clips++; }
        @Override public void popClip() { check(--clips >= 0, "clips cannot underflow"); }
    }

    static final class Host implements GuiHost, ClientGuiAdapter {
        final GuiViewport viewport;
        final List<GuiModule> modules = new ArrayList<>();
        final GuiPreferences preferences = new MemoryPreferences();
        final Renderer renderer;
        Theme current = ThemeCatalog.defaultTheme();
        GuiModule style;
        Host(int width, int height) { this(width, height, new Renderer()); }
        Host(int width, int height, Renderer renderer) { viewport = GuiViewport.of(width, height); this.renderer = renderer; }
        void draw(PortableScreen screen) { screen.render(new GuiRenderContext(renderer, viewport, current, branding(), keyNames(), 0), -1, -1); }
        public GuiViewport viewport() { return viewport; }
        public GuiRenderer renderer() { return renderer; }
        public ClientGuiAdapter adapter() { return this; }
        public Branding branding() { return Branding.of("icyaddons", "1.28"); }
        public List<String> categories() { return modules.stream().map(module -> module.category).distinct().toList(); }
        public List<GuiModule> modules() { return modules; }
        public GuiModule styleSettings() { return style; }
        public GuiPreferences preferences() { return preferences; }
        public List<Theme> themes() { return ThemeCatalog.defaults(); }
        public Theme currentTheme() { return current; }
        public Theme defaultTheme() { return ThemeCatalog.defaultTheme(); }
        public Theme theme() { return current; }
        public KeyNames keyNames() { return key -> "none"; }
        public IconProvider iconProvider() { return null; }
        public float deltaSeconds() { return 0; }
        public long nowMillis() { return 0; }
        public void openSettings(GuiModule module) { }
        public void openThemes() { }
        public void openClientInfo() { }
        public void back() { }
        public void close() { }
        public void save() { }
        public void applyTheme(Theme theme) { current = theme; }
        public void status(String message) { }
    }
}
