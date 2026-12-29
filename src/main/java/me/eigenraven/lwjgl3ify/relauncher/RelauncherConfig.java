package me.eigenraven.lwjgl3ify.relauncher;

import java.io.BufferedWriter;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFileAttributeView;
import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;

import net.minecraft.launchwrapper.Launch;

import org.apache.commons.lang3.SystemUtils;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

public class RelauncherConfig {

    private static final int CURRENT_CONFIG_VERSION = 2;
    static final int AVAILABLE_PROCESSORS = Runtime.getRuntime().availableProcessors();
    private static final String CONFIG_FILE = "thalliumrelauncher.json";

    public enum GCOption {

        G1GC,
        ZGC,
        Shenandoah,
        GenerationalShenandoah,
        Custom
    }

    public static class ConfigObject {

        public ConfigObject() {}

        // Basic
        public int configVersion = CURRENT_CONFIG_VERSION;
        public String[] javaInstallationsCache = new String[0];
        public int javaInstallation = 0;
        public int minMemoryMB = 1024;
        public int maxMemoryMB = 4096;
        public boolean inheritLauncherXmx = true;
        public int recommendedMinMemoryMB = 0;
        public int recommendedMemoryMB = 0;
        public boolean hidePackMinimumWarning = false;
        public int estimatedMemoryOverheadMB = 1024;
        public boolean showMemoryBar = false;
        public boolean useRecommendedJvmFlags = true;
        public GCOption garbageCollector = GCOption.G1GC;
        public String[] customOptions = new String[0];
        public boolean hideSettingsOnLaunch = false;
        public boolean skipWelcomeAfterFirstSuccessfulLaunch = false;
        public String welcomeMessage = "";
        public boolean useGamescope = false;
        public String gamescopeOptions = "";
        // Advanced
        public boolean forwardLogs = SystemUtils.IS_OS_LINUX;
        public boolean deduplicateJvmOptions = true;
        public boolean recordJfr = false;
        public boolean showLogWindow = true;
        public boolean allowDebugger = false;
        public boolean waitForDebugger = false;
        public boolean mixinDebug = false;
        public boolean mixinDebugExport = false;
        public boolean mixinDebugCount = false;
        public boolean fmlDebugAts = false;
        public boolean rfbDumpClasses = false;
        public boolean rfbDumpPerTransformer = false;

        public void setCustomOptionsFromQuotedString(final String input) {
            customOptions = JvmFlags.parseOptions(input);
        }

        public String customOptionsToQuotedString() {
            final StringBuilder out = new StringBuilder();
            for (final String arg : this.customOptions) {
                final String escaped = arg.replace("\\", "\\\\")
                    .replace("\"", "\\\"");
                if (escaped.chars()
                    .anyMatch(Character::isWhitespace)) {
                    out.append('"');
                    out.append(escaped);
                    out.append('"');
                } else {
                    out.append(escaped);
                }
                out.append('\n');
            }
            return out.toString();
        }

        public JvmFlags.EffectiveArguments effectiveJvmArguments() {
            final List<String> additional = new ArrayList<>();
            String java = javaInstallation >= 0 && javaInstallation < javaInstallationsCache.length
                ? javaInstallationsCache[javaInstallation]
                : "";
            int major = JvmLocator.javaMajor(java);
            if (allowDebugger) {
                additional.add(
                    "-agentlib:jdwp=transport=dt_socket,server=y,suspend=" + (waitForDebugger ? 'y' : 'n')
                        + ",address=5005");
            }
            if (mixinDebug) {
                additional.add("-Dmixin.debug=true");
            }
            if (mixinDebugExport) {
                additional.add("-Dmixin.debug.export=true");
            }
            if (mixinDebugCount) {
                additional.add("-Dmixin.debug.countInjections=true");
            }
            if (fmlDebugAts) {
                additional.add("-Dfml.debugAccessTransformer=true");
            }
            if (rfbDumpClasses) {
                additional.add("-Drfb.dumpLoadedClasses=true");
            }
            if (rfbDumpPerTransformer) {
                additional.add("-Drfb.dumpLoadedClassesPerTransformer=true");
            }
            JvmFlags.EffectiveArguments effective = JvmFlags.resolve(
                major,
                minMemoryMB,
                maxMemoryMB,
                garbageCollector.name(),
                useRecommendedJvmFlags,
                AVAILABLE_PROCESSORS,
                recommendedMinMemoryMB,
                () -> JvmLocator.supportsGenerationalShenandoah(java),
                deduplicateJvmOptions,
                recordJfr,
                customOptions,
                additional);
            JvmLocator.checkJvmFlags(java, JvmFlags.managedArguments(effective.arguments));
            return effective;
        }

        private int warningMinimumMiB() {
            return hidePackMinimumWarning ? 0 : recommendedMinMemoryMB;
        }

