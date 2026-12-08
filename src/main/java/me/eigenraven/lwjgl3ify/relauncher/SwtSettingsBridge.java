package me.eigenraven.lwjgl3ify.relauncher;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.ResourceBundle;
import java.util.concurrent.TimeUnit;

import net.minecraftforge.common.config.ConfigCategory;
import net.minecraftforge.common.config.Property;

import me.eigenraven.lwjgl3ify.core.Config;
import me.eigenraven.lwjgl3ify.startupdialog.StartupWarningDialog;

public final class SwtSettingsBridge {

    private SwtSettingsBridge() {}

    static Boolean show(String launchError, boolean reachedMenu, boolean reviewSavedMemory) {
        String platform = StartupWarningDialog.platform(System.getProperty("os.name"), System.getProperty("os.arch"));
        ProcessBuilder builder = new ProcessBuilder();
        if (platform == null || !StartupWarningDialog.configureDisplay(builder, platform)) return null;
        Path directory = null;
        Process helper = null;
        boolean opened = false;
        try {
            RelauncherConfig.ConfigObject config = RelauncherConfig.config;
            List<Path> installs = new ArrayList<>(config.javaInstallationsCache.length);
            for (String path : config.javaInstallationsCache) installs.add(Paths.get(path));
            String java = config.javaInstallationsCache[config.javaInstallation];
            directory = Files.createTempDirectory("lwjgl3ify-settings-");
            extract("startup-dialog.zip", directory.resolve("dialog.jar"));
            extract("swt-" + platform + ".zip", directory.resolve("swt.jar"));
            Properties initial = snapshot(config);
            initial.setProperty("launchError", launchError);
            initial.setProperty("reachedMenu", Boolean.toString(reachedMenu));
            initial.setProperty("reviewSavedMemory", Boolean.toString(reviewSavedMemory));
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
            write(directory.resolve("initial"), initial);
            List<String> command = new ArrayList<>();
            command.add(java);
            command.add("-Duser.home=" + System.getProperty("user.home"));
            if (platform.startsWith("macos")) command.add("-XstartOnFirstThread");
            command.add("-cp");
            command.add(directory.resolve("dialog.jar") + File.pathSeparator + directory.resolve("swt.jar"));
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
            while (helper.isAlive()) {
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
                        } else if ("launchSaved".equals(action)) {
                            if (!needsConfirmation(config, values, response)) {
                                result = true;
                                response.setProperty("launch", "true");
                                response.setProperty("close", "true");
                            }
                        } else if ("refresh".equals(action) || "selectInstalledJava".equals(action)) {
                            List<String> candidates = new ArrayList<>();
                            for (int i = 0; i < Integer.parseInt(values.getProperty("java.count")); i++)
                                candidates.add(values.getProperty("java." + i));
                            String preferred = values.getProperty("java.selected");
                            Path installed = null;
                            if ("selectInstalledJava".equals(action)) {
                                installed = JvmLocator
                                    .resolveExecutable(Paths.get(values.getProperty("java.installed")));
                                if (!JvmLocator.isSupportedJavaExecutable(installed))
                                    throw new IllegalArgumentException(
                                        "The installed Java executable could not be validated.");
                                preferred = installed.toString();
                                candidates.add(preferred);
                            }
                            List<Path> detected = JvmLocator.detectJavaInstalls(candidates);
                            if (installed != null && !detected.contains(installed)) throw new IllegalArgumentException(
                                "The installed Java executable was not found during refresh.");
                            setInstalls(response, detected, preferred);
                        } else {
                            RelauncherConfig.ConfigObject updated = settingsFromRequest(config, values);
                            if ("preview".equals(action)) {
                                JvmFlags.EffectiveArguments effective = updated.effectiveJvmArguments();
                                response.setProperty("preview", String.join("\n", effective.arguments));
                            } else if ("run".equals(action) || "save".equals(action)) {
                                List<Path> valid = JvmLocator
                                    .detectJavaInstalls(Arrays.asList(updated.javaInstallationsCache));
                                String choice = values.getProperty("java.selected");
                                if (valid.stream()
                                    .noneMatch(
                                        p -> p.toString()
                                            .equals(choice)))
                                    throw new IllegalArgumentException("Select a working Java 21 or newer executable.");
                                if ("run".equals(action) && needsConfirmation(updated, values, response)) {
                                    write(directory.resolve("response"), response);
                                    continue;
                                }
                                if ("save".equals(action)) {
                                    updated.effectiveJvmArguments();
                                    if (updated.useGamescope) Gamescope.arguments(updated.gamescopeOptions);
                                }
                                RelauncherConfig.config = updated;
                                config = updated;
                                RelauncherConfig.save();
                                boolean windowChanged = false;
                                for (Property property : window.values()) {
                                    String key = "window." + property.getName();
                                    String value = values.getProperty(key);
                                    if (value != null && initial.containsKey(key) && !value.equals(initial.getProperty(key))) {
                                        property.set(Boolean.parseBoolean(value));
                                        windowChanged = true;
                                    }
                                }
                                if (windowChanged) Config.config.save();
                                result = "run".equals(action);
                                if (result) response.setProperty("launch", "true");
                                response.setProperty("close", "true");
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
                helper.waitFor(100, TimeUnit.MILLISECONDS);
            }
            if (helper.exitValue() != 0) throw new IllegalStateException("Settings helper failed; see " + log);
            if (!opened && !Files.exists(directory.resolve("ready"))) return null;
            return result && Files.exists(directory.resolve("launchAccepted"));
        } catch (InterruptedException failure) {
            Thread.currentThread()
                .interrupt();
            return false;
        } catch (Exception | LinkageError failure) {
            Relauncher.logger.warn("SWT settings unavailable", failure);
            return null;
        } finally {
            if (helper != null && helper.isAlive()) {
                helper.destroyForcibly();
                try {
                    helper.waitFor(2, TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {
                    Thread.currentThread()
                        .interrupt();
                }
            }
            if (directory != null) {
                for (String name : new String[] { "dialog.jar", "swt.jar", "initial", "initial.tmp", "ready", "request",
                    "request.tmp", "response", "response.tmp", "launchAccepted" }) {
                    try {
                        Files.deleteIfExists(directory.resolve(name));
                    } catch (Exception ignored) {}
                }
                try {
                    Files.deleteIfExists(directory);
                } catch (Exception ignored) {}
            }
        }
    }

    private static boolean needsConfirmation(RelauncherConfig.ConfigObject config, Properties request, Properties response)
        throws IOException {
        SystemMemory.LaunchReview review = config.reviewLaunch();
        if (review.warning.isEmpty() || review.warning.equals(request.getProperty("confirmedWarning"))) return false;
        response.setProperty("confirm", review.warning);
        if (review.lowerMemory) response.setProperty("lowerMemory", "true");
        return true;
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
            values.setProperty(
                "java." + i,
                installs.get(i)
                    .toString());
            values.setProperty("java.label." + i, JvmLocator.installationLabel(installs.get(i)));
            values.setProperty(
                "java.major." + i,
                Integer.toString(
                    JvmLocator.javaMajor(
                        installs.get(i)
                            .toString())));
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

    private static void extract(String name, Path path) throws Exception {
        try (InputStream input = StartupWarningDialog.class.getResourceAsStream(name)) {
            if (input == null) throw new IllegalStateException("Missing settings resource " + name);
            Files.copy(input, path);
        }
    }
}
