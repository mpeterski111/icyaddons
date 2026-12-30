package com.peter.slate.general.arraylist;

import com.carnage.modernui.core.GuiModule;
import java.util.*;
import java.util.function.ToIntFunction;

public final class ArrayListModel {
    static List<String> enabled(List<GuiModule> modules) {
        var names = new LinkedHashMap<String, String>();
        for (var module : modules)
            if (module.canToggle() && !module.id.equals("array-list") && !module.name.isBlank() && module.isEnabled())
                names.putIfAbsent(module.id, module.name.toLowerCase(Locale.ROOT));
        return List.copyOf(names.values());
    }
    static List<String> sorted(List<String> names, ToIntFunction<String> width) {
        return names.stream().distinct().sorted(Comparator.<String>comparingInt(width).reversed().thenComparing(Comparator.naturalOrder())).toList();
    }
    public record Bounds(int x, int y, int width, int height) {
        public boolean contains(double px, double py) { return px >= x - 2 && py >= y - 2 && px < x + width + 2 && py < y + height + 2; }
    }
    static Bounds bounds(int contentWidth, int contentHeight, int rightX, int y, float scale, int width, int height) {
        int w = Math.min(Math.max(0, width), (int)Math.ceil(contentWidth * scale));
        int h = Math.min(Math.max(0, height), (int)Math.ceil(contentHeight * scale));
        int right = rightX < 0 ? width - 8 : rightX;
        return new Bounds(Math.clamp(right - w, 0, Math.max(0, width - w)), Math.clamp(y, 0, Math.max(0, height - h)), w, h);
    }
}
