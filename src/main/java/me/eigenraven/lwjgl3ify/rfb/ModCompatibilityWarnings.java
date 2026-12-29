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
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import com.google.common.io.ByteStreams;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;

import me.eigenraven.lwjgl3ify.compat.ArchiveScanCache;
import me.eigenraven.lwjgl3ify.compat.ClassMarkers;
import me.eigenraven.lwjgl3ify.compat.mixinloader.LoaderEnvironment;
import me.eigenraven.lwjgl3ify.relauncher.TranslationsBundle;

public final class ModCompatibilityWarnings {

    private static final Type CACHE_TYPE = new TypeToken<Map<String, CompatibilityFindings>>() {}.getType();
    private static final String MOD = "Lnet/minecraftforge/fml/common/Mod;";
    private static final ClassMarkers MARKERS = new ClassMarkers(MOD, EnumExtensionTargets.HELPER);
    private static final String ESSENTIAL_MOD = "gg/essential/Essential.class";
    private static final String ESSENTIAL_TWEAKER = "gg/essential/loader/stage0/EssentialSetupTweaker.class";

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
        Path cacheFile = gameDirectory.toPath().resolve("cache/thalliumrelauncher/mod-compatibility-v4.json");
        Map<String, CompatibilityFindings> previous = ArchiveScanCache.read(cacheFile, CACHE_TYPE);
        Map<String, CompatibilityFindings> current = new HashMap<>();
        for (File candidate : candidates) {
            CompatibilityFindings findings = null;
            try {
                BasicFileAttributes attributes = Files.readAttributes(candidate.toPath(), BasicFileAttributes.class);
                if (attributes.isDirectory()) {
                    findings = new CompatibilityFindings();
                    inspectDirectory(candidate, findings);
                } else if (attributes.isRegularFile()
                    && (candidate.getName().endsWith(".jar") || candidate.getName().endsWith(".zip"))) {
                    String key = ArchiveScanCache.key(candidate, attributes);
                    findings = previous.get(key);
                    if (findings == null || findings.cleanroomDependents == null
                        || findings.cleanroomDependents.contains(null) || findings.enumTargets == null
                        || findings.enumTargets.contains(null)) {
                        findings = new CompatibilityFindings();
                        if (inspectArchive(candidate, findings)) current.put(key, findings);
                    } else {
                        current.put(key, findings);
                    }
                }
            } catch (NoSuchFileException ignored) {
                continue;
            } catch (Exception e) {
                LogManager.getLogger("Thallium Relauncher/Compatibility")
                    .warn("Could not check compatibility for {}; continuing startup", candidate, e);
            }
            if (findings != null) {
                EarlyConfig.EXTENSIBLE_ENUMS.addAll(findings.enumTargets);
                if (findings.essential) {
                    warnings.add(candidate + " : " + TranslationsBundle.REPORT_ESSENTIAL);
                }
                for (String id : findings.cleanroomDependents) {
                    warnings.add(candidate + " : " + id + TranslationsBundle.REPORT_CLEANROOM_SUFFIX);
                }
            }
        }
        if (!current.equals(previous)) ArchiveScanCache.write(cacheFile, current, CACHE_TYPE);
        return warnings;
    }

    private static void inspectDirectory(File source, CompatibilityFindings findings) throws IOException {
        Path root = source.toPath();
        findings.essential = Files.isRegularFile(root.resolve(ESSENTIAL_MOD))
            || Files.isRegularFile(root.resolve(ESSENTIAL_TWEAKER));
        Path metadata = root.resolve("mcmod.info");
        if (Files.isRegularFile(metadata)) {
            try (InputStream input = Files.newInputStream(metadata)) {
                inspectMetadata(input, source, findings.cleanroomDependents);
            }
        }
        try (Stream<Path> files = Files.walk(root)) {
            for (Path file : (Iterable<Path>) files.filter(path -> path.toString().endsWith(".class"))::iterator) {
                inspectClass(Files.readAllBytes(file), findings, file.toString());
            }
        }
    }

    private static boolean inspectArchive(File source, CompatibilityFindings findings) throws IOException {
        boolean complete = true;
        try (ZipFile zip = new ZipFile(source)) {
            findings.essential = zip.getEntry(ESSENTIAL_MOD) != null || zip.getEntry(ESSENTIAL_TWEAKER) != null;
            java.util.Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory()) continue;
                if (!entry.getName().equals("mcmod.info") && !entry.getName().endsWith(".class")) continue;
                try (InputStream input = zip.getInputStream(entry)) {
                    if (entry.getName().equals("mcmod.info")) {
                        complete &= inspectMetadata(input, source, findings.cleanroomDependents);
                    } else {
                        inspectClass(ByteStreams.toByteArray(input), findings, entry.getName());
                    }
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
                String id = mod.has("modid") ? mod.get("modid").getAsString() : TranslationsBundle.REPORT_UNKNOWN_MOD;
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

    private static void inspectClass(byte[] bytes, CompatibilityFindings findings, String entry) {
        if (!MARKERS.matches(bytes)) return;
        boolean enums = EnumExtensionTargets.CALL_NAMES.matches(bytes)
            && LoaderEnvironment.contains(bytes, EnumExtensionTargets.HELPER);
        if (!enums && !LoaderEnvironment.contains(bytes, MOD)) return;
        try {
            inspectClass(new ClassReader(bytes), findings, enums);
        } catch (IllegalArgumentException | IndexOutOfBoundsException | NegativeArraySizeException e) {
            LogManager.getLogger("Thallium Relauncher/Compatibility")
                .warn("Skipping unsupported or malformed class {}: {}", entry, e.getMessage());
        }
    }

    private static void inspectClass(ClassReader reader, CompatibilityFindings findings, boolean enums) {
        reader.accept(new ClassVisitor(Opcodes.ASM9) {

            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature,
                String[] exceptions) {
                if (!enums || (access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) != 0) return null;
                return new EnumExtensionTargets(reader.getClassName(), access, name, descriptor, findings.enumTargets);
            }

            @Override
            public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                if (!MOD.equals(descriptor)) return null;
                return new AnnotationVisitor(Opcodes.ASM9) {

                    private String id = TranslationsBundle.REPORT_UNKNOWN_MOD;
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
                                && isCleanroom(parts[1])) findings.cleanroomDependents.add(id);
                        }
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES | (enums ? 0 : ClassReader.SKIP_CODE));
    }

    private static boolean isCleanroom(String dependency) {
        return "cleanroom".equals(dependency.split("@", 2)[0].trim());
    }

    private static final class CompatibilityFindings {

        private final Set<String> cleanroomDependents = new LinkedHashSet<>();
        private final Set<String> enumTargets = new LinkedHashSet<>();
        private boolean essential;
    }
}
