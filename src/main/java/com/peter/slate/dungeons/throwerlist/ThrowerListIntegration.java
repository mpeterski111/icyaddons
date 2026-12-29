package com.peter.slate.dungeons.throwerlist;

import com.carnage.modernui.core.GuiModule;
import com.carnage.modernui.core.GuiSetting;
import com.mojang.brigadier.CommandDispatcher;
import com.peter.slate.core.compat.MinecraftGuiAccess;
import com.peter.slate.core.vendor.stl.ThrowerList;
import com.peter.slate.core.vendor.stl.commands.CommandRegistry;
import com.peter.slate.core.vendor.stl.commands.ThrowerCommands;
import com.peter.slate.core.vendor.stl.data.ConfigData;
import com.peter.slate.core.vendor.stl.data.ThrowerData;
import net.fabricmc.fabric.api.client.command.v2.*;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.slf4j.LoggerFactory;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Slate controls and lifecycle only. Parsing, kick decisions, storage and PF behavior are ivyig's original classes. */
public final class ThrowerListIntegration {
    private ThrowerListIntegration() { }
    public static boolean enabled() { return ThrowerListConfig.get().enabled; }
    public static void register() {
        var config = ThrowerListConfig.get();
        var directory = FabricLoader.getInstance().getConfigDir();
        boolean canImport = !config.legacyImported;
        if (!config.legacyImported) {
            try { ThrowerListMigration.backup(directory); }
            catch (java.io.IOException error) {
                canImport = false;
                LoggerFactory.getLogger("slate").error("Could not back up STL list; legacy import postponed", error);
            }
        }
        ThrowerData.INSTANCE.load();
        ConfigData.INSTANCE.load();
        if (canImport) try {
            int imported = ThrowerListMigration.importLegacy(directory);
            config.legacyImported = true; config.save();
            LoggerFactory.getLogger("slate").info("Imported {} legacy Party Kick entries into ivyig's thrower list", imported);
        } catch (Exception error) { LoggerFactory.getLogger("slate").error("Could not import legacy kick list; original files retained for retry", error); }
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registry) -> registerCommands(dispatcher));
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (enabled()) ThrowerList.INSTANCE.onChatMessage(message.getString(), overlay);
        });
        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, type, time) -> {
            if (enabled()) ThrowerList.INSTANCE.onChatMessage(message.getString(), false);
        });
    }
    public static void registerCommands(CommandDispatcher<FabricClientCommandSource> dispatcher) {
        CommandRegistry.INSTANCE.registerAll(dispatcher);
        var root = dispatcher.getRoot().getChild("stl");
        var alias = ClientCommands.literal("sl");
        if (root.getCommand() != null) alias.executes(root.getCommand());
        for (var child : root.getChildren()) alias.then(child);
        dispatcher.register(alias);
    }
    public static GuiModule module(Screen parent) {
        var config = ThrowerListConfig.get(); var original = ConfigData.INSTANCE;
        var module = new GuiModule("thrower-list", "Thrower List", "Skyblock Thrower List by ivyig. Use /stl or /sl for all list commands.", "Dungeon", false,
            () -> config.enabled, value -> { config.enabled = value; config.save(); });
        toggle(module, "auto-kick", "Auto kick", original::getAutoKick, original::setAutoKick);
        toggle(module, "announce", "Announce kick reason", original::getAnnounceKick, original::setAnnounceKick);
        toggle(module, "pf-warning", "Party Finder warnings", original::getPfWarning, original::setPfWarning);
        toggle(module, "pf-confirm", "Confirm flagged Party Finder joins", original::getPfClickConfirm, original::setPfClickConfirm);
        toggle(module, "sound", "Sound alert", original::getSoundAlert, original::setSoundAlert);
        String[] entry = {"", ""};
        module.add(new GuiSetting.Text("player", "Player", false, 16, () -> entry[0], value -> entry[0] = value));
        module.add(new GuiSetting.Text("reason", "Reason", false, 256, () -> entry[1], value -> entry[1] = value));
        module.add(new GuiSetting.Action("add", "Add player", () -> ThrowerCommands.INSTANCE.addThrower(entry[0], entry[1])));
        module.add(new GuiSetting.Action("remove", "Remove player", () -> ThrowerCommands.INSTANCE.removeThrower(entry[0])));
        module.add(new GuiSetting.Action("list", "Show list in chat", () -> {
            MinecraftGuiAccess.setScreen(Minecraft.getInstance(), null); ThrowerCommands.INSTANCE.listThrowers(1);
        }));
        module.add(new GuiSetting.Action("import", "Import from clipboard", () -> ThrowerCommands.INSTANCE.importList(Minecraft.getInstance().keyboardHandler.getClipboard())));
        module.add(new GuiSetting.Action("export", "Export list", () -> ThrowerCommands.INSTANCE.exportList()));
        return module;
    }
    private static void toggle(GuiModule module, String id, String label, BooleanSupplier get, Consumer<Boolean> set) {
        module.add(new GuiSetting.Toggle(id, label, get, value -> { set.accept(value); ConfigData.INSTANCE.save(); }));
    }
}
