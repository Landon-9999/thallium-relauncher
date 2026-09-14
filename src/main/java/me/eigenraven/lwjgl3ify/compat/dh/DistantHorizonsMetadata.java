package me.eigenraven.lwjgl3ify.compat.dh;

import net.minecraftforge.fml.common.ModMetadata;

import me.eigenraven.lwjgl3ify.rfb.EarlyConfig;

public final class DistantHorizonsMetadata {

    private DistantHorizonsMetadata() {}

    public static ModMetadata adapt(ModMetadata metadata) {
        if (metadata != null && EarlyConfig.DISTANT_HORIZONS_COMPAT && "distanthorizons".equals(metadata.modId)) {
            metadata.requiredMods.removeIf(dependency -> "cleanroom".equals(dependency.getLabel()));
            metadata.dependencies.removeIf(dependency -> "cleanroom".equals(dependency.getLabel()));
        }
        return metadata;
    }
}
