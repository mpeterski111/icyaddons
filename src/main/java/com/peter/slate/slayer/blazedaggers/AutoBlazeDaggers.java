package com.peter.slate.slayer.blazedaggers;

import com.carnage.modernui.core.GuiModule;
import com.carnage.modernui.core.GuiSetting;
import com.peter.slate.core.compat.MinecraftGuiAccess;
import com.peter.slate.mixin.f7.autoss.MinecraftUseAccessor;
import com.peter.slate.slayer.bossesp.BossEspConfig;
import com.peter.slate.slayer.bossesp.SlayerBossEsp;
import com.peter.slate.slayer.common.BlazeAttunement;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;

/** Java port of Noamm's swapping sequence; ownership and rendering are supplied by Slate's ESP. */
public final class AutoBlazeDaggers {
    private static final BlazeAttunement[] active = { BlazeAttunement.ASHEN, BlazeAttunement.SPIRIT };
    private static final boolean[] updated = new boolean[2];
    private static Object level;
    private static long lastSwap;
    private static boolean clicked;
    private AutoBlazeDaggers() { }

    public static void register() {
        ClientTickEvents.START_CLIENT_TICK.register(AutoBlazeDaggers::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
    }

    private static void reset() {
        level = null; lastSwap = 0; clicked = false;
        active[0] = BlazeAttunement.ASHEN; active[1] = BlazeAttunement.SPIRIT;
        updated[0] = updated[1] = false;
    }

    private static String id(ItemStack stack) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? "" : data.copyTag().getStringOr("id", "");
    }

    private static void tick(Minecraft client) {
        if (client.level != level) { reset(); level = client.level; }
        var config = BossEspConfig.get();
        if (!config.autoBlazeDaggers || client.player == null || !client.player.isAlive() || client.player.isSpectator()
            || client.gameMode == null || !client.isWindowActive() || MinecraftGuiAccess.screen(client) != null) return;
        int current = BlazeAttunement.family(id(client.player.getMainHandItem()));
        if (current == -1 || !SlayerBossEsp.hasBlazeTargets()) return;
        // Noamm's HUD initializes dagger state from its lore. Keep that initialization without adding another HUD.
        for (int i = 0; i < 9; i++) {
            ItemStack stack = client.player.getInventory().getItem(i);
            int family = BlazeAttunement.family(id(stack));
            var lore = stack.get(DataComponents.LORE);
            if (family == -1 || updated[family] || lore == null) continue;
            for (var line : lore.lines()) {
                String text = BlazeAttunement.plain(line.getString());
                if (!text.startsWith("ATTUNED:")) continue;
                var mode = BlazeAttunement.fromText(text);
                if (mode != null && mode.family == family) { active[family] = mode; updated[family] = true; }
            }
        }
        var start = client.player.getEyePosition();
        var look = client.player.getLookAngle().scale(6);
        var end = start.add(look);
        var block = client.level.clip(new ClipContext(start, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, client.player));
        var hit = ProjectileUtil.getEntityHitResult(client.player, start, end,
            client.player.getBoundingBox().expandTowards(look).inflate(1),
            entity -> entity != client.player && !entity.isSpectator() && entity.isPickable(),
            start.distanceToSqr(block.getLocation()));
        if (hit == null) return;
        var shield = SlayerBossEsp.blazeShield(hit.getEntity().getId(), config.daggerOnlyYourBoss);
        if (shield == null || shield == BlazeAttunement.IMMUNE || clicked
            || System.currentTimeMillis() - lastSwap < config.daggerSwapDelay) return;
        if (current != shield.family) {
            for (int i = 0; i < 9; i++) {
                if (BlazeAttunement.family(id(client.player.getInventory().getItem(i))) != shield.family) continue;
                client.player.getInventory().setSelectedSlot(i);
                lastSwap = System.currentTimeMillis();
                return;
            }
        } else if (active[current] != shield) {
            ((MinecraftUseAccessor) client).slate$startUseItem();
            active[current] = active[current].other();
            lastSwap = System.currentTimeMillis();
            clicked = true;
        }
    }

    public static void onGamePacket(Minecraft client, Packet<?> packet) {
        if (!BossEspConfig.get().autoBlazeDaggers || client.level != level || client.player == null
            || !(packet instanceof ClientboundSetSubtitleTextPacket subtitle)) return;
        var shield = BlazeAttunement.fromText(subtitle.text().getString());
        if (shield == null) return;
        active[shield.family] = shield;
        updated[shield.family] = true;
        clicked = false;
    }

    public static GuiModule module() {
        var config = BossEspConfig.get();
        var module = new GuiModule("auto-blaze-daggers", "Auto Blaze Daggers", "Noamm's dagger swapping with own-boss filtering.",
            "Slayer", false, () -> config.autoBlazeDaggers, value -> { config.autoBlazeDaggers = value; reset(); config.save(); });
        module.add(new GuiSetting.Toggle("own", "Only your boss", () -> config.daggerOnlyYourBoss,
            value -> { config.daggerOnlyYourBoss = value; config.save(); }));
        module.add(new GuiSetting.Number("delay", "Swap delay", 0, 300, true, " ms", () -> config.daggerSwapDelay,
            value -> { config.daggerSwapDelay = (int) value; config.save(); }));
        return module;
    }
}
