package me.eigenraven.lwjgl3ify.rfb.transformers.mod;

import java.util.jar.Manifest;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;

import com.gtnewhorizons.retrofuturabootstrap.api.ClassNodeHandle;
import com.gtnewhorizons.retrofuturabootstrap.api.ExtensibleClassLoader;
import com.gtnewhorizons.retrofuturabootstrap.api.RfbClassTransformer;

public final class MouseTweaksTransformer implements RfbClassTransformer {

    private static final String CONFIG = "yalter.mousetweaks.Config";
    private static final String SCALING = "yalter/mousetweaks/ScrollItemScaling";

    @Override
    public String id() {
        return "mouse-tweaks-scroll-scaling";
    }

    @Override
    public boolean shouldTransformClass(ExtensibleClassLoader loader, Context context, Manifest manifest, String name,
        ClassNodeHandle handle) {
        return CONFIG.equals(name) && handle.isPresent();
    }

    @Override
    public void transformClass(ExtensibleClassLoader loader, Context context, Manifest manifest, String name,
        ClassNodeHandle handle) {
        for (MethodNode method : handle.getNode().methods) {
            for (AbstractInsnNode instruction : method.instructions.toArray()) {
                if (!(instruction instanceof FieldInsnNode)) continue;
                FieldInsnNode field = (FieldInsnNode) instruction;
                if (field.getOpcode() != Opcodes.PUTFIELD || !field.owner.equals(CONFIG.replace('.', '/'))
                    || !field.name.equals("scrollItemScaling")
                    || !field.desc.equals("L" + SCALING + ";")) continue;
                InsnList replacement = new InsnList();
                replacement.add(new InsnNode(Opcodes.POP));
                replacement.add(new FieldInsnNode(Opcodes.GETSTATIC, SCALING, "ALWAYS_ONE", field.desc));
                method.instructions.insertBefore(field, replacement);
            }
        }
    }
}
