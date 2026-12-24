package me.eigenraven.lwjgl3ify.rfb.transformers;

import static org.objectweb.asm.Opcodes.*;

import java.util.jar.Attributes;
import java.util.jar.Manifest;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.tree.*;

import com.gtnewhorizons.retrofuturabootstrap.api.ClassNodeHandle;
import com.gtnewhorizons.retrofuturabootstrap.api.ExtensibleClassLoader;
import com.gtnewhorizons.retrofuturabootstrap.api.RfbClassTransformer;

public class ForgePatchTransformer implements RfbClassTransformer {

    final Logger logger = LogManager.getLogger("Thallium Relauncher/Forge Patches");

    @Override
    public @NotNull String id() {
        return "forge-patch";
    }

    public static final String CLASS_PATCH_MANAGER = "net.minecraftforge.fml.common.patcher.ClassPatchManager";
    public static final String TRACING_PRINT_STREAM = "net.minecraftforge.fml.common.TracingPrintStream";
    public static final String FML_SECURITY_MANAGER = "net.minecraftforge.fml.relauncher.FMLSecurityManager";
    private static final String SPLASH_PROGRESS = "net.minecraftforge.fml.client.SplashProgress";
    private static final String MOD_CANDIDATE = "net.minecraftforge.fml.common.discovery.ModCandidate";
    private static final String CORE_MOD_MANAGER = "net.minecraftforge.fml.relauncher.CoreModManager";
    private static final String LIBRARY_MANAGER = "net.minecraftforge.fml.relauncher.libraries.LibraryManager";
    private static final String BIN_PATCHES = "me/eigenraven/lwjgl3ify/redirects/ForgeBinPatches";
    private static final Attributes.Name THALLIUM_MOD_SIDE = new Attributes.Name("Thallium-ModSide");

    public static final String[] PATCHED_CLASSES = new String[] { CLASS_PATCH_MANAGER, TRACING_PRINT_STREAM,
        FML_SECURITY_MANAGER, SPLASH_PROGRESS, MOD_CANDIDATE, CORE_MOD_MANAGER, LIBRARY_MANAGER, ForgeRemapperPatch.TARGET };

