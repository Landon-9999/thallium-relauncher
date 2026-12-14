package me.eigenraven.lwjgl3ify.rfb.transformers.mod;

import java.util.jar.Manifest;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import com.gtnewhorizons.retrofuturabootstrap.api.ClassNodeHandle;
import com.gtnewhorizons.retrofuturabootstrap.api.ExtensibleClassLoader;
import com.gtnewhorizons.retrofuturabootstrap.api.RfbClassTransformer;

import me.eigenraven.lwjgl3ify.Tags;
import me.eigenraven.lwjgl3ify.rfb.EarlyConfig;

public final class DistantHorizonsTransformer implements RfbClassTransformer {

    private static final String METADATA = "net.minecraftforge.fml.common.MetadataCollection";
    private static final String MIXIN = "com.seibel.distanthorizons.cleanroom.mixins.client.MixinRenderGlobal";
    private static final String RENDER_GLOBAL = "net.minecraft.client.renderer.RenderGlobal";
    private static final String GL_PROXY = "com.seibel.distanthorizons.common.render.openGl.glObject.GLProxy";
    private static final String BRIDGE = "me/eigenraven/lwjgl3ify/compat/dh/DistantHorizonsGlBridge";

    @Override
    public @NotNull String id() {
        return "distant-horizons";
    }

    @Override
    public String[] sortAfter() {
        return new String[] { "mixin:mixin" };
    }

    @Override
    public String[] sortBefore() {
        return new String[] { Tags.MOD_ID + ":redirect" };
    }

    @Override
    public boolean shouldTransformClass(@NotNull ExtensibleClassLoader loader, @NotNull Context context,
        @Nullable Manifest manifest, @Nullable String className, @NotNull ClassNodeHandle handle) {
        return EarlyConfig.DISTANT_HORIZONS_COMPAT && handle.isPresent()
            && (METADATA.equals(className) || MIXIN.equals(className)
                || RENDER_GLOBAL.equals(className)
                || GL_PROXY.equals(className)
                || "buy".equals(className));
    }

    @Override
    public void transformClass(@NotNull ExtensibleClassLoader loader, @NotNull Context context,
        @Nullable Manifest manifest, @Nullable String className, @NotNull ClassNodeHandle handle) {
        ClassNode node = handle.getNode();
        if (node == null) return;
        if (METADATA.equals(className)) {
            adaptMetadata(node);
        } else if (GL_PROXY.equals(className)) {
            bridgeDebugCallback(node);
        } else {
            bridgeGlCalls(node);
        }
    }

    private static void adaptMetadata(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (!method.name.equals("getMetadataForId") || !method.desc
                .equals("(Ljava/lang/String;Ljava/util/Map;)Lnet/minecraftforge/fml/common/ModMetadata;")) {
                continue;
            }
            for (AbstractInsnNode instruction : method.instructions.toArray()) {
                if (instruction.getOpcode() == Opcodes.ARETURN) {
                    method.instructions.insertBefore(
                        instruction,
                        new MethodInsnNode(
                            Opcodes.INVOKESTATIC,
                            "me/eigenraven/lwjgl3ify/compat/dh/DistantHorizonsMetadata",
                            "adapt",
                            "(Lnet/minecraftforge/fml/common/ModMetadata;)Lnet/minecraftforge/fml/common/ModMetadata;",
                            false));
                }
            }
            return;
        }
        throw new IllegalStateException("Unsupported Forge metadata lookup for Distant Horizons compatibility");
    }

    private static void bridgeGlCalls(ClassNode node) {
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode instruction : method.instructions.toArray()) {
                if (!(instruction instanceof MethodInsnNode call) || call.getOpcode() != Opcodes.INVOKESTATIC
                    || !call.owner.equals("org/lwjgl/opengl/GL33")) continue;
                if ((call.name.equals("glGetFloatv") && call.desc.equals("(I[F)V"))
                    || (call.name.equals("glBindVertexArray") && call.desc.equals("(I)V"))
                    || (call.name.equals("glBindBuffer") && call.desc.equals("(II)V"))
                    || (call.name.equals("glUseProgram") && call.desc.equals("(I)V"))) {
                    call.owner = BRIDGE;
                }
            }
        }
    }

    private static void bridgeDebugCallback(ClassNode node) {
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode instruction : method.instructions.toArray()) {
                if (instruction instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESTATIC
                    && call.owner.equals("org/lwjgl/opengl/GLUtil")
                    && call.name.equals("setupDebugMessageCallback")
                    && call.desc.equals("(Ljava/io/PrintStream;)Lorg/lwjgl/system/Callback;")) {
                    call.owner = BRIDGE;
                }
            }
        }
    }
}
