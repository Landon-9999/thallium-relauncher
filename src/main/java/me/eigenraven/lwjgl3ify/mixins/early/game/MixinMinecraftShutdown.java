package me.eigenraven.lwjgl3ify.mixins.early.game;

import net.minecraft.client.Minecraft;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import me.eigenraven.lwjgl3ify.client.ClientShutdown;

@Mixin(Minecraft.class)
public class MixinMinecraftShutdown {

    @Inject(method = "init", at = @At("HEAD"))
    private void lwjgl3ify$bindShutdown(CallbackInfo ci) {
        ClientShutdown.bind(((Minecraft) (Object) this)::shutdown);
    }
}
