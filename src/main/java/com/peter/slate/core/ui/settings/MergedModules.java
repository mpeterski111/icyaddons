package com.peter.slate.core.ui.settings;

import com.carnage.modernui.core.GuiModule;
import com.carnage.modernui.core.GuiSetting;
import java.util.List;

/** One menu entry with independent controls backed by the original feature configurations. */
public final class MergedModules {
    private MergedModules() { }

    public static GuiModule merge(String id, String name, String description,
                                  GuiModule first, String firstLabel, GuiModule second, String secondLabel) {
        var children = List.of(first, second);
        var labels = List.of(firstLabel, secondLabel);
        var module = new GuiModule(id, name, description, first.category, false,
            () -> children.stream().anyMatch(GuiModule::isEnabled),
            enabled -> children.forEach(child -> child.setEnabled(enabled)));
        for (int i = 0; i < children.size(); i++) {
            var child = children.get(i);
            module.add(new GuiSetting.Toggle(child.id + ":enabled", labels.get(i), child::isEnabled, child::setEnabled));
        }
        String[] selected = {firstLabel};
        module.add(new GuiSetting.Mode("section", "Settings for", labels, () -> selected[0], value -> selected[0] = value));
        for (int i = 0; i < children.size(); i++) {
            var child = children.get(i);
            String label = labels.get(i);
            for (var setting : child.settings) {
                var copy = copy(child.id + ":" + setting.id, setting);
                copy.description(setting.description()).visibleWhen(() -> selected[0].equals(label) && setting.isVisible());
                if (setting.isAdvanced()) copy.advanced();
                module.add(copy);
            }
        }
        return module;
    }

    private static GuiSetting copy(String id, GuiSetting setting) {
        return switch (setting) {
            case GuiSetting.Toggle value -> new GuiSetting.Toggle(id, value.label, value::get, value::set);
            case GuiSetting.Number value -> new GuiSetting.Number(id, value.label, value.min, value.max,
                value.integer, value.suffix, value::get, value::set);
            case GuiSetting.Mode value -> new GuiSetting.Mode(id, value.label, value::options, value::get, value::set);
            case GuiSetting.Color value -> new GuiSetting.Color(id, value.label, value::get, value::set).withPicker(value::activate);
            case GuiSetting.Keybind value -> new GuiSetting.Keybind(id, value.label, value::get, value::set);
            case GuiSetting.Action value -> new GuiSetting.Action(id, value.label, value::run);
            case GuiSetting.Text value -> new GuiSetting.Text(id, value.label, value.numericOnly, value.maxLength, value::get, value::set);
            default -> throw new IllegalArgumentException("Unsupported merged setting: " + setting.getClass().getName());
        };
    }
}
