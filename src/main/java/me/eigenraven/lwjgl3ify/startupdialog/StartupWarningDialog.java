package me.eigenraven.lwjgl3ify.startupdialog;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.apache.logging.log4j.LogManager;

public final class StartupWarningDialog {

    private StartupWarningDialog() {}

    public static boolean show(File gameDirectory, String details) {
        if ("false".equalsIgnoreCase(System.getProperty("lwjgl3ify.startupDialog"))) return true;
        String platform = platform(System.getProperty("os.name"), System.getProperty("os.arch"));
        ProcessBuilder builder = new ProcessBuilder();
        if (platform == null || !configureDisplay(builder, platform)) return true;
        Path temporary = null;
        Process helper = null;
        try {
            temporary = Files.createTempDirectory("lwjgl3ify-startup-dialog-");
            Path uiJar = temporary.resolve("startup-dialog.jar");
            Path swtJar = temporary.resolve("swt.jar");
            extract("startup-dialog.zip", uiJar);
            extract("swt-" + platform + ".zip", swtJar);
            Path message = temporary.resolve("message.txt");
            Path ready = temporary.resolve("ready");
            Files.write(message, details.getBytes(StandardCharsets.UTF_8));
            Path log = gameDirectory.toPath()
                .resolve("logs/startup-dialog.log");
            Files.createDirectories(log.getParent());
            List<String> command = new ArrayList<>();
            command.add(
                Paths.get(System.getProperty("java.home"), "bin", platform.startsWith("windows") ? "java.exe" : "java")
                    .toString());
            if (platform.startsWith("macos")) command.add("-XstartOnFirstThread");
            command.add("-cp");
            command.add(uiJar + File.pathSeparator + swtJar);
            command.add("me.eigenraven.lwjgl3ify.startupdialog.StartupDialogMain");
            command.add(message.toString());
            command.add(new File(gameDirectory, "mods").getAbsolutePath());
            command.add(ready.toString());
            command.add(Locale.getDefault().toLanguageTag());
            helper = builder.command(command).redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.appendTo(log.toFile()))
                .start();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
            while (helper.isAlive() && !Files.exists(ready) && System.nanoTime() < deadline) {
                helper.waitFor(100, TimeUnit.MILLISECONDS);
            }
            if (!Files.exists(ready)) {
                helper.destroyForcibly();
                throw new IllegalStateException("Startup popup could not open; see " + log);
            }
            int result = helper.waitFor();
            if (result == 2) return false;
            if (result != 0)
                throw new IllegalStateException("Startup popup exited with code " + result + "; see " + log);
        } catch (InterruptedException e) {
            Thread.currentThread()
                .interrupt();
            LogManager.getLogger("Thallium Relauncher/Startup Dialog")
                .warn("Startup popup interrupted; compatibility warnings remain in the launcher log", e);
        } catch (Exception | LinkageError e) {
            LogManager.getLogger("Thallium Relauncher/Startup Dialog")
                .warn("Could not display startup popup; continuing with compatibility warnings in the launcher log", e);
        } finally {
            if (helper != null && helper.isAlive()) helper.destroyForcibly();
            if (temporary != null) {
                for (String name : new String[] { "ready", "message.txt", "startup-dialog.jar", "swt.jar" }) {
                    try {
                        Files.deleteIfExists(temporary.resolve(name));
                    } catch (Exception ignored) {}
                }
                try {
                    Files.deleteIfExists(temporary);
                } catch (Exception ignored) {}
            }
        }
        return true;
    }

    public static String platform(String osName, String architecture) {
        String os = osName.toLowerCase(Locale.ROOT);
        String arch = architecture.toLowerCase(Locale.ROOT);
        String suffix = arch.equals("amd64") || arch.equals("x86_64") ? "x86_64"
            : arch.equals("aarch64") || arch.equals("arm64") ? "aarch64" : null;
        if (suffix == null) return null;
        if (os.contains("linux")) return "linux-" + suffix;
        if (os.contains("mac")) return "macos-" + suffix;
        if (os.contains("windows") && suffix.equals("x86_64")) return "windows-" + suffix;
        return null;
    }

    public static boolean configureDisplay(ProcessBuilder builder, String platform) {
        if (!platform.startsWith("linux")) return true;
        Map<String, String> env = builder.environment();
        String hostWayland = System.getProperty("thallium.loadingPopup.waylandDisplay");
        if (nonempty(hostWayland)) env.put("WAYLAND_DISPLAY", hostWayland);
        boolean wayland = nonempty(env.get("WAYLAND_DISPLAY"));
        boolean x11 = nonempty(env.get("DISPLAY"));
        if (!wayland && !x11) return false;
        env.put("GDK_BACKEND", wayland ? (x11 ? "wayland,x11" : "wayland") : "x11");
        return true;
    }

    private static boolean nonempty(String value) {
        return value != null && !value.isEmpty();
    }

    static void extract(String resource, Path destination) throws Exception {
        try (InputStream input = StartupWarningDialog.class.getResourceAsStream(resource)) {
            if (input == null) throw new IllegalStateException("Missing bundled popup resource: " + resource);
            Files.copy(input, destination);
        }
    }
}
