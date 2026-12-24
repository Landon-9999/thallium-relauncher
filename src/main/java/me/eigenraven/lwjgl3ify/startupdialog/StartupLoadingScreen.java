package me.eigenraven.lwjgl3ify.startupdialog;

import java.io.File;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.LogManager;

import me.eigenraven.lwjgl3ify.relauncher.ContainedLibraries;
import me.eigenraven.lwjgl3ify.relauncher.JvmLocator;

public final class StartupLoadingScreen {

    private static final String SESSION = "LWJGL3IFY_LOADING_SCREEN";
    private static Path directory;

    private StartupLoadingScreen() {}

    public static boolean enabled() {
        return System.getenv("LWJGL3IFY_CONSOLE_GATE") == null && !Boolean.getBoolean("java.awt.headless")
            && !"false".equalsIgnoreCase(System.getProperty("lwjgl3ify.startupDialog"));
    }

    public static synchronized void forwardTo(ProcessBuilder builder) {
        if (directory != null) builder.environment().put(SESSION, directory.toString());
        else if (!enabled()) builder.environment().put(SESSION, "");
    }

    public static synchronized void takeOver(long pid) {
        String session = System.getenv(SESSION);
        if (session == null || session.isEmpty()) return;
        directory = Paths.get(session);
        setState("starting " + pid);
    }

    public static synchronized void start(File gameDirectory) {
        if (directory != null) return;
        String session = System.getenv(SESSION);
        if (session == null) {
            start(gameDirectory, null);
        } else if (!session.isEmpty()) {
            directory = Paths.get(session);
            if (!enabled()) {
                finish();
            } else if (Files.exists(directory.resolve("pending"))) {
                finish();
                start(gameDirectory, null);
            } else {
                resume();
            }
        }
    }

    public static synchronized void start(File gameDirectory, String java) {
        if (directory != null || !enabled()) return;
        String arch = java == null ? System.getProperty("os.arch") : JvmLocator.architecture(java);
        String platform = StartupWarningDialog.platform(System.getProperty("os.name"), arch);
        ProcessBuilder builder = new ProcessBuilder();
        if (platform == null || !StartupWarningDialog.configureDisplay(builder, platform)) return;
        Path temporary = null;
        try {
            temporary = Files.createTempDirectory("lwjgl3ify-loading-screen-");
            Path state = temporary.resolve("state");
            if (java != null) Files.createFile(temporary.resolve("pending"));
            Files.write(state, ((java == null ? "loading " : "starting ") + pid()).getBytes(StandardCharsets.UTF_8));
            List<String> command = new ArrayList<>();
            command.add(java != null ? java
                : Paths.get(System.getProperty("java.home"), "bin", platform.startsWith("windows") ? "java.exe" : "java")
                    .toString());
            if (platform.startsWith("macos")) command.add("-XstartOnFirstThread");
            command.add("-cp");
            command.add(ContainedLibraries.dialogClasspath(gameDirectory.toPath(), platform));
            command.add("me.eigenraven.lwjgl3ify.startupdialog.LoadingScreenMain");
            command.add(state.toString());
            Path log = gameDirectory.toPath()
                .resolve("logs/startup-dialog.log");
            Files.createDirectories(log.getParent());
            Process helper = builder.command(command).redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.appendTo(log.toFile()))
                .start();
            adopt(temporary, helper);
        } catch (Exception | LinkageError e) {
            LogManager.getLogger("Thallium Relauncher/Loading Screen")
                .warn("Could not display loading screen; continuing startup", e);
            if (temporary != null) deleteDirectory(temporary);
        }
    }

    public static synchronized void adopt(Path session, Process helper) {
        directory = session;
        Thread cleanup = new Thread(() -> {
            try {
                helper.waitFor();
                if (!Files.exists(session.resolve("pending"))) deleteDirectory(session);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, "Thallium loading screen cleanup");
        cleanup.setDaemon(true);
        cleanup.start();
    }

    public static synchronized void pause() {
        if (directory != null) setState("paused " + pid());
    }

    public static synchronized void resume() {
        if (directory != null) setState("loading " + pid());
    }

    public static synchronized void finish() {
        if (directory == null) return;
        deleteDirectory(directory);
        directory = null;
    }

    private static String pid() {
        return ManagementFactory.getRuntimeMXBean().getName().split("@", 2)[0];
    }

    private static void setState(String state) {
        Path destination = directory.resolve("state");
        if (!Files.isRegularFile(destination)) return;
        Path temporary = directory.resolve("state.tmp");
        try {
            Files.write(temporary, state.getBytes(StandardCharsets.UTF_8));
            Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (NoSuchFileException closed) {
            return;
        } catch (IOException failure) {
            System.err.println("Could not update loading screen: " + failure);
        }
    }

    private static void deleteDirectory(Path path) {
        try {
            Files.deleteIfExists(path.resolve("state.tmp"));
            Files.deleteIfExists(path.resolve("state"));
            Files.deleteIfExists(path.resolve("pending"));
            Files.deleteIfExists(path);
        } catch (Exception ignored) {}
    }
}
