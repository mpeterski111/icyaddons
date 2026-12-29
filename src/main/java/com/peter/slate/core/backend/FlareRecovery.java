package com.peter.slate.core.backend;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import org.slf4j.LoggerFactory;

/** Replays the original detector for flares already loaded before enabling the display. */
final class FlareRecovery {
    private static Constructor<?> equipmentEvent;
    private static Object display;
    private static Method detect;
    private static Method typeFor;
    private static int ticks;
    private static boolean failed;

    private FlareRecovery() { }

    static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(FlareRecovery::tick);
    }

    private static void tick(Minecraft client) {
        if (client.level == null || client.player == null || !BackendHooks.ready() || failed) { ticks = 0; return; }
        var sidebar = client.level.getScoreboard().getDisplayObjective(net.minecraft.world.scores.DisplaySlot.SIDEBAR);
        if (sidebar == null || !sidebar.getDisplayName().getString().toUpperCase(java.util.Locale.ROOT).contains("SKYBLOCK")) return;
        var feature = BackendCatalog.features().stream().filter(value -> value.id().equals("flare-display")).findFirst().orElse(null);
        if (feature == null || !BackendHooks.enabled(feature)) { ticks = 0; return; }
        if (ticks++ % 20 != 0) return;
        try {
            if (detect == null) {
                Class<?> event = Class.forName(BackendHooks.ROOT + "events.entity.update.EntityEquipmentUpdateEvent");
                equipmentEvent = event.getConstructor(LivingEntity.class, EquipmentSlot.class,
                    net.minecraft.world.item.ItemStack.class);
                Class<?> type = Class.forName(BackendHooks.ROOT + "features.combat.FlareDisplay");
                display = type.getField("INSTANCE").get(null);
                detect = type.getMethod("onEntitySpawn", event);
                typeFor = type.getDeclaredMethod("getFlareTypeForTexture", ArmorStand.class);
                typeFor.setAccessible(true);
            }
            for (ArmorStand entity : client.level.getEntitiesOfClass(ArmorStand.class, client.player.getBoundingBox().inflate(48),
                stand -> stand.isAlive() && !stand.getItemBySlot(EquipmentSlot.HEAD).isEmpty()))
                if (typeFor.invoke(display, entity) != null)
                    detect.invoke(display, equipmentEvent.newInstance(entity, EquipmentSlot.HEAD, null));
        } catch (ReflectiveOperationException | RuntimeException error) {
            failed = true;
            LoggerFactory.getLogger("slate").warn("Flare recovery could not call the original detector", error);
        }
    }
}
