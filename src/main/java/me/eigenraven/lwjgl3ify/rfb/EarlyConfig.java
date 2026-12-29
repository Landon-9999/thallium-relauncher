package me.eigenraven.lwjgl3ify.rfb;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.gtnewhorizons.retrofuturabootstrap.api.RetroFuturaBootstrap;

import me.eigenraven.lwjgl3ify.relauncher.RelauncherConfig;

public class EarlyConfig {

    public static final String[] DEFAULT_EXTENSIBLE_ENUMS = new String[] {
        // From EnumHelper
        "net.minecraft.item.EnumAction", "net.minecraft.item.ItemArmor$ArmorMaterial",
        "net.minecraft.entity.item.EntityPainting$EnumArt", "net.minecraft.entity.EnumCreatureAttribute",
        "net.minecraft.entity.EnumCreatureType",
        "net.minecraft.world.gen.structure.StructureStrongholdPieces$Stronghold$Door",
        "net.minecraft.enchantment.EnumEnchantmentType", "net.minecraft.block.BlockPressurePlate$Sensitivity",
        "net.minecraft.util.math.RayTraceResult$Type", "net.minecraft.world.EnumSkyBlock",
        "net.minecraft.entity.player.EntityPlayer$SleepResult", "net.minecraft.item.Item$ToolMaterial",
        "net.minecraft.item.EnumRarity", "net.minecraft.entity.passive.HorseArmorType",
        "net.minecraft.entity.EntityLiving$SpawnPlacementType",
        // Not in EnumHelper but relied on by Forge anyway
        "net.minecraft.world.DimensionType",

        "net.minecraft.client.model.ModelBiped$ArmPose", "net.minecraft.util.EnumParticleTypes",

        // GTCEu
        "net.minecraft.util.BlockRenderLayer", "net.minecraft.util.EnumBlockRenderType",

        // Wizardry
        "net.minecraft.util.SoundCategory", "electroblob.wizardry.util.MagicDamage$DamageType",

        // Dark Utilities + Actually Additions
        "net.minecraft.tileentity.BannerPattern",

        // Extra Utilities
        "net.minecraftforge.common.EnumPlantType",

        // Nomilabs
        "com.elytradev.architecture.common.shape.EnumShape", "com.projecturanus.betterp2p.item.BetterMemoryCardModes",
        "com.projecturanus.betterp2p.client.gui.Filter",

        // Quark
        "net.minecraft.block.BlockChest$Type",

        // Tinkers Construct
        "net.minecraftforge.common.EnumPlantType",

        // JAOPCA
        "thelm.jaopca.api.EnumEntryType",

        // Twilight Forest
        "net.minecraft.client.audio.MusicTicker$MusicType",

        // Forestry
        "net.minecraftforge.event.terraingen.PopulateChunkEvent$Populate$EventType",
        "net.minecraftforge.event.terraingen.InitMapGenEvent$EventType",
        "net.minecraftforge.event.terraingen.OreGenEvent$GenerateMinable$EventType",
        "net.minecraftforge.event.terraingen.DecorateBiomeEvent$Decorate$EventType",

        // MIA
        "com.buuz135.industrial.tile.misc.FrosterTile$FrosterResult",
        // Bewitchment
        "thaumcraft.api.golems.EnumGolemTrait",
        // Gravisuite
        "ic2.core.util.Keyboard$Key", };

    public static final Set<String> EXTENSIBLE_ENUMS = new LinkedHashSet<>(Arrays.asList(DEFAULT_EXTENSIBLE_ENUMS));
    private static Path configPath;

    public static synchronized void load() {
        if (configPath != null) return;
        configPath = RetroFuturaBootstrap.API.gameDirectory().resolve("config/thalliumrelauncher-early.json");
        JsonObject config = read();
        JsonArray names = config.getAsJsonArray("extensibleEnums");
        for (JsonElement name : names) EXTENSIBLE_ENUMS.add(name.getAsString());
        JsonArray merged = new JsonArray(EXTENSIBLE_ENUMS.size());
        EXTENSIBLE_ENUMS.forEach(merged::add);
        if (merged.equals(names)) return;
        config.add("extensibleEnums", merged);
        RelauncherConfig.writeJson(configPath, config);
    }

    private static JsonObject read() {
        JsonObject config = new JsonObject();
        if (Files.exists(configPath)) {
            try (Reader reader = Files.newBufferedReader(configPath, StandardCharsets.UTF_8)) {
                JsonElement contents = JsonParser.parseReader(reader);
                if (!contents.isJsonNull()) config = contents.getAsJsonObject();
            } catch (IOException e) {
                throw new IllegalStateException("Could not read " + configPath, e);
            }
        }
        if (!config.has("extensibleEnums") || config.get("extensibleEnums").isJsonNull()) {
            config.add("extensibleEnums", new JsonArray());
        }
        return config;
    }

    public static synchronized boolean rememberEnum(String name) {
        JsonObject config = read();
        JsonArray names = config.getAsJsonArray("extensibleEnums");
        for (JsonElement existing : names) {
            if (name.equals(existing.getAsString())) return false;
        }
        names.add(name);
        RelauncherConfig.writeJson(configPath, config);
        return true;
    }
}
