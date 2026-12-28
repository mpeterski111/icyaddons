package slate.build;

import com.google.gson.*;
import org.objectweb.asm.*;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.tree.analysis.*;
import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.*;
import java.util.jar.*;

/** Packages the original pinned SkyHanni binary; does not translate feature logic. */
public final class BackendBuilder {
    static final String OLD = "at/hannibal2/skyhanni";
    static final String NEW = "com/peter/slate/backend/skyhanni";
    static final String HOOKS = "com/peter/slate/core/backend/BackendHooks";
    static final Map<String, String> HASHES = Map.of(
        "26.2", "ee067ac622cd8845c6e4d35303ff080e1be0d5259755e70bd9ae7a58c9273154",
        "26.3", "a0d63ab0c8b5bab910f8768e2e7584373f3abe73fc1bffedd0392323adac2691");
    static final Remapper NAMES = new Remapper(Opcodes.ASM9) {
        @Override public String map(String name) { return name.startsWith(OLD) ? NEW + name.substring(OLD.length()) : name; }
        @Override public Object mapValue(Object value) {
            if (value instanceof String text) {
                String mapped = text.replace(OLD, NEW).replace(OLD.replace('/', '.'), NEW.replace('/', '.'))
                    .replace("assets/skyhanni/", "assets/slate_backend/")
                    .replace("skyhanni:", "slate_backend:")
                    .replace("[SkyHanni", "[slate")
                    .replace("mixins.skyhanni.json", "mixins.slate_backend.json")
                    .replace("skyhanni.classtweaker", "slate_backend.classtweaker");
                return mapped.equals("skyhanni") ? "slate_backend" : mapped;
            }
            return super.mapValue(value);
        }
    };
    private record ModuleField(String owner, String name, String descriptor, String moduleClass) { }
    private record Call(String owner, String name, String descriptor) { }
    private static final Set<String> PATCHED = Set.of(OLD + "/skyhannimodule/LoadedModules", OLD + "/api/event/EventListeners$Listener",
        OLD + "/utils/tracker/SkyHanniTracker", OLD + "/config/ConfigManager",
        OLD + "/config/commands/CommandRegistrationEvent", OLD + "/config/ConfigGuiManager", OLD + "/data/slayer/SlayerApi", OLD + "/utils/ChatUtils",
        OLD + "/utils/tracker/SkyHanniItemTracker");

