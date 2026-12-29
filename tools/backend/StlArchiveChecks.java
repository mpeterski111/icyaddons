package slate.build;

import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;

/** Verifies the actual shipped copy and native member linkage without launching Minecraft. */
public final class StlArchiveChecks {
    private static final Map<String, ClassNode> TYPES = new HashMap<>();
    public static void main(String[] args) throws Exception {
        int checked = 0, linked = 0;
        try (var original = new JarFile(args[0]); var release = new JarFile(args[1])) {
            for (var entry : Collections.list(original.entries())) {
                String path = entry.getName();
                if (!path.endsWith(".class") || path.startsWith(StlBuilder.OLD + "/mixin/")) continue;
                byte[] expected;
                try (var input = original.getInputStream(entry)) { expected = StlBuilder.relocate(input.readAllBytes()); }
                String target = path.replace(StlBuilder.OLD + "/", StlBuilder.NEW + "/");
                var packaged = release.getJarEntry(target);
                if (packaged == null) throw new AssertionError("Missing original STL implementation: " + target);
                byte[] bytes;
                try (var input = release.getInputStream(packaged)) { bytes = input.readAllBytes(); }
                if (!Arrays.equals(expected, bytes)) throw new AssertionError("STL feature changed beyond namespace relocation: " + path);
                ClassNode node = new ClassNode(); new ClassReader(bytes).accept(node, 0);
                for (MethodNode method : node.methods) for (var instruction : method.instructions) {
                    if (instruction instanceof MethodInsnNode call && nativeType(call.owner)) {
                        if (!member(call.owner, call.name, call.desc, true, new HashSet<>()))
                            throw new AssertionError("STL native call unavailable: " + node.name + " -> " + call.owner + "." + call.name + call.desc);
                        linked++;
                    } else if (instruction instanceof FieldInsnNode field && nativeType(field.owner)) {
                        if (!member(field.owner, field.name, field.desc, false, new HashSet<>()))
                            throw new AssertionError("STL native field unavailable: " + node.name + " -> " + field.owner + "." + field.name + field.desc);
                        linked++;
                    }
                }
                checked++;
            }
            if (checked != 51) throw new AssertionError("Expected all 51 original STL classes");
            if (release.getEntry("third-party/SkyblockThrowerList.txt") == null) throw new AssertionError("Missing ivyig credit/license");
            if (release.stream().anyMatch(e -> e.getName().startsWith("com/peter/slate/general/partykick/") || e.getName().endsWith("PartyRosterChatMixin.class")))
                throw new AssertionError("Old Party Kick implementation is still shipped");
        }
        System.out.println("All " + checked + " STL classes match the supplied implementation after relocation; " + linked + " Minecraft/Fabric member references verified.");
    }
    private static boolean nativeType(String name) { return name.startsWith("net/minecraft/") || name.startsWith("net/fabricmc/"); }
    private static boolean member(String owner, String name, String descriptor, boolean method, Set<String> seen) throws IOException {
        if (owner == null || !seen.add(owner)) return false;
        var type = type(owner);
        if (method ? type.methods.stream().anyMatch(m -> m.name.equals(name) && m.desc.equals(descriptor))
            : type.fields.stream().anyMatch(f -> f.name.equals(name) && f.desc.equals(descriptor))) return true;
        if (name.equals("<init>")) return false;
        if (member(type.superName, name, descriptor, method, seen)) return true;
        for (String parent : type.interfaces) if (member(parent, name, descriptor, method, seen)) return true;
        return false;
    }
    private static ClassNode type(String name) throws IOException {
        var cached = TYPES.get(name); if (cached != null) return cached;
        try (var stream = StlArchiveChecks.class.getClassLoader().getResourceAsStream(name + ".class")) {
            if (stream == null) throw new IOException("Missing native type " + name);
            var node = new ClassNode(); new ClassReader(stream).accept(node, ClassReader.SKIP_CODE); TYPES.put(name, node); return node;
        }
    }
}
