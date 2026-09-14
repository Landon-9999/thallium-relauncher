package me.eigenraven.lwjgl3ify.compat.mixinloader;

import java.util.Collection;

import net.minecraft.launchwrapper.Launch;

import fermiumbooter.FermiumRegistryAPI;

public final class Context {

    private final String config;
    private final Collection<String> mods;

    public Context(String config, Collection<String> mods) {
        this.config = config;
        this.mods = mods;
    }

    public ModLoader modLoader() {
        return ModLoader.FORGE;
    }

    public boolean inDev() {
        return Boolean.TRUE.equals(Launch.blackboard.get("fml.deobfuscatedEnvironment"));
    }

    public String mixinConfig() {
        return config;
    }

    public boolean isModPresent(String id) {
        return mods.contains(id) || FermiumRegistryAPI.isModPresent(id);
    }

    public enum ModLoader {
        FORGE,
        CLEANROOM
    }
}
