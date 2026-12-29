package com.peter.slate.slayer.bossesp;

import com.carnage.modernui.core.GuiModule;
import com.carnage.modernui.core.GuiSetting;
import com.peter.slate.core.ui.screens.CpsColorPickerScreen;
import com.peter.slate.core.compat.MinecraftGuiAccess;
import com.peter.slate.core.compat.MinecraftVersionCompat;
import com.peter.slate.dungeons.starmob.StarMobBoxes;
import com.peter.slate.dungeons.starmob.StarMobRenderTypes;
import com.peter.slate.general.input.ToggleKey;
import com.peter.slate.general.notifications.ToggleNotifications;
import com.peter.slate.slayer.common.SlayerBossNames;
import com.peter.slate.slayer.common.BlazeAttunement;
import com.peter.slate.slayer.common.SlayerHighlightStyle;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.DisplaySlot;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Shared slayer body highlights and server-confirmed Blaze shield/ownership observations. */
public final class SlayerBossEsp {
    private record Target(LivingEntity body, Entity tag, SlayerBossNames.Family family) { }
    private static ClientLevel level;
    private static List<Target> targets = List.of();
    private static List<BlazeTargets.Target> blazes = List.of();
    private static int scanTick;

    private SlayerBossEsp() { }

    public static void register() {
        var key = new ToggleKey();
        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            var config = BossEspConfig.get();
            boolean down = config.toggleKeyCode != -1 && MinecraftVersionCompat.isKeyDown(client, config.toggleKeyCode);
            if (key.update(down, client.isWindowActive() && MinecraftGuiAccess.screen(client) == null)) {
                setEnabled(!config.enabled);
                if (client.player != null) ToggleNotifications.toggle("Slayer Boss ESP", config.enabled);
            }
            tick(client);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
        LevelRenderEvents.COLLECT_SUBMITS.register(SlayerBossEsp::render);
    }

    public static void setEnabled(boolean enabled) {
        BossEspConfig.get().enabled = enabled;
        BossEspConfig.get().save();
        reset();
    }

    private static void reset() { targets = List.of(); blazes = List.of(); level = null; scanTick = 0; }

