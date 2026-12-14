package me.eigenraven.lwjgl3ify.core;

import java.util.Map;

import net.minecraft.launchwrapper.Launch;
import net.minecraft.launchwrapper.LaunchClassLoader;
import net.minecraftforge.fml.relauncher.IFMLLoadingPlugin;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import me.eigenraven.lwjgl3ify.Tags;
import me.eigenraven.lwjgl3ify.compat.mixinloader.MixinRegistry;
import me.eigenraven.lwjgl3ify.compat.mixinloader.MixinRuntime;
import me.eigenraven.lwjgl3ify.relauncher.Relauncher;
import me.eigenraven.lwjgl3ify.rfb.EarlyConfig;

@IFMLLoadingPlugin.MCVersion("1.12.2")
@IFMLLoadingPlugin.SortingIndex(-1)
public class Lwjgl3ifyCoremod implements IFMLLoadingPlugin {

    public static final Logger LOGGER = LogManager.getLogger("Thallium Relauncher/Coremod");

    public Lwjgl3ifyCoremod() {
        if (Launch.blackboard.get(Tags.MOD_ID + ":rfb-booted") != Boolean.TRUE) {
            Relauncher.relaunchBeforeCoremods();
        }
        try {
            LaunchClassLoader launchLoader = (LaunchClassLoader) getClass().getClassLoader();
            launchLoader.addClassLoaderExclusion("org.hotswap.agent");
            launchLoader.addClassLoaderExclusion("org.lwjglx.debug");
        } catch (ClassCastException e) {
            LOGGER.warn(
                "Unsupported launch class loader type " + getClass().getClassLoader()
                    .getClass(),
                e);
        }
        Config.loadConfig();
        registerMixinConfigs();
        LateInit.lateConstruct();
    }

    @Override
    public String[] getASMTransformerClass() {
        return new String[0];
    }

    @Override
    public String getModContainerClass() {
        return null;
    }

    @Override
    public String getSetupClass() {
        return null;
    }

    @Override
    public void injectData(Map<String, Object> data) {
        // Let Forge classify booter tweaker jars before Mixin force-loads their mod containers.
        MixinRuntime.bootstrap();
        MixinRuntime.loadEarly();
    }

    @Override
    public String getAccessTransformerClass() {
        return null;
    }

    private static void registerMixinConfigs() {
        MixinRegistry.enqueueMixin(
            false,
            "distanthorizons.default.mixin.json",
            () -> shouldEnableDistantHorizonsMixin("distanthorizons.default.mixin.json"));
        MixinRegistry.enqueueMixin(
            false,
            "distanthorizons.mod.mixin.json",
            () -> shouldEnableDistantHorizonsMixin("distanthorizons.mod.mixin.json"));
        MixinRegistry.enqueueMixin(false, "mixins.lwjgl3ify.early.json");
        MixinRegistry.enqueueMixin(
            false,
            "mixins.lwjgl3ify.early.stb_tex.json",
            () -> shouldEnableStbMixin(Config.MIXIN_STBI_TEXTURE_LOADING, "texture loading"));
        MixinRegistry.enqueueMixin(
            false,
            "mixins.lwjgl3ify.early.stb_stitch.json",
            () -> shouldEnableStbMixin(Config.MIXIN_STBI_TEXTURE_STITCHING, "texture stitching"));

        enqueueLateMixin("custommainmenu", "mixins.lwjgl3ify.late.cmm.json");
        enqueueLateMixin("solarflux", "mixins.lwjgl3ify.late.sfr.json");
        enqueueLateMixin("plustic", "mixins.lwjgl3ify.late.plustic.json");
        enqueueLateMixin("logisticspipes", "mixins.lwjgl3ify.late.lp.json");
        enqueueLateMixin("athenaeum", "mixins.lwjgl3ify.late.athenaeum.json");
        enqueueLateMixin("gravisuite", "mixins.lwjgl3ify.late.gravisuite.json");
    }

    private static boolean shouldEnableStbMixin(boolean configured, String name) {
        if (MixinRegistry.isModPresent("vintagefix")) {
            LOGGER.warn("VintageFix loaded! STB {} mixin will NOT be loaded", name);
            return false;
        }
        LOGGER.info("{} STB {} mixin", configured ? "Enabling" : "Disabling", name);
        return configured;
    }

    private static boolean shouldEnableDistantHorizonsMixin(String config) {
        return EarlyConfig.DISTANT_HORIZONS_COMPAT && MixinRegistry.isModPresent("distanthorizons")
            && Launch.classLoader.getResource(config) != null;
    }

    private static void enqueueLateMixin(String modId, String config) {
        MixinRegistry.enqueueMixin(true, config, () -> MixinRegistry.isModPresent(modId));
    }
}
