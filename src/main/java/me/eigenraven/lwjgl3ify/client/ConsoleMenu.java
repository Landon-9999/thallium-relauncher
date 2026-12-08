package me.eigenraven.lwjgl3ify.client;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import net.minecraftforge.common.config.ConfigElement;
import net.minecraftforge.common.config.Property;
import net.minecraftforge.fml.client.config.DummyConfigElement.DummyCategoryElement;
import net.minecraftforge.fml.client.config.IConfigElement;

import me.eigenraven.lwjgl3ify.relauncher.ConsolePreferences;

final class ConsoleMenu {

    private final ConsolePreferences preferences;
    private final Property follow;
    private final Property wrap;

    private ConsoleMenu(ConsolePreferences preferences) {
        this.preferences = preferences;
        follow = toggle("follow", ConsolePreferences.DEFAULT_FOLLOW, preferences.follow());
        wrap = toggle("wrap", ConsolePreferences.DEFAULT_WRAP, preferences.wrap());
    }

    static ConsoleMenu load(Path configDir) {
        return new ConsoleMenu(new ConsolePreferences(configDir, ConsolePreferences.DEFAULT_FONT_SIZE));
    }

    private static Property toggle(String name, boolean defaultValue, boolean value) {
        return new Property(name, Boolean.toString(value), Property.Type.BOOLEAN, "lwjgl3ify.config." + name)
            .setDefaultValue(defaultValue);
    }

    void addTo(List<IConfigElement> elements) {
        elements.add(new DummyCategoryElement(
            "consoleView",
            "lwjgl3ify.config.consoleView",
            Arrays.asList(new ConfigElement(follow), new ConfigElement(wrap))));
    }

    void saveChanges() throws IOException {
        preferences.save(follow.getBoolean(), wrap.getBoolean(), preferences.fontSize());
    }
}
