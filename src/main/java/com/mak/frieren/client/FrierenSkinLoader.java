package com.mak.frieren.client;

import com.mak.frieren.FrierenMod;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;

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
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/frieren_custom.png");
    private static final long CHECK_INTERVAL_MS = 2000L;

    private static ResourceLocation cached;
    private static long cachedAt;
    private static FileTime loadedStamp;
    private static boolean customActive;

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
        Path base;
        try {
            base = Minecraft.getInstance().gameDirectory.toPath();
        } catch (Throwable t) {
            return FrierenClient.TEXTURE;
        }

        Path file = base.resolve(SKIN_FILE.replace('/', File.separatorChar));
        if (!Files.isRegularFile(file)) {
            if (customActive) {
                // The override was deleted: go back to the skin baked into the jar.
                customActive = false;
                loadedStamp = null;
                Minecraft.getInstance().getTextureManager().release(CUSTOM);
            }
            return FrierenClient.TEXTURE;
        }

        try {
            FileTime stamp = Files.getLastModifiedTime(file);
            if (customActive && stamp.equals(loadedStamp)) {
                return CUSTOM;
            }

            try (InputStream in = Files.newInputStream(file)) {
                NativeImage image = NativeImage.read(in);
                var textures = Minecraft.getInstance().getTextureManager();
                if (customActive) {
                    textures.release(CUSTOM);
                }
                textures.register(CUSTOM, new DynamicTexture(image));
            }

            customActive = true;
            loadedStamp = stamp;
            FrierenMod.LOG.info("Frieren is wearing the skin at {}", file);
            return CUSTOM;
        } catch (Exception e) {
            FrierenMod.LOG.warn("Could not use the custom Frieren skin at {}", file, e);
            return FrierenClient.TEXTURE;
        }
    }
}
