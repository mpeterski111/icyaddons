package com.peter.slate.general.arraylist;

import com.carnage.modernui.core.GuiModule;
import com.peter.slate.core.branding.ClientBrand;
import java.util.*;

public final class ArrayListChecks {
    public static void main(String[] args) {
        boolean[] enabled = {true};
        var clicker = new GuiModule("autoclicker", "Autoclicker", "", "General", false, () -> enabled[0], value -> enabled[0] = value);
        var off = new GuiModule("off", "Disabled", "", "Render", false, () -> false, value -> {});
        var settings = new GuiModule("settings", "GUI Style", "", "GUI Style", false, () -> true, null);
        var self = new GuiModule("array-list", "Array List", "", "Render", false, () -> true, value -> {});
        var modules = List.of(clicker, off, settings, self, clicker);
        check(ArrayListModel.enabled(modules).equals(List.of("autoclicker")), "only enabled toggleable modules appear, without self or duplicates");
        clicker.setEnabled(false);
        check(ArrayListModel.enabled(modules).isEmpty(), "live disabled flags immediately leave the source list");
        clicker.setEnabled(true);
        check(ArrayListModel.enabled(modules).equals(List.of("autoclicker")), "live re-enabling uses the same getter as the menu");
        check(ArrayListModel.sorted(List.of("iiiiiiiiii", "www", "alpha", "beta"), value -> switch (value) {
            case "www" -> 30; case "iiiiiiiiii" -> 10; default -> 20;
        }).equals(List.of("www", "alpha", "beta", "iiiiiiiiii")), "sort by rendered width, with stable alphabetical ties");
        var box = ArrayListModel.bounds(100, 50, -1, 8, 1, 640, 360);
        check(box.x() == 532 && box.y() == 8 && box.contains(540, 20), "default is eight pixels from top and right");
        var smaller = ArrayListModel.bounds(60, 30, -1, 8, 1, 640, 360);
        check(box.x() + box.width() == smaller.x() + smaller.width(), "toggling off the longest module preserves the right edge");
        for (float scale : new float[]{.5f, 1, 3}) {
            var clamped = ArrayListModel.bounds(150, 90, 2000, 2000, scale, 80, 45);
            check(clamped.x() >= 0 && clamped.y() >= 0 && clamped.x() + clamped.width() <= 80
                && clamped.y() + clamped.height() <= 45, "resized displays remain inside a small viewport");
        }
        var config = new ArrayListConfig(); config.scale = Float.NaN; config.rightX = -20; config.y = -9; config.normalize();
        check(config.scale == 1 && config.rightX == -1 && config.y == 0, "invalid saved layout values are sanitized");
        var text = ArrayListHud.text("autoclicker"); var colors = new ArrayList<Integer>();
        text.visit((style, part) -> { for (int i = 0; i < part.length(); i++) colors.add(style.getColor().getValue()); return Optional.empty(); },
            net.minecraft.network.chat.Style.EMPTY);
        check(text.getString().equals("autoclicker") && colors.size() == 11, "styled names retain their complete text");
        for (int i = 0; i < colors.size(); i++) check(colors.get(i) == ClientBrand.colorAt((float)i / (colors.size() - 1)), "exact branding fade on every glyph");
        System.out.println("Array list live flags, exclusions, rendered-width sorting, blue gradient, resizing and edge anchoring checks passed.");
    }
    private static void check(boolean value, String description) { if (!value) throw new AssertionError(description); }
}
