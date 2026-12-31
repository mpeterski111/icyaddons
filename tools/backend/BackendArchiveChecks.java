package slate.build;

import com.google.gson.*;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import java.util.function.BooleanSupplier;
import org.objectweb.asm.*;

/** Links class signatures without initializing the mod, Minecraft, native libraries or a window. */
public final class BackendArchiveChecks {
    public static void main(String[] args) throws Exception {
        Path release = Path.of(args[0]), upstream = Path.of(args[1]);
        Path temporary = Files.createTempDirectory("slate-backend-linkage-");
        try {
            List<URL> urls = new ArrayList<>();
            addJar(release, temporary, urls);
            Path backend = temporary.resolve("slate-skyhanni-backend.jar");
            JsonObject audit;
            try (JarFile jar = new JarFile(backend.toFile())) {
                audit = json(jar, "slate-backend-audit.json");
                var dependencies = audit.getAsJsonObject("supportConsumers");
                for (String helper : List.of("MinionFeatures", "InfernoMinionFeatures"))
                    if (!dependencies.has("at.hannibal2.skyhanni.features.minion." + helper))
                        throw new AssertionError("Missing original minion event/fuel dependency: " + helper);
                var area = dependencies.getAsJsonArray("at.hannibal2.skyhanni.features.misc.pathfind.IslandAreaBackend");
                if (area == null || !area.asList().stream().anyMatch(value -> value.getAsString().equals("slayer-profit-tracker"))
                    || !area.asList().stream().anyMatch(value -> value.getAsString().equals("slayer-items-on-ground")))
                    throw new AssertionError("Slayer consumers lost the area-state event producer through data/utils dependencies");
                Set<String> included = new HashSet<>(); audit.getAsJsonArray("includedModules").forEach(value -> included.add(value.getAsString()));
                for (String service : List.of("api.hypixelapi.HypixelLocationApi", "data.ProfileStorageData", "data.ScoreboardData", "data.ItemAddManager", "data.slayer.SlayerApi", "utils.TabListData", "data.model.TabWidget$Companion"))
                    if (!included.contains("at.hannibal2.skyhanni." + service)) throw new AssertionError("Missing shared feature data service: " + service);
                if (audit.get("selectedRegisteredModules").getAsInt() >= 400) throw new AssertionError("Selective backend unexpectedly enabled unrelated modules");
                if (audit.get("verifiedUnmodifiedFeatureClasses").getAsInt() != 42)
                    throw new AssertionError("Selected original feature verification incomplete");
                try (JarFile source = new JarFile(upstream.toFile())) {
                    String original = "at/hannibal2/skyhanni/data/slayer/SlayerApi.class";
                    byte[] expected;
                    try (var input = source.getInputStream(source.getJarEntry(original))) {
                        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                        var originalClass = new org.objectweb.asm.tree.ClassNode();
                        new ClassReader(input).accept(originalClass, 0);
                        BackendBuilder.excludeStronghold(originalClass);
                        originalClass.accept(new org.objectweb.asm.commons.ClassRemapper(writer, BackendBuilder.NAMES));
                        expected = writer.toByteArray();
                    }
                    try (var input = jar.getInputStream(jar.getJarEntry("com/peter/slate/backend/skyhanni/data/slayer/SlayerApi.class"))) {
                        if (!Arrays.equals(expected, input.readAllBytes())) throw new AssertionError("Slayer-area code differs beyond the requested Stronghold exclusion");
                    }
                    System.out.println("Slayer area code matches upstream plus only the requested Stronghold exclusion; no island-wide override.");
                }
                if (jar.getEntry("updater.jar") != null) throw new AssertionError("Unrequested updater packaged");
                if (jar.stream().anyMatch(e -> e.getName().startsWith("at/hannibal2/skyhanni/") && e.getName().endsWith(".class")))
                    throw new AssertionError("Unrelocated backend class");
                checkBackendMenus(jar);
                checkChatPrefixes(jar);
                checkPickupHooks(jar);
            }
            List<URL> originals = new ArrayList<>();
            originals.add(upstream.toUri().toURL());
            // Both class loaders share the same runtime dependencies, including the original renderer.
            originals.addAll(urls.stream().filter(url -> !url.getPath().endsWith("slate-skyhanni-backend.jar") && !url.getPath().equals(release.toUri().getPath())).toList());
            int linked = 0;
            try (var modified = new BackendTestLoader(urls.toArray(URL[]::new));
                 var original = new URLClassLoader(originals.toArray(URL[]::new), BackendArchiveChecks.class.getClassLoader())) {
                checkServices(upstream, backend, modified);
                checkCocoonAndFlare(modified);
                checkCraftMaterials(modified);
                checkPropertyControls(modified);
                checkPickupPreview(modified);
                checkConfigTraversal(backend, modified);
                checkShaderImports(release, backend, modified);
                for (var element : audit.getAsJsonArray("includedModules")) {
                    String name = element.getAsString();
                    Throwable baseline = link(original, name);
                    Throwable result = link(modified, name.replace("at.hannibal2.skyhanni.", "com.peter.slate.backend.skyhanni."));
                    if (result != null && baseline == null) throw new AssertionError("Backend linkage regression: " + name, result);
                    if (result != null && (!result.getClass().equals(baseline.getClass()) || !normalize(result.getMessage()).equals(normalize(baseline.getMessage()))))
                        throw new AssertionError("Backend differs from upstream linkage: " + name, result);
                    if (result == null) linked++;
                }
            }
            System.out.println("Nested dependency metadata verified; " + linked + " module signatures linked without class initialization; no upstream linkage regressions.");
        } finally {
            try (var files = Files.walk(temporary)) {
                for (Path path : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }
    private static void checkCraftMaterials(ClassLoader loader) throws Exception {
        String root = "com.peter.slate.backend.skyhanni.";
        Class<?> stack = Class.forName(root + "utils.PrimitiveItemStack", true, loader);
        var constructor = stack.getDeclaredConstructor(String.class, int.class); constructor.setAccessible(true);
        Class<?> collector = Class.forName(root + "features.inventory.bazaar.CraftMaterialCollector", true, loader);
        Object instance = collector.getField("INSTANCE").get(null);
        var calculate = collector.getDeclaredMethod("calculateMaterialsNeeded", Map.class); calculate.setAccessible(true);
        Map<Integer, Object> slots = new LinkedHashMap<>();
        for (int slot : List.of(19, 21)) slots.put(slot, constructor.newInstance("ENCHANTED_GOLD_BLOCK", 16));
        slots.put(10, constructor.newInstance("GOLDEN_TOOTH", 32));
        slots.put(12, constructor.newInstance("GOLDEN_TOOTH", 8));
        slots.put(28, constructor.newInstance("GOLDEN_TOOTH", 8));
        slots.put(30, constructor.newInstance("GOLDEN_TOOTH", 32));
        slots.put(20, constructor.newInstance("GOLD_CHESTPLATE", 1));
        slots.put(29, constructor.newInstance("GOLD_NUGGET", 64));
        slots.put(23, constructor.newInstance("CRAFTING_TABLE", 1));
        slots.put(25, constructor.newInstance("WOLFHOUND_CHESTPLATE", 1));
        slots.put(32, constructor.newInstance("GOLD_PICKAXE", 1));
        slots.put(54, constructor.newInstance("GOLDEN_TOOTH", 64));
        var name = stack.getDeclaredField("internalName"); name.setAccessible(true);
        var amount = stack.getDeclaredField("amount"); amount.setAccessible(true);
        Map<String, Integer> actual = new HashMap<>();
        for (Object material : (List<?>) calculate.invoke(instance, slots))
            actual.put((String) name.get(material), amount.getInt(material));
        if (!actual.equals(Map.of("ENCHANTED_GOLD_BLOCK", 32, "GOLDEN_TOOTH", 80, "GOLD_CHESTPLATE", 1, "GOLD_NUGGET", 64)))
            throw new AssertionError("Original recipe materials do not merge repeated ingredients or ignore menu/player slots: " + actual);
        if (!((List<?>) calculate.invoke(instance, Map.of())).isEmpty()) throw new AssertionError("Empty recipe invented materials");
        System.out.println("Original Craft Material Collector aggregates recipe ingredients and excludes result, menu and player inventory slots.");
    }

    private static void checkCocoonAndFlare(ClassLoader loader) throws Exception {
        Class<?> event = Class.forName("com.peter.slate.backend.skyhanni.events.entity.update.EntityEquipmentUpdateEvent", false, loader);
        Class<?> living = Class.forName("net.minecraft.world.entity.LivingEntity", false, loader);
        Class<?> slot = Class.forName("net.minecraft.world.entity.EquipmentSlot", false, loader);
        Class<?> item = Class.forName("net.minecraft.world.item.ItemStack", false, loader);
        event.getConstructor(living, slot, item);
        Class.forName("com.peter.slate.backend.skyhanni.features.combat.FlareDisplay", false, loader).getMethod("onEntitySpawn", event);
        Class.forName("com.peter.slate.backend.skyhanni.features.combat.FlareDisplay", false, loader)
            .getDeclaredMethod("getFlareTypeForTexture", Class.forName("net.minecraft.world.entity.decoration.ArmorStand", false, loader));
        Class.forName("com.peter.slate.backend.skyhanni.features.combat.cocoon.CocoonAPI", false, loader).getMethod("getVisible");
        Class.forName("com.peter.slate.backend.skyhanni.features.combat.cocoon.CocoonOverlay", false, loader)
            .getMethod("onRenderWorld", Class.forName("com.peter.slate.backend.skyhanni.events.minecraft.SkyHanniRenderWorldEvent", false, loader));
    }
    private static void checkPickupHooks(JarFile jar) throws IOException {
        for (var expected : Map.of("SkyHanniTracker", "displayData", "SkyHanniItemTracker", "confirmed").entrySet()) {
            var node = new org.objectweb.asm.tree.ClassNode();
            try (var input = jar.getInputStream(jar.getJarEntry("com/peter/slate/backend/skyhanni/utils/tracker/" + expected.getKey() + ".class"))) {
                new ClassReader(input).accept(node, 0);
            }
            long count = node.methods.stream().flatMap(m -> Arrays.stream(m.instructions.toArray()))
                .filter(i -> i instanceof org.objectweb.asm.tree.MethodInsnNode call
                    && call.owner.equals("com/peter/slate/core/backend/FastSlayerDrops") && call.name.equals(expected.getValue())).count();
            if (count != 1) throw new AssertionError("Missing/duplicate early-pickup integration in " + expected.getKey());
            if (expected.getKey().equals("SkyHanniTracker") && node.methods.stream().flatMap(m -> Arrays.stream(m.instructions.toArray()))
                .noneMatch(i -> i instanceof org.objectweb.asm.tree.MethodInsnNode call
                    && call.owner.equals("com/peter/slate/core/backend/FastSlayerDrops") && call.name.equals("trackerReset")))
                throw new AssertionError("Tracker reset can leave stale pickup previews");
        }
    }
    private static void checkPickupPreview(ClassLoader loader) throws Exception {
        Class<?> dataType = Class.forName("com.peter.slate.backend.skyhanni.features.slayer.SlayerProfitTracker$Data", true, loader);
        Object data = dataType.getConstructor().newInstance();
        var add = Arrays.stream(dataType.getMethods()).filter(m -> m.getName().startsWith("addItem-")
            && Arrays.equals(m.getParameterTypes(), new Class<?>[]{String.class, int.class, boolean.class})).findFirst().orElseThrow();
        add.invoke(data, "DERELICT_ASHE", 10, false);
        dataType.getMethod("setSlayerSpawnCost", long.class).invoke(data, -100L);
        dataType.getMethod("setSlayerCompletedCount", long.class).invoke(data, 3L);
        var items = dataType.getMethod("getItems");
        var originalItems = (Map<?, ?>) items.invoke(data);
        Object originalItem = originalItems.values().iterator().next();
        originalItem.getClass().getMethod("setHidden", boolean.class).invoke(originalItem, true);
        var preview = Class.forName("com.peter.slate.core.backend.FastSlayerDrops").getDeclaredMethod("previewData", Object.class, Map.class);
        preview.setAccessible(true);
        Object displayed = preview.invoke(null, data, Map.of("DERELICT_ASHE", 7, "BLAZE_ASHES", 2));
        var displayItems = (Map<?, ?>) items.invoke(displayed);
        if (displayItems == originalItems || displayItems.size() != 2 || originalItems.size() != 1)
            throw new AssertionError("Early display mutated saved tracker items");
        Object displayItem = displayItems.get(originalItems.keySet().iterator().next());
        var amount = originalItem.getClass().getMethod("getTotalAmount");
        if (displayItem == originalItem || (long) amount.invoke(displayItem) != 17 || (long) amount.invoke(originalItem) != 10
            || !(boolean) displayItem.getClass().getMethod("getHidden").invoke(displayItem)
            || (long) dataType.getMethod("getSlayerSpawnCost").invoke(displayed) != -100
            || (long) dataType.getMethod("getSlayerCompletedCount").invoke(displayed) != 3)
            throw new AssertionError("Early display lost real quantities, hidden flags, quest costs or boss count");
        displayItem.getClass().getMethod("setTotalAmount", long.class).invoke(displayItem, 999L);
        if ((long) amount.invoke(originalItem) != 10) throw new AssertionError("Preview shares mutable loot with saved data");
        System.out.println("Original slayer display receives isolated early quantities; persisted loot, hidden flags, boss count and costs are preserved.");
    }
    private static void checkChatPrefixes(JarFile jar) throws IOException {
        var type = new org.objectweb.asm.tree.ClassNode();
        try (var input = jar.getInputStream(jar.getJarEntry("com/peter/slate/backend/skyhanni/utils/ChatUtils.class"))) {
            new ClassReader(input).accept(type, 0);
        }
        var prefix = type.methods.stream().filter(m -> m.name.equals("getFormattedChatPrefix")).findFirst().orElseThrow();
        if (prefix.instructions.size() != 3 || !(prefix.instructions.get(1) instanceof org.objectweb.asm.tree.MethodInsnNode call)
            || !call.owner.equals("com/peter/slate/core/backend/BackendHooks") || !call.name.equals("chatPrefix"))
            throw new AssertionError("Bundled chat does not use Slate's prefix component");
        for (JarEntry entry : Collections.list(jar.entries())) {
            if (!entry.getName().endsWith(".class") && !(entry.getName().startsWith("assets/") && entry.getName().contains("/lang/"))) continue;
            try (var input = jar.getInputStream(entry)) {
                if (new String(input.readAllBytes(), java.nio.charset.StandardCharsets.ISO_8859_1).contains("[SkyHanni"))
                    throw new AssertionError("Old feature-message prefix remains in " + entry.getName());
            }
        }
        System.out.println("All bundled feature/debug/error chat prefixes use Slate; original source credits remain packaged.");
    }
    private static void checkBackendMenus(JarFile jar) throws IOException {
        String root = "com/peter/slate/backend/skyhanni/config/";
        var registration = new org.objectweb.asm.tree.ClassNode();
        try (var input = jar.getInputStream(jar.getJarEntry(root + "commands/CommandRegistrationEvent.class"))) {
            new ClassReader(input).accept(registration, 0);
        }
        var command = registration.methods.stream().filter(method -> method.name.equals("registerBrigadier")).findFirst().orElseThrow();
        var first = command.instructions.getFirst();
        if (!(first instanceof org.objectweb.asm.tree.VarInsnNode argument) || argument.var != 1
            || !(first.getNext() instanceof org.objectweb.asm.tree.MethodInsnNode guard)
            || !guard.owner.equals("com/peter/slate/core/backend/BackendHooks") || !guard.name.equals("allowBackendCommand"))
            throw new AssertionError("Backend menu commands are not filtered before registering aliases");
        var config = new org.objectweb.asm.tree.ClassNode();
        try (var input = jar.getInputStream(jar.getJarEntry(root + "ConfigGuiManager.class"))) {
            new ClassReader(input).accept(config, 0);
        }
        var menu = config.methods.stream().filter(method -> method.name.equals("openConfigGui")).findFirst().orElseThrow();
        if (menu.instructions.size() != 2
            || !(menu.instructions.getFirst() instanceof org.objectweb.asm.tree.MethodInsnNode redirect)
            || !redirect.owner.equals("com/peter/slate/core/backend/BackendHooks") || !redirect.name.equals("openSlateSettings")
            || menu.instructions.getLast().getOpcode() != Opcodes.RETURN)
            throw new AssertionError("Full upstream config menu can still open");
        System.out.println("Backend menu commands filtered and incidental config links redirected to Slate.");
    }
    private static void checkShaderImports(Path release, Path backend, ClassLoader loader) throws Exception {
        Class<?> identifier = Class.forName("net.minecraft.resources.Identifier", false, loader);
        var id = identifier.getMethod("fromNamespaceAndPath", String.class, String.class);
        var namespace = identifier.getMethod("getNamespace");
        var path = identifier.getMethod("getPath");
        Class<?> supplier = Class.forName("net.minecraft.server.packs.resources.IoSupplier", false, loader);
        Class<?> pack = Class.forName("net.minecraft.server.packs.PackResources", false, loader);
        Class<?> resource = Class.forName("net.minecraft.server.packs.resources.Resource", false, loader);
        var resourceConstructor = resource.getConstructor(pack, supplier);
        Map<Object, Object> cache = new HashMap<>();
        Set<String> missing = new LinkedHashSet<>();
        Map<Object, Object> resources = new AbstractMap<>() {
            @Override public Set<Entry<Object, Object>> entrySet() { return cache.entrySet(); }
            @Override public Object get(Object key) {
                if (cache.containsKey(key)) return cache.get(key);
                try {
                    String name = "assets/" + namespace.invoke(key) + "/" + path.invoke(key);
                    URL url = loader.getResource(name);
                    if (url == null) { missing.add(name); return null; }
                    Object stream = java.lang.reflect.Proxy.newProxyInstance(loader, new Class<?>[]{supplier}, (proxy, method, args) -> switch (method.getName()) {
                        case "get" -> {
                            var connection = url.openConnection();
                            connection.setUseCaches(false);
                            yield connection.getInputStream();
                        }
                        case "toString" -> url.toString();
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == args[0];
                        default -> throw new UnsupportedOperationException(method.getName());
                    });
                    Object value = resourceConstructor.newInstance(null, stream);
                    cache.put(key, value); return value;
                } catch (ReflectiveOperationException error) { throw new IllegalStateException(error); }
            }
        };
        // The game's actual import resolver is pure resource IO; no shader compilation or graphics context is started.
        java.lang.reflect.Constructor<?> constructor = null;
        java.lang.reflect.Method process = null;
        try {
            Class<?> imports = Class.forName("net.minecraft.client.renderer.ShaderManager$1", false, loader);
            constructor = imports.getDeclaredConstructor(identifier, Map.class); constructor.setAccessible(true);
            process = Class.forName("com.mojang.blaze3d.preprocessor.GlslPreprocessor", false, loader).getMethod("process", String.class);
        } catch (ClassNotFoundException renderPearl) {
            // 26.3 uses native shaderc. Validate its include graph without initializing native graphics.
        }
        int checked = 0;
        for (Path file : List.of(release, backend)) try (JarFile jar = new JarFile(file.toFile())) {
            for (JarEntry entry : Collections.list(jar.entries())) {
                String name = entry.getName();
                if (!name.startsWith("assets/") || !name.contains("/shaders/") || !name.matches(".*\\.(vsh|fsh|glsl|gsh|csh)$")) continue;
                String[] parts = name.split("/", 3);
                String parent = parts[2].substring(0, parts[2].lastIndexOf('/') + 1);
                String source;
                try (var input = jar.getInputStream(entry)) { source = new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8); }
                if (constructor != null) {
                    Object processor = constructor.newInstance(id.invoke(null, parts[1], parent), resources);
                    try { process.invoke(processor, source); }
                    catch (java.lang.reflect.InvocationTargetException error) {
                        throw new AssertionError("Minecraft cannot preprocess " + name + "; missing imports: " + missing, error.getCause());
                    }
                } else {
                    checkIncludeGraph(source, loader, new HashSet<>());
                }
                if (source.contains("skyhanni:")) throw new AssertionError("Unrelocated shader reference in " + name);
                checked++;
            }
        }
        if (checked < 17 || !missing.isEmpty()) throw new AssertionError("Incomplete shader resource checks: " + missing);
        System.out.println((constructor != null ? "Minecraft's shader preprocessor" : "RenderPearl include graph") + " resolved imports for all " + checked + " packaged shaders without a graphics context.");
    }
    private static void checkIncludeGraph(String source, ClassLoader loader, Set<String> seen) throws IOException {
        var matcher = java.util.regex.Pattern.compile("(?m)^\\s*#(?:include|moj_import)\\s*[<\"]([^>\"]+)[>\"]").matcher(source);
        while (matcher.find()) {
            String include = matcher.group(1);
            String[] id = include.contains(":") ? include.split(":", 2) : new String[]{"minecraft", include};
            String resource = "assets/" + id[0] + "/shaders/include/" + id[1];
            if (!seen.add(resource)) continue;
            try (var stream = loader.getResourceAsStream(resource)) {
                if (stream == null) throw new AssertionError("Missing shader include: " + resource);
                checkIncludeGraph(new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8), loader, seen);
            }
        }
    }
    private static void checkConfigTraversal(Path backend, BackendTestLoader loader) throws Exception {
        String root = "com.peter.slate.backend.skyhanni.";
        int[] toggles = {0};
        try (JarFile jar = new JarFile(backend.toFile())) {
            for (JarEntry entry : Collections.list(jar.entries())) {
                if (!entry.getName().endsWith(".class")) continue;
                try (var input = jar.getInputStream(entry)) {
                    ClassReader reader = new ClassReader(input);
                    reader.accept(new ClassVisitor(Opcodes.ASM9) {
                        @Override public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                            return new FieldVisitor(Opcodes.ASM9) {
                                @Override public AnnotationVisitor visitAnnotation(String annotation, boolean visible) {
                                    if (annotation.equals("Lcom/peter/slate/backend/skyhanni/config/FeatureToggle;")) {
                                        toggles[0]++;
                                        if (!reader.getClassName().startsWith("com/peter/slate/backend/skyhanni/config/features/"))
                                            throw new AssertionError("Feature toggle outside supported config sections: " + reader.getClassName());
                                    }
                                    return null;
                                }
                            };
                        }
                    }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                }
            }
        }
        if (toggles[0] == 0) throw new AssertionError("No original configuration toggles inspected");
        Class<?> bridge = Class.forName("com.peter.slate.core.backend.BackendHooks");
        var fields = bridge.getDeclaredMethod("fields", Class.class); fields.setAccessible(true);
        try (var stream = BackendArchiveChecks.class.getResourceAsStream("/skyhanni-features.json")) {
            if (stream == null) throw new AssertionError("Missing configuration catalog");
            var catalog = JsonParser.parseReader(new InputStreamReader(stream, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            for (var entry : catalog.getAsJsonArray("features")) {
                var feature = entry.getAsJsonObject();
                Class<?> owner = Class.forName(root + "config.SkyHanniConfig", false, loader);
                String path = feature.get("config").getAsString() + "." + feature.get("enabledField").getAsString();
                for (String name : path.split("\\.")) {
                    @SuppressWarnings("unchecked") var members = (List<java.lang.reflect.Field>) fields.invoke(null, owner);
                    var member = members.stream().filter(candidate -> candidate.getName().equals(name)).findFirst();
                    if (member.isEmpty()) throw new AssertionError("Config traversal cannot resolve selected control: " + path);
                    owner = member.get().getType();
                }
            }
        }
        Class<?> hud = Class.forName("com.peter.slate.core.backend.BackendHud");
        for (Object display : (List<?>) hud.getMethod("utilities").invoke(null)) {
            String path = (String) display.getClass().getMethod("positionPath").invoke(display);
            Class<?> owner = Class.forName(root + "config.SkyHanniConfig", false, loader);
            for (String name : path.split("\\.")) {
                @SuppressWarnings("unchecked") var members = (List<java.lang.reflect.Field>) fields.invoke(null, owner);
                owner = members.stream().filter(candidate -> candidate.getName().equals(name)).findFirst()
                    .orElseThrow(() -> new AssertionError("Missing HUD position path: " + path)).getType();
            }
            if (!owner.getName().equals(root + "config.core.config.Position")) throw new AssertionError("HUD field is not an original Position: " + path);
        }
        var walk = bridge.getDeclaredMethod("disableUnrequested", Object.class, String.class, Set.class);
        walk.setAccessible(true);
        Class<?> position = Class.forName(root + "config.core.config.Position", true, loader);
        Object point = position.getConstructor(int.class, int.class, float.class, boolean.class, boolean.class).newInstance(11, 17, 1f, false, false);
        Class<?> layoutType = Class.forName("com.peter.slate.core.backend.BackendSettings$Layout");
        var applyPosition = bridge.getDeclaredMethod("applyUtilityLayout", Object.class, layoutType); applyPosition.setAccessible(true);
        Object deployable = position.getConstructor(int.class, int.class, float.class, boolean.class, boolean.class).newInstance(-160, -70, 1f, true, true);
        Object flare = position.getConstructor(int.class, int.class, float.class, boolean.class, boolean.class).newInstance(150, 200, 1f, false, true);
        Object layout = layoutType.getConstructor().newInstance();
        layoutType.getField("x").setInt(layout, 82); layoutType.getField("y").setInt(layout, 64); layoutType.getField("scale").setFloat(layout, 1.5f);
        applyPosition.invoke(null, deployable, layout);
        if (!position.getMethod("getX").invoke(deployable).equals(82) || !position.getMethod("getY").invoke(deployable).equals(64)
            || !position.getMethod("getScale").invoke(deployable).equals(1.5f)
            || !position.getMethod("getCenterX").invoke(deployable).equals(false) || !position.getMethod("getCenterY").invoke(deployable).equals(false))
            throw new AssertionError("Saved HUD layout was not applied to the actual original Position");
        if (!position.getMethod("getX").invoke(flare).equals(150)) throw new AssertionError("Editing deployable also moved flare");
        layoutType.getField("x").setInt(layout, 230); applyPosition.invoke(null, flare, layout);
        if (!position.getMethod("getX").invoke(flare).equals(230) || !position.getMethod("getX").invoke(deployable).equals(82))
            throw new AssertionError("Original utility positions are not independent");
        System.out.println("All utility HUD paths resolved; real upstream positions accept independent saved coordinates and scales.");
        Object positions = Class.forName(root + "config.core.config.PositionList", true, loader).getConstructor().newInstance();
        @SuppressWarnings("unchecked") List<Object> list = (List<Object>) positions;
        list.add(point);
        // This actual SkyHanni collection reproduced the java.util.ArrayList access crash.
        walk.invoke(null, positions, "positions", Collections.newSetFromMap(new IdentityHashMap<>()));
        String baseName = "com/peter/slate/backend/skyhanni/config/features/checks/TraversalBase";
        ClassWriter parent = configFixture(baseName, "java/lang/Object");
        toggleField(parent, "inherited", "Z", false); parent.visitEnd(); loader.fixture(parent.toByteArray());
        String sectionName = "com/peter/slate/backend/skyhanni/config/features/checks/TraversalSection";
        ClassWriter section = configFixture(sectionName, baseName);
        for (String name : List.of("inventory", "attributeShards", "unlisted", "self", "positions", "data", "array", "enumValue"))
            section.visitField(Opcodes.ACC_PUBLIC, name, "Ljava/lang/Object;", null, null).visitEnd();
        toggleField(section, "enabled", "Z", false);
        toggleField(section, "disabled", "Z", true);
        String propertyName = "com/peter/slate/backend/skyhanni/deps/moulconfig/observer/Property";
        toggleField(section, "wrapped", "L" + propertyName + ";", false);
        section.visitEnd(); Class<?> type = loader.fixture(section.toByteArray());
        Class<?> contract = Class.forName(propertyName.replace('/', '.'), true, loader);
        Object config = type.getConstructor().newInstance(), inventory = type.getConstructor().newInstance();
        Object selected = type.getConstructor().newInstance(), other = type.getConstructor().newInstance();
        for (Object owner : List.of(config, inventory, selected, other)) {
            configField(type, "enabled").setBoolean(owner, true);
            configField(type.getSuperclass(), "inherited").setBoolean(owner, true);
            configField(type, "wrapped").set(owner, contract.getMethod("of", Object.class).invoke(null, true));
        }
        type.getField("inventory").set(config, inventory);
        type.getField("attributeShards").set(inventory, selected);
        type.getField("unlisted").set(config, other);
        type.getField("self").set(config, config);
        type.getField("self").set(other, config);
        type.getField("positions").set(config, positions);
        Map<String, Object> savedData = new HashMap<>(); savedData.put("point", point);
        type.getField("data").set(config, savedData);
        type.getField("array").set(config, new Object[]{point});
        type.getField("enumValue").set(config, java.util.concurrent.TimeUnit.SECONDS);
        walk.invoke(null, config, "", Collections.newSetFromMap(new IdentityHashMap<>()));
        if (configField(type, "enabled").getBoolean(other) || configField(type.getSuperclass(), "inherited").getBoolean(other))
            throw new AssertionError("Unrequested own/inherited toggles remain enabled");
        if (!configField(type, "disabled").getBoolean(other)) throw new AssertionError("Inverted toggle was not disabled");
        if (!configField(type, "enabled").getBoolean(selected) || !configField(type.getSuperclass(), "inherited").getBoolean(selected))
            throw new AssertionError("Selected attribute-shard settings were changed");
        if (!Boolean.FALSE.equals(contract.getMethod("get").invoke(configField(type, "wrapped").get(other)))
            || !Boolean.TRUE.equals(contract.getMethod("get").invoke(configField(type, "wrapped").get(selected))))
            throw new AssertionError("Nested property controls were not handled correctly");
        if (list.size() != 1 || list.getFirst() != point || savedData.get("point") != point)
            throw new AssertionError("Saved position/collection data was changed");
        System.out.println("Config traversal verified " + toggles[0] + " original toggle declarations; actual PositionList, nested/inherited/inverted controls, saved collections and cycles passed.");
    }
    private static ClassWriter configFixture(String name, String parent) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V25, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name, null, parent, null);
        MethodVisitor constructor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        constructor.visitCode(); constructor.visitVarInsn(Opcodes.ALOAD, 0);
        constructor.visitMethodInsn(Opcodes.INVOKESPECIAL, parent, "<init>", "()V", false);
        constructor.visitInsn(Opcodes.RETURN); constructor.visitMaxs(1, 1); constructor.visitEnd();
        return writer;
    }
    private static void toggleField(ClassWriter writer, String name, String descriptor, boolean inverted) {
        FieldVisitor field = writer.visitField(Opcodes.ACC_PRIVATE, name, descriptor, null, null);
        AnnotationVisitor annotation = field.visitAnnotation("Lcom/peter/slate/backend/skyhanni/config/FeatureToggle;", true);
        if (inverted) annotation.visit("trueIsEnabled", false);
        annotation.visitEnd(); field.visitEnd();
    }
    private static java.lang.reflect.Field configField(Class<?> type, String name) throws Exception {
        var field = type.getDeclaredField(name); field.setAccessible(true); return field;
    }
    private static final class BackendTestLoader extends URLClassLoader {
        BackendTestLoader(URL[] urls) { super(urls, BackendArchiveChecks.class.getClassLoader()); }
        Class<?> fixture(byte[] bytes) { return defineClass(null, bytes, 0, bytes.length); }
    }
    private static void checkPropertyControls(BackendTestLoader loader) throws Exception {
        String propertyName = "com/peter/slate/backend/skyhanni/deps/moulconfig/observer/Property";
        Class<?> contract = Class.forName(propertyName.replace('/', '.'), true, loader);
        Object value = contract.getMethod("of", Object.class).invoke(null, false);
        if (java.lang.reflect.Modifier.isPublic(value.getClass().getModifiers()))
            throw new AssertionError("Regression must exercise the bundled non-public property implementation");
        String name = "slate/build/fixture/PropertyControls", descriptor = "L" + propertyName + ";";
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V25, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name, null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC, "enabled", descriptor, null, null).visitEnd();
        MethodVisitor ctor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "(" + descriptor + ")V", null, null);
        ctor.visitCode(); ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        ctor.visitVarInsn(Opcodes.ALOAD, 0); ctor.visitVarInsn(Opcodes.ALOAD, 1);
        ctor.visitFieldInsn(Opcodes.PUTFIELD, name, "enabled", descriptor);
        ctor.visitInsn(Opcodes.RETURN); ctor.visitMaxs(2, 2); ctor.visitEnd(); writer.visitEnd();
        Class<?> fixture = loader.fixture(writer.toByteArray());
        Object config = fixture.getConstructor(contract).newInstance(value);
        var field = fixture.getField("enabled");
        Class<?> bridge = Class.forName("com.peter.slate.core.backend.BackendHooks");
        var setter = bridge.getDeclaredMethod("setBoolean", Object.class, java.lang.reflect.Field.class, boolean.class);
        setter.setAccessible(true);
        setter.invoke(null, config, field, true);
        if (!Boolean.TRUE.equals(contract.getMethod("get").invoke(value))) throw new AssertionError("Property write failed");
        var getter = bridge.getDeclaredMethod("booleanGetter", Object.class, java.lang.reflect.Field.class);
        getter.setAccessible(true);
        BooleanSupplier control = (BooleanSupplier) getter.invoke(null, config, field);
        if (!control.getAsBoolean()) throw new AssertionError("Property getter failed");
        setter.invoke(null, config, field, false);
        if (control.getAsBoolean()) throw new AssertionError("Property getter cached a stale value");
        System.out.println("Slate controls read/write the bundled non-public MoulConfig property through its public contract.");
    }
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void checkServices(Path upstream, Path backend, ClassLoader loader) throws Exception {
        int checked = 0;
        String prefix = "META-INF/services/";
        try (JarFile original = new JarFile(upstream.toFile()); JarFile relocated = new JarFile(backend.toFile())) {
            for (JarEntry entry : Collections.list(original.entries())) {
                if (entry.isDirectory() || !entry.getName().startsWith(prefix)) continue;
                String service = relocate(entry.getName().substring(prefix.length()));
                String descriptor = prefix + service;
                JarEntry registration = relocated.getJarEntry(descriptor);
                if (registration == null) throw new AssertionError("Missing relocated service registration: " + descriptor);
                if (loader.getResource(descriptor) == null) throw new AssertionError("Service registration is not visible to its class loader: " + service);
                List<String> expected;
                try (var stream = original.getInputStream(entry)) {
                    expected = new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).lines()
                        .map(line -> line.split("#", 2)[0].trim()).filter(line -> !line.isEmpty())
                        .map(BackendArchiveChecks::relocate).toList();
                }
                Class<?> contract = Class.forName(service, false, loader);
                Set<String> providers = new HashSet<>();
                // Provider.type() discovers implementations without constructing them or initializing Minecraft.
                ServiceLoader.load((Class) contract, loader).stream().forEach(provider ->
                    providers.add(((ServiceLoader.Provider<?>) provider).type().getName()));
                if (expected.isEmpty() || !providers.containsAll(expected))
                    throw new AssertionError("Service provider discovery failed for " + service + ": " + providers);
                checked++;
            }
        }
        if (checked < 2) throw new AssertionError("Expected Minecraft platform and waypoint-format service checks");
        System.out.println("Java ServiceLoader discovered all providers for " + checked + " relocated services without provider initialization.");
    }
    private static String relocate(String name) {
        return name.replace("at.hannibal2.skyhanni.", "com.peter.slate.backend.skyhanni.");
    }
    private static String normalize(String value) { return String.valueOf(value).replace("com/peter/slate/backend/skyhanni", "at/hannibal2/skyhanni").replace("com.peter.slate.backend.skyhanni", "at.hannibal2.skyhanni"); }
    private static Throwable link(ClassLoader loader, String name) {
        try {
            Class<?> type = Class.forName(name, false, loader);
            type.getDeclaredMethods(); type.getDeclaredFields(); type.getDeclaredConstructors(); return null;
        } catch (LinkageError | ReflectiveOperationException error) { return error; }
    }
    private static void addJar(Path path, Path directory, List<URL> urls) throws Exception {
        urls.add(path.toUri().toURL());
        try (JarFile jar = new JarFile(path.toFile())) {
            JsonObject metadata = json(jar, "fabric.mod.json");
            for (String field : List.of("icon", "accessWidener"))
                if (metadata.has(field) && jar.getEntry(metadata.get(field).getAsString()) == null)
                    throw new AssertionError("Missing " + field + " in " + path.getFileName());
            if (metadata.has("mixins")) for (var config : metadata.getAsJsonArray("mixins")) {
                String file = config.isJsonPrimitive() ? config.getAsString() : config.getAsJsonObject().get("config").getAsString();
                if (jar.getEntry(file) == null) throw new AssertionError("Missing mixin resource " + file);
            }
            if (!metadata.has("jars")) return;
            for (var element : metadata.getAsJsonArray("jars")) {
                String name = element.getAsJsonObject().get("file").getAsString();
                var entry = jar.getJarEntry(name);
                if (entry == null) throw new AssertionError("Missing nested dependency " + name);
                Path nested = directory.resolve(Path.of(name).getFileName().toString());
                try (var stream = jar.getInputStream(entry)) { Files.copy(stream, nested, StandardCopyOption.REPLACE_EXISTING); }
                addJar(nested, directory, urls);
            }
        }
    }
    private static JsonObject json(JarFile jar, String entry) throws IOException {
        var item = jar.getJarEntry(entry);
        if (item == null) throw new IOException("Missing " + entry + " in " + jar.getName());
        try (var reader = new InputStreamReader(jar.getInputStream(item), java.nio.charset.StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }
}
