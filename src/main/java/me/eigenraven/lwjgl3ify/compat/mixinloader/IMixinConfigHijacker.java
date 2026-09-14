package me.eigenraven.lwjgl3ify.compat.mixinloader;

import java.util.Set;

public interface IMixinConfigHijacker {

    Set<String> getHijackedMixinConfigs();

    default Set<String> getHijackedMixinConfigs(Context context) {
        return getHijackedMixinConfigs();
    }
}
