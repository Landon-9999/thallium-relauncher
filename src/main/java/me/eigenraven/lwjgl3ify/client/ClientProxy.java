package me.eigenraven.lwjgl3ify.client;

import java.io.IOException;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiErrorScreen;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.FMLClientHandler;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import org.lwjglx.input.Keyboard;
import org.lwjglx.opengl.Display;

import me.eigenraven.lwjgl3ify.CommonProxy;
import me.eigenraven.lwjgl3ify.Lwjgl3ify;
import me.eigenraven.lwjgl3ify.Tags;
import me.eigenraven.lwjgl3ify.compat.mixinloader.MixinDiscovery;
import me.eigenraven.lwjgl3ify.core.Config;
import me.eigenraven.lwjgl3ify.relauncher.LaunchHistory;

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
        if (Boolean.getBoolean(LaunchHistory.TRACK_FIRST_MENU)) {
            MinecraftForge.EVENT_BUS.register(new FirstMenuTracker());
        }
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
        if (!Tags.MOD_ID.equals(event.getModID())) {
            return;
        }
        Config.config.save();
        Config.reloadConfigObject();
        Display.lwjgl3ify$updateRawMouseMode(Config.INPUT_RAW_MOUSE);
    }

    public static final class FirstMenuTracker {

        private GuiOpenEvent menuOpen;

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void onGuiOpen(GuiOpenEvent event) {
            if (event.getGui() instanceof GuiMainMenu && !FMLClientHandler.instance().isLoading()) {
                menuOpen = event;
            }
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void onGuiDrawn(GuiScreenEvent.DrawScreenEvent.Post event) {
            if (menuOpen == null || menuOpen.isCanceled() || menuOpen.getGui() != event.getGui()
                || event.getGui() instanceof GuiErrorScreen || FMLClientHandler.instance().hasError()) {
                return;
            }
            Minecraft minecraft = Minecraft.getMinecraft();
            if (minecraft.currentScreen != event.getGui()) return;
            MinecraftForge.EVENT_BUS.unregister(this);
            try {
                LaunchHistory.recordMenu(minecraft.gameDir.toPath());
            } catch (IOException | SecurityException e) {
                Lwjgl3ify.LOG.warn("Could not record reaching the main menu", e);
            }
        }
    }
}
