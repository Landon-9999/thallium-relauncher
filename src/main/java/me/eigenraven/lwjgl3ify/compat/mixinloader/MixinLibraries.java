package me.eigenraven.lwjgl3ify.compat.mixinloader;

import java.io.File;
import java.net.URL;
import java.util.zip.ZipFile;

import net.minecraft.launchwrapper.Launch;

import com.gtnewhorizons.retrofuturabootstrap.api.RetroFuturaBootstrap;

import me.eigenraven.lwjgl3ify.relauncher.ContainedLibraries;

public final class MixinLibraries {

    private static final String MIXIN_BOOTSTRAP = "org/spongepowered/asm/launch/MixinBootstrap.class";

    private MixinLibraries() {}

    public static void install() {
        try {
            // Establish the host's classloader boundary before any mod verifier can resolve Mixin types.
            for (String prefix : new String[] { "org.spongepowered.asm.service.", "org.spongepowered.asm.launch.",
                "org.spongepowered.asm.logging.", "org.spongepowered.asm.lib.", "org.spongepowered.asm.mixin.",
                "org.spongepowered.asm.util.", "org.objectweb.asm." }) {
                Launch.classLoader.addClassLoaderExclusion(prefix);
            }
            URL mixinBooter = null;
            URL fermiumBooter = null;
            boolean fermiumProvidesEngine = false;
            for (File source : LoaderEnvironment.sources()) {
                if (source.isDirectory()) continue;
                try (ZipFile zip = new ZipFile(source)) {
                    if (zip.getEntry(LoaderEnvironment.MIXIN_BOOTER_PLUGIN) != null) {
                        mixinBooter = source.toURI().toURL();
                    } else if (zip.getEntry("fermiumbooter/FermiumBooter.class") != null) {
                        fermiumBooter = source.toURI().toURL();
                        fermiumProvidesEngine = zip.getEntry(MIXIN_BOOTSTRAP) != null;
                    }
                }
            }
            if (fermiumBooter != null && !fermiumProvidesEngine) add(fermiumBooter);
            if (mixinBooter != null) add(mixinBooter);
            if (fermiumProvidesEngine) add(fermiumBooter);
            if (RetroFuturaBootstrap.API.compatClassLoader()
                .getResource(MIXIN_BOOTSTRAP) == null) addBundled("mixin");
            if (RetroFuturaBootstrap.API.compatClassLoader()
                .getResource("com/llamalad7/mixinextras/MixinExtrasBootstrap.class") == null) addBundled("mixinextras");
        } catch (Exception e) {
            throw new IllegalStateException("Could not install Mixin runtime libraries", e);
        }
    }

    private static void addBundled(String name) throws Exception {
        add(ContainedLibraries.resolve(RetroFuturaBootstrap.API.gameDirectory(), name).toUri().toURL());
    }

    private static void add(URL source) {
        RetroFuturaBootstrap.API.compatClassLoader()
            .addURL(source);
        Launch.classLoader.addURL(source);
    }
}
