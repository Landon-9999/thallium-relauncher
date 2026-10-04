package me.eigenraven.lwjgl3ify.client;

import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import org.lwjglx.input.Keyboard;
import org.lwjglx.opengl.Display;

import me.eigenraven.lwjgl3ify.CommonProxy;
import me.eigenraven.lwjgl3ify.compat.mixinloader.MixinDiscovery;
import me.eigenraven.lwjgl3ify.core.Config;

public class ClientProxy extends CommonProxy {

    static final String javaVersion;
    static final String lwjglVersion = "LWJGL: " + org.lwjgl.Version.getVersion();
    private final String mixinWarning;

    static {
        String javaVersionRaw = "Java: " + System.getProperty("java.version");
        if (javaVersionRaw.length() > 32) {
            javaVersionRaw = javaVersionRaw.substring(0, 29) + "...";
        }
        javaVersion = javaVersionRaw;
    }

    public ClientProxy() {
        int warnings = MixinDiscovery.getWarningCount();
        mixinWarning = warnings > 0 ? "Thallium Relauncher: " + warnings + " mixin compatibility warning(s); see log."
            : null;
    }

    @Override
    public void runCompatHooks() {
        super.runCompatHooks();
        if (Config.DEBUG_REGISTER_OPENGL_LOGGER) {
            GLDebugLog.setupDebugMessageCallback();
        }
        // Populate keyboard-layout-dependent key lookup tables
        Keyboard.populateKeyLookupTables();
        MinecraftForge.EVENT_BUS.register(this);
    }

    @Override
    public void registerF3Handler() {
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    @SuppressWarnings("unused") // event handler
    public void onMixinWarningOverlayTextEvent(RenderGameOverlayEvent.Text event) {
        if (mixinWarning != null) event.getLeft()
            .add(mixinWarning);
    }

    @SubscribeEvent
    @SuppressWarnings("unused") // event handler
    public void onRenderGameOverlayTextEvent(RenderGameOverlayEvent.Text event) {
        if (Minecraft.getMinecraft().gameSettings.showDebugInfo
            && event.getType() == RenderGameOverlayEvent.ElementType.TEXT) {
            if (Config.SHOW_LWJGL_VERSION) {
                event.getRight()
                    .add(
                        Math.min(
                            3,
                            event.getRight()
                                .size()),
                        lwjglVersion);
            }
            if (Config.SHOW_JAVA_VERSION) {
                event.getRight()
                    .add(
                        Math.min(
                            3,
                            event.getRight()
                                .size()),
                        javaVersion);
            }
        }
    }

    @SubscribeEvent
    @SuppressWarnings("unused") // event handler
    public void onConfigChange(final ConfigChangedEvent.OnConfigChangedEvent event) {
        if (!event.getModID()
            .equals("lwjgl3ify")) {
            return;
        }
        Config.config.save();
        Config.reloadConfigObject();
        Display.lwjgl3ify$updateRawMouseMode(Config.INPUT_RAW_MOUSE);
    }
}
