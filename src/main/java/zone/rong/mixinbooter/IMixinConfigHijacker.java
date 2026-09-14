package zone.rong.mixinbooter;

import java.util.Set;

public interface IMixinConfigHijacker extends me.eigenraven.lwjgl3ify.compat.mixinloader.IMixinConfigHijacker {

    default Set<String> getHijackedMixinConfigs(Context context) {
        return getHijackedMixinConfigs();
    }
}
