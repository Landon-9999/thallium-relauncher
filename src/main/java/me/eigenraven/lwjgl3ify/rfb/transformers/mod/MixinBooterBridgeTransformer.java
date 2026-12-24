package me.eigenraven.lwjgl3ify.rfb.transformers.mod;

import java.util.ArrayList;
import java.util.List;
import java.util.jar.Manifest;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.tree.*;

import com.gtnewhorizons.retrofuturabootstrap.api.ClassNodeHandle;
import com.gtnewhorizons.retrofuturabootstrap.api.ExtensibleClassLoader;
import com.gtnewhorizons.retrofuturabootstrap.api.RfbClassTransformer;

import me.eigenraven.lwjgl3ify.compat.ClassMarkers;
import me.eigenraven.lwjgl3ify.compat.mixinloader.LoaderEnvironment;

public final class MixinBooterBridgeTransformer implements RfbClassTransformer {

    private static final String OLD = "zone/rong/mixinbooter/";
    private static final String FERMIUM = "fermiumbooter/";
    private static final String OWN = "me/eigenraven/lwjgl3ify/compat/mixinloader/";
    private static final String METADATA = "net.minecraftforge.fml.common.MetadataCollection";
    private static final String CONTAINER = "net.minecraftforge.fml.common.FMLModContainer";
    private static final String LOADER = "net.minecraftforge.fml.common.Loader";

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
            || name.startsWith("zone.rong.mixinbooter.")
            || name.startsWith("fermiumbooter.")
            || name.startsWith("org.spongepowered.")
            || name.startsWith("com.llamalad7.mixinextras.")) return false;
        if (METADATA.equals(name) || CONTAINER.equals(name) || LOADER.equals(name)) return true;
        byte[] bytes = handle.getOriginalBytes();
        return bytes != null && BridgeMarkers.MISSING != null && BridgeMarkers.MISSING.matches(bytes);
    }

    private static final class BridgeMarkers {

        static final ClassMarkers MISSING = missingMarkers();

        private static ClassMarkers missingMarkers() {
            List<String> markers = new ArrayList<>(3);
            if (!LoaderEnvironment.hasMixinBooter()) {
                markers.add("mixinbooter");
            } else if (!LoaderEnvironment.hasNativeModDiscoverer()) {
                markers.add("zone/rong/mixinbooter/service/ModDiscoverer");
                markers.add("zone.rong.mixinbooter.service.ModDiscoverer");
            }
            if (!LoaderEnvironment.hasFermiumBooter()) markers.add("fermiumbooter");
            return markers.isEmpty() ? null : new ClassMarkers(markers.toArray(new String[0]));
        }
    }

    public void transformClass(ExtensibleClassLoader loader, Context context, Manifest manifest, String name,
        ClassNodeHandle handle) {
        ClassNode node = handle.getNode();
        if (node == null) return;
        if (LOADER.equals(name)) {
            int count = 0;
            for (MethodNode method : node.methods) {
                if (!method.name.equals("loadMods") || !method.desc.equals("(Ljava/util/List;)V")) continue;
                int transitions = 0;
                for (AbstractInsnNode insn : method.instructions.toArray()) {
                    if (!(insn instanceof MethodInsnNode)) continue;
                    MethodInsnNode call = (MethodInsnNode) insn;
                    if (!call.owner.equals("net/minecraftforge/fml/common/LoadController")
                        || !call.name.equals("transition")
                        || !call.desc.equals("(Lnet/minecraftforge/fml/common/LoaderState;Z)V")) continue;
                    if (++transitions != 2) continue;
                    method.instructions.insertBefore(
                        insn,
                        new MethodInsnNode(
                            Opcodes.INVOKESTATIC,
                            OWN + "MixinRuntime",
                            "beforeModConstruction",
                            "()V",
                            false));
                    count++;
                }
            }
            if (count != 1) throw new IllegalStateException("Unsupported Forge mod construction lifecycle");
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
                        OWN + "MixinDiscovery",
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
                            OWN + "MixinDiscovery",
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
                    if (value instanceof String) {
                        String text = (String) value;
                        if (text.startsWith("zone.rong.mixinbooter.") || text.startsWith("fermiumbooter.")) {
                            return map(text.replace('.', '/')).replace('/', '.');
                        }
                    }
                    return super.mapValue(value);
                }

                @Override
                public String map(String type) {
                    if (type.equals(OLD + "service/ModDiscoverer") && !LoaderEnvironment.hasNativeModDiscoverer())
                        return OWN + "service/ModDiscoverer";
                    if (type.startsWith(OLD) && !LoaderEnvironment.hasMixinBooter()) {
                        String api = type.substring(OLD.length());
                        if (api.equals("IEarlyMixinLoader") || api.equals("ILateMixinLoader")
                            || api.equals("IMixinConfigHijacker")
                            || api.equals("MixinLoader")
                            || api.equals("Context")
                            || api.equals("Context$ModLoader")
                            || api.equals("service/ModDiscoverer")) return OWN + api;
                    }
                    if (type.startsWith(FERMIUM) && !LoaderEnvironment.hasFermiumBooter()) {
                        String api = type.substring(FERMIUM.length());
                        if (api.equals("FermiumRegistryAPI")) return OWN + "MixinRegistry";
                        if (api.equals("annotations/MixinConfig") || api.equals("annotations/MixinConfig$MixinToggle")
                            || api.equals("annotations/MixinConfig$CompatHandling")
                            || api.equals("annotations/MixinConfig$CompatHandlingContainer")) return OWN + api;
                    }
                    return type;
                }
            }));
            if (remapped.visibleAnnotations != null) for (AnnotationNode annotation : remapped.visibleAnnotations) {
                if (!annotation.desc.equals("Lnet/minecraftforge/fml/common/Mod;") || annotation.values == null)
                    continue;
                for (int i = 0; i < annotation.values.size(); i += 2) {
                    if (annotation.values.get(i)
                        .equals("dependencies")) {
                        annotation.values
                            .set(i + 1, LoaderEnvironment.adaptDependencies((String) annotation.values.get(i + 1)));
                    }
                }
            }
            handle.setNode(remapped);
        }
        handle.computeMaxs();
    }
}
