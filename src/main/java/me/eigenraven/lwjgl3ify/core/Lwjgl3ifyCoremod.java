package me.eigenraven.lwjgl3ify.core;

import java.util.Map;

import net.minecraft.launchwrapper.Launch;
import net.minecraft.launchwrapper.LaunchClassLoader;
import net.minecraftforge.fml.relauncher.IFMLLoadingPlugin;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import fermiumbooter.FermiumRegistryAPI;
import me.eigenraven.lwjgl3ify.rfb.EarlyConfig;

@IFMLLoadingPlugin.MCVersion("1.12.2")
@IFMLLoadingPlugin.SortingIndex(Integer.MAX_VALUE - 2)
public class Lwjgl3ifyCoremod implements IFMLLoadingPlugin {

    public static final Logger LOGGER = LogManager.getLogger("Thallium Relauncher/Coremod");

    public Lwjgl3ifyCoremod() {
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
        if (Launch.blackboard.get("lwjgl3ify:rfb-booted") != Boolean.TRUE) {
            return;
        }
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
    public void injectData(Map<String, Object> data) {}

    @Override
    public String getAccessTransformerClass() {
        return null;
    }

    private static void registerMixinConfigs() {
        FermiumRegistryAPI.enqueueMixin(
            false,
            "distanthorizons.default.mixin.json",
            () -> shouldEnableDistantHorizonsMixin("distanthorizons.default.mixin.json"));
        FermiumRegistryAPI.enqueueMixin(
            false,
            "distanthorizons.mod.mixin.json",
            () -> shouldEnableDistantHorizonsMixin("distanthorizons.mod.mixin.json"));
        FermiumRegistryAPI.enqueueMixin(
            false,
            "DistantHorizons.default.mixins.json",
            () -> shouldEnableDistantHorizonsMixin("DistantHorizons.default.mixins.json"));
        FermiumRegistryAPI.enqueueMixin(
            false,
            "DistantHorizons.iris.mixins.json",
            () -> shouldEnableDistantHorizonsMixin("DistantHorizons.iris.mixins.json")
                && Launch.classLoader.getResource("net/irisshaders/iris/api/v0/IrisApi.class") == null);
        FermiumRegistryAPI.enqueueMixin(
            true,
            "DistantHorizons.gregtech.mixins.json",
            () -> shouldEnableDistantHorizonsMixin("DistantHorizons.gregtech.mixins.json")
                && FermiumRegistryAPI.isModPresent("gregtech"));
        FermiumRegistryAPI.enqueueMixin(
            true,
            "DistantHorizons.lumenized.mixins.json",
            () -> shouldEnableDistantHorizonsMixin("DistantHorizons.lumenized.mixins.json")
                && FermiumRegistryAPI.isModPresent("lumenized"));
        FermiumRegistryAPI.enqueueMixin(false, "mixins.lwjgl3ify.early.json");
        FermiumRegistryAPI.enqueueMixin(
            false,
            "mixins.lwjgl3ify.early.stb_tex.json",
            () -> shouldEnableStbMixin(Config.MIXIN_STBI_TEXTURE_LOADING, "texture loading"));
        FermiumRegistryAPI.enqueueMixin(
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
        if (FermiumRegistryAPI.isModPresent("vintagefix")) {
            LOGGER.warn("VintageFix loaded! STB {} mixin will NOT be loaded", name);
            return false;
        }
        LOGGER.info("{} STB {} mixin", configured ? "Enabling" : "Disabling", name);
        return configured;
    }

    private static boolean shouldEnableDistantHorizonsMixin(String config) {
        return EarlyConfig.DISTANT_HORIZONS_COMPAT && FermiumRegistryAPI.isModPresent("distanthorizons")
            && Launch.classLoader.getResource(config) != null;
    }

    private static void enqueueLateMixin(String modId, String config) {
        FermiumRegistryAPI.enqueueMixin(true, config, () -> FermiumRegistryAPI.isModPresent(modId));
    }
}
