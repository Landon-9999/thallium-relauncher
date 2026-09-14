package zone.rong.mixinbooter;

import java.util.Collection;

public final class Context {

    private final me.eigenraven.lwjgl3ify.compat.mixinloader.Context delegate;

    public Context(String config, Collection<String> mods) {
        delegate = new me.eigenraven.lwjgl3ify.compat.mixinloader.Context(config, mods);
    }

    public ModLoader modLoader() {
        return ModLoader.FORGE;
    }

    public boolean inDev() {
        return delegate.inDev();
    }

    public String mixinConfig() {
        return delegate.mixinConfig();
    }

    public boolean isModPresent(String id) {
        return delegate.isModPresent(id);
    }

    public enum ModLoader {
        FORGE,
        CLEANROOM
    }
}
