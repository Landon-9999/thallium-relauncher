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
        return "lwjgl-jni-fog";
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
        MethodNode target = null;
        MethodNode initializer = null;
        for (MethodNode method : node.methods) {
            if ("callV".equals(method.name) && "(IFJ)V".equals(method.desc)) target = method;
            if ("<clinit>".equals(method.name)) initializer = method;
        }
        if (target == null || (target.access & Opcodes.ACC_NATIVE) != 0) return;

        target.access |= Opcodes.ACC_NATIVE;
        target.instructions.clear();
        target.tryCatchBlocks.clear();
        target.localVariables = null;
        target.visibleLocalVariableAnnotations = null;
        target.invisibleLocalVariableAnnotations = null;
        target.maxStack = 0;
        target.maxLocals = 0;

        if (initializer == null) {
            initializer = new MethodNode(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
            initializer.instructions.add(new InsnNode(Opcodes.RETURN));
            node.methods.add(initializer);
        }
        initializer.instructions.insert(
            new MethodInsnNode(Opcodes.INVOKESTATIC, "org/lwjgl/system/Library", "initialize", "()V", false));
    }
}
