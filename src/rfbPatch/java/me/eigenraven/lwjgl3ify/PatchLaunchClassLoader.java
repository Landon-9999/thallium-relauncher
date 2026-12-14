package me.eigenraven.lwjgl3ify;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.jar.JarFile;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
 import org.objectweb.asm.tree.VarInsnNode;

public final class PatchLaunchClassLoader {

    private static final String CLASS_URLS = "me/eigenraven/lwjgl3ify/bootstrap/ClassUrls";

    public static void main(String[] args) throws Exception {
        Path output = Paths.get(args[1]);
        try (JarFile jar = new JarFile(args[0]);
            InputStream input = jar.getInputStream(jar.getJarEntry("net/minecraft/launchwrapper/LaunchClassLoader.class"))) {
            ClassReader reader = new ClassReader(input);
            ClassNode node = new ClassNode();
            reader.accept(node, 0);
             int manifests = 0;
             int lookups = 0;
             int additions = 0;
             for (MethodNode method : node.methods) {
                 boolean addUrl = (method.name.equals("addURL") || method.name.equals("addSilentURL"))
                     && method.desc.equals("(Ljava/net/URL;)V");
                 for (AbstractInsnNode insn : method.instructions) {
                     if (addUrl && insn.getOpcode() == Opcodes.RETURN) {
                         method.instructions.insertBefore(insn, new VarInsnNode(Opcodes.ALOAD, 0));
                         method.instructions.insertBefore(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, CLASS_URLS,
                             "invalidate", "(Ljava/net/URLClassLoader;)V", false));
                         additions++;
                     }
                     if (!(insn instanceof MethodInsnNode) || insn.getOpcode() != Opcodes.INVOKEVIRTUAL) continue;
                     MethodInsnNode call = (MethodInsnNode) insn;
                     if (method.name.equals("findClass") && call.owner.equals("java/net/JarURLConnection")
                        && call.name.equals("getManifest") && call.desc.equals("()Ljava/util/jar/Manifest;")) {
                        call.setOpcode(Opcodes.INVOKESTATIC);
                        call.owner = "me/eigenraven/lwjgl3ify/bootstrap/ClassManifests";
                        call.name = "forConnection";
                        call.desc = "(Ljava/net/JarURLConnection;)Ljava/util/jar/Manifest;";
                         manifests++;
                     } else if (call.owner.equals(node.name) && call.name.equals("findResource")
                         && call.desc.equals("(Ljava/lang/String;)Ljava/net/URL;")) {
                         call.setOpcode(Opcodes.INVOKESTATIC);
                         call.owner = CLASS_URLS;
                         call.name = "find";
                         call.desc = "(Ljava/net/URLClassLoader;Ljava/lang/String;)Ljava/net/URL;";
                         lookups++;
                    }
                }
            }
             if (manifests != 1 || lookups != 2 || additions != 2) {
                 throw new IllegalStateException("Unexpected RFB patch sites: manifests=" + manifests
                     + ", class lookups=" + lookups + ", URL additions=" + additions);
             }
            ClassWriter writer = new ClassWriter(reader, 0);
            node.accept(writer);
            Path file = output.resolve(node.name + ".class");
            Files.createDirectories(file.getParent());
            Files.write(file, writer.toByteArray());
        }
    }
}
