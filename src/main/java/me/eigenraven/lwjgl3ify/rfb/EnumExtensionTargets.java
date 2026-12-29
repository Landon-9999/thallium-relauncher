package me.eigenraven.lwjgl3ify.rfb;

import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.SourceInterpreter;
import org.objectweb.asm.tree.analysis.SourceValue;

import me.eigenraven.lwjgl3ify.compat.ClassMarkers;

final class EnumExtensionTargets extends MethodNode {

    static final String HELPER = "net/minecraftforge/common/util/EnumHelper";
    static final ClassMarkers CALL_NAMES = new ClassMarkers("addEnum", "testEnum");

    private static final SourceInterpreter SOURCES = new SourceInterpreter(Opcodes.ASM9) {

        @Override
        public SourceValue copyOperation(AbstractInsnNode instruction, SourceValue value) {
            return value;
        }
    };

    private final String owner;
    private final Set<String> targets;

    EnumExtensionTargets(String owner, int access, String name, String descriptor, Set<String> targets) {
        super(Opcodes.ASM9, access, name, descriptor, null, null);
        this.owner = owner;
        this.targets = targets;
    }

    @Override
    public void visitEnd() {
        boolean branching = !tryCatchBlocks.isEmpty();
        AbstractInsnNode lastCall = null;
        for (AbstractInsnNode insn = instructions.getFirst(); insn != null; insn = insn.getNext()) {
            int type = insn.getType();
            if (type == AbstractInsnNode.JUMP_INSN || type == AbstractInsnNode.TABLESWITCH_INSN
                || type == AbstractInsnNode.LOOKUPSWITCH_INSN) branching = true;
            if (isEnumCall(insn)) lastCall = insn;
        }
        if (lastCall == null) return;
        try {
            if (branching) {
                Frame<SourceValue>[] frames = new Analyzer<>(SOURCES).analyze(owner, this);
                for (int i = 0; i < frames.length; i++) {
                    if (frames[i] != null && isEnumCall(instructions.get(i))) {
                        collect(frames[i], (MethodInsnNode) instructions.get(i));
                    }
                }
            } else {
                scanLinear(lastCall);
            }
        } catch (AnalyzerException e) {
            LogManager.getLogger("Thallium Relauncher/Extensible Enums")
                .warn("Could not identify enum targets in {}.{}", owner, name, e);
        }
    }

    private void scanLinear(AbstractInsnNode lastCall) throws AnalyzerException {
        Frame<SourceValue> frame = new Frame<>(maxLocals, maxStack);
        int local = 0;
        if ((access & Opcodes.ACC_STATIC) == 0) frame.setLocal(local++, new SourceValue(1));
        for (Type arg : Type.getArgumentTypes(desc)) {
            frame.setLocal(local, SOURCES.newValue(arg));
            local += arg.getSize();
        }
        for (AbstractInsnNode insn = instructions.getFirst(); insn != null; insn = insn.getNext()) {
            int opcode = insn.getOpcode();
            if (opcode < 0) continue;
            if (opcode == Opcodes.ATHROW || (opcode >= Opcodes.IRETURN && opcode <= Opcodes.RETURN)) return;
            if (isEnumCall(insn)) collect(frame, (MethodInsnNode) insn);
            if (insn == lastCall) return;
            frame.execute(insn, SOURCES);
        }
    }

    private static boolean isEnumCall(AbstractInsnNode insn) {
        if (insn.getOpcode() != Opcodes.INVOKESTATIC) return false;
        MethodInsnNode call = (MethodInsnNode) insn;
        return HELPER.equals(call.owner) && (call.name.equals("addEnum") || call.name.equals("testEnum"))
            && call.desc.startsWith("(Ljava/lang/Class;");
    }

    private void collect(Frame<SourceValue> frame, MethodInsnNode call) {
        SourceValue argument = frame.getStack(frame.getStackSize() - Type.getArgumentCount(call.desc));
        for (AbstractInsnNode source : argument.insns) {
            if (!(source instanceof LdcInsnNode)) continue;
            Object constant = ((LdcInsnNode) source).cst;
            if (constant instanceof Type && ((Type) constant).getSort() == Type.OBJECT) {
                targets.add(((Type) constant).getClassName());
            }
        }
    }
}
