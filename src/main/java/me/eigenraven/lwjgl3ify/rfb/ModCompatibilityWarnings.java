package me.eigenraven.lwjgl3ify.rfb;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import org.apache.logging.log4j.LogManager;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Opcodes;

import com.google.common.io.ByteStreams;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

public final class ModCompatibilityWarnings {

    private ModCompatibilityWarnings() {}

    public static Set<String> collect(File gameDirectory, URL[] classpath) {
        Set<File> candidates = new LinkedHashSet<>();
        Set<String> warnings = new LinkedHashSet<>();
        for (String directory : new String[] { "mods", "mods/1.12.2" }) {
            File[] files = new File(gameDirectory, directory).listFiles(File::isFile);
            if (files == null) continue;
            java.util.Arrays.sort(files);
            for (File file : files) candidates.add(file.getAbsoluteFile());
        }
        for (URL url : classpath) {
            if (!"file".equals(url.getProtocol())) continue;
            try {
                candidates.add(new File(url.toURI()).getAbsoluteFile());
            } catch (Exception e) {
                LogManager.getLogger("Thallium Relauncher/Compatibility")
                    .warn("Could not inspect classpath entry {}", url, e);
            }
        }
        for (File candidate : candidates) {
            try {
                inspect(candidate, warnings);
            } catch (Exception e) {
                LogManager.getLogger("Thallium Relauncher/Compatibility")
                    .warn("Could not check compatibility for {}; continuing startup", candidate, e);
            }
        }
        return warnings;
    }

    private static void inspect(File source, Set<String> warnings) throws IOException {
        if (source.isDirectory()) {
            Path metadata = source.toPath().resolve("mcmod.info");
            if (Files.isRegularFile(metadata)) {
                try (InputStream input = Files.newInputStream(metadata)) {
                    inspectMetadata(input, source, warnings);
                }
            }
            try (Stream<Path> files = Files.walk(source.toPath())) {
                for (Path file : (Iterable<Path>) files.filter(path -> path.toString().endsWith(".class"))::iterator) {
                    inspectClass(Files.readAllBytes(file), source, warnings);
                }
            }
        } else if (source.isFile() && (source.getName().endsWith(".jar") || source.getName().endsWith(".zip"))) {
            try (ZipFile zip = new ZipFile(source)) {
                java.util.Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    if (entry.isDirectory()) continue;
                    if (!entry.getName().equals("mcmod.info") && !entry.getName().endsWith(".class")) continue;
                    try (InputStream input = zip.getInputStream(entry)) {
                        if (entry.getName().equals("mcmod.info")) inspectMetadata(input, source, warnings);
                        else inspectClass(ByteStreams.toByteArray(input), source, warnings);
                    }
                }
            }
        }
    }

    private static void inspectMetadata(InputStream input, File source, Set<String> warnings) {
        try {
            JsonElement root = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8));
            JsonElement mods = root.isJsonObject() ? root.getAsJsonObject().get("modList") : root;
            if (mods == null || !mods.isJsonArray()) return;
            for (JsonElement element : mods.getAsJsonArray()) {
                if (!element.isJsonObject()) continue;
                JsonObject mod = element.getAsJsonObject();
                String id = mod.has("modid") ? mod.get("modid").getAsString() : "<unknown mod>";
                JsonElement required = mod.get("requiredMods");
                if (required == null || !required.isJsonArray()) continue;
                for (JsonElement dependency : required.getAsJsonArray()) {
                    if (isCleanroom(dependency.getAsString())) warnRequiredLoader(id, source, warnings);
                }
            }
        } catch (RuntimeException e) {
            LogManager.getLogger("Thallium Relauncher/Compatibility")
                .warn("Cannot parse mcmod.info in {}; checking @Mod declarations", source, e);
        }
    }

    private static void inspectClass(byte[] bytes, File source, Set<String> warnings) {
        if (!new String(bytes, StandardCharsets.ISO_8859_1).contains("Lnet/minecraftforge/fml/common/Mod;")) return;
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {

            @Override
            public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                if (!"Lnet/minecraftforge/fml/common/Mod;".equals(descriptor)) return null;
                return new AnnotationVisitor(Opcodes.ASM9) {

                    private String id = "<unknown mod>";
                    private String dependencies = "";

                    @Override
                    public void visit(String name, Object value) {
                        if ("modid".equals(name)) id = (String) value;
                        if ("dependencies".equals(name)) dependencies = (String) value;
                    }

                    @Override
                    public void visitEnd() {
                        for (String dependency : dependencies.split(";")) {
                            String[] parts = dependency.trim().split(":", 2);
                            if (parts.length == 2
                                && ("required-after".equals(parts[0].trim()) || "required-before".equals(parts[0].trim()))
                                && isCleanroom(parts[1])) warnRequiredLoader(id, source, warnings);
                        }
                    }
                };
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
    }

    private static boolean isCleanroom(String dependency) {
        return "cleanroom".equals(dependency.split("@", 2)[0].trim());
    }

    private static void warnRequiredLoader(String id, File source, Set<String> warnings) {
        if (EarlyConfig.DISTANT_HORIZONS_COMPAT && "distanthorizons".equals(id)) return;
        warnings.add(source + " : " + id + " requires Cleanroom. Its required loader or APIs may be missing, causing startup failures or bugs.");
    }
}
