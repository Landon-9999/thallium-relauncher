package me.eigenraven.lwjgl3ify.client;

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
    }
}
