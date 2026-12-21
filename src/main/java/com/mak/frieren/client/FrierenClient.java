package com.mak.frieren.client;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.entity.FrierenEntities;
import com.mak.frieren.item.FrierenItems;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;

@EventBusSubscriber(modid = FrierenMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class FrierenClient {

    /** Complete game atlas, including the isolated v6 ear and lock UV islands. */
    public static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/frieren_atlas.png");
    /** Source skin path retained for legacy resource packs and custom skins. */
    public static final ResourceLocation SOURCE_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "textures/entity/frieren.png");

    private FrierenClient() {}

    @SubscribeEvent
    public static void briefcase(net.neoforged.neoforge.event.AddPackFindersEvent event) {
        BriefcasePack.register(event);
    }

    @SubscribeEvent
    public static void onScreens(net.neoforged.neoforge.client.event.RegisterMenuScreensEvent event) {
        event.register(com.mak.frieren.luggage.Suitcase.MENU.get(), SuitcaseScreen::new);
    }

    // The chest item is a built-in renderer that dispatches by item, not just by model.
    @SubscribeEvent
    public static void mimicIcon(RegisterClientExtensionsEvent event) {
        event.registerItem(new IClientItemExtensions() {
            private BlockEntityWithoutLevelRenderer renderer;
            @Override public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    var client = Minecraft.getInstance();
                    renderer = new BlockEntityWithoutLevelRenderer(client.getBlockEntityRenderDispatcher(), client.getEntityModels()) {
                        private final ItemStack chest = new ItemStack(Items.CHEST);
                        @Override public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose,
                                                           MultiBufferSource buffers, int light, int overlay) {
                            client.getItemRenderer().getBlockEntityRenderer().renderByItem(chest, context, pose, buffers, light, overlay);
                        }
                    };
                }
                return renderer;
            }
        }, FrierenItems.MIMIC_EGG.get());
    }

    // Frieren Spells uses Iron's Ender-school scroll. Resolve the model from
    // the active pack, so resource packs apply to the whole row of scrolls.
    private static final ModelResourceLocation ENDER_SCROLL = ModelResourceLocation.standalone(
            ResourceLocation.parse("irons_spellbooks:item/scroll_ender"));

    @SubscribeEvent
    public static void loadScroll(ModelEvent.RegisterAdditional event) {
        if (com.mak.frieren.compat.Compat.ironSpellsLoaded()) event.register(ENDER_SCROLL);
    }

    @SubscribeEvent
    public static void matchScroll(ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        var scroll = models.get(ENDER_SCROLL);
        if (scroll != null && scroll != models.get(net.minecraft.client.resources.model.ModelBakery.MISSING_MODEL_VARIANT)) {
            models.put(ModelResourceLocation.inventory(ResourceLocation.parse("frieren:flight_scroll")), scroll);
        }
    }

    @SubscribeEvent
    public static void guiLayers(net.neoforged.neoforge.client.event.RegisterGuiLayersEvent event) {
        event.registerAbove(net.neoforged.neoforge.client.gui.VanillaGuiLayers.HOTBAR,
                ResourceLocation.fromNamespaceAndPath(FrierenMod.MOD_ID, "mana"), ManaHud.INSTANCE);
    }

    @SubscribeEvent
    public static void onKeys(net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent event) {
        event.register(StaffTeleportClient.TELEPORT);
    }

    @SubscribeEvent
    public static void onLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(FrierenModel.CLASSIC_LAYER, () -> FrierenModel.createBodyLayer(false));
        event.registerLayerDefinition(FrierenModel.SLIM_LAYER, () -> FrierenModel.createBodyLayer(true));
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(ContactPose::registerEmfCondition);
        boolean slim = isSlimSkin();
        EntityRenderers.register(FrierenEntities.FRIEREN.get(), ctx -> new FrierenRenderer(ctx, slim));
        EntityRenderers.register(FrierenEntities.MIMIC.get(), CofferRenderer::new);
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