    private static boolean active(Minecraft client) {
        if (client.player == null || client.level == null || !client.player.isAlive()) return false;
        var sidebar = client.level.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR);
        return sidebar != null && SlayerBossNames.plain(sidebar.getDisplayName()).toUpperCase(Locale.ROOT).contains("SKYBLOCK");
    }

    private static boolean body(Minecraft client, LivingEntity entity) {
        return entity != client.player && !(entity instanceof ArmorStand) && entity.isAlive() && !entity.isRemoved()
            && (!(entity instanceof Player player) || (client.getConnection() != null
                && client.getConnection().getPlayerInfo(player.getUUID()) == null));
    }

    private static boolean family(LivingEntity entity, SlayerBossNames.Family family) {
        return SlayerBossNames.bodyType(family, BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath());
    }

    private static Vec3 namePosition(Entity entity) {
        if (!(entity instanceof LivingEntity) || entity instanceof ArmorStand) return entity.position();
        var box = entity.getBoundingBox();
        return new Vec3(box.getCenter().x, box.maxY, box.getCenter().z);
    }

    private static net.minecraft.network.chat.Component name(Entity entity) {
        return entity instanceof Display.TextDisplay display ? display.getText() : entity.getCustomName();
    }

    private static void tick(Minecraft client) {
        if (client.level != level) { reset(); level = client.level; }
        var config = BossEspConfig.get();
        boolean trackBlazes = config.autoBlazeDaggers || (config.enabled && config.blazeAttunements);
        if (!active(client) || (!config.enabled && !trackBlazes)) {
            targets = List.of(); blazes = List.of(); scanTick = 0; return;
        }
        boolean scanOthers = config.enabled && scanTick++ % 4 == 0;
        if (!trackBlazes && !scanOthers) return;
        double range = config.enabled ? config.range : 16;
        var nearby = client.level.getEntities(client.player, client.player.getBoundingBox().inflate(range + 3),
            entity -> !entity.isRemoved() && (entity instanceof LivingEntity living && living.isAlive()
                || entity instanceof Display.TextDisplay));
        var bodies = nearby.stream().filter(entity -> entity instanceof LivingEntity living && body(client, living))
            .map(entity -> (LivingEntity) entity).toList();
        var labels = nearby.stream().filter(entity -> name(entity) != null).toList();
        if (trackBlazes) {
            var shapes = bodies.stream().map(entity -> new BlazeTargets.Body(
                new BossAssociation.Body(entity.getId(), entity.getBoundingBox()),
                BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath())).toList();
            blazes = BlazeTargets.scan(shapes, labels.stream()
                .map(entity -> new BlazeTargets.Label(entity.getId(), namePosition(entity), name(entity))).toList());
        } else blazes = List.of();
        if (!config.enabled) { targets = List.of(); return; }
        if (!scanOthers) return;
        var owners = labels.stream()
            .map(entity -> new BossAssociation.Owner(namePosition(entity), SlayerBossNames.owner(name(entity))))
            .filter(owner -> owner.name() != null).toList();
        Map<Integer, Target> found = new HashMap<>();
        for (var tag : labels) {
            var kind = SlayerBossNames.classify(name(tag));
            if (kind == null) continue;
            if (kind == SlayerBossNames.Family.BLAZE && config.blazeAttunements) continue;
            Vec3 position = namePosition(tag);
            if (config.onlyYourBoss && !BossAssociation.owned(position, owners, client.player.getGameProfile().name())) continue;
            if (tag instanceof LivingEntity living && body(client, living) && family(living, kind)) {
                found.put(tag.getId(), new Target(living, tag, kind));
                continue;
            }
            if (!(tag instanceof ArmorStand) && !(tag instanceof Display.TextDisplay)) continue;
            var candidates = bodies.stream().filter(entity -> family(entity, kind))
                .map(entity -> new BossAssociation.Body(entity.getId(), entity.getBoundingBox())).toList();
            int id = BossAssociation.body(position, candidates);
            bodies.stream().filter(entity -> entity.getId() == id).findFirst()
                .ifPresent(entity -> found.put(id, new Target(entity, tag, kind)));
        }
        targets = List.copyOf(found.values());
    }

    public static boolean hasBlazeTargets() {
        return level == Minecraft.getInstance().level && !blazes.isEmpty();
    }

    public static BlazeAttunement blazeShield(int entity, boolean onlyYourBoss) {
        var client = Minecraft.getInstance();
        if (!hasBlazeTargets() || client.player == null) return null;
        return BlazeTargets.select(liveBlazes(client), client.player.getGameProfile().name(), onlyYourBoss).stream()
            .filter(target -> target.body() == entity).map(BlazeTargets.Target::shield)
            .filter(java.util.Objects::nonNull).findFirst().orElse(null);
    }

    private static List<BlazeTargets.Target> liveBlazes(Minecraft client) {
        return blazes.stream().filter(target -> {
            Entity tag = client.level.getEntity(target.label());
            return client.level.getEntity(target.body()) instanceof LivingEntity living && body(client, living)
                && tag != null && !tag.isRemoved() && BlazeTargets.kind(name(tag)) == target.kind();
        }).toList();
    }

    private static void render(LevelRenderContext context) {
        var client = Minecraft.getInstance();
        if (!BossEspConfig.get().enabled || !active(client) || client.level != level || MinecraftGuiAccess.hudHidden(client)) return;
        var camera = context.levelState().cameraRenderState;
        if (camera == null || !camera.initialized) return;
        var config = BossEspConfig.get();
        for (var target : targets) {
            var entity = target.body;
            if (target.family == SlayerBossNames.Family.BLAZE && config.blazeAttunements) continue;
            if (!body(client, entity) || target.tag.isRemoved()
                || SlayerBossNames.classify(name(target.tag)) != target.family
                || entity.distanceToSqr(client.player) > config.range * config.range) continue;
            draw(context, client, entity, config.colorRgb);
        }
        if (config.blazeAttunements) for (var target : BlazeTargets.select(liveBlazes(client),
            client.player.getGameProfile().name(), config.onlyYourBoss)) {
            if (client.level.getEntity(target.body()) instanceof LivingEntity entity
                && entity.distanceToSqr(client.player) <= config.range * config.range) {
                draw(context, client, entity, target.shield() == null ? config.colorRgb : target.shield().color);
            }
        }
    }

    private static void draw(LevelRenderContext context, Minecraft client, LivingEntity entity, int rgb) {
        var config = BossEspConfig.get();
        var style = SlayerHighlightStyle.from(config.style);
        var camera = context.levelState().cameraRenderState;
        float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        var box = entity.getBoundingBox().move(entity.getPosition(partial).subtract(entity.position())).inflate(config.boxPadding)
            .move(-camera.pos.x, -camera.pos.y, -camera.pos.z);
        if (style.filled && config.fillOpacity > 0) {
            int color = SlayerHighlightStyle.fillColor(rgb, config.fillOpacity);
            context.submitNodeCollector().submitCustomGeometry(context.poseStack(), StarMobRenderTypes.FILLED,
                (matrix, vertices) -> StarMobBoxes.fillVisible(matrix, vertices, box, color));
        }
        if (style.outline) context.submitNodeCollector().submitCustomGeometry(context.poseStack(), StarMobRenderTypes.OUTLINE,
            (matrix, vertices) -> {
                StarMobBoxes.outline(matrix, vertices, box, 0xFF000000, (float) config.lineWidth + 2);
                StarMobBoxes.outline(matrix, vertices, box, 0xFF000000 | rgb, (float) config.lineWidth);
            });
    }

    public static GuiModule module(Screen parent) {
        var config = BossEspConfig.get();
        var module = new GuiModule("slayer-boss-esp", "Slayer Boss ESP", "Highlights slayer bosses; Blaze colors show the vulnerable target's attunement.",
            "Slayer", false, () -> config.enabled, SlayerBossEsp::setEnabled);
        module.add(new GuiSetting.Toggle("own", "Only your boss", () -> config.onlyYourBoss,
            value -> { config.onlyYourBoss = value; config.save(); targets = List.of(); scanTick = 0; }));
        module.add(new GuiSetting.Toggle("blaze-attunement", "Blaze demon / attunement highlight", () -> config.blazeAttunements,
            value -> { config.blazeAttunements = value; config.save(); targets = List.of(); scanTick = 0; }));
        module.add(new GuiSetting.Mode("style", "Style", SlayerHighlightStyle.LABELS, () -> config.style,
            value -> { config.style = value; config.save(); }));
        module.add(new GuiSetting.Color("color", "Color", () -> 0xFF000000 | config.colorRgb,
            color -> { config.colorRgb = color & 0xFFFFFF; config.save(); })
            .withPicker(() -> MinecraftGuiAccess.setScreen(Minecraft.getInstance(), new CpsColorPickerScreen(parent,
                "Slayer Boss Color", () -> config.colorRgb, color -> config.colorRgb = color & 0xFFFFFF, config::save))));
        module.add(new GuiSetting.Number("opacity", "Fill opacity", 0, 100, true, "%", () -> config.fillOpacity,
            value -> { config.fillOpacity = value; config.save(); }).visibleWhen(() -> SlayerHighlightStyle.from(config.style).filled));
        module.add(new GuiSetting.Number("width", "Outline width", 1, 10, false, "", () -> config.lineWidth,
            value -> { config.lineWidth = value; config.save(); }).visibleWhen(() -> SlayerHighlightStyle.from(config.style).outline));
        module.add(new GuiSetting.Number("range", "Range", 16, 128, true, " blocks", () -> config.range,
            value -> { config.range = value; config.save(); }));
        module.add(new GuiSetting.Number("padding", "Box padding", 0.04, 0.5, false, " blocks", () -> config.boxPadding,
            value -> { config.boxPadding = value; config.save(); }));
        module.add(new GuiSetting.Keybind("keybind", "Keybind", () -> config.toggleKeyCode == -1 ? 0 : config.toggleKeyCode,
            value -> { config.toggleKeyCode = value == 0 ? -1 : value; config.save(); }));
        return module;
    }
}
