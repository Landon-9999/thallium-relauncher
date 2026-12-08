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
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import net.minecraft.launchwrapper.ITweaker;
import net.minecraft.launchwrapper.Launch;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.fakelwjgl3ify.SafeRuntimeExit;
import net.minecraftforge.fml.relauncher.FMLLaunchHandler;

import org.apache.commons.codec.digest.DigestUtils;
import org.apache.commons.io.IOUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.SystemUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import me.eigenraven.lwjgl3ify.Tags;

public class Relauncher {

    static final Logger logger = LogManager.getLogger("Thallium Relauncher");
    static final String[] SYSTEM_PROPERTY_PREFIXES = new String[] { "java.", "os.", "path.", "file.", "line.", "user.",
        "native.", "com.sun.", "sun.", "awt.", };
    static final String[] RECOMMENDED_JAVA_ARGS = Tags.RECOMMENDED_JAVA_ARGS.split("\t");
    final Path osCache;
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

        final String userHome = System.getProperty("user.home");
        final String system = System.getProperty("os.name")
            .toLowerCase();
        Path cacheDir;
        try {
            if (system.contains("win")) {
                String temp = System.getenv("TEMP");
                String localAppData = System.getenv("LOCALAPPDATA");
                if (temp != null) {
                    cacheDir = Paths.get(temp, "lwjgl3ify");
                } else if (localAppData != null) {
                    cacheDir = Paths.get(localAppData, "Temp", "lwjgl3ify");
                } else {
                    cacheDir = Paths.get(userHome, "AppData", "Local", "Temp", "lwjgl3ify");
                }
            } else if (system.contains("mac")) {
                cacheDir = Paths.get(userHome, "Library", "Caches", "lwjgl3ify");
            } else {
                String xdgCacheHome = System.getenv("XDG_CACHE_HOME");
                if (xdgCacheHome == null) {
                    cacheDir = Paths.get(userHome, ".cache", "lwjgl3ify");
                } else {
                    cacheDir = Paths.get(xdgCacheHome, "lwjgl3ify");
                }
            }
        } catch (InvalidPathException e) {
            if (system.contains("win")) {
                cacheDir = Paths.get(userHome, "AppData", "Local", "Temp", "lwjgl3ify");
            } else {
                cacheDir = Paths.get(userHome, ".cache", "lwjgl3ify");
            }
            logger.warn(
                "Thallium Relauncher could not create its cache path. TEMP or LOCALAPPDATA may be set incorrectly. Using the default cache location: {}",
                cacheDir,
                e);
        }
        osCache = cacheDir;

