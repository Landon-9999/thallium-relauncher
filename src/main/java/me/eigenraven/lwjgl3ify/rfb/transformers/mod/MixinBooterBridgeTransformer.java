package me.eigenraven.lwjgl3ify.rfb.transformers.mod;

import java.nio.charset.StandardCharsets;
import java.util.jar.Manifest;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.tree.*;

import com.gtnewhorizons.retrofuturabootstrap.api.ClassNodeHandle;
import com.gtnewhorizons.retrofuturabootstrap.api.ExtensibleClassLoader;
import com.gtnewhorizons.retrofuturabootstrap.api.RfbClassTransformer;

public final class MixinBooterBridgeTransformer implements RfbClassTransformer {

    private static final String OLD = "zone/rong/mixinbooter/";
    private static final String OWN = "me/eigenraven/lwjgl3ify/compat/mixinloader/";
    private static final String REGISTRY = "fermiumbooter.FermiumRegistryAPI";
    private static final String METADATA = "net.minecraftforge.fml.common.MetadataCollection";
    private static final String CONTAINER = "net.minecraftforge.fml.common.FMLModContainer";

    public String id() {
        return "mixin-loader-bridge";
    }

    public String[] sortBefore() {
        return new String[] { "mixin:mixin" };
    }

    public boolean shouldTransformClass(ExtensibleClassLoader loader, Context context, Manifest manifest, String name,
        ClassNodeHandle handle) {
        if (!handle.isPresent() || name == null
            || name.startsWith("me.eigenraven.lwjgl3ify.")
            || name.startsWith("zone.rong.mixinbooter.")) return false;
        if (REGISTRY.equals(name) || METADATA.equals(name) || CONTAINER.equals(name)) return true;
        byte[] bytes = handle.getOriginalBytes();
        return bytes != null && new String(bytes, StandardCharsets.ISO_8859_1).contains("mixinbooter");
    }

    public void transformClass(ExtensibleClassLoader loader, Context context, Manifest manifest, String name,
        ClassNodeHandle handle) {
        ClassNode node = handle.getNode();
        if (node == null) return;
        if (REGISTRY.equals(name)) {
            int count = 0;
            for (MethodNode method : node.methods) {
                if (!method.desc.equals("()Ljava/util/HashMap;")
                    || (!method.name.equals("getEarlyMixins") && !method.name.equals("getLateMixins"))) continue;
                InsnList hook = new InsnList();
                hook.add(new InsnNode(method.name.equals("getLateMixins") ? Opcodes.ICONST_1 : Opcodes.ICONST_0));
                hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, OWN + "FermiumBridge", "register", "(Z)V", false));
                method.instructions.insert(hook);
                count++;
            }
            if (count != 2)
                throw new IllegalStateException("Unsupported FermiumBooter registry for mixin loader bridge");
        } else if (CONTAINER.equals(name)) {
            int count = 0;
            for (MethodNode method : node.methods) {
                if (!method.name.equals("<init>") || !method.desc.equals(
                    "(Ljava/lang/String;Lnet/minecraftforge/fml/common/discovery/ModCandidate;Ljava/util/Map;)V"))
                    continue;
                InsnList hook = new InsnList();
                hook.add(new VarInsnNode(Opcodes.ALOAD, 3));
                hook.add(
                    new MethodInsnNode(
                        Opcodes.INVOKESTATIC,
                        OWN + "FermiumBridge",
                        "adaptDescriptor",
                        "(Ljava/util/Map;)Ljava/util/Map;",
                        false));
                hook.add(new VarInsnNode(Opcodes.ASTORE, 3));
                method.instructions.insert(hook);
                count++;
            }
            if (count != 1) throw new IllegalStateException("Unsupported Forge mod descriptor for mixin loader bridge");
        } else if (METADATA.equals(name)) {
            for (MethodNode method : node.methods) {
                if (!method.name.equals("getMetadataForId") || !method.desc
                    .equals("(Ljava/lang/String;Ljava/util/Map;)Lnet/minecraftforge/fml/common/ModMetadata;")) continue;
                for (AbstractInsnNode insn : method.instructions.toArray()) if (insn.getOpcode() == Opcodes.ARETURN) {
                    method.instructions.insertBefore(
                        insn,
                        new MethodInsnNode(
                            Opcodes.INVOKESTATIC,
                            OWN + "FermiumBridge",
                            "adaptMetadata",
                            "(Lnet/minecraftforge/fml/common/ModMetadata;)Lnet/minecraftforge/fml/common/ModMetadata;",
                            false));
                }
            }
        } else {
            ClassNode remapped = new ClassNode();
            node.accept(new ClassRemapper(remapped, new Remapper() {

                @Override
                public Object mapValue(Object value) {
                    if (value instanceof String && ((String) value).startsWith("zone.rong.mixinbooter.")) {
                        return map(((String) value).replace('.', '/')).replace('/', '.');
                    }
                    return super.mapValue(value);
                }

                @Override
                public String map(String type) {
                    if (!type.startsWith(OLD)) return type;
                    String api = type.substring(OLD.length());
                    if (!api.equals("IEarlyMixinLoader") && !api.equals("ILateMixinLoader")
                        && !api.equals("IMixinConfigHijacker")
                        && !api.equals("MixinLoader")
                        && !api.equals("Context")
                        && !api.equals("Context$ModLoader")) {
                        throw new IllegalStateException("Unsupported MixinBooter API: " + type);
                    }
                    return OWN + api;
                }
            }));
            if (remapped.visibleAnnotations != null) for (AnnotationNode annotation : remapped.visibleAnnotations) {
                if (!annotation.desc.equals("Lnet/minecraftforge/fml/common/Mod;") || annotation.values == null)
                    continue;
                for (int i = 0; i < annotation.values.size(); i += 2) {
                    if (annotation.values.get(i)
                        .equals("dependencies")) {
                        String deps = (String) annotation.values.get(i + 1);
                        annotation.values
                            .set(i + 1, deps.replaceAll("(?<=:)mixinbooter(?:@[^;]+)?(?=;|$)", "fermiumbooter"));
                    }
                }
            }
            handle.setNode(remapped);
        }
        handle.computeMaxs();
    }
}
