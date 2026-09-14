package zone.rong.mixinbooter;

public interface ILateMixinLoader extends me.eigenraven.lwjgl3ify.compat.mixinloader.ILateMixinLoader {

    default boolean shouldMixinConfigQueue(Context context) {
        return shouldMixinConfigQueue(context.mixinConfig());
    }

    default void onMixinConfigQueued(Context context) {
        onMixinConfigQueued(context.mixinConfig());
    }
}
