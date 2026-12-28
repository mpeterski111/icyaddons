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
        trackers.add(new GuiSetting.Action("move-trackers", "Move Displays", () -> MinecraftGuiAccess.setScreen(Minecraft.getInstance(), new com.peter.slate.core.ui.screens.SlateHudScreen(parent))));
        trackers.add(slayerAreaSetting());
        modules.add(trackers);
        for (var feature : BackendCatalog.features()) {
            if (feature.tracker()) continue;
            var module = new GuiModule(feature.id(), feature.name(), "SkyHanni's original implementation. SkyHanni contributors, LGPL.",
                feature.kind().equals("inventory") ? "Inventory" : feature.kind().equals("slayer") ? "Slayer" : "Render", false,
                () -> BackendSettings.get().enabled(feature), value -> BackendSettings.get().setEnabled(feature, value));
            if (feature.id().equals("slayer-items-on-ground")) {
                module.add(slayerAreaSetting());
                module.add(new GuiSetting.Number("minimum-drop-price", "Minimum Drop Value", 0, 1_000_000, true, " coins",
                    BackendHooks::slayerGroundMinimumPrice, value -> {
                        BackendSettings.get().slayerGroundMinimumPrice = (int) value;
                        BackendHooks.applyControls(); BackendSettings.get().save();
                    }).description("Zero includes cheap drops. The original SkyHanni default is 50,000 coins. Labels show within 15 blocks during an active slayer quest."));
            }
            for (var display : BackendHud.utilities()) if (display.featureId().equals(feature.id()))
                module.add(new GuiSetting.Action("move-" + display.positionPath(), "Move / Size: " + display.name(),
                    () -> MinecraftGuiAccess.setScreen(Minecraft.getInstance(), com.peter.slate.core.ui.screens.SlateHudScreen.backend(parent, display.name()))));
            modules.add(module);
        }
        return modules;
    }
    private static GuiSetting slayerAreaSetting() {
        return new GuiSetting.Toggle("slayer-quest-island", "Track Anywhere on Quest Island",
            () -> BackendSettings.get().slayerQuestIsland, value -> {
                BackendSettings.get().slayerQuestIsland = value; BackendSettings.get().save();
            }).description("Use the active slayer type and island, including newer subareas. Turn off to use SkyHanni's original named-area restrictions.");
    }
}
