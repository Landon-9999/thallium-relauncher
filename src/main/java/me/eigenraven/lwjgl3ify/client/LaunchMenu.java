package me.eigenraven.lwjgl3ify.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraftforge.common.config.ConfigElement;
import net.minecraftforge.common.config.Property;
import net.minecraftforge.fml.client.config.DummyConfigElement.DummyCategoryElement;
import net.minecraftforge.fml.client.config.IConfigElement;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.JsonWriter;

import me.eigenraven.lwjgl3ify.Lwjgl3ify;
import me.eigenraven.lwjgl3ify.relauncher.RelauncherConfig;
import me.eigenraven.lwjgl3ify.rfb.EarlyConfig;

final class LaunchMenu {

    private static final String PREFIX = "lwjgl3ify.config.";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().serializeNulls().create();

    private final List<IConfigElement> groups = new ArrayList<>();
    private final JsonSettings launch;
    private final JsonSettings early;

    static LaunchMenu load(Path configDir) {
        return new LaunchMenu(configDir);
    }

    private LaunchMenu(Path configDir) {
        launch = new JsonSettings(configDir.resolve("thalliumrelauncher.json"));
        early = new JsonSettings(configDir.resolve("thalliumrelauncher-early.json"));
        RelauncherConfig.ConfigObject defaults = new RelauncherConfig.ConfigObject();
        boolean recommendByDefault = defaults.useRecommendedJvmFlags;
        RelauncherConfig.migrate(launch.stored, defaults);

        group("launch",
            launch.option("hideSettingsOnLaunch", defaults.hideSettingsOnLaunch),
            launch.option("skipWelcomeAfterFirstSuccessfulLaunch", defaults.skipWelcomeAfterFirstSuccessfulLaunch),
            launch.option("useGamescope", defaults.useGamescope),
            early.option("distantHorizonsCompat", new EarlyConfig.ConfigObject().distantHorizonsCompat));
        group("launchMemory",
            launch.option("inheritLauncherXmx", defaults.inheritLauncherXmx),
            launch.option("showMemoryBar", defaults.showMemoryBar),
            launch.option("useRecommendedJvmFlags", recommendByDefault, defaults.useRecommendedJvmFlags),
            launch.option("deduplicateJvmOptions", defaults.deduplicateJvmOptions));
        group("launchLogs",
            launch.option("showLogWindow", defaults.showLogWindow),
            launch.option("forwardLogs", defaults.forwardLogs),
            launch.option("recordJfr", defaults.recordJfr));
        group("launchDebug",
            launch.option("allowDebugger", defaults.allowDebugger),
            launch.option("waitForDebugger", defaults.waitForDebugger),
            launch.option("mixinDebug", defaults.mixinDebug),
            launch.option("mixinDebugExport", defaults.mixinDebugExport),
            launch.option("mixinDebugCount", defaults.mixinDebugCount),
            launch.option("fmlDebugAts", defaults.fmlDebugAts),
            launch.option("rfbDumpClasses", defaults.rfbDumpClasses),
            launch.option("rfbDumpPerTransformer", defaults.rfbDumpPerTransformer));
    }

    private void group(String name, IConfigElement... options) {
        groups.add(new DummyCategoryElement(name, PREFIX + name, Arrays.asList(options)));
    }

    void addTo(List<IConfigElement> elements) {
        elements.addAll(groups);
    }

    void saveChanges() throws IOException {
        launch.saveChanges();
        early.saveChanges();
    }

    private static final class JsonSettings {

        private final Path path;
        private final JsonObject stored;
        private final Map<Property, Boolean> saved = new LinkedHashMap<>();

        JsonSettings(Path path) {
            this.path = path;
            JsonObject json;
            try {
                json = read();
            } catch (IOException failure) {
                Lwjgl3ify.LOG.warn("Cannot read launcher settings from " + path, failure);
                json = new JsonObject();
            }
            stored = json;
        }

        IConfigElement option(String name, boolean defaultValue) {
            return option(name, defaultValue, defaultValue);
        }

        IConfigElement option(String name, boolean defaultValue, boolean missingValue) {
            JsonElement value = stored.get(name);
            boolean current = value != null && value.isJsonPrimitive() ? value.getAsBoolean() : missingValue;
            Property property = new Property(name, Boolean.toString(current), Property.Type.BOOLEAN, PREFIX + name)
                .setDefaultValue(defaultValue)
                .setRequiresMcRestart(true)
                .setRequiresWorldRestart(false);
            saved.put(property, current);
            return new ConfigElement(property);
        }

        private JsonObject read() throws IOException {
            try (JsonReader reader = new JsonReader(Files.newBufferedReader(path, StandardCharsets.UTF_8))) {
                JsonElement value = GSON.getAdapter(JsonElement.class).read(reader);
                if (!value.isJsonObject() || reader.peek() != JsonToken.END_DOCUMENT) {
                    throw new IOException("Expected a JSON object in " + path);
                }
                return value.getAsJsonObject();
            } catch (NoSuchFileException missing) {
                return new JsonObject();
            } catch (NumberFormatException invalidEscape) {
                throw new IOException("Invalid JSON in " + path, invalidEscape);
            }
        }

        void saveChanges() throws IOException {
            JsonObject updated = null;
            for (Map.Entry<Property, Boolean> entry : saved.entrySet()) {
                Property property = entry.getKey();
                boolean current = property.getBoolean();
                if (current != entry.getValue()) {
                    if (updated == null) updated = read();
                    updated.addProperty(property.getName(), current);
                }
            }
            if (updated == null) return;

            Files.createDirectories(path.getParent());
            Path temp = Files.createTempFile(path.getParent(), path.getFileName().toString(), ".tmp");
            try {
                try (JsonWriter out = GSON.newJsonWriter(Files.newBufferedWriter(temp, StandardCharsets.UTF_8))) {
                    GSON.getAdapter(JsonElement.class).write(out, updated);
                }
                try {
                    Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException unsupported) {
                    Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temp);
            }
            saved.replaceAll((property, previous) -> property.getBoolean());
        }
    }
}