        boolean belowPackMinimum() {
            int minimum = warningMinimumMiB();
            if (minimum <= 0) return false;
            long maximum = useRecommendedJvmFlags ? maxMemoryMB * JvmFlags.MIB
                : JvmFlags.maximumBytes(maxMemoryMB, customOptions);
            return SystemMemory.belowPackMinimum(maximum, minimum);
        }

        JvmFlags.EffectiveArguments launchJvmArgs(SystemMemory memory) {
            JvmFlags.EffectiveArguments effective = effectiveJvmArguments();
            String error = memory.launchMemoryError(effective, overheadBytes(), RelauncherConfig::label);
            if (!error.isEmpty()) throw new IllegalArgumentException(error);
            return effective;
        }

        SystemMemory.LaunchReview reviewLaunch() throws IOException {
            SystemMemory memory = SystemMemory.read();
            JvmFlags.EffectiveArguments effective = launchJvmArgs(memory);
            if (useGamescope) {
                Gamescope.arguments(gamescopeOptions);
                Gamescope.executable(true);
            }
            return memory.launchConfirmation(effective, overheadBytes(), warningMinimumMiB(), recommendedMemoryMB,
                RelauncherConfig::label);
        }

        private long overheadBytes() {
            return Math.max(0, estimatedMemoryOverheadMB) * JvmFlags.MIB;
        }
    }

    public static ConfigObject config = new ConfigObject();
    private static final Gson gson = new GsonBuilder().setPrettyPrinting()
        .create();

    private static String label(String key) {
        return ResourceBundle.getBundle(TranslationsBundle.class.getName()).getString(key);
    }

    static Path gameDirectory() {
        return Launch.minecraftHome == null ? Paths.get(".") : Launch.minecraftHome.toPath();
    }

    public static void load() {
        final Path configPath = gameDirectory().resolve("config")
            .resolve(CONFIG_FILE);
        JsonObject stored = null;

        if (Files.exists(configPath)) {
            try {
                final String configContents = new String(Files.readAllBytes(configPath), StandardCharsets.UTF_8);
                stored = new JsonParser().parse(configContents)
                    .getAsJsonObject();
                config = gson.fromJson(stored, ConfigObject.class);
                migrate(stored, config);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        } else {
            config = new ConfigObject();
        }

        if (config.inheritLauncherXmx && !hasValue(stored, "maxMemoryMB")) {
            int maximum = JvmFlags.launcherHeapMiB(
                ManagementFactory.getRuntimeMXBean().getInputArguments(), false, config.maxMemoryMB);
            if (maximum > 512) config.maxMemoryMB = maximum;
            if (!hasValue(stored, "minMemoryMB")) {
                config.minMemoryMB = Math.min(config.minMemoryMB, config.maxMemoryMB);
            }
        }

        if (config.javaInstallationsCache.length > 0) {
            config.javaInstallation = Math
                .max(0, Math.min(config.javaInstallation, config.javaInstallationsCache.length - 1));
        }

        save();
    }

    private static boolean hasValue(JsonObject stored, String key) {
        return stored != null && stored.has(key) && !stored.get(key).isJsonNull();
    }

    public static void migrate(JsonObject stored, ConfigObject loaded) {
        if (hasValue(stored, "garbageCollector") && "GenerationalZGC".equals(stored.get("garbageCollector").getAsString())) {
            loaded.garbageCollector = GCOption.ZGC;
        }
        if (!hasValue(stored, "useRecommendedJvmFlags") && (hasValue(stored, "minMemoryMB")
            || hasValue(stored, "maxMemoryMB") || hasValue(stored, "garbageCollector")
            || hasValue(stored, "customOptions"))) {
            loaded.useRecommendedJvmFlags = false;
        }
        loaded.configVersion = CURRENT_CONFIG_VERSION;
    }

    public static void save() {
        save(config);
    }

    static void save(ConfigObject settings) {
        writeJson(gameDirectory().resolve("config").resolve(CONFIG_FILE), settings);
    }

    public static void writeJson(Path path, Object settings) {
        try {
            writeConfig(path, StandardCharsets.UTF_8, writer -> gson.toJson(settings, writer));
        } catch (IOException e) {
            throw new RuntimeException("Could not save " + path + ": " + e.getMessage(), e);
        }
    }

    interface ConfigWriter {
        void write(BufferedWriter writer) throws IOException;
    }

    static void writeConfig(Path path, Charset encoding, ConfigWriter contents) throws IOException {
        path = path.toAbsolutePath();
        PosixFileAttributeView permissions = null;
        if (Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
            path = path.toRealPath();
            if (!Files.isWritable(path)) throw new IOException("The file is not writable.");
            permissions = Files.getFileAttributeView(path, PosixFileAttributeView.class);
        } else {
            Files.createDirectories(path.getParent());
        }
        Path temp = Files.createTempFile(path.getParent(), "thalliumrelauncher-", ".tmp");
        try {
            try (BufferedWriter writer = Files.newBufferedWriter(temp, encoding)) {
                contents.write(writer);
            }
            if (permissions != null) Files.setPosixFilePermissions(temp, permissions.readAttributes().permissions());
            try {
                Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
