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
                if (audit.get("verifiedUnmodifiedFeatureClasses").getAsInt() != 39)
                    throw new AssertionError("Selected original feature verification incomplete");
                if (jar.getEntry("updater.jar") != null) throw new AssertionError("Unrequested updater packaged");
                if (jar.stream().anyMatch(e -> e.getName().startsWith("at/hannibal2/skyhanni/") && e.getName().endsWith(".class")))
                    throw new AssertionError("Unrelocated backend class");
            }
            List<URL> originals = new ArrayList<>();
            originals.add(upstream.toUri().toURL());
            // Both class loaders share the same runtime dependencies, including the original renderer.
            originals.addAll(urls.stream().filter(url -> !url.getPath().endsWith("slate-skyhanni-backend.jar") && !url.getPath().equals(release.toUri().getPath())).toList());
            int linked = 0;
            try (var modified = new BackendTestLoader(urls.toArray(URL[]::new));
                 var original = new URLClassLoader(originals.toArray(URL[]::new), BackendArchiveChecks.class.getClassLoader())) {
                checkServices(upstream, backend, modified);
                checkPropertyControls(modified);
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
