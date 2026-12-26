package me.eigenraven.lwjgl3ify.rfb;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import net.minecraft.launchwrapper.Launch;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.google.common.base.Throwables;
import com.gtnewhorizons.retrofuturabootstrap.api.PluginContext;
import com.gtnewhorizons.retrofuturabootstrap.api.RetroFuturaBootstrap;
import com.gtnewhorizons.retrofuturabootstrap.api.RfbClassTransformer;
import com.gtnewhorizons.retrofuturabootstrap.api.RfbPlugin;

import me.eigenraven.lwjgl3ify.Tags;
import me.eigenraven.lwjgl3ify.relauncher.JvmFlags;
import me.eigenraven.lwjgl3ify.rfb.entry.ServerMain;
import me.eigenraven.lwjgl3ify.rfb.transformers.*;
import me.eigenraven.lwjgl3ify.rfb.transformers.mod.*;

public class Lwjgl3ifyRfbPlugin implements RfbPlugin {

    @Override
    public void onConstruction(@NotNull PluginContext ctx) {
        verifyJavaVersion();
        java.io.File gameDirectory = RetroFuturaBootstrap.API.gameDirectory()
            .toFile();
        boolean server = ServerMain.isServerLaunch((java.util.List<?>) Launch.blackboard.get("TweakClasses"));
        if (!server) {
            Launch.classLoader.addClassLoaderExclusion("me.eigenraven.lwjgl3ify.startupdialog.");
            Launch.classLoader.addClassLoaderExclusion("me.eigenraven.lwjgl3ify.client.ClientShutdown");
            me.eigenraven.lwjgl3ify.client.ClientShutdown.install();
            me.eigenraven.lwjgl3ify.startupdialog.StartupLoadingScreen.start(gameDirectory);
        }
        Launch.classLoader.addClassLoaderExclusion("me.eigenraven.lwjgl3ify.redirects.ForgeBinPatches");
        me.eigenraven.lwjgl3ify.compat.mixinloader.MixinLibraries.install();
        Launch.classLoader.addClassLoaderExclusion("me.eigenraven.lwjgl3ify.rfb.EarlyConfig");
        Launch.blackboard.put(Tags.MOD_ID + ":rfb-booted", Boolean.TRUE);
        try {
            @SuppressWarnings("unchecked")
            final Class<EarlyConfig> earlyConfig = (Class<EarlyConfig>) Class
                .forName("me.eigenraven.lwjgl3ify.rfb.EarlyConfig");
            MethodHandles.lookup()
                .findStatic(earlyConfig, "load", MethodType.methodType(void.class))
                .invokeExact();
        } catch (Throwable e) {
            throw Throwables.propagate(e);
        }
        java.util.Set<String> warnings = ModCompatibilityWarnings.collect(gameDirectory, Launch.classLoader.getURLs());
        if (!warnings.isEmpty()) {
            String message = "Mod compatibility warnings:\n - " + String.join("\n - ", warnings);
            org.apache.logging.log4j.LogManager.getLogger("Thallium Relauncher/Compatibility")
                .warn(message);
            if (!server) {
                signalConsole("warning");
                me.eigenraven.lwjgl3ify.startupdialog.StartupLoadingScreen.pause();
                if (!me.eigenraven.lwjgl3ify.startupdialog.StartupWarningDialog.show(gameDirectory, message)) {
                    signalConsole("exited");
                    System.exit(0);
                    return;
                }
                me.eigenraven.lwjgl3ify.startupdialog.StartupLoadingScreen.resume();
            }
        }
        signalConsole("ready");
        Launch.classLoader.addClassLoaderExclusion("org.openjdk.nashorn");
        Launch.classLoader.addClassLoaderExclusion("jakarta.xml.bind.");
        Launch.classLoader.addClassLoaderExclusion("org.glassfish.jaxb.");
        Launch.classLoader.addClassLoaderExclusion("com.sun.istack.");
        Launch.classLoader.addTransformerExclusion("org.lwjgl.");
        Launch.classLoader.addTransformerExclusion("org.lwjglx.");

        // TODO: Look into why these get loaded with LWJGL3ify
        // Unload classes which shouldn't be loaded on serverside
        if (server) {
            Launch.classLoader.addClassLoaderExclusion("landmaster.plustic.api.Toggle$Gui");
        }
    }

    @Override
    public @NotNull RfbClassTransformer @Nullable [] makeEarlyTransformers() {
        return new RfbClassTransformer[] { new PatchyBootstrapTransformer() };
    }

    @Override
    public @NotNull RfbClassTransformer @Nullable [] makeTransformers() {
        return new RfbClassTransformer[] { new LwjglRedirectTransformer(), new LwjglJniTransformer(),
            new ExtensibleEnumTransformer(),
            new UnfinalizeObjectHoldersTransformer(), new ForgePatchTransformer(), new LagGogglesTransformer(),
            new EnderCoreTransformer(), new ZenUtilsTransformer(), new LPTransformer(), new ChiselAndBitsTransformer(),
            new AllASMTransformer(), new LadyLibTransformer(), new MixinBooterBridgeTransformer(),
            new MixinCandidateFilterTransformer(),
            new MixinCompatibilityDefaultsTransformer(),
            new MouseTweaksTransformer() };
    }

    private static void signalConsole(String state) {
        String gate = System.getenv("LWJGL3IFY_CONSOLE_GATE");
        if (gate == null) return;
        try {
            java.nio.file.Files
                .write(java.nio.file.Paths.get(gate), state.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (java.io.IOException failure) {
            org.apache.logging.log4j.LogManager.getLogger("Thallium Relauncher")
                .warn("Could not signal startup console", failure);
        }
    }

    private void verifyJavaVersion() {
        if (!Boolean.getBoolean("lwjgl3ify.skipjavacheck")) {
            final String specVer = System.getProperty("java.specification.version");
            if (Integer.parseInt(specVer) < JvmFlags.MIN_JAVA_MAJOR)
                throw new IllegalStateException("Thallium Relauncher requires Java 25 or newer; found " + specVer);
        }
    }
}