    @Override
    public boolean shouldTransformClass(@NotNull ExtensibleClassLoader classLoader,
        @NotNull RfbClassTransformer.Context context, @Nullable Manifest manifest, @NotNull String className,
        @NotNull ClassNodeHandle classNode) {
        for (final String toPatch : PATCHED_CLASSES) {
            if (toPatch.equals(className)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void transformClass(@NotNull ExtensibleClassLoader classLoader, @NotNull RfbClassTransformer.Context context,
        @Nullable Manifest manifest, @NotNull String className, @NotNull ClassNodeHandle classNode) {
        if (!classNode.isPresent()) {
            return;
        }
        switch (className) {
            case CLASS_PATCH_MANAGER -> tfClassPatchManager(classNode);
            case TRACING_PRINT_STREAM -> tfTracingPrintStream(classNode);
            case FML_SECURITY_MANAGER -> tfFmlSecurityManager(classNode);
            case SPLASH_PROGRESS -> tfSplashProgress(classNode);
            case MOD_CANDIDATE -> tfModCandidate(classNode);
            case CORE_MOD_MANAGER, LIBRARY_MANAGER -> patchModSide(classNode);
            case ForgeRemapperPatch.TARGET -> ForgeRemapperPatch.apply(classNode);
        }
    }

    public static String modSide(Attributes attributes, Attributes.Name forgeKey) {
        String override = attributes.getValue(THALLIUM_MOD_SIDE);
        return override != null ? override : attributes.getValue(forgeKey);
    }

    private static void patchModSide(ClassNodeHandle handle) {
        ClassNode node = handle.getNode();
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions) {
                if (!(insn instanceof FieldInsnNode key) || key.getOpcode() != GETSTATIC
                    || !"MODSIDE".equals(key.name) || !"net/minecraftforge/fml/relauncher/libraries/LibraryManager".equals(key.owner)
                    || !(key.getNext() instanceof MethodInsnNode read) || read.getOpcode() != INVOKEVIRTUAL
                    || !"java/util/jar/Attributes".equals(read.owner) || !"getValue".equals(read.name)
                    || !"(Ljava/util/jar/Attributes$Name;)Ljava/lang/String;".equals(read.desc)) continue;
                method.instructions.set(read, new MethodInsnNode(
                    INVOKESTATIC, "me/eigenraven/lwjgl3ify/rfb/transformers/ForgePatchTransformer", "modSide",
                    "(Ljava/util/jar/Attributes;Ljava/util/jar/Attributes$Name;)Ljava/lang/String;", false));
                handle.markDirty();
                return;
            }
        }
        throw new IllegalStateException("Missing Forge ModSide lookup in " + node.name);
    }

    private void tfModCandidate(@NotNull ClassNodeHandle handle) {
        final ClassNode node = handle.getNode();
        if (node != null && node.methods != null) {
            for (final MethodNode method : node.methods) {
                if (!"<init>".equals(method.name)) {
                    continue;
                }
                for (final AbstractInsnNode instruction : method.instructions) {
                    if (instruction instanceof FieldInsnNode field && field.getOpcode() == PUTFIELD
                        && "net/minecraftforge/fml/common/discovery/ModCandidate".equals(field.owner)
                        && "modContainer".equals(field.name)
                        && "Ljava/io/File;".equals(field.desc)) {
                        method.instructions.insertBefore(
                            field,
                            new MethodInsnNode(
                                INVOKEVIRTUAL,
                                "java/io/File",
                                "getCanonicalFile",
                                "()Ljava/io/File;",
                                false));
                        handle.markDirty();
                        return;
                    }
                }
            }
        }
        throw new IllegalStateException("Forge ModCandidate constructor missing its mod container assignment");
    }

    private void tfSplashProgress(@NotNull ClassNodeHandle handle) {
        final ClassNode node = handle.getNode();
        if (node != null && node.methods != null) {
            for (final MethodNode method : node.methods) {
                if ("start".equals(method.name) && "()V".equals(method.desc)) {
                    method.instructions.insert(
                        new MethodInsnNode(
                            INVOKESTATIC,
                            "me/eigenraven/lwjgl3ify/startupdialog/StartupLoadingScreen",
                            "finish",
                            "()V",
                            false));
                    return;
                }
            }
        }
        logger.error("Forge splash missing the start method; loading screen cannot hand off");
    }

    private void tfTracingPrintStream(@NotNull ClassNodeHandle handle) {
        // Add a close() override that does not close the underlying stream
        // Pack200 tries to close this stream when loading patches.
        final ClassNode node = handle.getNode();
        if (node == null || node.methods == null) {
            logger.error("Tracing print stream missing class data");
            return;
        }
        if (node.methods.stream()
            .anyMatch(m -> "close".equals(m.name) && "()V".equals(m.desc))) {
            logger.warn("{} already has a close method", TRACING_PRINT_STREAM);
            // Someone already added a close method
            return;
        }
        final MethodVisitor mv = node.visitMethod(ACC_PUBLIC, "close", "()V", null, null);
        mv.visitInsn(RETURN);
        mv.visitMaxs(0, 1);
        mv.visitEnd();
    }

    private static Integer tryIconst(AbstractInsnNode i) {
        return switch (i.getOpcode()) {
            case ICONST_0 -> 0;
            case ICONST_1 -> 1;
            case ICONST_2 -> 2;
            case ICONST_3 -> 3;
            case ICONST_4 -> 4;
            case ICONST_5 -> 5;
            case ICONST_M1 -> -1;
            case LDC -> {
                final Object cst = ((LdcInsnNode) i).cst;
                if (cst instanceof Integer) {
                    yield (Integer) cst;
                } else {
                    yield null;
                }
            }
            default -> null;
        };
    }

    private static AbstractInsnNode makeIconst(int i) {
        return switch (i) {
            case 0 -> new InsnNode(ICONST_0);
            case 1 -> new InsnNode(ICONST_1);
            case 2 -> new InsnNode(ICONST_2);
            case 3 -> new InsnNode(ICONST_3);
            case 4 -> new InsnNode(ICONST_4);
            case 5 -> new InsnNode(ICONST_5);
            case -1 -> new InsnNode(ICONST_M1);
            default -> new LdcInsnNode(i);
        };
    }

    private void tfFmlSecurityManager(@NotNull ClassNodeHandle handle) {
        // Fix an ArrayIndexOutOfBounds exception due to off-by-1 array length checks
        final ClassNode node = handle.getNode();
        if (node == null || node.methods == null) {
            logger.error("FML security manager missing class data");
            return;
        }
        final MethodNode checkPermission = node.methods.stream()
            .filter(m -> "checkPermission".equals(m.name) && "(Ljava/security/Permission;)V".equals(m.desc))
            .findFirst()
            .orElse(null);
        if (checkPermission == null || checkPermission.instructions == null
            || checkPermission.instructions.size() < 5) {
            logger.error("FML security manager missing the checkPermission method");
            return;
        }
        final InsnList chkInsns = checkPermission.instructions;
        // Search for a iconst_A; if_icmple; _; iconst_A+1 pattern and fix it
        final int insns = chkInsns.size();
        int matches = 0;
        for (int i = 0; i < insns - 4; i++) {
            final AbstractInsnNode i_iconstA = chkInsns.get(i);
            final AbstractInsnNode i_icmple = chkInsns.get(i + 1);
            final AbstractInsnNode i_iconstAp1 = chkInsns.get(i + 3);
            if (i_icmple.getOpcode() != IF_ICMPLE) {
                continue;
            }
            final Integer A = tryIconst(i_iconstA);
            final Integer Ap1 = tryIconst(i_iconstAp1);
            if (A == null || Ap1 == null || Ap1 != A + 1) {
                continue;
            }
            matches++;
            chkInsns.set(i_iconstA, makeIconst(A + 1));
        }

        if (matches < 2) {
            logger.warn("Only found {}<2 instances of AIOOB fixes in FMLSecurityManager", matches);
        }
    }

    private void tfClassPatchManager(@NotNull ClassNodeHandle handle) {
        // Fix an infinite loop if an EOFException happens
        final ClassNode node = handle.getNode();
        if (node == null || node.methods == null) {
            logger.error("Class patch manager missing class data");
            return;
        }
        for (final MethodNode mn : node.methods) {
            if (!"setup".equals(mn.name)) {
                continue;
            }
            if (mn.instructions == null || mn.instructions.size() == 0) {
                logger.error("ClassPatchManager#setup(Side) missing code");
                return;
            }
            if ("(Lnet/minecraftforge/fml/relauncher/Side;)V".equals(mn.desc) && cacheBinPatches(mn)) {
                handle.computeMaxs();
                handle.markDirty();
            }
            for (final AbstractInsnNode insn : mn.instructions) {
                if (insn.getOpcode() != INVOKEVIRTUAL) {
                    continue;
                }
                if (!(insn instanceof MethodInsnNode minsn)) {
                    continue;
                }
                if (!"java/util/jar/JarInputStream".equals(minsn.owner)) {
                    continue;
                }
                if (!"getNextJarEntry".equals(minsn.name)) {
                    continue;
                }
                // redirect
                minsn.setOpcode(INVOKESTATIC);
                minsn.owner = "me/eigenraven/lwjgl3ify/redirects/JarInputStream";
                minsn.name = "getNextJarEntrySafe";
                minsn.desc = "(Ljava/util/jar/JarInputStream;)Ljava/util/jar/JarEntry;";
            }
        }
    }

    private static AbstractInsnNode nextInstruction(AbstractInsnNode node) {
        do {
            node = node.getNext();
        } while (node != null && node.getOpcode() < 0);
        return node;
    }

    private static boolean cacheBinPatches(MethodNode method) {
        for (TryCatchBlockNode block : method.tryCatchBlocks) {
            if (!"java/lang/Exception".equals(block.type)
                || !(nextInstruction(block.start) instanceof TypeInsnNode start) || start.getOpcode() != NEW
                || !"LZMA/LzmaInputStream".equals(start.desc) || start.getNext().getOpcode() != DUP
                || !(start.getNext().getNext() instanceof VarInsnNode source) || source.getOpcode() != ALOAD
                || !(nextInstruction(block.end) instanceof JumpInsnNode done) || done.getOpcode() != GOTO) continue;

            MethodInsnNode bytes = null;
            for (AbstractInsnNode insn = start; insn != block.end; insn = insn.getNext()) {
                if (insn instanceof FrameNode) break;
                if (!(insn instanceof MethodInsnNode call)) continue;
                if (call.getOpcode() == INVOKEVIRTUAL && "java/io/ByteArrayOutputStream".equals(call.owner)
                    && "toByteArray".equals(call.name) && "()[B".equals(call.desc)) bytes = call;
                if (bytes == null || call.getOpcode() != INVOKESPECIAL || !"java/util/jar/JarInputStream".equals(call.owner)
                    || !"<init>".equals(call.name) || !"(Ljava/io/InputStream;)V".equals(call.desc)
                    || !(call.getNext() instanceof VarInsnNode jar) || jar.getOpcode() != ASTORE) continue;

                InsnList lookup = new InsnList();
                lookup.add(new VarInsnNode(ALOAD, source.var));
                lookup.add(new MethodInsnNode(INVOKESTATIC, BIN_PATCHES, "open", "(Ljava/io/InputStream;)L" + BIN_PATCHES + ";", false));
                lookup.add(new InsnNode(DUP));
                lookup.add(new VarInsnNode(ASTORE, source.var));
                lookup.add(new MethodInsnNode(INVOKEVIRTUAL, BIN_PATCHES, "cachedJar", "()Ljava/util/jar/JarInputStream;", false));
                lookup.add(new InsnNode(DUP));
                lookup.add(new VarInsnNode(ASTORE, jar.var));
                lookup.add(new JumpInsnNode(IFNONNULL, done.label));
                method.instructions.insertBefore(start, lookup);

                InsnList save = new InsnList();
                save.add(new VarInsnNode(ALOAD, source.var));
                save.add(new InsnNode(SWAP));
                save.add(new MethodInsnNode(INVOKEVIRTUAL, BIN_PATCHES, "save", "([B)[B", false));
                method.instructions.insert(bytes, save);
                return true;
            }
        }
        return false;
    }
}
