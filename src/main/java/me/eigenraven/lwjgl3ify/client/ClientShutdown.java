package me.eigenraven.lwjgl3ify.client;

import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Toolkit;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import net.minecraftforge.fml.common.fakelwjgl3ify.SafeRuntimeExit;

import org.apache.logging.log4j.LogManager;

import com.sun.jna.Callback;
import com.sun.jna.Function;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;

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
    }

    public static void watchGamescopeDisplays(long glfwDisplay) {
        if (GraphicsEnvironment.isHeadless()) return;
        if (!"sun.awt.X11.XToolkit".equals(Toolkit.getDefaultToolkit().getClass().getName())) return;
        try {
            Class.forName("sun.awt.X11.XSystemTrayPeer", true, null);
        } catch (ClassNotFoundException unavailable) {
            LogManager.getLogger("Thallium Relauncher").debug("Cannot preinitialize X11 tray atoms on this JDK", unavailable);
        }
        try {
            GraphicsDevice screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice();
            long awtDisplay = (long) screen.getClass().getMethod("getDisplay").invoke(screen);
            X11.watch(awtDisplay, glfwDisplay);
        } catch (ReflectiveOperationException | LinkageError unavailable) {
            LogManager.getLogger("Thallium Relauncher").warn("Cannot handle Gamescope X11 disconnects", unavailable);
        }
    }

    private static final class X11 {

        private static final NativeLibrary LIBRARY = NativeLibrary.getInstance("X11");
        private static final Function UNLOCK = LIBRARY.getFunction("XUnlockDisplay");
        private static final ExitHandler ON_DISCONNECT = (display, data) -> {
            UNLOCK.invokeInt(new Object[] { display });
            Runnable action = shutdownAction;
            if (action != null) action.run();
        };

        private interface ExitHandler extends Callback {
            void invoke(Pointer display, Pointer data);
        }

        private static void watch(long awtDisplay, long glfwDisplay) {
            Function setHandler = LIBRARY.getFunction("XSetIOErrorExitHandler");
            setHandler.invokeVoid(new Object[] { new Pointer(awtDisplay), ON_DISCONNECT, null });
            setHandler.invokeVoid(new Object[] { new Pointer(glfwDisplay), ON_DISCONNECT, null });
        }
    }
}
