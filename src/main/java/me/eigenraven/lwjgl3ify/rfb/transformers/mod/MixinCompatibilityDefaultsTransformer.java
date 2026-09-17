package me.eigenraven.lwjgl3ify.rfb.transformers.mod;

import java.util.jar.Manifest;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import com.gtnewhorizons.retrofuturabootstrap.api.ClassNodeHandle;
import com.gtnewhorizons.retrofuturabootstrap.api.ExtensibleClassLoader;
import com.gtnewhorizons.retrofuturabootstrap.api.RfbClassTransformer;

public final class MixinCompatibilityDefaultsTransformer implements RfbClassTransformer {

    private static final String AT = "org.spongepowered.asm.mixin.injection.At";
    private static final String FLAGS = "org.spongepowered.asm.mixin.injection.InjectionPoint$Flags";
    private static final String OVERWRITES = "org.spongepowered.asm.mixin.transformer.MixinConfig$OverwriteOptions";

    @Override
    public String id() {
        return "mixin-compatibility-defaults";
    }

    @Override
    public String[] sortBefore() {
        return new String[] { "mixin:mixin" };
    }

    @Override
    public boolean shouldTransformClass(ExtensibleClassLoader loader, Context context, Manifest manifest, String name,
        ClassNodeHandle handle) {
        return handle.isPresent() && (AT.equals(name) || FLAGS.equals(name) || OVERWRITES.equals(name));
    }

    @Override
    public void transformClass(ExtensibleClassLoader loader, Context context, Manifest manifest, String name,
        ClassNodeHandle handle) {
        int matches = 0;
        for (MethodNode method : handle.getNode().methods) {
            if (AT.equals(name) && method.name.equals("unsafe") && method.desc.equals("()Z")) {
                method.annotationDefault = Boolean.TRUE;
                matches++;
            } else if (FLAGS.equals(name) && method.name.equals("parse")
                && method.desc.equals("(Lorg/objectweb/asm/tree/AnnotationNode;)I")) {
                    for (AbstractInsnNode instruction : method.instructions) {
                        if (!(instruction instanceof FieldInsnNode)) continue;
                        FieldInsnNode field = (FieldInsnNode) instruction;
                        AbstractInsnNode previous = previousInstruction(field);
                        AbstractInsnNode next = nextInstruction(field);
                        if (field.getOpcode() != Opcodes.GETSTATIC || !field.owner.equals("java/lang/Boolean")
                            || !field.desc.equals("Ljava/lang/Boolean;")
                            || (!field.name.equals("FALSE") && !field.name.equals("TRUE"))
                            || !(previous instanceof LdcInsnNode)
                            || !"unsafe".equals(((LdcInsnNode) previous).cst)
                            || !(next instanceof MethodInsnNode)) continue;
                        MethodInsnNode call = (MethodInsnNode) next;
                        if (!call.owner.equals("org/spongepowered/asm/util/Annotations")
                            || !call.name.equals("getValue")
                            || !call.desc.equals(
                                "(Lorg/objectweb/asm/tree/AnnotationNode;Ljava/lang/String;Ljava/lang/Object;)Ljava/lang/Object;"))
                            continue;
                        field.name = "TRUE";
                        matches++;
                    }
                } else if (OVERWRITES.equals(name) && method.name.equals("<init>") && method.desc.equals("()V")) {
                    for (AbstractInsnNode instruction : method.instructions.toArray()) {
                        if (instruction.getOpcode() != Opcodes.RETURN) continue;
                        InsnList defaults = new InsnList();
                        defaults.add(new VarInsnNode(Opcodes.ALOAD, 0));
                        defaults.add(new InsnNode(Opcodes.ICONST_1));
                        defaults.add(
                            new FieldInsnNode(
                                Opcodes.PUTFIELD,
                                OVERWRITES.replace('.', '/'),
                                "conformAccessModifiers",
                                "Z"));
                        method.instructions.insertBefore(instruction, defaults);
                        matches++;
                    }
                }
        }
        if (matches != 1) {
            throw new IllegalStateException("Unsupported Mixin compatibility defaults in " + name + ": " + matches);
        }
        handle.computeMaxs();
    }

    private static AbstractInsnNode previousInstruction(AbstractInsnNode node) {
        do {
            node = node.getPrevious();
        } while (node != null && node.getOpcode() < 0);
        return node;
    }

    private static AbstractInsnNode nextInstruction(AbstractInsnNode node) {
        do {
            node = node.getNext();
        } while (node != null && node.getOpcode() < 0);
        return node;
    }
}
