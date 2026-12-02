package me.eigenraven.lwjgl3ify.rfb.transformers;

import static org.objectweb.asm.Opcodes.*;

import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.tree.*;

import com.gtnewhorizons.retrofuturabootstrap.api.ClassNodeHandle;

final class ForgeRemapperPatch {

    static final String TARGET = "net.minecraftforge.fml.common.asm.transformers.deobf.FMLDeobfuscatingRemapper";
    private static final String STRING = "Ljava/lang/String;";
    private static final String MAP = "Ljava/util/Map;";
    private static final String NAMES = "Lcom/google/common/collect/BiMap;";
    private static final String PROOF = "lwjgl3ify$packagedNamesUnchanged";
    private static final String HELPER = "me/eigenraven/lwjgl3ify/bootstrap/ForgeDescriptors";

    private ForgeRemapperPatch() {}

    static void apply(ClassNodeHandle handle) {
        ClassNode node = handle.getNode();
        if (node == null || !"org/objectweb/asm/commons/Remapper".equals(node.superName)) return;
        if (node.fields.stream().anyMatch(field -> PROOF.equals(field.name))) return;
        boolean descriptors = true;
        boolean changed = false;
        for (MethodNode method : node.methods) {
            switch (method.name) {
                case "mapMethodName" -> {
                    if (method.desc.equals("(" + STRING + STRING + STRING + ")" + STRING)) {
                        changed |= guardOwnerMap(node, method, "getMethodMap", "(" + STRING + ")" + MAP);
                    }
                }
                case "mapFieldName" -> {
                    if (method.desc.equals("(" + STRING + STRING + STRING + "Z)" + STRING)) {
                        changed |= guardOwnerMap(node, method, "getFieldMap", "(" + STRING + "Z)" + MAP);
                    }
                }
                case "mapType", "mapDesc", "mapMethodDesc" -> descriptors = false;
            }
        }
        if (descriptors && trackMappingTable(node)) {
            node.visitField(ACC_PRIVATE | ACC_SYNTHETIC, PROOF, MAP, null, null).visitEnd();
            addIdentityGuard(node, "mapType", "unchangedType");
            addIdentityGuard(node, "mapDesc", "unchangedDescriptor");
            addIdentityGuard(node, "mapMethodDesc", "unchangedMethodDescriptor");
            changed = true;
        }
        if (changed) {
            handle.computeMaxs();
            handle.markDirty();
        }
    }

    private static boolean guardOwnerMap(ClassNode node, MethodNode method, String getter, String descriptor) {
        LabelNode unchanged = null;
        for (AbstractInsnNode insn : method.instructions) {
            if (insn instanceof JumpInsnNode jump && jump.getOpcode() == IFNULL) {
                AbstractInsnNode target = jump.label;
                while (target != null && target.getOpcode() < 0) target = target.getNext();
                if (target instanceof VarInsnNode load && load.getOpcode() == ALOAD && load.var == 2
                    && load.getNext().getOpcode() == ARETURN) unchanged = jump.label;
            }
            if (!(insn instanceof MethodInsnNode call) || call.getOpcode() != INVOKESPECIAL
                || !node.name.equals(call.owner) || !getter.equals(call.name) || !descriptor.equals(call.desc)) continue;
            if (!(call.getNext() instanceof VarInsnNode store) || store.getOpcode() != ASTORE) return false;
            if (unchanged == null) return false;
            InsnList guard = new InsnList();
            guard.add(new VarInsnNode(ALOAD, store.var));
            guard.add(new JumpInsnNode(IFNULL, unchanged));
            guard.add(new VarInsnNode(ALOAD, store.var));
            guard.add(new MethodInsnNode(INVOKEINTERFACE, "java/util/Map", "isEmpty", "()Z", true));
            guard.add(new JumpInsnNode(IFNE, unchanged));
            method.instructions.insert(store, guard);
            return true;
        }
        return false;
    }

    private static boolean trackMappingTable(ClassNode node) {
        boolean found = false;
        for (MethodNode method : node.methods) {
            if (!method.name.equals("setup") && !method.name.equals("setupLoadOnly")) continue;
            for (AbstractInsnNode insn : method.instructions) {
                if (!(insn instanceof FieldInsnNode field) || field.getOpcode() != PUTFIELD
                    || !node.name.equals(field.owner) || !"classNameBiMap".equals(field.name)
                    || !NAMES.equals(field.desc)) continue;
                if (!(field.getPrevious() instanceof MethodInsnNode build)
                    || !"com/google/common/collect/ImmutableBiMap$Builder".equals(build.owner)
                    || !"build".equals(build.name) || !"()Lcom/google/common/collect/ImmutableBiMap;".equals(build.desc))
                    continue;
                method.instructions.insertBefore(field, new InsnNode(DUP2));
                InsnList proof = new InsnList();
                proof.add(new MethodInsnNode(INVOKESTATIC, HELPER, "validate", "(" + MAP + ")" + MAP, false));
                proof.add(new FieldInsnNode(PUTFIELD, node.name, PROOF, MAP));
                method.instructions.insert(field, proof);
                found = true;
            }
        }
        return found;
    }

    private static void addIdentityGuard(ClassNode node, String name, String predicate) {
        String descriptor = "(" + STRING + ")" + STRING;
        MethodVisitor mv = node.visitMethod(ACC_PUBLIC, name, descriptor, null, null);
        Label stock = new Label();
        mv.visitCode();
        mv.visitVarInsn(ALOAD, 0);
        mv.visitFieldInsn(GETFIELD, node.name, PROOF, MAP);
        mv.visitJumpInsn(IFNULL, stock);
        mv.visitVarInsn(ALOAD, 0);
        mv.visitFieldInsn(GETFIELD, node.name, PROOF, MAP);
        mv.visitVarInsn(ALOAD, 0);
        mv.visitFieldInsn(GETFIELD, node.name, "classNameBiMap", NAMES);
        mv.visitJumpInsn(IF_ACMPNE, stock);
        mv.visitVarInsn(ALOAD, 1);
        mv.visitMethodInsn(INVOKESTATIC, HELPER, predicate, "(" + STRING + ")Z", false);
        mv.visitJumpInsn(IFEQ, stock);
        mv.visitVarInsn(ALOAD, 1);
        mv.visitInsn(ARETURN);
        mv.visitLabel(stock);
        mv.visitFrame(F_SAME, 0, null, 0, null);
        mv.visitVarInsn(ALOAD, 0);
        mv.visitVarInsn(ALOAD, 1);
        mv.visitMethodInsn(INVOKESPECIAL, node.superName, name, descriptor, false);
        mv.visitInsn(ARETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
    }
}
