package me.eigenraven.lwjgl3ify.mixins.early.game;

import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;

import org.lwjglx.opengl.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public class MixinBorderlessWindow {

    @Shadow
    public int displayWidth;

    @Shadow
    public int displayHeight;

    @Shadow
    private boolean fullscreen;

    @Shadow
    public GameSettings gameSettings;

    @Inject(method = "createDisplay", at = @At("RETURN"))
    private void lwjgl3ify$initialWindowDimensions(CallbackInfo ci) {
        displayWidth = Math.max(1, Display.getWidth());
        displayHeight = Math.max(1, Display.getHeight());
    }

    @Inject(method = "toggleFullscreen", at = @At("RETURN"))
    private void lwjgl3ify$fullscreenWindowDimensions(CallbackInfo ci) {
        int width = Math.max(1, Display.getWidth());
        int height = Math.max(1, Display.getHeight());
        if (displayWidth != width || displayHeight != height) {
            ((Minecraft) (Object) this).resize(width, height);
        }
    }

    @Inject(method = "checkWindowResize", at = @At("HEAD"))
    private void lwjgl3ify$restoreWindowedState(CallbackInfo ci) {
        if (fullscreen && !Display.isFullscreen()) {
            fullscreen = false;
            gameSettings.fullScreen = false;
        }
    }
}
