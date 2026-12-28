package me.eigenraven.lwjgl3ify.relauncher;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.management.ManagementFactory;
import java.lang.management.RuntimeMXBean;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import net.minecraft.launchwrapper.ITweaker;
import net.minecraft.launchwrapper.Launch;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.fakelwjgl3ify.SafeRuntimeExit;
import net.minecraftforge.fml.relauncher.FMLLaunchHandler;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.SystemUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import me.eigenraven.lwjgl3ify.Tags;
import me.eigenraven.lwjgl3ify.startupdialog.StartupLoadingScreen;

public class Relauncher {

    static final Logger logger = LogManager.getLogger("Thallium Relauncher");
    static final String[] SYSTEM_PROPERTY_PREFIXES = new String[] { "java.", "os.", "path.", "file.", "line.", "user.",
        "native.", "com.sun.", "sun.", "awt.", };
    static final String[] RECOMMENDED_JAVA_ARGS = Tags.RECOMMENDED_JAVA_ARGS.split("\t");
    final Path mavenDownloadPath;
    final String[] args;
    final Downloader downloader;
    final RelauncherUserInterface gui;
    Path forgePatchesJarPath;

    @SuppressWarnings("unchecked")
    public static void relaunchBeforeCoremods() {
        if (FMLLaunchHandler.side()
            .isServer()) {
            throw new IllegalStateException("Launch servers through the Forge patches jar with modern Java.");
        }
        List<ITweaker> tweakers = (List<ITweaker>) Launch.blackboard.get("Tweaks");
        try {
            new Relauncher(
                tweakers.get(0)
                    .getLaunchArguments()).run();
        } catch (IOException e) {
            throw new RuntimeException("Could not start the modern-Java relauncher", e);
        }
        throw new IllegalStateException("Relauncher returned without transferring control");
    }

    public void runtimeExit(int exitCode) {
        SafeRuntimeExit.exitRuntime(exitCode);
    }

    public Relauncher(String[] args) {
        this.args = args;

        final String mavenDownloadRoot = System.getProperty("lwjgl3ify.relauncher.mavenDownloadRoot", "");
        final Path mavenDownloadPath;
        if (mavenDownloadRoot.isEmpty()) {
            mavenDownloadPath = UserStorage.cacheRoot().resolve("maven");
        } else {
            mavenDownloadPath = Paths.get(mavenDownloadRoot);
        }
        if (!Files.isDirectory(mavenDownloadPath)) {
            try {
                Files.createDirectories(mavenDownloadPath);
            } catch (IOException e) {
                logger.fatal("Could not create Maven download cache at {}", mavenDownloadPath, e);
                FMLCommonHandler.instance()
                    .exitJava(1, false);
            }
        }
        this.mavenDownloadPath = mavenDownloadPath;
        RelauncherConfig.load();

        this.gui = new RelauncherUserInterface(this);

        downloader = new Downloader(mavenDownloadPath);
    }

