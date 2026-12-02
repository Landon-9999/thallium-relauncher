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

public final class PatchLaunchClassLoader {

    public static void main(String[] args) throws Exception {
        Path output = Paths.get(args[1]);
        try (JarFile jar = new JarFile(args[0]);
            InputStream input = jar.getInputStream(jar.getJarEntry("net/minecraft/launchwrapper/LaunchClassLoader.class"))) {
            ClassReader reader = new ClassReader(input);
            ClassNode node = new ClassNode();
            reader.accept(node, 0);
            int patched = 0;
            for (MethodNode method : node.methods) {
                if (!method.name.equals("findClass") || !method.desc.equals("(Ljava/lang/String;)Ljava/lang/Class;")) continue;
                for (AbstractInsnNode insn : method.instructions) {
                    if (!(insn instanceof MethodInsnNode)) continue;
                    MethodInsnNode call = (MethodInsnNode) insn;
                    if (call.getOpcode() == Opcodes.INVOKEVIRTUAL && call.owner.equals("java/net/JarURLConnection")
                        && call.name.equals("getManifest") && call.desc.equals("()Ljava/util/jar/Manifest;")) {
                        call.setOpcode(Opcodes.INVOKESTATIC);
                        call.owner = "me/eigenraven/lwjgl3ify/bootstrap/ClassManifests";
                        call.name = "forConnection";
                        call.desc = "(Ljava/net/JarURLConnection;)Ljava/util/jar/Manifest;";
                        patched++;
                    }
                }
            }
            if (patched != 1) throw new IllegalStateException("Expected one RFB manifest lookup, found " + patched);
            ClassWriter writer = new ClassWriter(reader, 0);
            node.accept(writer);
            Path file = output.resolve(node.name + ".class");
            Files.createDirectories(file.getParent());
            Files.write(file, writer.toByteArray());
        }
    }
}
