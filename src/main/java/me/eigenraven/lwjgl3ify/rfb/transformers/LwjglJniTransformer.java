package me.eigenraven.lwjgl3ify.rfb.transformers;

import java.util.jar.Manifest;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import com.gtnewhorizons.retrofuturabootstrap.api.ClassNodeHandle;
import com.gtnewhorizons.retrofuturabootstrap.api.ExtensibleClassLoader;
import com.gtnewhorizons.retrofuturabootstrap.api.RfbClassTransformer;

public final class LwjglJniTransformer implements RfbClassTransformer {

    @Override
    public String id() {
        return "lwjgl-jni";
    }

    @Override
    public boolean shouldTransformClass(ExtensibleClassLoader loader, Context context, Manifest manifest, String name,
        ClassNodeHandle handle) {
        return "org.lwjgl.system.JNI".equals(name) && handle.isPresent();
    }

    @Override
    public void transformClass(ExtensibleClassLoader loader, Context context, Manifest manifest, String name,
        ClassNodeHandle handle) {
        ClassNode node = handle.getNode();
        boolean transformed = false;
        MethodNode initializer = null;
        for (MethodNode method : node.methods) {
            if ("<clinit>".equals(method.name)) initializer = method;
            if ((method.access & (Opcodes.ACC_STATIC | Opcodes.ACC_NATIVE)) != Opcodes.ACC_STATIC
                || !(method.name.startsWith("call") || method.name.startsWith("invoke"))) continue;
            method.access |= Opcodes.ACC_NATIVE;
            clearCode(method);
            transformed = true;
        }
        if (!transformed) return;

        node.fields.removeIf(field -> "jni".equals(field.name)
            && "Lorg/lwjgl/system/JNI$JNIBindings;".equals(field.desc));
        if (initializer == null) {
            initializer = new MethodNode(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
            node.methods.add(initializer);
        }
        clearCode(initializer);
        initializer.instructions.add(
            new MethodInsnNode(Opcodes.INVOKESTATIC, "org/lwjgl/system/Library", "initialize", "()V", false));
        initializer.instructions.add(new InsnNode(Opcodes.RETURN));
    }

    private static void clearCode(MethodNode method) {
        method.instructions.clear();
        method.tryCatchBlocks.clear();
        method.localVariables = null;
        method.visibleLocalVariableAnnotations = null;
        method.invisibleLocalVariableAnnotations = null;
        method.maxStack = 0;
        method.maxLocals = 0;
    }
}
