package me.eigenraven.lwjgl3ify.startupdialog;

import java.io.File;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.apache.logging.log4j.LogManager;

public final class StartupLoadingScreen {

    private static Path directory;

    private StartupLoadingScreen() {}

    public static synchronized void start(File gameDirectory) {
        if (directory != null || Boolean.getBoolean("java.awt.headless")) return;
        String platform = StartupWarningDialog.platform(System.getProperty("os.name"), System.getProperty("os.arch"));
        if (platform == null || (platform.startsWith("linux") && !StartupWarningDialog.hasDisplay())) return;
        Path temporary = null;
        try {
            temporary = Files.createTempDirectory("lwjgl3ify-loading-screen-");
            Path uiJar = temporary.resolve("startup-dialog.jar");
            Path swtJar = temporary.resolve("swt.jar");
            StartupWarningDialog.extract("startup-dialog.zip", uiJar);
            StartupWarningDialog.extract("swt-" + platform + ".zip", swtJar);
            Path state = temporary.resolve("state");
            Files.write(state, "loading".getBytes(StandardCharsets.UTF_8));
            List<String> command = new ArrayList<>();
            command.add(
                Paths.get(System.getProperty("java.home"), "bin", platform.startsWith("windows") ? "java.exe" : "java")
                    .toString());
            if (platform.startsWith("macos")) command.add("-XstartOnFirstThread");
            command.add("-cp");
            command.add(uiJar + File.pathSeparator + swtJar);
            command.add("me.eigenraven.lwjgl3ify.startupdialog.LoadingScreenMain");
            command.add(state.toString());
            command.add(
                ManagementFactory.getRuntimeMXBean()
                    .getName()
                    .split("@", 2)[0]);
            Path log = gameDirectory.toPath()
                .resolve("logs/startup-dialog.log");
            Files.createDirectories(log.getParent());
            ProcessBuilder builder = new ProcessBuilder(command).redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.appendTo(log.toFile()));
            if (platform.startsWith("linux")) {
                String wayland = System.getProperty("thallium.loadingPopup.waylandDisplay");
                if (wayland != null && !wayland.isEmpty()) {
                    builder.environment().put("WAYLAND_DISPLAY", wayland);
                } else {
                    wayland = System.getenv("WAYLAND_DISPLAY");
                }
                builder.environment()
                    .put("GDK_BACKEND", wayland != null && !wayland.isEmpty() ? "wayland" : "x11");
            }
            Process helper = builder.start();
            directory = temporary;
            Path cleanupDirectory = temporary;
            Thread cleanup = new Thread(() -> {
                try {
                    helper.waitFor();
                } catch (InterruptedException e) {
                    Thread.currentThread()
                        .interrupt();
                } finally {
                    synchronized (StartupLoadingScreen.class) {
                        if (directory == cleanupDirectory) directory = null;
                    }
                    deleteDirectory(cleanupDirectory);
                }
            }, "Thallium loading screen cleanup");
            cleanup.setDaemon(true);
            cleanup.start();
            Runtime.getRuntime()
                .addShutdownHook(new Thread(() -> {
                    finish();
                    try {
                        if (!helper.waitFor(2, TimeUnit.SECONDS)) helper.destroyForcibly();
                    } catch (InterruptedException e) {
                        Thread.currentThread()
                            .interrupt();
                        helper.destroyForcibly();
                    } finally {
                        deleteDirectory(cleanupDirectory);
                    }
                }, "Thallium loading screen shutdown"));
        } catch (Exception | LinkageError e) {
            LogManager.getLogger("Thallium Relauncher/Loading Screen")
                .warn("Could not display loading screen; continuing startup", e);
            if (temporary != null) deleteDirectory(temporary);
        }
    }

    public static synchronized void pause() {
        setState("paused");
    }

    public static synchronized void resume() {
        setState("loading");
    }

    public static synchronized void finish() {
        setState("finished");
    }

    private static void setState(String state) {
        if (directory == null) return;
        try {
            Files.write(directory.resolve("state"), state.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            LogManager.getLogger("Thallium Relauncher/Loading Screen")
                .warn("Could not update loading screen", e);
        }
    }

    private static void deleteDirectory(Path path) {
        for (String name : new String[] { "state", "startup-dialog.jar", "swt.jar" }) {
            try {
                Files.deleteIfExists(path.resolve(name));
            } catch (Exception ignored) {}
        }
        try {
            Files.deleteIfExists(path);
        } catch (Exception ignored) {}
    }
}
