package me.eigenraven.lwjgl3ify.relauncher;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryUsage;
import java.lang.reflect.Field;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.ResourceBundle;
import java.util.concurrent.TimeUnit;

import net.minecraftforge.common.config.ConfigCategory;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

import me.eigenraven.lwjgl3ify.core.Config;
import me.eigenraven.lwjgl3ify.startupdialog.StartupLoadingScreen;
import me.eigenraven.lwjgl3ify.startupdialog.StartupWarningDialog;

public final class SwtSettingsBridge {

    private SwtSettingsBridge() {}

    static Boolean show(String launchError, boolean reachedMenu, SystemMemory.LaunchReview savedReview) {
        Path directory = null;
        Process helper = null;
        boolean opened = false;
        boolean detached = false;
        try {
            RelauncherConfig.ConfigObject config = RelauncherConfig.config;
            List<Path> installs = new ArrayList<>(config.javaInstallationsCache.length);
            for (String path : config.javaInstallationsCache) installs.add(Paths.get(path));
            String java = config.javaInstallationsCache[config.javaInstallation];
            String platform = StartupWarningDialog.platform(System.getProperty("os.name"), JvmLocator.architecture(java));
            ProcessBuilder builder = new ProcessBuilder();
            if (platform == null || !StartupWarningDialog.configureDisplay(builder, platform)) return null;
            directory = Files.createTempDirectory("lwjgl3ify-settings-");
            Properties initial = snapshot(config);
            initial.setProperty("launcherPid", Long.toString(Relauncher.getCurrentPid()));
            initial.setProperty("loadingPopup", Boolean.toString(StartupLoadingScreen.enabled()));
            initial.setProperty("launchError", launchError);
            initial.setProperty("reachedMenu", Boolean.toString(reachedMenu));
            if (savedReview != null && (savedReview.lowerMemory || savedReview.belowMinimum))
                initial.setProperty("reviewSavedMemory", "true");
            Config.loadConfig();
            ConfigCategory window = Config.config.getCategory(Config.CATEGORY_WINDOW);
            for (Property property : window.values()) {
                if (property.getType() == Property.Type.BOOLEAN)
                    initial.setProperty("window." + property.getName(), Boolean.toString(property.getBoolean()));
            }
            setInstalls(initial, installs, java);
            ResourceBundle translations = ResourceBundle
                .getBundle("me.eigenraven.lwjgl3ify.relauncher.TranslationsBundle");
            for (String key : translations.keySet()) initial.setProperty("label." + key, translations.getString(key));
            if (platform.startsWith("windows")) initial.setProperty("forwardLogsWarning", forwardingWarning(translations));
            write(directory.resolve("initial"), initial);
            List<String> command = new ArrayList<>();
            command.add(java);
            command.add("-Duser.home=" + System.getProperty("user.home"));
            if (platform.startsWith("macos")) command.add("-XstartOnFirstThread");
            command.add("-cp");
            command.add(ContainedLibraries.dialogClasspath(RelauncherConfig.gameDirectory(), platform));
            command.add("me.eigenraven.lwjgl3ify.startupdialog.SettingsDialogMain");
            command.add(directory.toString());
            Path log = new File("logs/relauncher-settings.log").toPath()
                .toAbsolutePath();
            Files.createDirectories(log.getParent());
            builder.command(command).redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.appendTo(log.toFile()));
            helper = builder.start();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
            boolean result = false;
            Path accepted = directory.resolve("launchAccepted");
            while (helper.isAlive()) {
                if (result && Files.exists(accepted) && Files.size(accepted) > 0) break;
                opened |= Files.exists(directory.resolve("ready"));
                if (!opened && System.nanoTime() > deadline)
                    throw new IllegalStateException("Settings dialog did not open; see " + log);
                Path request = directory.resolve("request");
                if (Files.exists(request)) {
                    Properties values = read(request);
                    Files.delete(request);
                    Properties response = new Properties();
                    try {
                        String action = values.getProperty("action");
                        if ("launchSaved".equals(action) && config.belowPackMinimum()) {
                            response.setProperty("reviewSettings", "true");
                        } else if ("launchSaved".equals(action) || "reviewSaved".equals(action)) {
                            if (!needsConfirmation(config, values, response)) {
                                result = true;
                                response.setProperty("launch", "true");
                                response.setProperty("close", "true");
                            }
                        } else if ("refresh".equals(action) || "selectJava".equals(action)) {
                            refreshInstalls(values, response, translations);
                        } else {
                            RelauncherConfig.ConfigObject updated = settingsFromRequest(config, values);
                            if ("preview".equals(action)) {
                                JvmFlags.EffectiveArguments effective = updated.effectiveJvmArguments();
                                response.setProperty("preview", String.join("\n", effective.arguments));
                            } else if ("run".equals(action) || "save".equals(action)) {
                                if (updated.javaInstallation < 0
                                    || !JvmLocator.isSupportedInstallation(values.getProperty("java.selected")))
                                    throw new IllegalArgumentException(translations.getString("javaSetupInvalid"));
                                if ("run".equals(action) && needsConfirmation(updated, values, response)) {
                                    write(directory.resolve("response"), response);
                                    continue;
                                }
                                if ("save".equals(action)) {
                                    updated.effectiveJvmArguments();
                                    if (updated.useGamescope) Gamescope.arguments(updated.gamescopeOptions);
                                }
                                saveWindowSettings(Config.config, values);
                                RelauncherConfig.save(updated);
                                RelauncherConfig.config = updated;
                                config = updated;
                                if ("run".equals(action)) {
                                    result = true;
                                    response.setProperty("launch", "true");
                                    response.setProperty("close", "true");
                                } else {
                                    response.setProperty("saved", "true");
                                }
                            }
                        }
                    } catch (Exception failure) {
                        response.clear();
                        response.setProperty(
                            "error",
                            failure.getMessage() == null ? failure.toString() : failure.getMessage());
                    }
                    write(directory.resolve("response"), response);
                }
                helper.waitFor(result ? 10 : 100, TimeUnit.MILLISECONDS);
            }
            if (!helper.isAlive() && helper.exitValue() != 0) throw new IllegalStateException("Settings helper failed; see " + log);
            if (!opened && !Files.exists(directory.resolve("ready"))) return null;
            if (!result || !Files.exists(accepted)) return false;
            if (Files.size(accepted) > 0) {
                StartupLoadingScreen.adopt(directory, helper);
                detached = true;
            }
            return true;
        } catch (InterruptedException failure) {
            Thread.currentThread()
                .interrupt();
            return false;
        } catch (Exception | LinkageError failure) {
            Relauncher.logger.warn("SWT settings unavailable", failure);
            return null;
        } finally {
            if (!detached && helper != null && helper.isAlive()) {
                helper.destroyForcibly();
                try {
                    helper.waitFor(2, TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {
                    Thread.currentThread()
                        .interrupt();
                }
            }
            if (directory != null) {
                for (String name : new String[] { "initial", "initial.tmp", "ready", "request",
                    "request.tmp", "response", "response.tmp", "launchAccepted" }) {
                    try {
                        Files.deleteIfExists(directory.resolve(name));
                    } catch (Exception ignored) {}
                }
                try {
                    Path state = directory.resolve("state");
                    if (!detached) Files.deleteIfExists(state);
                    if (!Files.exists(state)) Files.deleteIfExists(directory);
                } catch (Exception ignored) {}
            }
        }
    }

    static String forwardingWarning(ResourceBundle translations) {
        MemoryUsage heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        List<String> arguments = ManagementFactory.getRuntimeMXBean().getInputArguments();
        return String.format(translations.getString(TranslationsBundle.KEY_FORWARD_LOGS_WINDOWS),
            JvmFlags.launcherHeapMiB(arguments, true, (int) (heap.getInit() / JvmFlags.MIB)),
            JvmFlags.launcherHeapMiB(arguments, false, (int) (heap.getMax() / JvmFlags.MIB)));
    }

    static void saveWindowSettings(Configuration config, Properties values) throws IOException {
        ConfigCategory window = config.getCategory(Config.CATEGORY_WINDOW);
        Map<String, Boolean> previous = new HashMap<>();
        for (Property property : window.values()) {
            if (property.getType() != Property.Type.BOOLEAN) continue;
            String value = values.getProperty("window." + property.getName());
            if (value == null) continue;
            boolean requested = Boolean.parseBoolean(value);
            boolean current = property.getBoolean();
            if (requested == current) continue;
            previous.put(property.getName(), current);
            property.set(requested);
        }
        if (previous.isEmpty()) return;
        try {
            RelauncherConfig.writeConfig(config.getConfigFile().toPath(), Charset.forName(config.defaultEncoding), writer -> {
                writer.write("# Configuration file");
                writer.newLine();
                writer.newLine();
                for (String name : config.getCategoryNames()) {
                    ConfigCategory category = config.getCategory(name);
                    if (!category.isChild()) category.write(writer, 0);
                }
            });
        } catch (IOException | RuntimeException failure) {
            previous.forEach((name, value) -> window.get(name).set(value));
            throw new IOException("Could not save " + config.getConfigFile() + ": " + failure.getMessage(), failure);
        }
    }

    static boolean needsConfirmation(RelauncherConfig.ConfigObject config, Properties request, Properties response)
        throws IOException {
        SystemMemory.LaunchReview review = config.reviewLaunch();
        if (review.warning.isEmpty()) return false;
        if (review.confirmedBy(request.getProperty("confirmedWarning"))) {
            if (review.belowMinimum && Boolean.parseBoolean(request.getProperty("dismissPackMinimum")))
                config.hidePackMinimumWarning = true;
            return false;
        }
        response.setProperty("confirm", review.confirmation);
        response.setProperty("warning", review.warning);
        if (review.lowerMemory) response.setProperty("lowerMemory", "true");
        if (review.belowMinimum) response.setProperty("belowMinimum", "true");
        return true;
    }

    static void refreshInstalls(Properties request, Properties response, ResourceBundle translations) throws IOException {
        int count = Integer.parseInt(request.getProperty("java.count"));
        List<String> candidates = new ArrayList<>(count + 1);
        for (int i = 0; i < count; i++) candidates.add(request.getProperty("java." + i));
        String preferred = request.getProperty("java.selected");
        Path candidate = null;
        if ("selectJava".equals(request.getProperty("action"))) {
            try {
                candidate = JvmLocator.resolveExecutable(Paths.get(request.getProperty("java.candidate")));
            } catch (IOException failure) {
                throw new IllegalArgumentException(translations.getString("javaSetupInvalid"), failure);
            }
            preferred = candidate.toString();
            candidates.add(preferred);
        }
        List<Path> detected = JvmLocator.detectJavaInstalls(candidates);
        if (candidate != null && !detected.contains(candidate))
            throw new IllegalArgumentException(translations.getString("javaSetupInvalid"));
        setInstalls(response, detected, preferred);
    }

    static RelauncherConfig.ConfigObject settingsFromRequest(RelauncherConfig.ConfigObject saved, Properties values)
        throws Exception {
        RelauncherConfig.ConfigObject updated = new RelauncherConfig.ConfigObject();
        updated.customOptions = saved.customOptions;
        apply(values, updated);
        return updated;
    }

    public static Properties snapshot(RelauncherConfig.ConfigObject config) throws Exception {
        Properties values = new Properties();
        for (Field field : RelauncherConfig.ConfigObject.class.getFields()) {
            if (field.getType() == boolean.class || field.getType() == int.class
                || field.getType()
                    .isEnum())
                values.setProperty(field.getName(), String.valueOf(field.get(config)));
        }
        values.setProperty("availableProcessors", Integer.toString(RelauncherConfig.AVAILABLE_PROCESSORS));
        values.setProperty("customOptions", config.customOptionsToQuotedString());
        if (config.welcomeMessage != null) values.setProperty("welcomeMessage", config.welcomeMessage);
        values.setProperty("gamescopeOptions", config.gamescopeOptions);
        values.setProperty("java.count", Integer.toString(config.javaInstallationsCache.length));
        for (int i = 0; i < config.javaInstallationsCache.length; i++)
            values.setProperty("java." + i, config.javaInstallationsCache[i]);
        values.setProperty(
            "java.selected",
            config.javaInstallation >= 0 && config.javaInstallation < config.javaInstallationsCache.length
                ? config.javaInstallationsCache[config.javaInstallation]
                : "");
        return values;
    }

    public static void apply(Properties values, RelauncherConfig.ConfigObject config) throws Exception {
        for (Field field : RelauncherConfig.ConfigObject.class.getFields()) {
            String value = values.getProperty(field.getName());
            if (value == null) continue;
            if (field.getType() == boolean.class) field.setBoolean(config, Boolean.parseBoolean(value));
            else if (field.getType() == int.class) field.setInt(config, Integer.parseInt(value));
        }
        config.welcomeMessage = values.getProperty("welcomeMessage", config.welcomeMessage);
        config.gamescopeOptions = values.getProperty("gamescopeOptions", config.gamescopeOptions);
        config.garbageCollector = RelauncherConfig.GCOption
            .valueOf(values.getProperty("garbageCollector", config.garbageCollector.name()));
        if (!config.useRecommendedJvmFlags && values.containsKey("customOptions"))
            config.setCustomOptionsFromQuotedString(values.getProperty("customOptions"));
        if (values.containsKey("java.count")) {
            int count = Integer.parseInt(values.getProperty("java.count"));
            if (count < 0 || count > 1024) throw new IllegalArgumentException("Invalid Java installation count");
            config.javaInstallationsCache = new String[count];
            config.javaInstallation = -1;
            for (int i = 0; i < count; i++) {
                config.javaInstallationsCache[i] = values.getProperty("java." + i);
                if (config.javaInstallationsCache[i].equals(values.getProperty("java.selected")))
                    config.javaInstallation = i;
            }
        }
    }

    private static void setInstalls(Properties values, List<Path> installs, String selected) {
        try {
            selected = JvmLocator.resolveExecutable(java.nio.file.Paths.get(selected))
                .toString();
        } catch (Exception ignored) {}
        final String selection = selected;
        values.setProperty("java.count", Integer.toString(installs.size()));
        for (int i = 0; i < installs.size(); i++) {
            String executable = installs.get(i).toString();
            values.setProperty("java." + i, executable);
            values.setProperty("java.label." + i, JvmLocator.installationLabel(installs.get(i)));
            values.setProperty("java.major." + i, Integer.toString(JvmLocator.javaMajor(executable)));
            if (RelauncherConfig.AVAILABLE_PROCESSORS >= JvmFlags.SHENANDOAH_MIN_PROCESSORS) {
                values.setProperty("java.shenandoah." + i,
                    Boolean.toString(JvmLocator.supportsGenerationalShenandoah(executable)));
            }
        }
        values.setProperty(
            "java.selected",
            installs.stream()
                .map(Path::toString)
                .filter(selection::equals)
                .findFirst()
                .orElse(
                    installs.isEmpty() ? ""
                        : installs.get(0)
                            .toString()));
    }

    private static Properties read(Path path) throws Exception {
        Properties values = new Properties();
        try (InputStream input = Files.newInputStream(path)) {
            values.load(input);
        }
        return values;
    }

    private static void write(Path path, Properties values) throws Exception {
        Path temporary = path.resolveSibling(path.getFileName() + ".tmp");
        try (OutputStream output = Files.newOutputStream(temporary)) {
            values.store(output, null);
        }
        Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
    }
}
