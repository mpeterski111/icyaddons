package com.peter.slate.core.backend;

import org.slf4j.LoggerFactory;
import java.lang.annotation.Annotation;
import java.lang.reflect.*;
import java.lang.invoke.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;

/** Narrow framework adapters; the bundled feature classes are not reimplemented here. */
public final class BackendHooks {
    static final String ROOT = "com.peter.slate.backend.skyhanni.";
    private static final Map<String, List<BackendCatalog.Feature>> LISTENERS = new ConcurrentHashMap<>();
    private static final Map<String, List<BackendCatalog.Feature>> SUPPORT = new LinkedHashMap<>();
    private static final Map<String, Object> POSITIONS = new HashMap<>();
    private static final Map<String, Boolean> HOT_EVENTS = new ConcurrentHashMap<>();
    private static final Map<String, Optional<BackendCatalog.Feature>> TRACKERS = new HashMap<>();
    private static final Set<String> SEEN_TRACKERS = new LinkedHashSet<>();
    private static final Map<String, BooleanSupplier> NATIVE_FLAGS = new ConcurrentHashMap<>();
    private static Object config;
    private static Constructor<?> positionConstructor;
    private static Method moveTo, setScale;
    private static boolean wasOriginalScreen;
    private BackendHooks() { }

    public static boolean allowListener(String listener, Object event) {
        if (!HOT_EVENTS.computeIfAbsent(event.getClass().getName(), BackendHooks::hotEvent)) return true;
        var consumers = LISTENERS.computeIfAbsent(listener, BackendHooks::listenerConsumers);
        if (consumers.isEmpty()) return true;
        for (var consumer : consumers) if (enabled(consumer)) return true;
        return false;
    }
    private static List<BackendCatalog.Feature> listenerConsumers(String name) {
        List<BackendCatalog.Feature> consumers = new ArrayList<>();
        for (var feature : BackendCatalog.features()) for (String module : feature.modules()) {
            if (module.endsWith("Data") || module.endsWith("Api")) continue;
            if (name.startsWith(relocate(module) + ".") || name.startsWith(relocate(module) + "$")) consumers.add(feature);
        }
        SUPPORT.forEach((module, features) -> {
            if (name.startsWith(module + ".") || name.startsWith(module + "$")) consumers.addAll(features);
        });
        return List.copyOf(consumers);
    }
    public static boolean enabled(BackendCatalog.Feature feature) {
        BooleanSupplier binding = NATIVE_FLAGS.get(feature.id());
        return binding == null ? BackendSettings.get().enabled(feature) : binding.getAsBoolean();
    }
    static boolean hotEvent(String name) {
        String simple = name.substring(name.lastIndexOf('.') + 1);
        // Repository/configuration/world reset events must still reach disabled modules.
        return !(simple.contains("Repo") || simple.contains("Config") || simple.contains("Init")
            || simple.contains("WorldChange") || simple.contains("Disconnect") || simple.contains("IslandChange")
            || simple.contains("Profile") || simple.contains("ServerChange") || simple.contains("SlayerChange")
            || simple.contains("InventoryClose") || simple.contains("WorldUnload") || simple.contains("WorldLoad"));
    }
    private static String relocate(String original) { return original.replace("at.hannibal2.skyhanni.", ROOT); }
    public static void configReady() {
        try {
            config = Class.forName(ROOT + "SkyHanniMod").getField("feature").get(null);
            try (var stream = BackendHooks.class.getResourceAsStream("/slate-backend-audit.json")) {
                if (stream == null) throw new IllegalStateException("Missing backend module audit");
                var report = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                for (var entry : report.getAsJsonObject("supportConsumers").entrySet()) {
                    Set<String> ids = new HashSet<>(); entry.getValue().getAsJsonArray().forEach(value -> ids.add(value.getAsString()));
                    SUPPORT.put(relocate(entry.getKey()), BackendCatalog.features().stream().filter(feature -> ids.contains(feature.id())).toList());
                }
                LISTENERS.clear();
            } catch (java.io.IOException error) { throw new IllegalStateException("Cannot read backend module audit", error); }
            disableUnrequested(config, "", Collections.newSetFromMap(new IdentityHashMap<>()));
            applyControls();
            for (var feature : BackendCatalog.features()) {
                Object owner = section(feature); Field field = field(owner, feature.enabledField());
                NATIVE_FLAGS.put(feature.id(), booleanGetter(owner, field));
            }
            LoggerFactory.getLogger("slate").info("Loaded original SkyHanni backend with {} selected feature groups", BackendCatalog.features().size());
        } catch (ReflectiveOperationException error) { throw new IllegalStateException("Cannot initialize pinned SkyHanni backend", error); }
    }
    private static void disableUnrequested(Object object, String path, Set<Object> seen) throws ReflectiveOperationException {
        if (object == null || !isConfigSection(object.getClass()) || !seen.add(object)) return;
        for (Field field : fields(object.getClass())) {
            if (Modifier.isStatic(field.getModifiers()) || field.isSynthetic()) continue;
            field.setAccessible(true);
            String child = path.isEmpty() ? field.getName() : path + "." + field.getName();
            Annotation toggle = Arrays.stream(field.getAnnotations()).filter(a -> a.annotationType().getSimpleName().equals("FeatureToggle")).findFirst().orElse(null);
            boolean selected = BackendCatalog.features().stream().anyMatch(feature -> child.startsWith(feature.config() + "."));
            if (toggle != null && !selected) {
                boolean trueIsEnabled = (boolean) toggle.annotationType().getMethod("trueIsEnabled").invoke(toggle);
                setBoolean(object, field, !trueIsEnabled);
            } else if (!field.getType().isPrimitive() && !field.getType().isEnum()) {
                disableUnrequested(field.get(object), child, seen);
            }
        }
    }
    static List<Field> fields(Class<?> type) {
        List<Field> result = new ArrayList<>();
        for (Class<?> current = type; current != null && configClassName(current); current = current.getSuperclass())
            result.addAll(Arrays.asList(current.getDeclaredFields()));
        return result;
    }
    private static boolean configClassName(Class<?> type) {
        String name = type.getName();
        return name.equals(ROOT + "config.SkyHanniConfig") || name.startsWith(ROOT + "config.features.");
    }
    private static boolean isConfigSection(Class<?> type) {
        // PositionList and saved data are values, not configuration sections. Never inspect JDK internals.
        return configClassName(type) && !type.isArray() && !type.isHidden()
            && !Enum.class.isAssignableFrom(type) && !Collection.class.isAssignableFrom(type)
            && !Map.class.isAssignableFrom(type);
    }
    public static Object section(BackendCatalog.Feature feature) {
        if (config == null) return null;
        try {
            Object value = config;
            for (String part : feature.config().split("\\.")) {
                Field field = field(value, part); value = field.get(value);
            }
            return value;
        } catch (ReflectiveOperationException error) { throw new IllegalStateException("Invalid upstream config path: " + feature.config(), error); }
    }
    private static Field field(Object object, String name) throws NoSuchFieldException {
        Field field = fields(object.getClass()).stream().filter(candidate -> candidate.getName().equals(name)).findFirst().orElseThrow(() -> new NoSuchFieldException(name));
        field.setAccessible(true); return field;
    }
    public static void applyControls() {
        if (config == null) return;
        for (var feature : BackendCatalog.features()) {
            try {
                Object section = section(feature);
                setBoolean(section, field(section, feature.enabledField()), BackendSettings.get().enabled(feature));
            } catch (ReflectiveOperationException error) { throw new IllegalStateException("Invalid upstream toggle: " + feature.id(), error); }
        }
    }
    private static void setBoolean(Object section, Field field, boolean value) throws ReflectiveOperationException {
        if (field.getType() == boolean.class || field.getType() == Boolean.class) field.set(section, value);
        else {
            Object property = field.get(section);
            // PropertyImpl is package-private; invoke through the field's public Property contract.
            field.getType().getMethod("set", Object.class).invoke(property, value);
        }
    }
    private static BooleanSupplier booleanGetter(Object owner, Field field) throws ReflectiveOperationException {
        MethodHandle getter;
        if (field.getType() == boolean.class || field.getType() == Boolean.class)
            getter = MethodHandles.lookup().unreflectGetter(field).bindTo(owner);
        else {
            Object property = field.get(owner);
            getter = MethodHandles.lookup().unreflect(field.getType().getMethod("get")).bindTo(property);
        }
        MethodHandle bound = getter.asType(MethodType.methodType(boolean.class));
        return () -> {
            try { return (boolean) bound.invokeExact(); }
            catch (Throwable error) { throw new IllegalStateException("Cannot read original feature control", error); }
        };
    }
    public static boolean trackerEnabled(String name) {
        var feature = trackerFeature(name);
        return feature.isEmpty() || enabled(feature.get());
    }
    private static Optional<BackendCatalog.Feature> trackerFeature(String name) {
        return TRACKERS.computeIfAbsent(name, value -> Optional.ofNullable(findTracker(value)));
    }
    private static BackendCatalog.Feature findTracker(String name) {
        String clean = canonical(name);
        return BackendCatalog.features().stream().filter(BackendCatalog.Feature::tracker)
            .filter(feature -> canonical(feature.name()).equals(clean)
                || clean.contains(canonical(feature.name()))
                || feature.id().equals("slayer-profit-tracker") && (clean.contains("slayer")
                    || List.of("revenant", "tarantula", "sven", "voidgloom", "inferno", "riftstalker", "packmaster").stream().anyMatch(clean::contains)))
            .findFirst().orElse(null);
    }
    private static String canonical(String name) { return name.toLowerCase(Locale.ROOT).replaceAll("profit|tracker|[^a-z0-9]", ""); }
    public static String layoutKey(String name) {
        var feature = trackerFeature(name).orElse(null);
        return feature == null || feature.id().equals("slayer-profit-tracker") ? name : feature.name();
    }
    public static Object trackerPosition(String name, Object original) {
        try {
            name = layoutKey(name);
            SEEN_TRACKERS.add(name);
            var feature = trackerFeature(name).orElse(null);
            if (feature != null && feature.id().equals("slayer-profit-tracker") && !BackendSettings.get().layouts.containsKey(name)) {
                var template = BackendSettings.get().layout(feature.name());
                var individual = new BackendSettings.Layout();
                individual.x = template.x; individual.y = template.y; individual.scale = template.scale;
                BackendSettings.get().layouts.put(name, individual);
            }
            BackendSettings.Layout layout = BackendSettings.get().layout(name);
            if (positionConstructor == null) {
                Class<?> type = original.getClass();
                positionConstructor = type.getConstructor(int.class, int.class, float.class, boolean.class, boolean.class);
                moveTo = type.getMethod("moveTo", int.class, int.class); setScale = type.getMethod("setScale", float.class);
            }
            Object position = POSITIONS.get(name);
            if (position == null) {
                position = positionConstructor.newInstance(layout.x, layout.y, layout.scale, false, false);
                POSITIONS.put(name, position);
            }
            // Positions are reused; updates occur only when their saved layout changes.
            return position;
        } catch (ReflectiveOperationException error) { throw new IllegalStateException("Cannot position original tracker " + name, error); }
    }
    public static void updateLayout(String name) {
        BackendSettings.Layout layout = BackendSettings.get().layout(name); layout.normalize();
        Object position = POSITIONS.get(name);
        if (position == null) return;
        try { moveTo.invoke(position, layout.x, layout.y); setScale.invoke(position, layout.scale); }
        catch (ReflectiveOperationException error) { throw new IllegalStateException(error); }
    }
    public static List<String> trackerNames() {
        Set<String> names = new LinkedHashSet<>();
        BackendCatalog.features().stream().filter(BackendCatalog.Feature::tracker).map(BackendCatalog.Feature::name).forEach(names::add);
        names.addAll(SEEN_TRACKERS); names.addAll(BackendSettings.get().layouts.keySet());
        return List.copyOf(names);
    }
    public static void openOriginalSettings(BackendCatalog.Feature feature) {
        try {
            Class<?> type = Class.forName(ROOT + "config.ConfigGuiManager");
            String search = switch (feature.id()) {
                case "experiment-notifier" -> "ULTRA-RARE";
                case "attribute-shard-helper" -> "Attribute Shards";
                case "estimated-chest-value" -> "Chest Value";
                case "slayer-items-on-ground" -> "Items on Ground";
                default -> feature.name();
            };
            type.getMethod("openConfigGui", String.class).invoke(type.getField("INSTANCE").get(null), search);
        } catch (ReflectiveOperationException error) { throw new IllegalStateException("Cannot open original feature settings", error); }
    }
    public static void captureOriginalControls() {
        boolean changed = false;
        for (var feature : BackendCatalog.features()) {
            boolean nativeValue = enabled(feature);
            if (nativeValue != BackendSettings.get().enabled(feature)) {
                BackendSettings.get().enabled.put(feature.id(), nativeValue); changed = true;
            }
        }
        if (changed) BackendSettings.get().save();
    }
    public static void register() {
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(client -> BackendSettings.get().save());
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
            var screen = com.peter.slate.core.compat.MinecraftGuiAccess.screen(minecraft);
            boolean originalScreen = screen != null && screen.getClass().getName().startsWith(ROOT);
            if (wasOriginalScreen && !originalScreen) captureOriginalControls();
            wasOriginalScreen = originalScreen;
        });
    }
}
