package me.eigenraven.lwjgl3ify.compat.mixinloader;

import java.util.*;
import java.util.function.Supplier;

import org.spongepowered.asm.mixin.Mixins;

public final class MixinRegistry {

    private static final HashMap<String, List<Supplier<Boolean>>> EARLY = new LinkedHashMap<>();
    private static final HashMap<String, List<Supplier<Boolean>>> LATE = new LinkedHashMap<>();
    private static final List<String> REJECTED = new ArrayList<>();

    private MixinRegistry() {}

    public static void enqueueMixin(boolean late, String... configs) {
        for (String config : configs) enqueueMixin(late, config);
    }

    public static void enqueueMixin(boolean late, String config) {
        enqueueMixin(late, config, true);
    }

    public static void enqueueMixin(boolean late, String config, boolean enabled) {
        enqueueMixin(late, config, () -> enabled);
    }

    public static void enqueueMixin(boolean late, String config, Supplier<Boolean> enabled) {
        (late ? LATE : EARLY).computeIfAbsent(config, key -> new ArrayList<>())
            .add(enabled);
    }

    public static void removeMixin(String config) {
        REJECTED.add(config);
    }

    public static boolean isModPresent(String id) {
        return MixinDiscovery.isModPresent(id);
    }

    public static HashMap<String, List<Supplier<Boolean>>> getEarlyMixins() {
        return EARLY;
    }

    public static HashMap<String, List<Supplier<Boolean>>> getLateMixins() {
        return LATE;
    }

    public static List<String> getRejectMixins() {
        return REJECTED;
    }

    public static void clear() {
        EARLY.clear();
        LATE.clear();
        REJECTED.clear();
    }

    static void apply(boolean late) {
        for (Map.Entry<String, List<Supplier<Boolean>>> entry : (late ? LATE : EARLY).entrySet()) {
            if (REJECTED.contains(entry.getKey())) continue;
            boolean enabled = false;
            for (Supplier<Boolean> condition : entry.getValue()) enabled |= Boolean.TRUE.equals(condition.get());
            if (enabled) Mixins.addConfiguration(entry.getKey());
        }
        (late ? LATE : EARLY).clear();
    }
}
