package com.peter.slate.core.backend;

import com.carnage.modernui.core.*;
import com.peter.slate.core.compat.MinecraftGuiAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import java.util.*;

public final class BackendModules {
    private BackendModules() { }
    public static List<GuiModule> modules(Screen parent) {
        BackendHooks.captureOriginalControls();
        List<GuiModule> modules = new ArrayList<>();
        var trackers = new GuiModule("profit-trackers", "Profit Trackers", "Original SkyHanni trackers. Each display has its own position and size.",
            "Trackers", false, () -> BackendCatalog.features().stream().anyMatch(f -> f.tracker() && BackendSettings.get().enabled(f)), null);
        trackers.add(new GuiSetting.Action("manage-trackers", "Manage Trackers", () -> MinecraftGuiAccess.setScreen(Minecraft.getInstance(), new ProfitTrackersScreen(parent))));
        trackers.add(new GuiSetting.Action("move-trackers", "Move Displays", () -> MinecraftGuiAccess.setScreen(Minecraft.getInstance(), new TrackerLayoutScreen(parent, null))));
        modules.add(trackers);
        for (var feature : BackendCatalog.features()) {
            if (feature.tracker()) continue;
            var module = new GuiModule(feature.id(), feature.name(), "SkyHanni's original implementation. SkyHanni contributors, LGPL.",
                feature.kind().equals("inventory") ? "Inventory" : feature.kind().equals("slayer") ? "Slayer" : "Render", false,
                () -> BackendSettings.get().enabled(feature), value -> BackendSettings.get().setEnabled(feature, value));
            module.add(new GuiSetting.Action("original-settings", "Feature Settings", () -> BackendHooks.openOriginalSettings(feature)));
            modules.add(module);
        }
        return modules;
    }
}
