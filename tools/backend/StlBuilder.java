package slate.build;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.jar.*;

/** Packages ivyig's supplied implementation without reconstructing it from decompiled Java. */
public final class StlBuilder {
    public static final String OLD = "xyz/ivyig/stl", NEW = "com/peter/slate/core/vendor/stl";
    public static final String SHA256 = "d0b01483f779ba6dbd351677282901c1af48b7362f2a74fdf113f1976bbf43f9";
    static final Remapper NAMES = new Remapper(Opcodes.ASM9) {
        @Override public String map(String name) { return name.startsWith(OLD + "/") ? NEW + name.substring(OLD.length()) : name; }
        @Override public Object mapValue(Object value) {
            if (value instanceof String s) return s.replace(OLD, NEW).replace(OLD.replace('/', '.'), NEW.replace('/', '.'));
            return super.mapValue(value);
        }
    };
    public static byte[] relocate(byte[] input) {
        var writer = new ClassWriter(0);
        new ClassReader(input).accept(new ClassRemapper(writer, NAMES), 0);
        return writer.toByteArray();
    }
    public static void main(String[] args) throws Exception {
        Path input = Path.of(args[0]), output = Path.of(args[1]);
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(input)));
        if (!hash.equals(SHA256)) throw new IllegalStateException("Supplied STL input checksum mismatch");
        Files.createDirectories(output.getParent());
        int classes = 0;
        try (var source = new JarFile(input.toFile()); var target = new JarOutputStream(Files.newOutputStream(output))) {
            for (var entry : Collections.list(source.entries())) {
                String name = entry.getName();
                if (!name.endsWith(".class") || name.startsWith(OLD + "/mixin/")) continue;
                byte[] bytes;
                try (var stream = source.getInputStream(entry)) { bytes = relocate(stream.readAllBytes()); }
                var result = new JarEntry(name.replace(OLD + "/", NEW + "/")); result.setTime(0);
                target.putNextEntry(result); target.write(bytes); target.closeEntry(); classes++;
            }
        }
        if (classes != 51) throw new IllegalStateException("Unexpected STL class count: " + classes);
        System.out.println("Packaged " + classes + " original STL classes by ivyig; namespace relocation only.");
    }
}
