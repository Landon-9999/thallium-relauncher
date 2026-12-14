package me.eigenraven.lwjgl3ify.client;

 import java.awt.GraphicsEnvironment;
 import java.awt.Toolkit;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import net.minecraftforge.fml.common.fakelwjgl3ify.SafeRuntimeExit;

public final class ClientShutdown {

    private static volatile Runnable shutdownAction;

    private ClientShutdown() {}

    public static void install() {
        String request = System.getenv("LWJGL3IFY_SHUTDOWN_REQUEST");
        if (request == null) return;
        Path file = Paths.get(request);
        Thread listener = new Thread(() -> {
            while (!Files.exists(file)) {
                try {
                    Thread.sleep(100);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
            Runnable action = shutdownAction;
            if (action == null) SafeRuntimeExit.exitRuntime(0);
            else action.run();
        }, "Minecraft shutdown requests");
        listener.setDaemon(true);
        listener.start();
    }

    public static void bind(Runnable action) {
        shutdownAction = action;
         if (System.getenv("GAMESCOPE_WAYLAND_DISPLAY") == null || GraphicsEnvironment.isHeadless()) return;
         if (!"sun.awt.X11.XToolkit".equals(Toolkit.getDefaultToolkit().getClass().getName())) return;
         try {
             Class.forName("sun.awt.X11.XSystemTrayPeer", true, null);
         } catch (ClassNotFoundException unavailable) {
             org.apache.logging.log4j.LogManager.getLogger("Thallium Relauncher")
                 .debug("Cannot preinitialize X11 tray atoms on this JDK", unavailable);
         }
    }
}
