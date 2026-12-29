package me.eigenraven.lwjgl3ify.compat.mixinloader;

import java.io.*;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.*;

import net.minecraft.launchwrapper.Launch;
import net.minecraftforge.fml.common.ModMetadata;
import net.minecraftforge.fml.common.versioning.ArtifactVersion;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.*;
import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.launch.platform.container.ContainerHandleURI;

import com.google.common.io.ByteStreams;
import com.google.gson.*;
import com.google.gson.reflect.TypeToken;
import com.gtnewhorizons.retrofuturabootstrap.versioning.DefaultArtifactVersion;
import com.gtnewhorizons.retrofuturabootstrap.versioning.InvalidVersionSpecificationException;
import com.gtnewhorizons.retrofuturabootstrap.versioning.VersionRange;

import me.eigenraven.lwjgl3ify.Tags;
import me.eigenraven.lwjgl3ify.compat.ArchiveScanCache;
import me.eigenraven.lwjgl3ify.compat.ClassMarkers;

public final class MixinDiscovery {

    private static final Logger LOGGER = LogManager.getLogger("Thallium Relauncher/Mixins");
    private static final String LEGACY = "zone/rong/mixinbooter/";
    private static final String OWN = "me/eigenraven/lwjgl3ify/compat/mixinloader/";
    private static final String CONFIG = "Lfermiumbooter/annotations/MixinConfig";
    private static final String MOD = "Lnet/minecraftforge/fml/common/Mod;";
    private static final ClassMarkers MARKERS = new ClassMarkers(LEGACY, CONFIG, MOD);
    private static final Type INDEX_TYPE = new TypeToken<Map<String, ArchiveIndex>>() {}.getType();
    private static final Map<String, ModInfo> MODS = new LinkedHashMap<>();
    private static final Map<String, File> LATE_LOADERS = new TreeMap<>();
    private static final List<Toggle> TOGGLES = new ArrayList<>();
    private static final Map<String, String> CONFIG_FILES = new HashMap<>();
    private static final boolean[] REGISTERED = new boolean[2];
    private static boolean scanned;
    private static int warningCount;

    private MixinDiscovery() {}

    public static boolean isModPresent(String id) {
        scan();
        return MODS.containsKey(id);
    }

    public static int getWarningCount() {
        return warningCount;
    }

    private static void scan() {
        if (scanned) return;
        scanned = true;
        MODS.put("minecraft", new ModInfo("1.12.2", "Minecraft"));
        MODS.put("mcp", new ModInfo("9.42", "Minecraft Coder Pack"));
        MODS.put("FML", new ModInfo(null, "Forge Mod Loader"));
        MODS.put("forge", new ModInfo(null, "Minecraft Forge"));
        try {
            File home = Launch.minecraftHome != null ? Launch.minecraftHome
                : com.gtnewhorizons.retrofuturabootstrap.api.RetroFuturaBootstrap.API.gameDirectory().toFile();
            scanSources(home, LoaderEnvironment.sources());
            LOGGER.info("Discovered {} mod IDs and {} annotated mixin toggles", MODS.size(), TOGGLES.size());
        } catch (Exception e) {
            throw new IllegalStateException("Could not discover mixin configurations", e);
        }
    }

    private static void scanSources(File gameDirectory, Set<File> sources) throws IOException {
        Path cache = gameDirectory.toPath().resolve("cache/thalliumrelauncher/mixin-discovery-v1.json");
        Map<String, ArchiveIndex> previous = ArchiveScanCache.read(cache, INDEX_TYPE);
        Map<String, ArchiveIndex> current = new HashMap<>();
        for (File source : sources) {
            if (source.isDirectory()) {
                scanDirectory(source);
                continue;
            }
            String key = null;
            try {
                key = ArchiveScanCache.key(source, Files.readAttributes(source.toPath(), BasicFileAttributes.class));
            } catch (IOException | SecurityException e) {
                LOGGER.warn("Cannot cache mixin discovery for {}", source, e);
            }
            try (ZipFile zip = new ZipFile(source)) {
                ZipEntry info = zip.getEntry("mcmod.info");
                if (info != null) try (InputStream input = zip.getInputStream(info)) {
                    readModInfo(input, source);
                }
                ArchiveIndex index = key == null ? null : previous.get(key);
                ZipEntry[] entries = index == null ? null : index.resolve(zip);
                if (entries == null) {
                    index = scanArchive(zip, source);
                } else {
                    for (ZipEntry entry : entries) scanEntry(zip, entry, source);
                }
                if (key != null && index != null) current.put(key, index);
            }
        }
        if (!current.equals(previous)) ArchiveScanCache.write(cache, current, INDEX_TYPE);
    }