        final String mavenDownloadRoot = System.getProperty("lwjgl3ify.relauncher.mavenDownloadRoot", "");
        final Path mavenDownloadPath;
        if (mavenDownloadRoot.isEmpty()) {
            mavenDownloadPath = osCache.resolve("maven");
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
            // Extract RFB&libraries jar
            final byte[] forgePatchesData = IOUtils.toByteArray(
                Objects.requireNonNull(
                    Relauncher.class.getResourceAsStream("forgePatches.zip"),
                    "missing bundled forgePatches jar"));
            final String forgePatchesDigest = DigestUtils.sha256Hex(forgePatchesData);
            final Path jarsDir = mavenDownloadPath.getParent()
                .resolve("jars");
            Files.createDirectories(jarsDir);
            final Path jarFile = jarsDir.resolve("forgePatches-" + forgePatchesDigest + ".jar");
            if (!Files.exists(jarFile)) {
                logger.info("Extracting bundled early classpath libraries to {}", jarFile);
                Files.write(jarFile, forgePatchesData, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            } else {
                logger.info("Using previously extracted bundled early classpath libraries from {}", jarFile);
            }
            classpath.add(jarFile.toString());
            this.forgePatchesJarPath = jarFile;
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

    private static long getCurrentPid() {
        final RuntimeMXBean runtime = ManagementFactory.getRuntimeMXBean();
        // getName is implemented to return getPid() + "@" + hostname
        final String combinedPidHostname = runtime.getName();
        final String[] parts = combinedPidHostname.split("@", 2);
        return Integer.parseInt(parts[0]);
    }

    @SuppressWarnings("deprecation")
    public void run() throws IOException {
        gui.startSettingsIfNeeded();
        if (!gui.runClicked) {
            runtimeExit(0);
            return;
        }
        final String[] javas = RelauncherConfig.config.javaInstallationsCache;
        final int javaIdx = RelauncherConfig.config.javaInstallation;
        final String javaPath;
        if (javaIdx < 0 || javaIdx >= javas.length) {
            javaPath = SystemUtils.IS_OS_WINDOWS ? "javaw" : "java";
        } else {
            javaPath = javas[javaIdx];
        }
        if (!JvmLocator.isSupportedJavaExecutable(javaPath)) {
            throw new IOException("Selected Java executable is missing or is older than Java 21: " + javaPath);
        }

        downloader.loadTasks();
        final int dlTasks = downloader.remainingTasks();
        if (dlTasks > 0) {
            logger.info("We need to download {} libraries into the cache at {}", dlTasks, mavenDownloadPath);
            gui.downloadWithGui(downloader, javaPath);
        } else {
            logger.info("All libraries found in the cache at {}", mavenDownloadPath);
        }
        final String gamescope = Gamescope.executable(RelauncherConfig.config.useGamescope);
        final List<String> gamescopeOptions = gamescope.isEmpty() ? java.util.Collections.emptyList()
            : Gamescope.arguments(RelauncherConfig.config.gamescopeOptions);

        URL myJarUrl = Relauncher.class.getProtectionDomain()
            .getCodeSource()
            .getLocation();
        // In case of broken LW-like classloaders that pass in jar: urls as the code source
        while ("jar".equalsIgnoreCase(myJarUrl.getProtocol())) {
            final String str = myJarUrl.toString();
            myJarUrl = new URL(str.substring(4, str.lastIndexOf('!')));
        }
        final Path myJarPath;
        try {
            myJarPath = Paths.get(myJarUrl.toURI());
        } catch (URISyntaxException e) {
            throw new RuntimeException(e);
        }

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
        if (RelauncherConfig.config.skipWelcomeAfterFirstSuccessfulLaunch
            && !LaunchHistory.hasReachedMenu(RelauncherConfig.gameDirectory())) {
            cmd.add("-D" + LaunchHistory.TRACK_FIRST_MENU + "=true");
        }
        if (!gamescope.isEmpty()) {
            String hostWayland = System.getenv("WAYLAND_DISPLAY");
            if (StringUtils.isNotEmpty(hostWayland)) {
                cmd.add("-Dthallium.loadingPopup.waylandDisplay=" + hostWayland);
            }
        }

        cmd.add("com.gtnewhorizons.retrofuturabootstrap.Main");

        cmd.add("--tweakClass");
        cmd.add("net.minecraftforge.fml.common.launcher.FMLTweaker");
        cmd.addAll(Arrays.asList(args));

        final List<String> bootstrapCmd = new ArrayList<>();

        final Path argFile = Files.createTempFile("lwjgl3ify-relaunch-", ".arg");
        Files.write(
            argFile,
            cmd.stream()
                .map(Relauncher::quoteArgFileEntry)
                .collect(Collectors.toList()),
            argFileCharset());

        final boolean forwardDirectly = RelauncherConfig.config.forwardLogs && gamescope.isEmpty();
        bootstrapCmd.add(javaPath);
        if (forwardDirectly) {
            bootstrapCmd.add("@" + argFile);
        } else {
            if (SystemUtils.IS_OS_MAC) bootstrapCmd.add("-XstartOnFirstThread");
            bootstrapCmd.add("-Xms16M");
            bootstrapCmd.add("-Xmx128M");
            bootstrapCmd.add("-XX:+UseSerialGC");
            bootstrapCmd.add("-cp");
            bootstrapCmd.add(forgePatchesJarPath + File.pathSeparator + myJarPath);
            bootstrapCmd.add("me.eigenraven.lwjgl3ify.relauncherstub.RelauncherStubMain");
            bootstrapCmd.add(Long.toString(getCurrentPid()));
            bootstrapCmd.add(RelauncherConfig.config.forwardLogs ? "FORWARD"
                : RelauncherConfig.config.showLogWindow ? "CONSOLE" : "FILE");
            bootstrapCmd.add(javaPath);
            bootstrapCmd.add(argFile.toString());
            if (!gamescope.isEmpty()) {
                bootstrapCmd.add(gamescope);
                bootstrapCmd.addAll(gamescopeOptions);
            }
        }

        final ProcessBuilder pb = new ProcessBuilder(bootstrapCmd);
        if (!forwardDirectly && System.getenv("WAYLAND_DISPLAY") != null) {
            pb.environment()
                .put("GDK_BACKEND", "wayland");
        }
        if (forwardDirectly) {
            final String renderDocLibrary = System.getenv("LWJGL3IFY_RENDERDOC_LIBRARY");
            if ("1".equals(System.getenv("LWJGL3IFY_RENDERDOC")) && StringUtils.isNotBlank(renderDocLibrary)) {
                final String existingPreload = pb.environment().get("LD_PRELOAD");
                pb.environment().put("LD_PRELOAD",
                    StringUtils.isBlank(existingPreload) ? renderDocLibrary
                        : renderDocLibrary + File.pathSeparator + existingPreload);
            }
        }
        pb.inheritIO();
        if (!RelauncherConfig.config.forwardLogs) {
            pb.redirectOutput(ProcessBuilder.Redirect.PIPE);
        }
        logger.info("Starting relaunched process using args {}", bootstrapCmd);
        final Process p = pb.start();
        if (RelauncherConfig.config.forwardLogs) {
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
}
