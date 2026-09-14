package me.eigenraven.lwjgl3ify.compat.mixinloader;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import net.minecraft.launchwrapper.Launch;
import net.minecraftforge.fml.common.ModMetadata;
import net.minecraftforge.fml.common.versioning.ArtifactVersion;
import net.minecraftforge.fml.common.versioning.DefaultArtifactVersion;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;

import com.google.common.io.ByteStreams;

import fermiumbooter.FermiumRegistryAPI;

public final class FermiumBridge {

    private static final boolean[] REGISTERED = new boolean[2];
    private static final String LEGACY = "zone/rong/mixinbooter/";

    private FermiumBridge() {}

    public static void register(boolean late) {
        int phase = late ? 1 : 0;
        if (REGISTERED[phase]) return;
        REGISTERED[phase] = true;
        try {
            Map<String, Object> existing = corePlugins();
            if (!late) {
                List<LoaderContract> providers = new ArrayList<>();
                List<IMixinConfigHijacker> hijackers = new ArrayList<>();
                for (Object plugin : existing.values()) {
                    if (plugin instanceof IEarlyMixinLoader) providers.add((IEarlyMixinLoader) plugin);
                    if (plugin instanceof IMixinConfigHijacker) hijackers.add((IMixinConfigHijacker) plugin);
                }
                enqueue(false, providers, hijackers);
                return;
            }
            Set<File> sources = new LinkedHashSet<>();
            for (URL url : Launch.classLoader.getURLs()) {
                if (url.getProtocol()
                    .equals("file")) sources.add(new File(url.toURI()).getCanonicalFile());
            }
            File mods = new File(Launch.minecraftHome, "mods");
            for (File folder : new File[] { mods, new File(mods, "1.12.2") }) {
                File[] jars = folder.listFiles(
                    file -> file.isFile() && (file.getName()
                        .endsWith(".jar")
                        || file.getName()
                            .endsWith(".zip")));
                if (jars != null) for (File jar : jars) sources.add(jar.getCanonicalFile());
            }
            Map<String, File> candidates = new TreeMap<>();
            for (File source : sources) discover(source, late, candidates);
            List<LoaderContract> providers = new ArrayList<>();
            List<IMixinConfigHijacker> hijackers = new ArrayList<>();
            for (Map.Entry<String, File> entry : candidates.entrySet()) {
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
            enqueue(late, providers, hijackers);
        } catch (Exception e) {
            throw new IllegalStateException(
                "Could not bridge " + (late ? "late" : "early") + " mixin loaders to FermiumBooter",
                e);
        }
    }

    public static void enqueue(boolean late, Collection<? extends LoaderContract> providers,
        Collection<? extends IMixinConfigHijacker> hijackers) {
        for (LoaderContract provider : providers) {
            for (String config : provider.getMixinConfigs()) {
                Context context = new Context(config, Collections.emptySet());
                FermiumRegistryAPI.enqueueMixin(late, config, () -> {
                    for (IMixinConfigHijacker hijacker : hijackers) {
                        if (hijacker.getHijackedMixinConfigs(context)
                            .contains(config)) return false;
                    }
                    if (!provider.shouldMixinConfigQueue(context)) return false;
                    provider.onMixinConfigQueued(context);
                    return true;
                });
            }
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

    private static void discover(File source, boolean late, Map<String, File> candidates) throws Exception {
        if (source.isDirectory()) {
            try (Stream<Path> paths = Files.walk(source.toPath())) {
                for (Path path : (Iterable<Path>) paths.filter(
                    p -> p.toString()
                        .endsWith(".class"))::iterator) {
                    discoverClass(Files.readAllBytes(path), source, late, candidates);
                }
            }
        } else if (source.isFile() && (source.getName()
            .endsWith(".jar")
            || source.getName()
                .endsWith(".zip"))) {
                    try (ZipFile zip = new ZipFile(source)) {
                        Enumeration<? extends ZipEntry> entries = zip.entries();
                        while (entries.hasMoreElements()) {
                            ZipEntry entry = entries.nextElement();
                            if (!entry.getName()
                                .endsWith(".class") || entry.getName()
                                    .startsWith("META-INF/"))
                                continue;
                            try (InputStream input = zip.getInputStream(entry)) {
                                discoverClass(ByteStreams.toByteArray(input), source, late, candidates);
                            }
                        }
                    }
                }
    }

    private static void discoverClass(byte[] bytes, File source, boolean late, Map<String, File> candidates) {
        if (!new String(bytes, StandardCharsets.ISO_8859_1).contains(LEGACY)) return;
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        if (node.interfaces.contains(LEGACY + (late ? "ILateMixinLoader" : "IEarlyMixinLoader"))
            || (late && node.visibleAnnotations != null
                && node.visibleAnnotations.stream()
                    .anyMatch(a -> a.desc.equals("L" + LEGACY + "MixinLoader;")))) {
            candidates.put(node.name.replace('/', '.'), source);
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
        String adapted = original.replaceAll("(?<=:)mixinbooter(?:@[^;]+)?(?=;|$)", "fermiumbooter");
        if (adapted.equals(original)) return descriptor;
        Map<String, Object> result = new HashMap<>(descriptor);
        result.put("dependencies", adapted);
        return result;
    }

    private static void replaceDependency(Collection<ArtifactVersion> dependencies) {
        if (dependencies.removeIf(
            dependency -> dependency.getLabel()
                .equals("mixinbooter"))) {
            dependencies.add(new DefaultArtifactVersion("fermiumbooter", true));
        }
    }
}
