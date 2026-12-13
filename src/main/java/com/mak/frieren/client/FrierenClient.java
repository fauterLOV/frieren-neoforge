package com.mak.frieren.client;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.entity.FrierenEntities;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;

@EventBusSubscriber(modid = FrierenMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class FrierenClient {

    /** Her default look. Overridden by any resource pack that ships this path. */
    public static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/frieren.png");

    private FrierenClient() {}

    @SubscribeEvent
    public static void onLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(FrierenModel.CLASSIC_LAYER, () -> FrierenModel.createBodyLayer(false));
        event.registerLayerDefinition(FrierenModel.SLIM_LAYER, () -> FrierenModel.createBodyLayer(true));
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        boolean slim = isSlimSkin();
        EntityRenderers.register(FrierenEntities.FRIEREN.get(), ctx -> new FrierenRenderer(ctx, slim));
    }

    /**
     * She is an Alex (slim) model — that is the default and what her skin is
     * drawn for. The one exception is a deliberately classic skin: those paint
     * the strip at x=54, slim ones leave it empty. Same test vanilla uses.
     */
    private static boolean isSlimSkin() {
        Path skin = FMLPaths.CONFIGDIR.get().resolve("frieren").resolve("frieren.png");
        if (!Files.exists(skin)) return true;

        try {
            BufferedImage image = ImageIO.read(skin.toFile());
            if (image == null) return true;

            int scale = Math.max(1, image.getWidth() / 64);
            int alpha = (image.getRGB(54 * scale, 20 * scale) >>> 24) & 0xFF;
            boolean slim = alpha < 16;
            FrierenMod.LOG.info("Frieren skin: {} model", slim ? "Alex (slim)" : "Steve (classic)");
            return slim;
        } catch (Exception e) {
            return true;
        }
    }
}