    public List<String> createClasspath() {
        final List<String> classpath = new ArrayList<>();
        try {
            forgePatchesJarPath = ContainedLibraries.resolve(RelauncherConfig.gameDirectory(), "forge-patches");
            classpath.add(forgePatchesJarPath.toString());
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        for (final Path cpFile : downloader.jarPaths()) {
            if (!Files.isRegularFile(cpFile)) {
                throw new IllegalStateException("Required library is missing: " + cpFile);
            }
            classpath.add(
                cpFile.toAbsolutePath()
                    .toString());
        }
        return classpath;
    }

    static String quoteArgFileEntry(String arg) {
        return '"' + arg.replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t")
            .replace("\f", "\\f") + '"';
    }

    static Charset argFileCharset() {
        final String jnuEncoding = System.getProperty("sun.jnu.encoding");
        if (jnuEncoding != null) {
            try {
                return Charset.forName(jnuEncoding);
            } catch (IllegalArgumentException e) {
                logger.warn(
                    "Unknown sun.jnu.encoding {}, using the default charset for the relaunch arg file",
                    jnuEncoding);
            }
        }
        return Charset.defaultCharset();
    }

     static void removeXmclLibraries(Map<String, String> environment) {
         String path = environment.get("LD_LIBRARY_PATH");
         if (path == null || !path.contains("/.mount_xmcl-")) return;

         Pattern xmcl = Pattern.compile("/(?:.*/)?\\.mount_xmcl-[^/]+/usr/lib/?");
         List<String> entries = new ArrayList<>(Arrays.asList(path.split("[:;]", -1)));
         if (!entries.removeIf(entry -> xmcl.matcher(entry).matches())) return;
         if (entries.isEmpty()) environment.remove("LD_LIBRARY_PATH");
         else environment.put("LD_LIBRARY_PATH", String.join(":", entries));
     }

    static long getCurrentPid() {
        final RuntimeMXBean runtime = ManagementFactory.getRuntimeMXBean();
        // getName is implemented to return getPid() + "@" + hostname
        final String combinedPidHostname = runtime.getName();
        final String[] parts = combinedPidHostname.split("@", 2);
        return Integer.parseInt(parts[0]);
    }

    public void run() throws IOException {
        gui.startSettingsIfNeeded();
        if (!gui.runClicked) {
            runtimeExit(0);
            return;
        }
        try {
            launch();
        } finally {
            StartupLoadingScreen.finish();
        }
    }

    private static boolean useLoadingPopup(RelauncherConfig.ConfigObject config) {
        if (config.showLogWindow && !config.forwardLogs) return false;
        if (!config.useRecommendedJvmFlags) {
            for (String option : config.customOptions) {
                if ("-Djava.awt.headless=true".equalsIgnoreCase(option)
                    || "-Dlwjgl3ify.startupDialog=false".equalsIgnoreCase(option)) return false;
            }
        }
        return true;
    }

    @SuppressWarnings("deprecation")
    private void launch() throws IOException {
        final String[] javas = RelauncherConfig.config.javaInstallationsCache;
        final int javaIdx = RelauncherConfig.config.javaInstallation;
        final String javaPath;
        if (javaIdx < 0 || javaIdx >= javas.length) {
            javaPath = SystemUtils.IS_OS_WINDOWS ? "javaw" : "java";
        } else {
            javaPath = javas[javaIdx];
        }
        if (!JvmLocator.isSupportedJavaExecutable(javaPath)) {
            throw new IOException("Selected Java executable is missing or is older than Java 25: " + javaPath);
        }

        if (useLoadingPopup(RelauncherConfig.config)) {
            StartupLoadingScreen.start(RelauncherConfig.gameDirectory().toFile(), javaPath);
        }
        downloader.loadTasks();
        final int dlTasks = downloader.remainingTasks();
        if (dlTasks > 0) {
            logger.info("We need to download {} libraries into the cache at {}", dlTasks, mavenDownloadPath);
            StartupLoadingScreen.pause();
            gui.downloadWithGui(downloader, javaPath);
            StartupLoadingScreen.resume();
        } else {
            logger.info("All libraries found in the cache at {}", mavenDownloadPath);
        }
        final String gamescope = Gamescope.executable(RelauncherConfig.config.useGamescope);
        final List<String> gamescopeOptions = gamescope.isEmpty() ? Collections.emptyList()
            : Gamescope.arguments(RelauncherConfig.config.gamescopeOptions);

        final List<String> cmd = new ArrayList<>();
        cmd.addAll(Arrays.asList(RECOMMENDED_JAVA_ARGS));
        cmd.addAll(RelauncherConfig.config.launchJvmArgs(SystemMemory.read()).arguments);
        cmd.add("-cp");
        cmd.add(StringUtils.join(createClasspath(), File.pathSeparatorChar));
        // Forward any custom system properties
        outer: for (final Map.Entry<Object, Object> prop : System.getProperties()
            .entrySet()) {
            if (prop.getKey() == null || prop.getValue() == null) {
                continue;
            }
            final String key = prop.getKey()
                .toString();
            for (final String systemPrefix : SYSTEM_PROPERTY_PREFIXES) {
                if (key.startsWith(systemPrefix)) {
                    continue outer;
                }
            }
            final String value = prop.getValue()
                .toString();
            cmd.add("-D" + key + "=" + value);
        }
        if (!LaunchHistory.hasReachedMenu(RelauncherConfig.gameDirectory())) {
            cmd.add("-D" + LaunchHistory.TRACK_FIRST_MENU + "=true");
        }
        cmd.add("-Dthallium.gamescope=" + !gamescope.isEmpty());
        if (!gamescope.isEmpty()) {
            String hostWayland = System.getenv("WAYLAND_DISPLAY");
            String hostX11 = System.getenv("DISPLAY");
            if (StringUtils.isNotEmpty(hostWayland)) cmd.add("-Dthallium.host.waylandDisplay=" + hostWayland);
            if (StringUtils.isNotEmpty(hostX11)) {
                cmd.add("-Dthallium.host.x11Display=" + hostX11);
                cmd.add("-Dthallium.host.xAuthority=" + StringUtils.defaultString(System.getenv("XAUTHORITY")));
            }
        }

        cmd.add("com.gtnewhorizons.retrofuturabootstrap.Main");

        cmd.add("--tweakClass");
        cmd.add("net.minecraftforge.fml.common.launcher.FMLTweaker");
        cmd.addAll(Arrays.asList(args));

        cmd.replaceAll(Relauncher::quoteArgFileEntry);
        final Charset charset = argFileCharset();
        final boolean forwardLogs = RelauncherConfig.config.forwardLogs;
        final ProcessBuilder pb = new ProcessBuilder().inheritIO();
        final List<String> bootstrapCmd = pb.command();
        StartupLoadingScreen.forwardTo(pb);
        if (SystemUtils.IS_OS_LINUX) removeXmclLibraries(pb.environment());
        if ((!forwardLogs || !gamescope.isEmpty()) && System.getenv("WAYLAND_DISPLAY") != null) {
            pb.environment().put("GDK_BACKEND", "wayland");
        }

        final Path argFile;
        if (forwardLogs) {
            configureForwarding(pb, javaPath, gamescope, gamescopeOptions);
            if (SystemUtils.IS_OS_LINUX) {
                logger.info("Replacing the launcher JVM with {}", bootstrapCmd.get(0));
                try {
                    LinuxExec.replace(pb, cmd, charset, !gamescope.isEmpty());
                } catch (IOException | LinkageError | SecurityException failure) {
                    logger.warn("Could not replace the launcher JVM; keeping it running to forward logs", failure);
                }
            }
            argFile = writeArguments(cmd, charset);
            bootstrapCmd.add("@" + argFile);
        } else {
            bootstrapCmd.add(javaPath);
            if (SystemUtils.IS_OS_MAC) bootstrapCmd.add("-XstartOnFirstThread");
            bootstrapCmd.add("-Xms16M");
            bootstrapCmd.add("-Xmx128M");
            bootstrapCmd.add("-XX:+UseSerialGC");
            bootstrapCmd.add("-Dthallium.gameDirectory=" + RelauncherConfig.gameDirectory().toAbsolutePath());
            bootstrapCmd.add("-cp");
            bootstrapCmd.add(forgePatchesJarPath + File.pathSeparator + relauncherJar());
            bootstrapCmd.add("me.eigenraven.lwjgl3ify.relauncherstub.RelauncherStubMain");
            bootstrapCmd.add(Long.toString(getCurrentPid()));
            bootstrapCmd.add(RelauncherConfig.config.showLogWindow ? "CONSOLE" : "FILE");
            bootstrapCmd.add(javaPath);
            argFile = writeArguments(cmd, charset);
            bootstrapCmd.add(argFile.toString());
            if (!gamescope.isEmpty()) {
                bootstrapCmd.add(gamescope);
                bootstrapCmd.addAll(gamescopeOptions);
            }
            pb.redirectOutput(ProcessBuilder.Redirect.PIPE);
        }
        logger.info("Starting relaunched process using args {}", bootstrapCmd);
        final Process p;
        try {
            p = pb.start();
        } catch (IOException failure) {
            Files.deleteIfExists(argFile);
            throw failure;
        }
        if (forwardLogs) {
            while (p.isAlive()) {
                try {
                    p.waitFor();
                    break;
                } catch (InterruptedException e) {
                    continue;
                }
            }
            try {
                Files.deleteIfExists(argFile);
            } catch (IOException e) {
                logger.warn("Could not delete temporary relaunch argument file {}", argFile, e);
            }
            runtimeExit(p.exitValue());
        } else {
            // Wait for the "quit" message from the child process
            final String signal;
            try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                signal = reader.readLine();
            }
            if (!"quit".equals(signal)) {
                final int stubExitCode;
                try {
                    stubExitCode = p.waitFor();
                } catch (InterruptedException e) {
                    Thread.currentThread()
                        .interrupt();
                    throw new IOException("Interrupted while starting relaunched process", e);
                }
                throw new IOException("Thallium Relauncher failed before starting the game, exit code " + stubExitCode);
            }
            runtimeExit(0);
        }
    }

