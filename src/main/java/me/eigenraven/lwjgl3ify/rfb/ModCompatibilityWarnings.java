package me.eigenraven.lwjgl3ify.rfb;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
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
import com.google.gson.reflect.TypeToken;

import me.eigenraven.lwjgl3ify.compat.ArchiveScanCache;

public final class ModCompatibilityWarnings {

    private static final Type CACHE_TYPE = new TypeToken<Map<String, Set<String>>>() {}.getType();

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
        Path cacheFile = gameDirectory.toPath().resolve("cache/thalliumrelauncher/cleanroom-dependencies-v1.json");
        Map<String, Set<String>> previous = ArchiveScanCache.read(cacheFile, CACHE_TYPE);
        Map<String, Set<String>> current = new HashMap<>();
        for (File candidate : candidates) {
            Set<String> ids = null;
            try {
                BasicFileAttributes attributes = Files.readAttributes(candidate.toPath(), BasicFileAttributes.class);
                if (attributes.isDirectory()) {
                    ids = new LinkedHashSet<>();
                    inspectDirectory(candidate, ids);
                } else if (attributes.isRegularFile()
                    && (candidate.getName().endsWith(".jar") || candidate.getName().endsWith(".zip"))) {
                    String key = ArchiveScanCache.key(candidate, attributes);
                    ids = previous.get(key);
                    if (ids != null && !ids.contains(null)) {
                        current.put(key, ids);
                    } else {
                        ids = new LinkedHashSet<>();
                        if (inspectArchive(candidate, ids)) current.put(key, ids);
                    }
                }
            } catch (NoSuchFileException ignored) {
                continue;
            } catch (Exception e) {
                LogManager.getLogger("Thallium Relauncher/Compatibility")
                    .warn("Could not check compatibility for {}; continuing startup", candidate, e);
            }
            if (ids != null) {
                for (String id : ids) warnRequiredLoader(id, candidate, warnings);
            }
        }
        if (!current.equals(previous)) ArchiveScanCache.write(cacheFile, current, CACHE_TYPE);
        return warnings;
    }

    private static void inspectDirectory(File source, Set<String> ids) throws IOException {
        Path metadata = source.toPath().resolve("mcmod.info");
        if (Files.isRegularFile(metadata)) {
            try (InputStream input = Files.newInputStream(metadata)) {
                inspectMetadata(input, source, ids);
            }
        }
        try (Stream<Path> files = Files.walk(source.toPath())) {
            for (Path file : (Iterable<Path>) files.filter(path -> path.toString().endsWith(".class"))::iterator) {
                inspectClass(Files.readAllBytes(file), ids);
            }
        }
    }

    private static boolean inspectArchive(File source, Set<String> ids) throws IOException {
        boolean complete = true;
        try (ZipFile zip = new ZipFile(source)) {
            java.util.Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory()) continue;
                if (!entry.getName().equals("mcmod.info") && !entry.getName().endsWith(".class")) continue;
                try (InputStream input = zip.getInputStream(entry)) {
                    if (entry.getName().equals("mcmod.info")) complete &= inspectMetadata(input, source, ids);
                    else inspectClass(ByteStreams.toByteArray(input), ids);
                }
            }
        }
        return complete;
    }

    private static boolean inspectMetadata(InputStream input, File source, Set<String> ids) {
        try {
            JsonElement root = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8));
            JsonElement mods = root.isJsonObject() ? root.getAsJsonObject().get("modList") : root;
            if (mods == null || !mods.isJsonArray()) return true;
            for (JsonElement element : mods.getAsJsonArray()) {
                if (!element.isJsonObject()) continue;
                JsonObject mod = element.getAsJsonObject();
                String id = mod.has("modid") ? mod.get("modid").getAsString() : "<unknown mod>";
                JsonElement required = mod.get("requiredMods");
                if (required == null || !required.isJsonArray()) continue;
                for (JsonElement dependency : required.getAsJsonArray()) {
                    if (isCleanroom(dependency.getAsString())) ids.add(id);
                }
            }
            return true;
        } catch (RuntimeException e) {
            LogManager.getLogger("Thallium Relauncher/Compatibility")
                .warn("Cannot parse mcmod.info in {}; checking @Mod declarations", source, e);
            return false;
        }
    }

    private static void inspectClass(byte[] bytes, Set<String> ids) {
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
                                && isCleanroom(parts[1])) ids.add(id);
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
