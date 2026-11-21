package me.eigenraven.lwjgl3ify.rfb.transformers;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.jar.Manifest;

import org.intellij.lang.annotations.Pattern;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;

import com.gtnewhorizons.retrofuturabootstrap.api.ClassNodeHandle;
import com.gtnewhorizons.retrofuturabootstrap.api.ExtensibleClassLoader;
import com.gtnewhorizons.retrofuturabootstrap.api.RfbClassTransformer;

import me.eigenraven.lwjgl3ify.WasFinalObjectHolder;
import me.eigenraven.lwjgl3ify.core.Lwjgl3ifyCoremod;

public class UnfinalizeObjectHoldersTransformer implements RfbClassTransformer {

    private static final Set<String> HARDCODED_MC_CLASSES = new HashSet<>();
    private static final String REGISTRY = "net/minecraftforge/fml/common/registry/GameRegistry";
    private static final String OBJECT_HOLDER = "ObjectHolder";
    private static final String ITEM_STACK_HOLDER = "ItemStackHolder";
    private static final byte[] REGISTRY_BYTES = REGISTRY.getBytes(StandardCharsets.US_ASCII);
    private static final byte[] OBJECT_BYTES = OBJECT_HOLDER.getBytes(StandardCharsets.US_ASCII);
    private static final byte[] ITEM_STACK_BYTES = ITEM_STACK_HOLDER.getBytes(StandardCharsets.US_ASCII);
    private static final int[] REGISTRY_SHIFT = new int[256];

    static {
        Arrays.fill(REGISTRY_SHIFT, REGISTRY_BYTES.length);
        for (int i = 0; i < REGISTRY_BYTES.length - 1; i++) {
            REGISTRY_SHIFT[REGISTRY_BYTES[i] & 0xff] = REGISTRY_BYTES.length - 1 - i;
        }
        // forge hardcodes these
        HARDCODED_MC_CLASSES.addAll(
            Arrays.asList(
                new String[] { "net.minecraft.init.Blocks", "net.minecraft.init.Items", "net.minecraft.init.MobEffects",
                    "net.minecraft.init.Biomes", "net.minecraft.init.Enchantments", "net.minecraft.init.SoundEvents",
                    "net.minecraft.init.PotionTypes" }));
    }

    @Pattern("[a-z0-9-]+")
    @Override
    public @NotNull String id() {
        return "unfinalize-object-holders";
    }

    @Override
    public boolean shouldTransformClass(@NotNull ExtensibleClassLoader classLoader,
        @NotNull RfbClassTransformer.Context context, @Nullable Manifest manifest, @NotNull String className,
        @NotNull ClassNodeHandle classNode) {
        if (!classNode.isPresent()) {
            return false;
        }
        if (HARDCODED_MC_CLASSES.contains(className)) {
            return true;
        }
        return !classNode.isOriginal() || containsHolder(classNode.getOriginalBytes());
    }

    private static boolean containsHolder(byte[] bytes) {
        if (bytes == null) return false;
        int last = REGISTRY_BYTES.length - 1;
        for (int start = 0, limit = bytes.length - REGISTRY_BYTES.length - 1; start <= limit;) {
            byte tail = bytes[start + last];
            int separator = start + REGISTRY_BYTES.length;
            if (tail == REGISTRY_BYTES[last] && (bytes[separator] == '$' || bytes[separator] == '/')
                && matchesAt(bytes, start, REGISTRY_BYTES)
                && (matchesAt(bytes, separator + 1, OBJECT_BYTES) || matchesAt(bytes, separator + 1, ITEM_STACK_BYTES))) {
                return true;
            }
            start += REGISTRY_SHIFT[tail & 0xff];
        }
        return false;
    }

    private static boolean matchesAt(byte[] bytes, int start, byte[] pattern) {
        if (pattern.length > bytes.length - start) return false;
        for (int i = 0; i < pattern.length; i++) {
            if (bytes[start + i] != pattern[i]) return false;
        }
        return true;
    }

    @Override
    public void transformClass(@NotNull ExtensibleClassLoader classLoader, @NotNull RfbClassTransformer.Context context,
        @Nullable Manifest manifest, @NotNull String name, @NotNull ClassNodeHandle classNodeHandle) {
        final ClassNode node = classNodeHandle.getNode();
        if (node == null) {
            return;
        }
        boolean transformClass = false;
        boolean workDone = false;
        if (HARDCODED_MC_CLASSES.contains(name)) {
            transformClass = true;
        }
        transformClass |= isHolder(node.visibleAnnotations);
        int fieldsModified = 0;
        for (FieldNode field : node.fields) {
            boolean transform = transformClass;
            if (!transform) {
                transform = isHolder(field.visibleAnnotations);
            }
            if (transform) {
                workDone = true;
                if ((field.access & Opcodes.ACC_FINAL) != 0) {
                    if (field.visibleAnnotations == null) {
                        field.visibleAnnotations = new ArrayList<>(1);
                        field.visibleAnnotations
                            .add(new AnnotationNode(Type.getDescriptor(WasFinalObjectHolder.class)));
                    }
                    field.access = field.access & (~Opcodes.ACC_FINAL);
                }
                fieldsModified++;
            }
        }
        if (workDone) {
            Lwjgl3ifyCoremod.LOGGER.debug("Unfinalized {} Holder fields in {}", fieldsModified, name);
        }
    }

    private static boolean isHolder(List<AnnotationNode> annotations) {
        if (annotations == null) {
            return false;
        }
        for (AnnotationNode annotationNode : annotations) {
            String desc = annotationNode.desc;
            if (desc.contains(REGISTRY + "$" + OBJECT_HOLDER) || desc.contains(REGISTRY + "/" + OBJECT_HOLDER)
                || desc.contains(REGISTRY + "$" + ITEM_STACK_HOLDER) || desc.contains(REGISTRY + "/" + ITEM_STACK_HOLDER)) {
                return true;
            }
        }
        return false;
    }
}