    static void configureForwarding(ProcessBuilder builder, String javaPath, String gamescope, List<String> options) {
        List<String> command = builder.command();
        if (!gamescope.isEmpty()) {
            command.add(gamescope);
            command.addAll(options);
            command.add("--");
        }
        command.add(javaPath);
        String renderDocLibrary = System.getenv("LWJGL3IFY_RENDERDOC_LIBRARY");
        if ("1".equals(System.getenv("LWJGL3IFY_RENDERDOC")) && StringUtils.isNotBlank(renderDocLibrary)) {
            String existingPreload = builder.environment().get("LD_PRELOAD");
            builder.environment().put("LD_PRELOAD", StringUtils.isBlank(existingPreload) ? renderDocLibrary
                : renderDocLibrary + File.pathSeparator + existingPreload);
        }
    }

    private static Path relauncherJar() throws IOException {
        URL url = Relauncher.class.getProtectionDomain().getCodeSource().getLocation();
        while ("jar".equalsIgnoreCase(url.getProtocol())) {
            String str = url.toString();
            url = new URL(str.substring(4, str.lastIndexOf('!')));
        }
        try {
            return Paths.get(url.toURI());
        } catch (URISyntaxException e) {
            throw new IOException(e);
        }
    }

    private static Path writeArguments(List<String> arguments, Charset charset) throws IOException {
        Path file = Files.createTempFile("lwjgl3ify-relaunch-", ".arg");
        try {
            return Files.write(file, arguments, charset);
        } catch (IOException failure) {
            Files.deleteIfExists(file);
            throw failure;
        }
    }
}
