package me.eigenraven.lwjgl3ify.rfb.transformers;

import java.io.IOException;
import java.io.InputStream;
import java.net.JarURLConnection;
import java.net.URL;
import java.util.Enumeration;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.Manifest;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import com.gtnewhorizons.retrofuturabootstrap.api.ClassNodeHandle;
import com.gtnewhorizons.retrofuturabootstrap.api.ExtensibleClassLoader;
import com.gtnewhorizons.retrofuturabootstrap.api.RfbClassTransformer;

public final class PatchyBootstrapTransformer implements RfbClassTransformer {

    private static final String BOOTSTRAP = "io.netty.bootstrap.Bootstrap";
    private static final String BOOTSTRAP_RESOURCE = "io/netty/bootstrap/Bootstrap.class";
    private static final String BLOCKLIST_RESOURCE = "com/mojang/patchy/BlockedServers.class";
    private static final String ADDRESS = "Ljava/net/SocketAddress;";
    private static final String FUTURE = "io/netty/channel/ChannelFuture";

    @Override
    public String id() {
        return "patchy-bootstrap";
    }

    @Override
    public boolean shouldTransformClass(ExtensibleClassLoader loader, Context context, Manifest manifest, String name,
        ClassNodeHandle handle) {
        return BOOTSTRAP.equals(name) || (name.startsWith(BOOTSTRAP + '$') && !isNettyTransport(manifest));
    }

    @Override
    public boolean transformClassIfNeeded(ExtensibleClassLoader loader, Context context, Manifest manifest, String name,
        ClassNodeHandle handle) {
        try {
            JarFile transport = null;
            JarFile patchy = null;
            Enumeration<URL> resources = loader.asURLClassLoader().findResources(BOOTSTRAP_RESOURCE);
            while (resources.hasMoreElements()) {
                if (!(resources.nextElement().openConnection() instanceof JarURLConnection connection)) continue;
                JarFile jar = connection.getJarFile();
                if (isNettyTransport(connection.getManifest())) {
                    if (transport == null) transport = jar;
                } else if (patchy == null && jar.getJarEntry(BLOCKLIST_RESOURCE) != null) {
                    patchy = jar;
                }
                if (transport != null && patchy != null) break;
            }
            if (transport == null || patchy == null) return false;

            String resource = name.replace('.', '/') + ".class";
            ClassNode bootstrap = isNettyTransport(manifest) ? handle.getNode() : readClass(transport, resource);
            if (BOOTSTRAP.equals(name)) carryBlocklist(bootstrap, readClass(patchy, BOOTSTRAP_RESOURCE));
            handle.setNode(bootstrap);
            return true;
        } catch (IOException e) {
            throw new IllegalStateException("Could not patch Netty Bootstrap with Mojang's server blocklist", e);
        }
    }

    private static boolean isNettyTransport(Manifest manifest) {
        return manifest != null && "io.netty.transport".equals(manifest.getMainAttributes().getValue("Automatic-Module-Name"));
    }

    private static ClassNode readClass(JarFile jar, String resource) throws IOException {
        JarEntry entry = jar.getJarEntry(resource);
        if (entry == null) throw new IOException(resource + " is missing from " + jar.getName());
        try (InputStream input = jar.getInputStream(entry)) {
            ClassNode node = new ClassNode();
            new ClassReader(input).accept(node, 0);
            return node;
        }
    }

    private static void carryBlocklist(ClassNode bootstrap, ClassNode patchy) {
        MethodNode check = requireMethod(patchy, "checkAddress", '(' + ADDRESS + ")L" + FUTURE + ';');
        MethodNode connect = requireMethod(bootstrap, "doResolveAndConnect", '(' + ADDRESS + ADDRESS + ")L" + FUTURE + ';');
        check.name = "thallium$checkAddress";
        check.access |= Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC;
        bootstrap.methods.add(check);

        LabelNode allowed = new LabelNode();
        InsnList guard = new InsnList();
        guard.add(new VarInsnNode(Opcodes.ALOAD, 0));
        guard.add(new VarInsnNode(Opcodes.ALOAD, 1));
        guard.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, bootstrap.name, check.name, check.desc, false));
        guard.add(new InsnNode(Opcodes.DUP));
        guard.add(new JumpInsnNode(Opcodes.IFNULL, allowed));
        guard.add(new InsnNode(Opcodes.ARETURN));
        guard.add(allowed);
        guard.add(new FrameNode(Opcodes.F_SAME1, 0, null, 1, new Object[] { FUTURE }));
        guard.add(new InsnNode(Opcodes.POP));
        connect.instructions.insert(guard);
        connect.maxStack = Math.max(connect.maxStack, 2);
    }

    private static MethodNode requireMethod(ClassNode node, String name, String descriptor) {
        for (MethodNode method : node.methods) {
            if (method.name.equals(name) && method.desc.equals(descriptor)) return method;
        }
        throw new IllegalStateException("Missing " + node.name + '.' + name + descriptor);
    }
}
