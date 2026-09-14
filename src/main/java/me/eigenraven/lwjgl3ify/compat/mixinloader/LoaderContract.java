package me.eigenraven.lwjgl3ify.compat.mixinloader;

import java.util.List;

public interface LoaderContract {

    List<String> getMixinConfigs();

    default boolean shouldMixinConfigQueue(Context context) {
        return shouldMixinConfigQueue(context.mixinConfig());
    }

    default boolean shouldMixinConfigQueue(String config) {
        return true;
    }

    default void onMixinConfigQueued(Context context) {
        onMixinConfigQueued(context.mixinConfig());
    }

    default void onMixinConfigQueued(String config) {}
}
