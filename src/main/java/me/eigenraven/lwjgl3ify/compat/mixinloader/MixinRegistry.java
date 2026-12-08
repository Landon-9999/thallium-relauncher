package me.eigenraven.lwjgl3ify.compat.mixinloader;

import java.util.*;
import java.util.function.Predicate;
import java.util.function.Supplier;

import org.spongepowered.asm.mixin.Mixins;

public final class MixinRegistry {

    private static final HashMap<String, List<Supplier<Boolean>>> EARLY = new LinkedHashMap<>();
    private static final HashMap<String, List<Supplier<Boolean>>> LATE = new LinkedHashMap<>();
    private static final List<String> REJECTED = new ArrayList<>();
    private static final List<Predicate<String>> FILTERS = new ArrayList<>();

    private MixinRegistry() {}

    public static void enqueueMixin(String... configs) {
        enqueueMixin(false, configs);
    }

    public static void enqueueMixin(String config) {
        enqueueMixin(false, config);
    }

    public static void enqueueMixin(String config, boolean enabled) {
        enqueueMixin(false, config, enabled);
    }

    public static void enqueueMixin(String config, Supplier<Boolean> enabled) {
        enqueueMixin(false, config, enabled);
    }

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

    public static void registerMixinFilter(Predicate<String> filter) {
        FILTERS.add(Objects.requireNonNull(filter, "filter"));
    }

    public static List<String> filterMixins(String mixinPackage, List<String> mixins) {
        if (mixins == null || mixins.isEmpty() || FILTERS.isEmpty()) return mixins;
        String prefix = mixinPackage == null || mixinPackage.isEmpty() ? ""
            : mixinPackage.endsWith(".") ? mixinPackage : mixinPackage + ".";
        List<String> filtered = null;
        for (int i = 0; i < mixins.size(); i++) {
            String mixin = mixins.get(i);
            String name = prefix.isEmpty() ? mixin : prefix + mixin;
            boolean allowed = true;
            for (int j = 0; j < FILTERS.size(); j++) {
                if (!FILTERS.get(j).test(name)) {
                    allowed = false;
                    break;
                }
            }
            if (!allowed && filtered == null) {
                filtered = new ArrayList<>(mixins.size() - 1);
                for (int j = 0; j < i; j++) filtered.add(mixins.get(j));
            } else if (allowed && filtered != null) {
                filtered.add(mixin);
            }
        }
        return filtered == null ? mixins : filtered;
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
        FILTERS.clear();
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
