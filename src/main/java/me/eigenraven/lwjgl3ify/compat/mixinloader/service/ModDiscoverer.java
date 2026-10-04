package me.eigenraven.lwjgl3ify.compat.mixinloader.service;

import me.eigenraven.lwjgl3ify.compat.mixinloader.MixinRegistry;

public final class ModDiscoverer {

    private ModDiscoverer() {}

    public static boolean isModPresent(String modId) {
        return MixinRegistry.isModPresent(modId);
    }
}