    public static void main(String[] args) throws Exception {
        Path project = Path.of(args[0]), output = Path.of(args[2]);
        String minecraft = args[1];
        if (!HASHES.containsKey(minecraft)) throw new IllegalArgumentException("Unsupported Minecraft target");
        Path cache = project.resolve(".gradle/slate-backend-cache"); Files.createDirectories(cache);
        String name = "SkyHanni-9.10.0-mc" + minecraft + ".jar";
        Path original = cache.resolve(name);
        if (!Files.isRegularFile(original)) download("https://github.com/SkyHanniStudios/SkyHanni/releases/download/9.10.0/" + name, original);
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(original)));
        if (!hash.equals(HASHES.get(minecraft))) throw new IOException("Upstream SkyHanni checksum mismatch");
        JsonObject catalog = JsonParser.parseString(Files.readString(project.resolve("src/main/resources/skyhanni-features.json"))).getAsJsonObject();
        Path source = project.resolve("third_party/skyhanni/upstream-source-9.10.0.zip");
        String sourceHash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(source)));
        if (!sourceHash.equals("c14914afdadc70f5c5f21763aa8b7a955a37cf19824fcfcdae2ca35e8ac8c935")) throw new IOException("Corresponding source archive checksum mismatch");
        try (var archive = new java.util.zip.ZipFile(source.toFile())) {
            for (var item : catalog.getAsJsonArray("features")) {
                var feature = item.getAsJsonObject();
                if (!feature.has("source")) continue;
                try (var input = archive.getInputStream(archive.getEntry(feature.get("source").getAsString()))) {
                    String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(input.readAllBytes()));
                    if (!digest.equals(feature.get("sha256").getAsString())) throw new IOException("Tracker source checksum mismatch: " + feature.get("id"));
                }
            }
        }
        Set<String> selected = new HashSet<>();
        for (var feature : catalog.getAsJsonArray("features")) for (var module : feature.getAsJsonObject().getAsJsonArray("modules")) selected.add(module.getAsString().replace('.', '/'));
        Map<String, byte[]> entries = new LinkedHashMap<>();
        try (JarFile jar = new JarFile(original.toFile())) {
            for (JarEntry entry : Collections.list(jar.entries())) if (!entry.isDirectory()) try (var input = jar.getInputStream(entry)) { entries.put(entry.getName(), input.readAllBytes()); }
        }
        validateConfig(catalog, entries);
        ClassNode registry = node(entries.get(OLD + "/skyhannimodule/LoadedModules.class"));
        List<ModuleField> all = registry.methods.stream().filter(method -> method.name.equals("<clinit>")).flatMap(method -> Arrays.stream(method.instructions.toArray()))
            .filter(instruction -> instruction instanceof FieldInsnNode field && field.getOpcode() == Opcodes.GETSTATIC && field.owner.startsWith(OLD)
                && !field.owner.equals(OLD + "/skyhannimodule/LoadedModules"))
            .map(instruction -> (FieldInsnNode) instruction)
            .filter(field -> field.desc.startsWith("L"))
            .map(field -> new ModuleField(field.owner, field.name, field.desc, Type.getType(field.desc).getInternalName())).distinct().toList();
        Map<String, Set<String>> support = supportDependencies(catalog, all, entries, selected);
        List<ModuleField> kept = all.stream().filter(field -> keep(field.moduleClass, selected) || support.containsKey(field.moduleClass)).toList();
        Set<String> present = new HashSet<>(); all.forEach(field -> present.add(field.moduleClass));
        for (String feature : selected) if (!present.contains(feature)) throw new IOException("Selected feature missing from original registry: " + feature);
        if (kept.size() >= all.size()) throw new IOException("Backend module pruning did not remove any modules");
        Files.createDirectories(output.getParent());
        int verified = 0;
        try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(output))) {
            Set<String> written = new HashSet<>();
            for (var entry : entries.entrySet()) {
                String path = entry.getKey();
                if (path.equals("updater.jar") || path.matches("META-INF/.*\\.(SF|RSA|DSA)")) continue;
                byte[] bytes = entry.getValue();
                String renamed = path.replace(OLD, NEW).replace("assets/skyhanni/", "assets/slate_backend/")
                    .replace("mixins.skyhanni.json", "mixins.slate_backend.json").replace("skyhanni.classtweaker", "slate_backend.classtweaker");
                if (path.startsWith("META-INF/services/")) {
                    // ServiceLoader looks up the interface's binary name in the filename, not its contents.
                    renamed = "META-INF/services/" + NAMES.mapValue(path.substring("META-INF/services/".length()));
                }
                if (path.endsWith(".class")) {
                    ClassNode originalNode = node(bytes);
                    if (PATCHED.contains(originalNode.name)) {
                        if (originalNode.name.endsWith("/LoadedModules")) rewriteRegistry(originalNode, kept);
                        else if (originalNode.name.endsWith("EventListeners$Listener")) gateListener(originalNode);
                        else if (originalNode.name.endsWith("/SkyHanniTracker")) { positionTracker(originalNode); earlyPickupDisplay(originalNode); }
                        else if (originalNode.name.endsWith("/SkyHanniItemTracker")) confirmPickupDisplay(originalNode);
                        else if (originalNode.name.endsWith("/ConfigManager")) configHook(originalNode);
                        else if (originalNode.name.endsWith("/CommandRegistrationEvent")) filterConfigCommand(originalNode);
                        else if (originalNode.name.endsWith("/ConfigGuiManager")) redirectConfigMenu(originalNode);
                        else if (originalNode.name.endsWith("/SlayerApi")) excludeStronghold(originalNode);
                        else if (originalNode.name.endsWith("/ChatUtils")) slateChatPrefix(originalNode);
                    }
                    ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                    originalNode.accept(new ClassRemapper(writer, NAMES)); bytes = writer.toByteArray();
                    if (PATCHED.contains(originalNode.name)) {
                        ClassNode patched = node(bytes);
                        for (MethodNode method : patched.methods) if ((method.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) == 0)
                            new Analyzer<>(new BasicVerifier()).analyze(patched.name, method);
                    }
                    if (selected.contains(originalNode.name) || originalNode.name.equals(OLD + "/data/slayer/SlayerApi")) {
                        ClassWriter expectedWriter = new ClassWriter(ClassWriter.COMPUTE_MAXS);
                        ClassNode expected = node(entry.getValue());
                        if (expected.name.equals(OLD + "/data/slayer/SlayerApi")) excludeStronghold(expected);
                        expected.accept(new ClassRemapper(expectedWriter, NAMES));
                        if (!Arrays.equals(bytes, expectedWriter.toByteArray())) throw new IOException("Feature logic was modified: " + path);
                        if (selected.contains(originalNode.name)) verified++;
                    }
                } else if (path.equals("fabric.mod.json")) {
                    JsonObject metadata = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
                    metadata.addProperty("id", "slate_backend"); metadata.addProperty("name", "SkyHanni backend for Slate");
                    metadata.addProperty("description", "Original SkyHanni 9.10.0 features, selectively registered by Slate. Copyright SkyHanni contributors; LGPL-2.1.");
                    metadata.addProperty("license", "LGPL-2.1-only"); metadata.addProperty("icon", "assets/slate_backend/logo.png");
                    metadata.addProperty("accessWidener", "slate_backend.classtweaker");
                    JsonObject entrypoints = new JsonObject(); JsonArray main = new JsonArray(); JsonObject loader = new JsonObject();
                    loader.addProperty("adapter", "kotlin"); loader.addProperty("value", NEW.replace('/', '.') + ".SkyHanniModLoader"); main.add(loader); entrypoints.add("main", main);
                    metadata.add("entrypoints", entrypoints);
                    JsonArray mixins = new JsonArray(); mixins.add("mixins.slate_backend.json"); metadata.add("mixins", mixins);
                    JsonObject custom = metadata.has("custom") ? metadata.getAsJsonObject("custom") : new JsonObject();
                    if (custom.has("modmenu")) {
                        custom.getAsJsonObject("modmenu").addProperty("parent", "slate");
                        custom.getAsJsonObject("modmenu").addProperty("update_checker", false);
                    }
                    custom.addProperty("slate:source", "https://github.com/SkyHanniStudios/SkyHanni/tree/d7b54f35f2b73673e173a33a7d4aa4d4162bed30");
                    metadata.add("custom", custom); bytes = new Gson().toJson(metadata).getBytes(StandardCharsets.UTF_8);
                } else if (path.endsWith(".json") || path.endsWith(".xml") || path.endsWith(".properties")
                    || path.endsWith(".vsh") || path.endsWith(".fsh") || path.endsWith(".glsl")
                    || path.endsWith(".gsh") || path.endsWith(".csh")
                    || path.endsWith(".classtweaker") || path.startsWith("META-INF/services/")) {
                    String text = new String(bytes, StandardCharsets.UTF_8).replace(OLD, NEW).replace(OLD.replace('/', '.'), NEW.replace('/', '.'));
                    if (path.startsWith("assets/")) text = text.replace("skyhanni:", "slate_backend:");
                    if (path.startsWith("assets/") && path.contains("/lang/")) text = text.replace("[SkyHanni", "[slate");
                    bytes = text.getBytes(StandardCharsets.UTF_8);
                }
                if (!written.add(renamed)) throw new IOException("Duplicate output entry " + renamed);
                write(jar, renamed, bytes);
            }
            JsonObject audit = new JsonObject(); audit.addProperty("upstreamVersion", "9.10.0"); audit.addProperty("upstreamSha256", hash);
            audit.addProperty("originalRegisteredModules", all.size()); audit.addProperty("selectedRegisteredModules", kept.size());
            audit.addProperty("verifiedUnmodifiedFeatureClasses", verified);
            JsonArray included = new JsonArray(), excluded = new JsonArray();
            kept.forEach(field -> included.add(field.moduleClass.replace('/', '.')));
            all.stream().filter(field -> !kept.contains(field)).forEach(field -> excluded.add(field.moduleClass.replace('/', '.')));
            audit.add("includedModules", included); audit.add("excludedModules", excluded);
            JsonObject consumers = new JsonObject();
            support.forEach((module, ids) -> {
                JsonArray list = new JsonArray(); ids.forEach(list::add); consumers.add(module.replace('/', '.'), list);
            });
            audit.add("supportConsumers", consumers);
            byte[] report = new GsonBuilder().setPrettyPrinting().create().toJson(audit).getBytes(StandardCharsets.UTF_8);
            write(jar, "slate-backend-audit.json", report);
            Files.write(output.resolveSibling("backend-audit-" + minecraft + ".json"), report);
            write(jar, "META-INF/SLATE-SKYHANNI-NOTICE.txt", Files.readAllBytes(project.resolve("src/main/resources/third-party/SkyHanni-Inventory.txt")));
        }
        System.out.println("SkyHanni " + minecraft + ": " + kept.size() + "/" + all.size() + " registered modules; " + verified + " original feature classes verified unchanged apart from relocation.");
    }
    private static boolean keep(String module, Set<String> selected) {
        if (module.startsWith(OLD + "/features/misc/update/") || module.endsWith("Debug") || module.endsWith("ComputerEnvDebug")) return false;
        if (selected.contains(module)) return true;
        if (!module.startsWith(OLD + "/features/")) return !module.startsWith(OLD + "/test/")
            || module.equals(OLD + "/test/command/ErrorManager") || module.equals(OLD + "/test/SkyBlockIslandTest");
        String simple = module.substring(module.lastIndexOf('/') + 1);
        return simple.endsWith("Api") || simple.endsWith("API") || simple.endsWith("Data") || simple.endsWith("Manager")
            || simple.equals("GardenCropBreakTracker") || simple.equals("DianaApi") || simple.equals("BurrowApi");
    }
    private static Map<String, Set<String>> supportDependencies(JsonObject catalog, List<ModuleField> all,
                                                                Map<String, byte[]> entries, Set<String> selected) {
        Set<String> modules = new HashSet<>(); all.forEach(field -> modules.add(field.moduleClass));
        Map<String, Set<String>> result = new LinkedHashMap<>();
        Map<String, ClassNode> parsed = new HashMap<>();
        for (var item : catalog.getAsJsonArray("features")) {
            var feature = item.getAsJsonObject(); String id = feature.get("id").getAsString();
            Deque<Call> pending = new ArrayDeque<>();
            for (var module : feature.getAsJsonArray("modules")) {
                String name = module.getAsString().replace('.', '/');
                ClassNode type = parsed.computeIfAbsent(name, key -> node(entries.get(key + ".class")));
                type.methods.forEach(method -> pending.add(new Call(name, method.name, method.desc)));
            }
            Set<Call> seen = new HashSet<>();
            Set<String> initialized = new HashSet<>();
            while (!pending.isEmpty()) {
                Call call = pending.removeFirst(); String name = call.owner();
                if (!seen.add(call) || !dependencyClass(name) || !entries.containsKey(name + ".class")) continue;
                ClassNode type = parsed.computeIfAbsent(name, key -> node(entries.get(key + ".class")));
                if (initialized.add(name)) {
                    if (modules.contains(name)) {
                        if (!keep(name, selected)) result.computeIfAbsent(name, ignored -> new LinkedHashSet<>()).add(id);
                        // A helper's event handlers produce the state used by its getters.
                        type.methods.stream().filter(BackendBuilder::handlesEvent)
                            .forEach(method -> pending.add(new Call(name, method.name, method.desc)));
                    }
                    if (type.superName != null && (type.superName.equals("kotlin/jvm/internal/Lambda")
                        || type.superName.contains("/SuspendLambda") || type.interfaces.stream().anyMatch(i -> i.startsWith("kotlin/jvm/functions/") || i.startsWith("java/util/function/"))))
                        type.methods.forEach(m -> pending.add(new Call(name, m.name, m.desc)));
                    pending.add(new Call(name, "<clinit>", "()V"));
                }
                MethodNode method = type.methods.stream().filter(m -> m.name.equals(call.name()) && m.desc.equals(call.descriptor())).findFirst().orElse(null);
                if (method == null) {
                    if (type.superName != null) pending.add(new Call(type.superName, call.name(), call.descriptor()));
                    continue;
                }
                for (var instruction : method.instructions) {
                    if (instruction instanceof FieldInsnNode field) {
                        pending.add(new Call(field.owner, "<clinit>", "()V"));
                    } else if (instruction instanceof MethodInsnNode invoke) {
                        pending.add(new Call(invoke.owner, invoke.name, invoke.desc));
                    } else if (instruction instanceof InvokeDynamicInsnNode dynamic) {
                        for (Object argument : dynamic.bsmArgs) if (argument instanceof Handle handle)
                            pending.add(new Call(handle.getOwner(), handle.getName(), handle.getDesc()));
                    } else if (instruction instanceof LdcInsnNode literal && literal.cst instanceof Type reference && reference.getSort() == Type.OBJECT) {
                        pending.add(new Call(reference.getInternalName(), "<clinit>", "()V"));
                    }
                }
            }
        }
        return result;
    }
    private static boolean dependencyClass(String name) {
        return name.startsWith(OLD + "/") && !name.startsWith(OLD + "/config/")
            && !name.startsWith(OLD + "/api/event/") && !name.startsWith(OLD + "/skyhannimodule/")
            && !name.startsWith(OLD + "/test/") && !name.startsWith(OLD + "/features/misc/update/")
            && !name.equals(OLD + "/SkyHanniMod") && !name.startsWith(OLD + "/SkyHanniMod$")
            && !name.equals(OLD + "/SkyHanniModLoader");
    }
    private static boolean handlesEvent(MethodNode method) {
        return method.visibleAnnotations != null && method.visibleAnnotations.stream().anyMatch(a -> a.desc.equals("L" + OLD + "/api/event/HandleEvent;"));
    }
    private static void validateConfig(JsonObject catalog, Map<String, byte[]> entries) throws IOException {
        for (var element : catalog.getAsJsonArray("features")) {
            var feature = element.getAsJsonObject();
            String type = OLD + "/config/SkyHanniConfig";
            String path = feature.get("config").getAsString() + "." + feature.get("enabledField").getAsString();
            for (String segment : path.split("\\.")) {
                FieldNode field = findField(type, segment, entries);
                if (field == null) throw new IOException("Invalid upstream config path " + path + " at " + type + "." + segment);
                type = Type.getType(field.desc).getSort() == Type.OBJECT ? Type.getType(field.desc).getInternalName() : field.desc;
            }
            if (!type.equals("Z") && !type.contains("Property")) throw new IOException("Not a boolean config: " + path + " (" + type + ")");
        }
    }
    private static FieldNode findField(String type, String name, Map<String, byte[]> entries) {
        while (entries.containsKey(type + ".class")) {
            ClassNode node = node(entries.get(type + ".class"));
            for (FieldNode field : node.fields) if (field.name.equals(name)) return field;
            type = node.superName;
        }
        return null;
    }
    private static ClassNode node(byte[] bytes) { if (bytes == null) throw new IllegalArgumentException("Missing backend class"); ClassNode node = new ClassNode(); new ClassReader(bytes).accept(node, 0); return node; }
    private static void rewriteRegistry(ClassNode node, List<ModuleField> fields) {
        MethodNode method = node.methods.stream().filter(value -> value.name.equals("<clinit>")).findFirst().orElseThrow();
        method.instructions.clear(); method.tryCatchBlocks.clear(); if (method.localVariables != null) method.localVariables.clear();
        var code = method.instructions;
        code.add(new TypeInsnNode(Opcodes.NEW, node.name)); code.add(new InsnNode(Opcodes.DUP));
        code.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, node.name, "<init>", "()V", false));
        code.add(new FieldInsnNode(Opcodes.PUTSTATIC, node.name, "INSTANCE", "L" + node.name + ";"));
        code.add(new InsnNode(Opcodes.ICONST_0)); code.add(new FieldInsnNode(Opcodes.PUTSTATIC, node.name, "isDev", "Z"));
        code.add(new TypeInsnNode(Opcodes.NEW, "java/util/ArrayList")); code.add(new InsnNode(Opcodes.DUP));
        code.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/util/ArrayList", "<init>", "()V", false));
        for (var field : fields) {
            code.add(new InsnNode(Opcodes.DUP)); code.add(new FieldInsnNode(Opcodes.GETSTATIC, field.owner, field.name, field.descriptor));
            code.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, "java/util/List", "add", "(Ljava/lang/Object;)Z", true)); code.add(new InsnNode(Opcodes.POP));
        }
        code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/util/Collections", "unmodifiableList", "(Ljava/util/List;)Ljava/util/List;", false));
        code.add(new FieldInsnNode(Opcodes.PUTSTATIC, node.name, "modules", "Ljava/util/List;")); code.add(new InsnNode(Opcodes.RETURN));
        method.maxLocals = 0;
    }
    private static void gateListener(ClassNode node) {
        MethodNode method = node.methods.stream().filter(value -> value.name.equals("shouldInvoke")).findFirst().orElseThrow();
        InsnList code = new InsnList(); LabelNode next = new LabelNode();
        code.add(new VarInsnNode(Opcodes.ALOAD, 0)); code.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, "getName", "()Ljava/lang/String;", false));
        code.add(new VarInsnNode(Opcodes.ALOAD, 1)); code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "allowListener", "(Ljava/lang/String;Ljava/lang/Object;)Z", false));
        code.add(new JumpInsnNode(Opcodes.IFNE, next)); code.add(new InsnNode(Opcodes.ICONST_0)); code.add(new InsnNode(Opcodes.IRETURN));
        code.add(next); code.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null)); method.instructions.insert(code);
    }
    private static void positionTracker(ClassNode node) {
        MethodNode method = node.methods.stream().filter(value -> value.name.equals("renderDisplay") && value.desc.equals("(L" + OLD + "/config/core/config/Position;)V")).findFirst().orElseThrow();
        InsnList code = new InsnList(); LabelNode next = new LabelNode();
        code.add(new VarInsnNode(Opcodes.ALOAD, 0)); code.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, "getName", "()Ljava/lang/String;", false));
        code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "trackerEnabled", "(Ljava/lang/String;)Z", false));
        code.add(new JumpInsnNode(Opcodes.IFNE, next)); code.add(new InsnNode(Opcodes.RETURN)); code.add(next); code.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        code.add(new VarInsnNode(Opcodes.ALOAD, 0)); code.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.name, "getName", "()Ljava/lang/String;", false));
        code.add(new VarInsnNode(Opcodes.ALOAD, 1)); code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "trackerPosition", "(Ljava/lang/String;Ljava/lang/Object;)Ljava/lang/Object;", false));
        code.add(new TypeInsnNode(Opcodes.CHECKCAST, OLD + "/config/core/config/Position")); code.add(new VarInsnNode(Opcodes.ASTORE, 1)); method.instructions.insert(code);
    }
    private static void earlyPickupDisplay(ClassNode node) {
        MethodNode method = node.methods.stream().filter(m -> m.name.equals("getDisplay") && m.desc.equals("()Ljava/util/List;")).findFirst().orElseThrow();
        int hooks = 0;
        for (var instruction : method.instructions.toArray()) {
            if (!(instruction instanceof MethodInsnNode call) || !call.owner.equals("kotlin/jvm/functions/Function1") || !call.name.equals("invoke")) continue;
            InsnList code = new InsnList(); code.add(new VarInsnNode(Opcodes.ALOAD, 0));
            code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "com/peter/slate/core/backend/FastSlayerDrops", "displayData", "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", false));
            method.instructions.insertBefore(call, code); hooks++;
        }
        if (hooks != 1) throw new IllegalStateException("Original tracker display callback changed");
        MethodNode reset = node.methods.stream().filter(m -> m.name.equals("reset")
            && m.desc.equals("(L" + OLD + "/utils/tracker/SkyHanniTracker$DisplayMode;Ljava/lang/String;)V")).findFirst().orElseThrow();
        InsnList clear = new InsnList(); clear.add(new VarInsnNode(Opcodes.ALOAD, 0));
        clear.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "com/peter/slate/core/backend/FastSlayerDrops", "trackerReset", "(Ljava/lang/Object;)V", false));
        reset.instructions.insert(clear);
    }
    private static void confirmPickupDisplay(ClassNode node) {
        MethodNode method = node.methods.stream().filter(m -> m.name.startsWith("addItem-") && m.desc.equals("(Ljava/lang/String;IZZ)V")).findFirst().orElseThrow();
        for (var instruction : method.instructions.toArray()) if (instruction.getOpcode() == Opcodes.RETURN) {
            InsnList code = new InsnList(); code.add(new VarInsnNode(Opcodes.ALOAD, 0)); code.add(new VarInsnNode(Opcodes.ALOAD, 1));
            code.add(new VarInsnNode(Opcodes.ILOAD, 2)); code.add(new VarInsnNode(Opcodes.ILOAD, 3));
            code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "com/peter/slate/core/backend/FastSlayerDrops", "confirmed", "(Ljava/lang/Object;Ljava/lang/String;IZ)V", false));
            method.instructions.insertBefore(instruction, code);
        }
    }
    private static void configHook(ClassNode node) {
        MethodNode method = node.methods.stream().filter(value -> value.name.equals("firstLoad") && value.desc.equals("()V")).findFirst().orElseThrow();
        for (var instruction : method.instructions.toArray()) if (instruction.getOpcode() == Opcodes.RETURN)
            method.instructions.insertBefore(instruction, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "configReady", "()V", false));
    }
    private static void filterConfigCommand(ClassNode node) {
        MethodNode method = node.methods.stream().filter(value -> value.name.equals("registerBrigadier")).findFirst().orElseThrow();
        InsnList code = new InsnList(); LabelNode next = new LabelNode();
        code.add(new VarInsnNode(Opcodes.ALOAD, 1));
        code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "allowBackendCommand", "(Ljava/lang/String;)Z", false));
        code.add(new JumpInsnNode(Opcodes.IFNE, next)); code.add(new InsnNode(Opcodes.RETURN));
        code.add(next); code.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        method.instructions.insert(code);
    }
    private static void slateChatPrefix(ClassNode node) {
        MethodNode method = node.methods.stream().filter(m -> m.name.equals("getFormattedChatPrefix")).findFirst().orElseThrow();
        method.instructions.clear(); method.tryCatchBlocks.clear();
        if (method.localVariables != null) method.localVariables.clear();
        method.visibleLocalVariableAnnotations = null; method.invisibleLocalVariableAnnotations = null;
        method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        method.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "chatPrefix", "(Ljava/lang/Integer;)Lnet/minecraft/network/chat/MutableComponent;", false));
        method.instructions.add(new InsnNode(Opcodes.ARETURN));
    }
    static void excludeStronghold(ClassNode node) {
        MethodNode method = node.methods.stream().filter(m -> m.name.equals("updateArea")).findFirst().orElseThrow();
        for (var instruction : method.instructions.toArray()) if (instruction.getOpcode() == Opcodes.RETURN) {
            InsnList code = new InsnList();
            code.add(new FieldInsnNode(Opcodes.GETSTATIC, node.name, "isInCorrectArea", "Z"));
            String skyblock = OLD + "/utils/SkyBlockUtils";
            code.add(new FieldInsnNode(Opcodes.GETSTATIC, skyblock, "INSTANCE", "L" + skyblock + ";"));
            code.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, skyblock, "getGraphArea", "()Ljava/lang/String;", false));
            code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "slayerAreaAllowed", "(ZLjava/lang/String;)Z", false));
            code.add(new FieldInsnNode(Opcodes.PUTSTATIC, node.name, "isInCorrectArea", "Z"));
            method.instructions.insertBefore(instruction, code);
        }
    }
    private static void redirectConfigMenu(ClassNode node) {
        MethodNode method = node.methods.stream().filter(value -> value.name.equals("openConfigGui")).findFirst().orElseThrow();
        method.instructions.clear(); method.tryCatchBlocks.clear();
        if (method.localVariables != null) method.localVariables.clear();
        method.visibleLocalVariableAnnotations = null; method.invisibleLocalVariableAnnotations = null;
        method.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "openSlateSettings", "()V", false));
        method.instructions.add(new InsnNode(Opcodes.RETURN));
    }
    private static void write(JarOutputStream jar, String path, byte[] bytes) throws IOException { JarEntry entry = new JarEntry(path); entry.setTime(0); jar.putNextEntry(entry); jar.write(bytes); jar.closeEntry(); }
    private static void download(String url, Path path) throws Exception {
        try (var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).followRedirects(HttpClient.Redirect.NORMAL).build()) {
            var request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMinutes(2)).header("User-Agent", "Slate-build/1.12").GET().build();
            var response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (var input = response.body()) {
                if (response.statusCode() != 200) throw new IOException("Upstream download HTTP " + response.statusCode());
                byte[] bytes = input.readNBytes(64000001); if (bytes.length > 64000000) throw new IOException("Backend archive too large");
                Files.write(path, bytes);
            }
        }
    }
}
