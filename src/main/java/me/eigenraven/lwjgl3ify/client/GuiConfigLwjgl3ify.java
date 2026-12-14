package me.eigenraven.lwjgl3ify.client;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.common.config.ConfigCategory;
import net.minecraftforge.common.config.ConfigElement;
import net.minecraftforge.common.config.Property;
import net.minecraftforge.fml.client.config.DummyConfigElement.DummyCategoryElement;
import net.minecraftforge.fml.client.config.GuiConfig;
import net.minecraftforge.fml.client.config.GuiMessageDialog;
import net.minecraftforge.fml.client.config.IConfigElement;

import me.eigenraven.lwjgl3ify.Tags;
import me.eigenraven.lwjgl3ify.core.Config;

public class GuiConfigLwjgl3ify extends GuiConfig {
    private final LaunchMenu launch;
    private final ConsoleMenu console;

    public GuiConfigLwjgl3ify(GuiScreen parent) {
        this(parent, Config.config.getConfigFile().toPath().toAbsolutePath().getParent());
    }

    private GuiConfigLwjgl3ify(GuiScreen parent, Path configDir) {
        this(parent, LaunchMenu.load(configDir), ConsoleMenu.load(configDir));
    }

    private GuiConfigLwjgl3ify(GuiScreen parent, LaunchMenu launch, ConsoleMenu console) {
        super(parent, elements(launch, console), Tags.MOD_ID, "config", false, false, "Thallium Relauncher");
        this.launch = launch;
        this.console = console;
    }

    private static List<IConfigElement> elements(LaunchMenu launch, ConsoleMenu console) {
        List<IConfigElement> startup = new ArrayList<>();
        launch.addTo(startup);
        console.addTo(startup);
        return Arrays.asList(
            category(Config.CATEGORY_WINDOW),
            category(Config.CATEGORY_INPUT),
            category(Config.CATEGORY_OPENALCONTEXT),
            category(Config.CATEGORY_CORE),
            new DummyCategoryElement("advanced", "lwjgl3ify.config.advanced", Arrays.asList(
                category(Config.CATEGORY_GLCONTEXT), category(Config.CATEGORY_MIXIN), category(Config.CATEGORY_DEBUG))),
            new DummyCategoryElement("startup", "lwjgl3ify.config.startup", startup));
    }

    private static IConfigElement category(String name) {
        ConfigCategory category = Config.config.getCategory(name);
        category.setLanguageKey("lwjgl3ify.config." + name);
        for (Property property : category.values()) {
            String key = property.getName();
            property.setLanguageKey("lwjgl3ify.config." + key);
            boolean restart = name.equals(Config.CATEGORY_MIXIN) || name.equals(Config.CATEGORY_GLCONTEXT)
                || name.equals(Config.CATEGORY_OPENALCONTEXT) || key.equals("registerOpenGLLogger")
                || (name.equals(Config.CATEGORY_WINDOW) && !key.equals("borderless") && !key.equals("borderlessWindowsCompatibility"));
            property.setRequiresMcRestart(restart).setRequiresWorldRestart(false);
        }
        return new ConfigElement(category);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        super.actionPerformed(button);
        if (button.id == 2000) {
            try {
                launch.saveChanges();
                console.saveChanges();
            } catch (IOException failure) {
                mc.displayGuiScreen(new GuiMessageDialog(this, "lwjgl3ify.config.saveFailed",
                    new TextComponentString(failure.getMessage()), "gui.back"));
            }
        }
    }
}
