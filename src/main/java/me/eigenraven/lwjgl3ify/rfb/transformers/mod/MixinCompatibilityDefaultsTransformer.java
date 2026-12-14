package me.eigenraven.lwjgl3ify.rfb.transformers.mod;

import java.util.jar.Manifest;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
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
    private static final String LAUNCH_SERVICE = "org.spongepowered.asm.service.mojang.MixinServiceLaunchWrapper";
    private static final String BYTECODE_PROVIDER = "zone.rong.mixinbooter.service.BytecodeProvider";
    private static final String LOCK = "org/spongepowered/asm/util/ReEntranceLock";
    private static final String DEOBF = "net.minecraftforge.fml.common.asm.transformers.DeobfuscationTransformer";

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
        return handle.isPresent() && (AT.equals(name) || FLAGS.equals(name) || OVERWRITES.equals(name)
            || LAUNCH_SERVICE.equals(name) || BYTECODE_PROVIDER.equals(name));
    }

    @Override
    public void transformClass(ExtensibleClassLoader loader, Context context, Manifest manifest, String name,
        ClassNodeHandle handle) {
        int matches = 0;
        boolean metadataProvider = LAUNCH_SERVICE.equals(name) || BYTECODE_PROVIDER.equals(name);
        for (MethodNode method : handle.getNode().methods) {
            if (metadataProvider) {
                if (method.name.equals("applyTransformers") && preserveForgeRemapping(method)) matches++;
            } else if (AT.equals(name) && method.name.equals("unsafe") && method.desc.equals("()Z")) {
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

    private static boolean preserveForgeRemapping(MethodNode method) {
        JumpInsnNode skipExclusion = null;
        for (AbstractInsnNode instruction : method.instructions) {
            if (skipExclusion != null && instruction == skipExclusion.label) break;
            if (!(instruction instanceof MethodInsnNode call)) continue;
            if (call.owner.equals(LOCK) && call.name.equals("isSet") && call.desc.equals("()Z")
                && nextInstruction(call) instanceof JumpInsnNode jump && jump.getOpcode() == Opcodes.IFEQ) {
                skipExclusion = jump;
                continue;
            }
            if (skipExclusion == null || !call.name.equals("addTransformerExclusion")
                || !call.desc.equals("(Ljava/lang/String;)V")) continue;
            if (!(previousInstruction(call) instanceof MethodInsnNode getName)
                || !getName.owner.equals("org/spongepowered/asm/service/ILegacyClassTransformer")
                || !getName.name.equals("getName") || !getName.desc.equals("()Ljava/lang/String;")
                || !(previousInstruction(getName) instanceof VarInsnNode transformer)
                || transformer.getOpcode() != Opcodes.ALOAD) return false;

            AbstractInsnNode receiver = nextInstruction(call);
            if (receiver.getOpcode() != Opcodes.ALOAD
                || !(receiver.getNext() instanceof FieldInsnNode lock) || lock.getOpcode() != Opcodes.GETFIELD
                || !lock.desc.equals("L" + LOCK + ";")
                || !(lock.getNext() instanceof MethodInsnNode clear) || !clear.owner.equals(LOCK)
                || !clear.name.equals("clear") || clear.getNext().getOpcode() != Opcodes.POP) return false;

            InsnList guard = new InsnList();
            AbstractInsnNode afterClear = clear.getNext().getNext();
            while (receiver != afterClear) {
                AbstractInsnNode next = receiver.getNext();
                method.instructions.remove(receiver);
                guard.add(receiver);
                receiver = next;
            }
            guard.add(new LdcInsnNode(DEOBF));
            guard.add(new VarInsnNode(Opcodes.ALOAD, transformer.var));
            guard.add(getName.clone(null));
            guard.add(
                new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/String", "equals", "(Ljava/lang/Object;)Z", false));
            guard.add(new JumpInsnNode(Opcodes.IFNE, skipExclusion.label));
            method.instructions.insert(skipExclusion, guard);
            return true;
        }
        return false;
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
