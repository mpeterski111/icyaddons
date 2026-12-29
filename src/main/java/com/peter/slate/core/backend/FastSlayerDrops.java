package com.peter.slate.core.backend;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import com.peter.slate.slayer.common.SlayerBossNames;
import org.slf4j.LoggerFactory;

import java.lang.reflect.*;
import java.util.*;

/** Shows confirmed local pickups before sack chat arrives, without writing estimated loot to storage. */
public final class FastSlayerDrops {
    private static final PickupLedger RECEIPTS = new PickupLedger(System::nanoTime);
    private record PacketStamp(int stack, int amount, long time) { }
    private static final Map<Integer, PacketStamp> SEEN = new HashMap<>();
    private static Access access;
    private static Object world, profile;
    private static long joined;
    private static boolean failed;
    private static final GroundPickupLedger GROUND = new GroundPickupLedger();
    private static final SlayerDropWindow WINDOWS = new SlayerDropWindow();
    private static int bossScan;
    private static final Map<Object, Boolean> SLAYER_TRACKERS = Collections.synchronizedMap(new WeakHashMap<>());
    private FastSlayerDrops() { }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            Object currentProfile = access == null ? null : access.profile();
            if (world != client.level || profile != currentProfile || client.player == null) {
                reset(); world = client.level; profile = currentProfile; joined = System.nanoTime();
            }
            for (Object tracker : RECEIPTS.expire()) refresh(tracker);
            long now = System.nanoTime();
            SEEN.values().removeIf(stamp -> now - stamp.time() >= 2_000_000_000L);
            GROUND.expire(now);
            observeGround(client, now);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> { reset(); world = profile = null; });
    }

    private static void reset() {
        for (Object tracker : RECEIPTS.clear()) refresh(tracker);
        SEEN.clear();
        GROUND.clear(); WINDOWS.clear(); bossScan = 0;
    }

    public static void onGamePacket(Minecraft client, Packet<?> packet) {
        if (packet instanceof ClientboundSystemChatPacket chat && !chat.overlay()
            && chat.content().getString().replaceAll("(?i)§[0-9a-fk-or]", "").strip().equals("SLAYER QUEST COMPLETE!"))
            WINDOWS.completed(System.nanoTime());
        if (packet instanceof ClientboundTakeItemEntityPacket taken && client.player != null
            && taken.getPlayerId() != client.player.getId()) {
            var ground = GROUND.consume(taken.getItemId(), taken.getAmount());
            if (ground != null) {
                RECEIPTS.retract(ground.tracker(), ground.item(), ground.amount());
                refresh(ground.tracker());
            }
            return;
        }
        if (!(packet instanceof ClientboundTakeItemEntityPacket pickup) || failed || client.player == null || client.level == null
            || pickup.getPlayerId() != client.player.getId() || pickup.getAmount() <= 0) return;
        if (!(client.level.getEntity(pickup.getItemId()) instanceof ItemEntity entity) || entity.isRemoved()
            || entity.getOwner() == client.player || entity.getItem().isEmpty()) return;
        if (world != client.level || System.nanoTime() - joined < 3_000_000_000L) return;
        try {
            if (access == null) access = new Access();
            Object currentProfile = access.profile();
            if (profile != currentProfile) { reset(); profile = currentProfile; }
            if (currentProfile == null || !access.active()) return;
            ItemStack stack = entity.getItem();
            String item = (String) access.itemName.invoke(access.itemUtils, stack);
            if (item == null || !(boolean) access.allowed.invoke(access.slayer, item)) return;
            Object tracker = access.tracker.invoke(access.slayer);
            if (tracker == null || !BackendHooks.trackerEnabled((String) access.name.invoke(tracker))) return;
            int amount = Math.min(pickup.getAmount(), stack.getCount());
            long now = System.nanoTime();
            var previous = SEEN.get(pickup.getItemId());
            if (previous != null && previous.stack() == stack.getCount() && previous.amount() == amount
                && now - previous.time() < 2_000_000_000L) return;
            if (SEEN.size() >= 1024) SEEN.clear();
            SEEN.put(pickup.getItemId(), new PacketStamp(stack.getCount(), amount, now));
            var ground = GROUND.get(pickup.getItemId());
            int covered = ground != null && ground.tracker() == tracker && ground.item().equals(item)
                ? Math.min(amount, ground.amount()) : 0;
            if (covered > 0) GROUND.consume(pickup.getItemId(), covered);
            if (RECEIPTS.pickup(tracker, item, amount - covered)) refresh(tracker);
        } catch (ReflectiveOperationException | RuntimeException error) { disable(error); }
    }

    private static void observeGround(Minecraft client, long now) {
        if (failed || client.player == null || client.level == null || !BackendHooks.ready()) return;
        var feature = BackendCatalog.features().stream().filter(value -> value.id().equals(SlayerTracker.GROUP_ID)).findFirst().orElse(null);
        if (feature == null || !BackendHooks.enabled(feature)) return;
        try {
            if (access == null) access = new Access();
            if (!access.active()) { WINDOWS.clear(); return; }
            Object tracker = access.tracker.invoke(access.slayer);
            if (tracker == null || !BackendHooks.trackerEnabled((String)access.name.invoke(tracker))) { WINDOWS.clear(); return; }
            if (bossScan++ % 4 == 0) {
                List<Entity> owners = client.level.getEntities(client.player, client.player.getBoundingBox().inflate(48),
                    entity -> !entity.isRemoved() && (entity instanceof ArmorStand || entity instanceof Display.TextDisplay));
                String local = client.player.getGameProfile().name();
                var own = owners.stream().filter(entity -> local.equalsIgnoreCase(owner(entity))).map(Entity::position).toList();
                var others = owners.stream().filter(entity -> owner(entity) != null && !local.equalsIgnoreCase(owner(entity)))
                    .map(Entity::position).toList();
                WINDOWS.watch(tracker, own, others, now);
            }
            var window = WINDOWS.current(now);
            if (window == null) return;
            if (tracker != window.tracker()) { WINDOWS.clear(); return; }
            for (ItemEntity entity : client.level.getEntitiesOfClass(ItemEntity.class, client.player.getBoundingBox().inflate(48)))
                observeDrop(entity, window, now);
        } catch (ReflectiveOperationException | RuntimeException error) { disable(error); }
    }

    /** Called after vanilla applies item metadata, including inside a bundle's spawn/update/pickup sequence. */
    public static void entityDataApplied(Minecraft client, int id) {
        if (failed || access == null || world != client.level || client.level == null || !client.isSameThread()) return;
        long now = System.nanoTime();
        var window = WINDOWS.current(now);
        if (window == null || !(client.level.getEntity(id) instanceof ItemEntity entity)) return;
        try {
            if (access.active() && access.tracker.invoke(access.slayer) == window.tracker()
                && BackendHooks.trackerEnabled((String)access.name.invoke(window.tracker()))) observeDrop(entity, window, now);
        } catch (ReflectiveOperationException | RuntimeException error) { disable(error); }
    }

    private static void observeDrop(ItemEntity entity, SlayerDropWindow.Window window, long now) throws ReflectiveOperationException {
        if (entity.isRemoved() || entity.getOwner() != null || entity.getItem().isEmpty()
            || !window.accepts(entity.position(), entity.tickCount, now)) return;
        ItemStack stack = entity.getItem();
        String item = (String)access.itemName.invoke(access.itemUtils, stack);
        if (item == null || !(boolean)access.allowed.invoke(access.slayer, item)) return;
        int added = GROUND.observe(entity.getId(), window.tracker(), item, stack.getCount(), now);
        if (RECEIPTS.pickup(window.tracker(), item, added)) refresh(window.tracker());
    }

    private static String owner(Entity entity) {
        var name = entity instanceof Display.TextDisplay display ? display.getText() : entity.getCustomName();
        return SlayerBossNames.owner(name);
    }

    /** Called after the original tracker has accepted a real inventory/sack addition. */
    public static void confirmed(Object tracker, String item, int amount, boolean command) {
        if (failed || tracker == null) return;
        boolean slayer = SLAYER_TRACKERS.computeIfAbsent(tracker, value -> {
            try { return SlayerTracker.fromName((String) value.getClass().getMethod("getName").invoke(value)) != null; }
            catch (ReflectiveOperationException error) { disable(error); return false; }
        });
        if (!slayer) return;
        RECEIPTS.confirm(tracker, item, amount, command);
    }

    public static void trackerReset(Object tracker) { RECEIPTS.clear(tracker); }

    /** Only the data passed to the original renderer is copied; saved/session data stays authoritative. */
    public static Object displayData(Object data, Object tracker) {
        if (failed || data == null || !data.getClass().getName().equals(BackendHooks.ROOT + "features.slayer.SlayerProfitTracker$Data")) return data;
        var pending = RECEIPTS.snapshot(tracker);
        if (pending.isEmpty()) return data;
        try {
            Enum<?> mode = (Enum<?>) MODES.get(tracker.getClass()).invoke(tracker);
            // Historical day/week/month views must not include today's pending pickups.
            if (mode == null || !(mode.name().equals("TOTAL") || mode.name().equals("SESSION"))) return data;
            return previewData(data, pending);
        }
        catch (ReflectiveOperationException | RuntimeException error) { disable(error); return data; }
    }

    static Object previewData(Object original, Map<String, Integer> pending) throws ReflectiveOperationException {
        // Perform the same one-time legacy uptime migration as the original draw callback.
        // A shallow copy must not repeat that migration against shared stopwatch values.
        for (Method method : original.getClass().getMethods())
            if (method.getName().startsWith("getTotalUptime-") && method.getParameterCount() == 0) { method.invoke(original); break; }
        Object copy = COPIES.get(original.getClass()).copy(original);
        var itemsMethod = original.getClass().getMethod("getItems");
        @SuppressWarnings("unchecked") var items = (Map<Object, Object>) itemsMethod.invoke(copy);
        for (var entry : ((Map<?, ?>) itemsMethod.invoke(original)).entrySet())
            items.put(entry.getKey(), COPIES.get(entry.getValue().getClass()).copy(entry.getValue()));
        Method add = Arrays.stream(original.getClass().getMethods()).filter(m -> m.getName().startsWith("addItem-")
            && Arrays.equals(m.getParameterTypes(), new Class<?>[]{String.class, int.class, boolean.class})).findFirst().orElseThrow();
        for (var entry : pending.entrySet()) add.invoke(copy, entry.getKey(), entry.getValue(), false);
        return copy;
    }

    private record CopyPlan(Constructor<?> constructor, List<Field> fields) {
        Object copy(Object original) throws ReflectiveOperationException {
            Object copy = constructor.newInstance();
            for (Field field : fields) field.set(copy, field.get(original));
            return copy;
        }
    }
    private static final ClassValue<CopyPlan> COPIES = new ClassValue<>() {
        @Override protected CopyPlan computeValue(Class<?> type) {
            try {
                var constructor = type.getDeclaredConstructor(); constructor.setAccessible(true);
                List<Field> fields = new ArrayList<>();
                for (Class<?> owner = type; owner != null && owner != Object.class; owner = owner.getSuperclass())
                    for (Field field : owner.getDeclaredFields())
                        if (!Modifier.isStatic(field.getModifiers()) && !field.getName().equals("items")) {
                            field.setAccessible(true); fields.add(field);
                        }
                return new CopyPlan(constructor, List.copyOf(fields));
            } catch (ReflectiveOperationException error) { throw new IllegalStateException("Cannot copy tracker display data", error); }
        }
    };
    private static final ClassValue<Method> MODES = new ClassValue<>() {
        @Override protected Method computeValue(Class<?> type) {
            for (Class<?> owner = type; owner != null; owner = owner.getSuperclass()) {
                try { var method = owner.getDeclaredMethod("getDisplayMode"); method.setAccessible(true); return method; }
                catch (NoSuchMethodException ignored) { }
            }
            throw new IllegalStateException("Original tracker display mode is unavailable");
        }
    };

    private static void refresh(Object tracker) {
        try { tracker.getClass().getMethod("update").invoke(tracker); }
        catch (ReflectiveOperationException error) { disable(error); }
    }
    private static void disable(Exception error) {
        if (!failed) LoggerFactory.getLogger("slate").warn("Early slayer pickup display disabled; original tracking remains active", error);
        failed = true;
        // Clear cached preview displays too, so a fallback cannot leave an early count on screen.
        for (Object tracker : RECEIPTS.clear()) try { tracker.getClass().getMethod("update").invoke(tracker); }
        catch (ReflectiveOperationException ignored) { }
        SEEN.clear();
    }

    private static final class Access {
        final Object slayer, api, itemUtils;
        final Method tracker, allowed, enabled, area, quest, itemName, name;
        final Field profile;
        Access() throws ReflectiveOperationException {
            Class<?> type = Class.forName(BackendHooks.ROOT + "features.slayer.SlayerProfitTracker");
            slayer = type.getField("INSTANCE").get(null);
            tracker = type.getDeclaredMethod("getTracker"); tracker.setAccessible(true);
            allowed = Arrays.stream(type.getDeclaredMethods()).filter(m -> m.getName().startsWith("isAllowedItem-")).findFirst().orElseThrow(); allowed.setAccessible(true);
            enabled = type.getMethod("isEnabled");
            Class<?> apiClass = Class.forName(BackendHooks.ROOT + "data.slayer.SlayerApi"); api = apiClass.getField("INSTANCE").get(null);
            area = apiClass.getMethod("isInCorrectArea"); quest = apiClass.getMethod("hasActiveQuest");
            Class<?> utils = Class.forName(BackendHooks.ROOT + "utils.ItemUtils"); itemUtils = utils.getField("INSTANCE").get(null);
            itemName = Arrays.stream(utils.getMethods()).filter(m -> m.getName().startsWith("getInternalNameOrNull-")
                && Arrays.equals(m.getParameterTypes(), new Class<?>[]{ItemStack.class})).findFirst().orElseThrow();
            name = Class.forName(BackendHooks.ROOT + "utils.tracker.SkyHanniTracker").getMethod("getName");
            profile = Class.forName(BackendHooks.ROOT + "data.ProfileStorageData").getDeclaredField("profileSpecific"); profile.setAccessible(true);
        }
        Object profile() {
            try { return profile.get(null); } catch (IllegalAccessException error) { disable(error); return null; }
        }
        boolean active() throws ReflectiveOperationException {
            return (boolean) enabled.invoke(slayer) && (boolean) area.invoke(api) && (boolean) quest.invoke(api);
        }
    }
}
