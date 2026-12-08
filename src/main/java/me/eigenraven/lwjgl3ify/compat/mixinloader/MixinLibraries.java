package me.eigenraven.lwjgl3ify.compat.mixinloader;

import java.io.File;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipFile;

import net.minecraft.launchwrapper.Launch;

import com.gtnewhorizons.retrofuturabootstrap.api.RetroFuturaBootstrap;

public final class MixinLibraries {

    private MixinLibraries() {}

    public static void install() {
        try {
            // Establish the host's classloader boundary before any mod verifier can resolve Mixin types.
            for (String prefix : new String[] { "org.spongepowered.asm.service.", "org.spongepowered.asm.launch.",
                "org.spongepowered.asm.logging.", "org.spongepowered.asm.lib.", "org.spongepowered.asm.mixin.",
                "org.spongepowered.asm.util.", "org.objectweb.asm." }) {
                Launch.classLoader.addClassLoaderExclusion(prefix);
            }
            File mixinBooter = null;
            File fermiumBooter = null;
            for (File source : LoaderEnvironment.sources()) {
                if (source.isDirectory()) continue;
                try (ZipFile zip = new ZipFile(source)) {
                    if (zip.getEntry("zone/rong/mixinbooter/MixinBooterPlugin.class") != null) mixinBooter = source;
                    if (zip.getEntry(LoaderEnvironment.FERMIUM_REGISTRY_API) != null) fermiumBooter = source;
                }
            }
            // MixinBooter's engine implements its native extension APIs. Never shadow it with the fallback engine.
            if (mixinBooter != null) add(
                mixinBooter.toURI()
                    .toURL());
            if (fermiumBooter != null) add(
                fermiumBooter.toURI()
                    .toURL());
            if (mixinBooter == null && fermiumBooter == null) addBundled("mixin");
            if (RetroFuturaBootstrap.API.compatClassLoader()
                .getResource("com/llamalad7/mixinextras/MixinExtrasBootstrap.class") == null) addBundled("mixinextras");
        } catch (Exception e) {
            throw new IllegalStateException("Could not install Mixin runtime libraries", e);
        }
    }

    private static void addBundled(String name) throws Exception {
        try (InputStream input = MixinLibraries.class.getResourceAsStream("/META-INF/lwjgl3ify/" + name + ".bin")) {
            if (input == null) throw new IllegalStateException("Missing bundled Mixin library: " + name);
            Path library = Files.createTempFile("lwjgl3ify-" + name + "-", ".jar");
            library.toFile()
                .deleteOnExit();
            Files.copy(input, library, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            add(
                library.toUri()
                    .toURL());
        }
    }

    private static void add(URL source) {
        RetroFuturaBootstrap.API.compatClassLoader()
            .addURL(source);
        Launch.classLoader.addURL(source);
    }
}
