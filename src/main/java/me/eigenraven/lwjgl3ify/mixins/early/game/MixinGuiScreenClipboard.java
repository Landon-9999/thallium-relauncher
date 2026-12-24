package me.eigenraven.lwjgl3ify.mixins.early.game;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.SystemUtils;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import me.eigenraven.lwjgl3ify.client.LinuxClipboard;

@Mixin(GuiScreen.class)
public class MixinGuiScreenClipboard {

    @Inject(method = "getClipboardString", at = @At("HEAD"), cancellable = true)
    private static void lwjgl3ify$paste(CallbackInfoReturnable<String> cir) {
        if (!SystemUtils.IS_OS_LINUX) return;
        Minecraft client = Minecraft.getMinecraft();
        cir.setReturnValue(client.isCallingFromMinecraftThread() ? LinuxClipboard.get()
            : lwjgl3ify$awaitPaste(client.addScheduledTask(LinuxClipboard::get)));
    }

    @Unique
    private static String lwjgl3ify$awaitPaste(Future<String> paste) {
        try {
            return paste.get(500, TimeUnit.MILLISECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return "";
        } catch (ExecutionException | TimeoutException unavailable) {
            return "";
        }
    }

    @Inject(method = "setClipboardString", at = @At("HEAD"), cancellable = true)
    private static void lwjgl3ify$copy(String text, CallbackInfo ci) {
        if (!SystemUtils.IS_OS_LINUX) return;
        ci.cancel();
        if (StringUtils.isEmpty(text)) return;
        Minecraft client = Minecraft.getMinecraft();
        if (client.isCallingFromMinecraftThread()) LinuxClipboard.set(text);
        else client.addScheduledTask(() -> LinuxClipboard.set(text));
    }
}
