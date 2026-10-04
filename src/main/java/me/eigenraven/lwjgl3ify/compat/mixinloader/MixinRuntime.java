package me.eigenraven.lwjgl3ify.compat.mixinloader;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;

import org.spongepowered.asm.launch.MixinBootstrap;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.transformer.ext.Extensions;

import com.llamalad7.mixinextras.MixinExtrasBootstrap;

public final class MixinRuntime {

    private static boolean earlyLoaded;
    private static boolean lateLoaded;

    private MixinRuntime() {}

    public static void bootstrap() {
        MixinBootstrap.init();
        MixinExtrasBootstrap.init();
    }

    public static void loadEarly() {
        if (earlyLoaded) return;
        earlyLoaded = true;
        MixinDiscovery.register(false);
        MixinRegistry.apply(false);
        if (!LoaderEnvironment.hasMixinBooter() && !LoaderEnvironment.hasFermiumBooter()) {
            MixinBootstrap.getPlatform()
                .inject();
        }
    }

    public static void beforeModConstruction() {
        try {
            Loader loader = Loader.instance();
            for (ModContainer mod : loader.getActiveModList()) loader.getModClassLoader()
                .addFile(mod.getSource());
            loadLate();
        } catch (Exception e) {
            throw new IllegalStateException("Could not load late mixins before mod construction", e);
        }
    }

    public static void loadLate() {
        if (lateLoaded) return;
        lateLoaded = true;
        MixinDiscovery.register(true);
        MixinRegistry.apply(true);
        // Late configs must be prepared even when Mixin is already in the DEFAULT phase.
        try {
            Object transformer = MixinEnvironment.getCurrentEnvironment()
                .getActiveTransformer();
            Field processorField = transformer.getClass()
                .getDeclaredField("processor");
            processorField.setAccessible(true);
            Object processor = processorField.get(transformer);
            Field extensionsField = processor.getClass()
                .getDeclaredField("extensions");
            extensionsField.setAccessible(true);
            Method select = processor.getClass()
                .getDeclaredMethod("selectConfigs", MixinEnvironment.class);
            select.setAccessible(true);
            select.invoke(processor, MixinEnvironment.getCurrentEnvironment());
            Method prepare = processor.getClass()
                .getDeclaredMethod("prepareConfigs", MixinEnvironment.class, Extensions.class);
            prepare.setAccessible(true);
            prepare.invoke(processor, MixinEnvironment.getCurrentEnvironment(), extensionsField.get(processor));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Unsupported Mixin runtime for late configuration loading", e);
        }
    }
}
