package zone.rong.mixinbooter;

public interface IEarlyMixinLoader extends me.eigenraven.lwjgl3ify.compat.mixinloader.IEarlyMixinLoader {

    default boolean shouldMixinConfigQueue(Context context) {
        return shouldMixinConfigQueue(context.mixinConfig());
    }

    default void onMixinConfigQueued(Context context) {
        onMixinConfigQueued(context.mixinConfig());
    }
}