    private static void scanDirectory(File source) throws IOException {
        Path info = source.toPath().resolve("mcmod.info");
        if (Files.isRegularFile(info)) try (InputStream input = Files.newInputStream(info)) {
            readModInfo(input, source);
        }
        try (Stream<Path> paths = Files.walk(source.toPath())) {
            for (Path path : (Iterable<Path>) paths.filter(p -> p.toString().endsWith(".class"))::iterator) {
                scanClass(Files.readAllBytes(path), source);
            }
        }
    }

    private static ArchiveIndex scanArchive(ZipFile zip, File source) throws IOException {
        List<String> classes = new ArrayList<>();
        boolean replayable = true;
        Enumeration<? extends ZipEntry> entries = zip.entries();
        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            String name = entry.getName();
            if (!isClassEntry(name) || !scanEntry(zip, entry, source)) continue;
            ZipEntry byName = zip.getEntry(name);
            if (byName == null || byName.getCrc() != entry.getCrc() || byName.getSize() != entry.getSize()) {
                replayable = false;
            }
            classes.add(name);
        }
        return replayable ? new ArchiveIndex(classes) : null;
    }

    private static boolean isClassEntry(String name) {
        return name.endsWith(".class") && !name.startsWith("META-INF/");
    }

    private static boolean scanEntry(ZipFile zip, ZipEntry entry, File source) throws IOException {
        try (InputStream input = zip.getInputStream(entry)) {
            return scanClass(ByteStreams.toByteArray(input), source);
        }
    }

    private static final class ArchiveIndex {

        final List<String> classes;
        final int checksum;

        ArchiveIndex(List<String> classes) {
            this.classes = classes;
            checksum = classes.hashCode();
        }

        ZipEntry[] resolve(ZipFile zip) {
            if (classes == null || classes.hashCode() != checksum) return null;
            ZipEntry[] entries = new ZipEntry[classes.size()];
            for (int i = 0; i < entries.length; i++) {
                String name = classes.get(i);
                if (name == null || !isClassEntry(name)) return null;
                entries[i] = zip.getEntry(name);
                if (entries[i] == null) return null;
            }
            return entries;
        }
    }

    private static void readModInfo(InputStream input, File source) {
        try {
            readModInfo(JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)));
        } catch (RuntimeException e) {
            LOGGER.warn("Ignoring malformed mcmod.info in {}", source, e);
        }
    }

    private static void readModInfo(JsonElement element) {
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) readModInfo(child);
        } else if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            if (object.has("modid")) {
                MODS.put(
                    object.get("modid")
                        .getAsString(),
                    new ModInfo(jsonString(object, "version"), jsonString(object, "name")));
            } else for (Map.Entry<String, JsonElement> child : object.entrySet()) readModInfo(child.getValue());
        }
    }

    private static String jsonString(JsonObject object, String key) {
        return object.has(key) && !object.get(key)
            .isJsonNull() ? object.get(key)
                .getAsString() : null;
    }

    private static boolean scanClass(byte[] bytes, File source) {
        if (!MARKERS.matches(bytes)) return false;
        boolean legacyMarker = LoaderEnvironment.contains(bytes, LEGACY);
        boolean configMarker = LoaderEnvironment.contains(bytes, CONFIG);
        boolean loader = legacyMarker && !LoaderEnvironment.hasMixinBooter();
        boolean config = configMarker && !LoaderEnvironment.hasFermiumBooter();
        if (!loader && !config && !LoaderEnvironment.contains(bytes, MOD)) return legacyMarker || configMarker;
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        AnnotationNode mod = annotation(node.visibleAnnotations, MOD);
        if (mod != null) {
            String id = value(mod, "modid", "");
            if (!id.isEmpty()) {
                ModInfo previous = MODS.get(id);
                MODS.put(
                    id,
                    new ModInfo(
                        value(mod, "version", previous == null ? null : previous.version),
                        value(mod, "name", previous == null ? null : previous.name)));
            }
        }
        if (loader && (node.interfaces.contains(LEGACY + "ILateMixinLoader")
            || node.interfaces.contains(OWN + "ILateMixinLoader")
            || annotation(node.visibleAnnotations, "L" + LEGACY + "MixinLoader;") != null)) {
            LATE_LOADERS.put(node.name.replace('/', '.'), source);
        }
        AnnotationNode options = annotation(node.visibleAnnotations, CONFIG + ";");
        if (config && options != null) {
            for (FieldNode field : node.fields) {
                AnnotationNode toggle = annotation(field.visibleAnnotations, CONFIG + "$MixinToggle;");
                if (toggle == null) continue;
                AnnotationNode name = annotation(
                    field.visibleAnnotations,
                    "Lnet/minecraftforge/common/config/Config$Name;");
                List<AnnotationNode> compat = new ArrayList<>();
                AnnotationNode single = annotation(field.visibleAnnotations, CONFIG + "$CompatHandling;");
                if (single != null) compat.add(single);
                AnnotationNode multiple = annotation(field.visibleAnnotations, CONFIG + "$CompatHandlingContainer;");
                if (multiple != null) compat.addAll(value(multiple, "value", Collections.<AnnotationNode>emptyList()));
                TOGGLES.add(
                    new Toggle(source, value(options, "name", ""), value(name, "value", field.name), toggle, compat));
            }
        }
        return true;
    }

    private static AnnotationNode annotation(List<AnnotationNode> annotations, String descriptor) {
        if (annotations != null) for (AnnotationNode annotation : annotations) {
            if (annotation.desc.equals(descriptor)) return annotation;
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static <T> T value(AnnotationNode annotation, String name, T fallback) {
        if (annotation != null && annotation.values != null) for (int i = 0; i < annotation.values.size(); i += 2) {
            if (annotation.values.get(i)
                .equals(name)) return (T) annotation.values.get(i + 1);
        }
        return fallback;
    }

    public static void register(boolean late) {
        int phase = late ? 1 : 0;
        if (REGISTERED[phase]) return;
        REGISTERED[phase] = true;
        scan();
        try {
            if (!late) {
                for (File source : LoaderEnvironment.sources()) {
                    ContainerHandleURI container = new ContainerHandleURI(source.toURI());
                    if (container.getAttribute("MixinConnector") == null
                        && container.getAttribute("MixinConfigs") == null) continue;
                    Launch.classLoader.addURL(
                        source.toURI()
                            .toURL());
                    MixinBootstrap.getPlatform()
                        .addContainer(container);
                }
                for (Toggle toggle : TOGGLES) toggle.enqueue();
                TOGGLES.clear();
                CONFIG_FILES.clear();
            }
            if (LoaderEnvironment.hasMixinBooter()) return;
            Map<String, Object> existing = corePlugins();
            List<LoaderContract> providers = new ArrayList<>();
            List<IMixinConfigHijacker> hijackers = new ArrayList<>();
            if (!late) {
                for (Object plugin : existing.values()) {
                    if (plugin instanceof IEarlyMixinLoader) providers.add((IEarlyMixinLoader) plugin);
                    if (plugin instanceof IMixinConfigHijacker) hijackers.add((IMixinConfigHijacker) plugin);
                }
            } else {
                for (Map.Entry<String, File> entry : LATE_LOADERS.entrySet()) {
                    Launch.classLoader.addURL(
                        entry.getValue()
                            .toURI()
                            .toURL());
                    Object instance = existing.get(entry.getKey());
                    if (instance == null) {
                        Class<?> type = Class.forName(entry.getKey(), false, Launch.classLoader);
                        if (type.isInterface() || Modifier.isAbstract(type.getModifiers())) continue;
                        instance = type.getDeclaredConstructor()
                            .newInstance();
                    }
                    if (instance instanceof LoaderContract) providers.add((LoaderContract) instance);
                    if (instance instanceof IMixinConfigHijacker) hijackers.add((IMixinConfigHijacker) instance);
                }
                LATE_LOADERS.clear();
            }
            for (LoaderContract provider : providers) for (String config : provider.getMixinConfigs()) {
                Context context = new Context(config, MODS.keySet());
                MixinRegistry.enqueueMixin(late, config, () -> {
                    for (IMixinConfigHijacker hijacker : hijackers) if (hijacker.getHijackedMixinConfigs(context)
                        .contains(config)) return false;
                    if (!provider.shouldMixinConfigQueue(context)) return false;
                    provider.onMixinConfigQueued(context);
                    return true;
                });
            }
        } catch (Exception e) {
            throw new IllegalStateException(
                "Could not register " + (late ? "late" : "early") + " mixin configurations",
                e);
        }
    }

    private static Map<String, Object> corePlugins() throws Exception {
        Class<?> manager = Class.forName("net.minecraftforge.fml.relauncher.CoreModManager", false, Launch.classLoader);
        Field plugins = manager.getDeclaredField("loadPlugins");
        plugins.setAccessible(true);
        Map<String, Object> result = new LinkedHashMap<>();
        for (Object wrapper : (List<?>) plugins.get(null)) {
            Field plugin = wrapper.getClass()
                .getDeclaredField("coreModInstance");
            plugin.setAccessible(true);
            Object instance = plugin.get(wrapper);
            result.put(
                instance.getClass()
                    .getName(),
                instance);
        }
        return result;
    }

    private static boolean readBoolean(String file, String name, boolean fallback) throws IOException {
        String content = CONFIG_FILES.get(file);
        if (content == null) {
            Path path = new File(Launch.minecraftHome, "config/" + file + ".cfg").toPath();
            content = Files.isRegularFile(path) ? new String(Files.readAllBytes(path), StandardCharsets.UTF_8) : "";
            CONFIG_FILES.put(file, content);
        }
        java.util.regex.Matcher match = Pattern
            .compile(
                "(?m)^\\s*B:(?:\"" + Pattern.quote(name) + "\"|" + Pattern.quote(name) + ")\\s*=\\s*(true|false)\\s*$")
            .matcher(content);
        return match.find() ? Boolean.parseBoolean(match.group(1)) : fallback;
    }

    private static final class ModInfo {

        final String version;
        final String name;

        ModInfo(String version, String name) {
            this.version = version;
            this.name = name;
        }
    }

    private static final class Toggle {

        final File source;
        final String file;
        final String name;
        final AnnotationNode toggle;
        final List<AnnotationNode> compat;

        Toggle(File source, String file, String name, AnnotationNode toggle, List<AnnotationNode> compat) {
            this.source = source;
            this.file = file;
            this.name = name;
            this.toggle = toggle;
            this.compat = compat;
        }

        void enqueue() throws Exception {
            if (!readBoolean(file, name, value(toggle, "defaultValue", false))) return;
            boolean enabled = true;
            if (!readBoolean("fermiumbooter", "Override Mixin Config Compatibility Checks", false))
                for (AnnotationNode rule : compat) {
                    String id = value(rule, "modid", "");
                    ModInfo mod = MODS.get(id);
                    boolean matches = mod != null;
                    String targetName = value(rule, "modName", "");
                    String range = value(rule, "targetVersionRange", "");
                    if (matches && !targetName.isEmpty()) matches = targetName.equals(mod.name);
                    if (matches && !range.isEmpty()) {
                        if (mod.version == null) matches = false;
                        else if (!range.equals(mod.version)) {
                            try {
                                matches = VersionRange.createFromVersionSpec(range)
                                    .containsVersion(new DefaultArtifactVersion(mod.version));
                            } catch (InvalidVersionSpecificationException e) {
                                LOGGER.warn("Ignoring invalid mixin compatibility version range {} in {}", range, file);
                            }
                        }
                    }
                    if (matches != (boolean) value(rule, "desired", true)) {
                        if (value(rule, "warnIngame", true)) warningCount++;
                        boolean disable = value(rule, "disableMixin", true);
                        enabled &= !disable;
                        LOGGER.warn(
                            "Mixin option {} in {} {}: {} ({})",
                            name,
                            file,
                            disable ? "disabled" : "has a compatibility warning",
                            id,
                            value(rule, "reason", "Undefined"));
                    }
                }
            if (!enabled) return;
            Launch.classLoader.addURL(
                source.toURI()
                    .toURL());
            String early = value(toggle, "earlyMixin", "");
            String late = value(toggle, "lateMixin", "");
            if (!early.isEmpty()) MixinRegistry.enqueueMixin(false, early);
            if (!late.isEmpty()) MixinRegistry.enqueueMixin(true, late);
        }
    }

    public static ModMetadata adaptMetadata(ModMetadata metadata) {
        if (metadata != null) {
            replaceDependency(metadata.requiredMods);
            replaceDependency(metadata.dependencies);
        }
        return metadata;
    }

    public static Map<String, Object> adaptDescriptor(Map<String, Object> descriptor) {
        Object dependencies = descriptor.get("dependencies");
        if (!(dependencies instanceof String)) return descriptor;
        String original = (String) dependencies;
        String adapted = LoaderEnvironment.adaptDependencies(original);
        if (adapted.equals(original)) return descriptor;
        Map<String, Object> result = new HashMap<>(descriptor);
        result.put("dependencies", adapted);
        return result;
    }

    private static void replaceDependency(Collection<ArtifactVersion> dependencies) {
        boolean replaced = dependencies.removeIf(
            dependency -> (dependency.getLabel()
                .equals("mixinbooter") && !LoaderEnvironment.hasMixinBooter())
                || (dependency.getLabel()
                    .equals("fermiumbooter") && !LoaderEnvironment.hasFermiumBooter()));
        if (replaced) {
            dependencies.add(new net.minecraftforge.fml.common.versioning.DefaultArtifactVersion(Tags.MOD_ID, true));
        }
    }
}
