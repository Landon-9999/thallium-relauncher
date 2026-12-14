package me.eigenraven.lwjgl3ify.compat.mixinloader;

import java.io.File;
import java.net.URL;
import java.util.*;
import java.util.zip.ZipFile;

import net.minecraft.launchwrapper.Launch;

import me.eigenraven.lwjgl3ify.Tags;

public final class LoaderEnvironment {

    static final String FERMIUM_REGISTRY_API = "fermiumbooter/FermiumRegistryAPI.class";

    private static Boolean mixinBooter;
    private static Boolean fermiumBooter;
    private static Boolean modDiscoverer;

    private LoaderEnvironment() {}

    public static boolean hasMixinBooter() {
        if (mixinBooter == null) mixinBooter = hasPlugin("zone/rong/mixinbooter/MixinBooterPlugin.class");
        return mixinBooter;
    }

    public static boolean hasFermiumBooter() {
        if (fermiumBooter == null) fermiumBooter = hasPlugin(FERMIUM_REGISTRY_API);
        return fermiumBooter;
    }

    public static boolean hasNativeModDiscoverer() {
        if (modDiscoverer == null) modDiscoverer = hasPlugin("zone/rong/mixinbooter/service/ModDiscoverer.class");
        return modDiscoverer;
    }

    private static boolean hasPlugin(String resource) {
        String key = Tags.MOD_ID + ":loader:" + resource;
        Object cached = Launch.blackboard.get(key);
        if (cached instanceof Boolean) return (Boolean) cached;
        try {
            boolean present = Launch.classLoader.getResource(resource) != null;
            if (!present) for (File source : sources()) {
                if (source.isDirectory()) {
                    present = new File(source, resource).isFile();
                } else {
                    try (ZipFile zip = new ZipFile(source)) {
                        present = zip.getEntry(resource) != null;
                    }
                }
                if (present) break;
            }
            Launch.blackboard.put(key, present);
            return present;
        } catch (Exception e) {
            throw new IllegalStateException("Could not determine native mixin loader ownership", e);
        }
    }

    public static Set<File> sources() throws Exception {
        Set<File> sources = new LinkedHashSet<>();
        for (URL url : Launch.classLoader.getURLs()) {
            if (!url.getProtocol()
                .equals("file")) continue;
            File source = new File(url.toURI()).getCanonicalFile();
            if (source.isDirectory() || isArchive(source)) sources.add(source);
        }
        File home = Launch.minecraftHome != null ? Launch.minecraftHome
            : com.gtnewhorizons.retrofuturabootstrap.api.RetroFuturaBootstrap.API.gameDirectory()
                .toFile();
        File mods = new File(home, "mods");
        for (File folder : new File[] { mods, new File(mods, "1.12.2") }) {
            File[] jars = folder.listFiles(LoaderEnvironment::isArchive);
            if (jars == null) continue;
            Arrays.sort(jars);
            for (File jar : jars) sources.add(jar.getCanonicalFile());
        }
        return sources;
    }

    public static boolean contains(byte[] bytes, String text) {
        outer: for (int i = 0; i <= bytes.length - text.length(); i++) {
            for (int j = 0; j < text.length(); j++) if (bytes[i + j] != text.charAt(j)) continue outer;
            return true;
        }
        return false;
    }

    public static String adaptDependencies(String dependencies) {
        if (!LoaderEnvironment.hasMixinBooter())
            dependencies = dependencies.replaceAll("(?<=:)mixinbooter(?:@[^;]+)?(?=;|$)", Tags.MOD_ID);
        if (!LoaderEnvironment.hasFermiumBooter())
            dependencies = dependencies.replaceAll("(?<=:)fermiumbooter(?:@[^;]+)?(?=;|$)", Tags.MOD_ID);
        return dependencies;
    }

    private static boolean isArchive(File file) {
        return file.isFile() && (file.getName()
            .endsWith(".jar")
            || file.getName()
                .endsWith(".zip"));
    }
}
