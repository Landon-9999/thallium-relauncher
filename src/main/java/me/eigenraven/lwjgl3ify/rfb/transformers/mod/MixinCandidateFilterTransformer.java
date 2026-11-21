package me.eigenraven.lwjgl3ify.rfb.transformers.mod;

import java.util.jar.Manifest;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import com.gtnewhorizons.retrofuturabootstrap.api.ClassNodeHandle;
import com.gtnewhorizons.retrofuturabootstrap.api.ExtensibleClassLoader;
import com.gtnewhorizons.retrofuturabootstrap.api.RfbClassTransformer;

public final class MixinCandidateFilterTransformer implements RfbClassTransformer {

    private static final String TARGET = "org.spongepowered.asm.mixin.transformer.MixinConfig";
    private static final String OWNER = TARGET.replace('.', '/');
    private static final String REGISTRY = "me/eigenraven/lwjgl3ify/compat/mixinloader/MixinRegistry";
    private static final String PREPARE = "(Ljava/lang/String;Ljava/util/List;Z"
        + "Lorg/spongepowered/asm/mixin/transformer/ext/Extensions;)V";
    private static final String FILTER = "(Ljava/lang/String;Ljava/util/List;)Ljava/util/List;";

    @Override
    public String id() {
        return "mixin-candidate-filter";
    }

    @Override
    public String[] sortBefore() {
        return new String[] { "mixin:mixin" };
    }

    @Override
    public boolean shouldTransformClass(ExtensibleClassLoader loader, Context context, Manifest manifest, String name,
        ClassNodeHandle handle) {
        return handle.isPresent() && TARGET.equals(name);
    }

    @Override
    public void transformClass(ExtensibleClassLoader loader, Context context, Manifest manifest, String name,
        ClassNodeHandle handle) {
        ClassNode node = handle.getNode();
        if (node == null || !OWNER.equals(node.name)) throw unsupported("missing class");
        int fields = 0;
        for (FieldNode field : node.fields) {
            if (!field.name.equals("mixinPackage")) continue;
            if (!field.desc.equals("Ljava/lang/String;") || (field.access & Opcodes.ACC_STATIC) != 0)
                throw unsupported("mixinPackage field");
            fields++;
        }
        if (fields != 1) throw unsupported("mixinPackage field count: " + fields);
        MethodNode prepare = null;
        for (MethodNode method : node.methods) {
            if (!method.name.equals("prepareMixins") || !method.desc.equals(PREPARE)) continue;
            if (prepare != null || (method.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) != 0
                || method.instructions.size() == 0) throw unsupported("prepareMixins method");
            prepare = method;
        }
        if (prepare == null) throw unsupported("prepareMixins descriptor");
        int calls = 0;
        for (AbstractInsnNode instruction : prepare.instructions) {
            if (!(instruction instanceof MethodInsnNode)) continue;
            MethodInsnNode call = (MethodInsnNode) instruction;
            if (call.owner.equals(REGISTRY) && call.name.equals("filterMixins")) calls++;
        }
        if (calls != 0) {
            if (calls != 1 || !hasFilterAtHead(prepare)) throw unsupported("existing candidate filter");
            return;
        }
        InsnList hook = new InsnList();
        hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
        hook.add(new FieldInsnNode(Opcodes.GETFIELD, OWNER, "mixinPackage", "Ljava/lang/String;"));
        hook.add(new VarInsnNode(Opcodes.ALOAD, 2));
        hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, REGISTRY, "filterMixins", FILTER, false));
        hook.add(new VarInsnNode(Opcodes.ASTORE, 2));
        prepare.instructions.insert(hook);
        handle.computeMaxs();
    }

    private static boolean hasFilterAtHead(MethodNode method) {
        AbstractInsnNode instruction = nextInstruction(method.instructions.getFirst());
        if (!isVariable(instruction, Opcodes.ALOAD, 0)) return false;
        instruction = nextInstruction(instruction.getNext());
        if (!(instruction instanceof FieldInsnNode)) return false;
        FieldInsnNode field = (FieldInsnNode) instruction;
        if (field.getOpcode() != Opcodes.GETFIELD || !field.owner.equals(OWNER) || !field.name.equals("mixinPackage")
            || !field.desc.equals("Ljava/lang/String;")) return false;
        instruction = nextInstruction(instruction.getNext());
        if (!isVariable(instruction, Opcodes.ALOAD, 2)) return false;
        instruction = nextInstruction(instruction.getNext());
        if (!(instruction instanceof MethodInsnNode)) return false;
        MethodInsnNode call = (MethodInsnNode) instruction;
        if (call.getOpcode() != Opcodes.INVOKESTATIC || !call.owner.equals(REGISTRY) || !call.name.equals("filterMixins")
            || !call.desc.equals(FILTER) || call.itf) return false;
        return isVariable(nextInstruction(instruction.getNext()), Opcodes.ASTORE, 2);
    }

    private static boolean isVariable(AbstractInsnNode instruction, int opcode, int variable) {
        return instruction instanceof VarInsnNode && instruction.getOpcode() == opcode
            && ((VarInsnNode) instruction).var == variable;
    }

    private static AbstractInsnNode nextInstruction(AbstractInsnNode instruction) {
        while (instruction != null && instruction.getOpcode() < 0) instruction = instruction.getNext();
        return instruction;
    }

    private static IllegalStateException unsupported(String detail) {
        return new IllegalStateException("Unsupported MixinConfig candidate filtering: " + detail);
    }
}
