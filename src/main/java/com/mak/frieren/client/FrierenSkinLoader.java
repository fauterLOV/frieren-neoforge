package com.mak.frieren.client;

import com.mak.frieren.FrierenMod;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * Her skin.
 *
 * A 64x64 PNG at config/frieren/frieren.png replaces the one baked into the jar.
 * The file is polled twice a second, but the texture is only re-uploaded when
 * the file actually changes — so you can swap it while the game is running
 * without the model flickering.
 *
 * A resource pack override at assets/frieren/textures/entity/frieren.png also
 * works and is what servers should use.
 */
public final class FrierenSkinLoader {

    /** Loose skin file, relative to the game directory. */
    public static final String SKIN_FILE = "config/frieren/frieren.png";

    private static final ResourceLocation CUSTOM =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/frieren_custom_atlas.png");
    private static final long CHECK_INTERVAL_MS = 2000L;
    private static final String BLOCKBENCH_V6_SKIN_SHA256 =
            "A3132CDC8B5585D511DAC3FCB6D4E4EC1A275F14AEB3CA355D8F54E5EC280632";

    private static ResourceLocation cached;
    private static long cachedAt;
    private static String loadedHash;
    private static boolean customActive;
    private static boolean scarf;

    static boolean scarfVisible(com.mak.frieren.entity.FrierenEntity actor) {
        return actor != null && switch (actor.outfit()) {
            case WINTER -> true;
            case CUSTOM -> scarf && CUSTOM.equals(cached);
            default -> false;
        };
    }

    private static final ResourceLocation SUMMER = ResourceLocation.parse("frieren:textures/entity/frieren_summer.png");
    private static final ResourceLocation WINTER = ResourceLocation.parse("frieren:textures/entity/frieren_winter.png");
    private static final ResourceLocation TRAVEL = ResourceLocation.parse("frieren:textures/entity/frieren_travel.png");

    static ResourceLocation texture(com.mak.frieren.entity.FrierenEntity actor) {
        return switch(actor.outfit()) {
            case WINTER -> WINTER;
            case SUMMER -> SUMMER;
            case TRAVEL -> TRAVEL;
            case CUSTOM -> current();
        };
    }

    private FrierenSkinLoader() {}

    public static ResourceLocation current() {
        long now = System.currentTimeMillis();
        if (cached != null && now - cachedAt < CHECK_INTERVAL_MS) {
            return cached;
        }
        cachedAt = now;
        cached = locate();
        return cached;
    }

    private static ResourceLocation locate() {
        try {
            Minecraft minecraft = Minecraft.getInstance();
            Path file = minecraft.gameDirectory.toPath().resolve(SKIN_FILE.replace('/', File.separatorChar));
            byte[] bytes;
            String source;
            if (Files.isRegularFile(file)) {
                bytes = Files.readAllBytes(file);
                source = file.toString();
            } else {
                var resource = minecraft.getResourceManager().getResource(FrierenClient.SOURCE_TEXTURE)
                        .orElseThrow(() -> new IOException("Missing source skin " + FrierenClient.SOURCE_TEXTURE));
                try (var in = resource.open()) {
                    bytes = in.readAllBytes();
                }
                source = resource.sourcePackId();
            }

            String hash = HexFormat.of().withUpperCase().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(bytes));
            if (hash.equals(loadedHash) && cached != null) return cached;

            if (hash.equals(BLOCKBENCH_V6_SKIN_SHA256)) {
                releaseCustom(minecraft);
                loadedHash = hash;
                FrierenMod.LOG.info("Frieren v6 skin atlas: exact Blockbench reference");
                return FrierenClient.TEXTURE;
            }

            BufferedImage skin = ImageIO.read(new ByteArrayInputStream(bytes));
            BufferedImage atlas = FrierenHairAtlas.compose(skin);
            byte[] atlasBytes;
            try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                ImageIO.write(atlas, "png", out);
                atlasBytes = out.toByteArray();
            }
            NativeImage image = NativeImage.read(new ByteArrayInputStream(atlasBytes));
            releaseCustom(minecraft);
            minecraft.getTextureManager().register(CUSTOM, new DynamicTexture(image));
            customActive = true;
            scarf = FrierenHairAtlas.hasScarf(skin);
            loadedHash = hash;
            FrierenMod.LOG.info("Frieren skin atlas composed from {}", source);
            return CUSTOM;
        } catch (Exception e) {
            loadedHash = null;
            FrierenMod.LOG.warn("Could not build the v6 hair atlas; using the bundled atlas", e);
            return FrierenClient.TEXTURE;
        }
    }

    private static void releaseCustom(Minecraft minecraft) {
        if (customActive) minecraft.getTextureManager().release(CUSTOM);
        customActive = false;
    }
}
