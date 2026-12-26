package dev.xelking.frieren.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.xelking.frieren.Frieren;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin.Model;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.client.event.EntityRenderersEvent.AddLayers;

final class Gilding<T extends LivingEntity, M extends EntityModel<T>> extends RenderLayer<T, M> {
   private static final ResourceLocation GOLD = Frieren.id("textures/effect/statue.png");

   private Gilding(LivingEntityRenderer<T, M> parent) {
      super(parent);
   }

   static void register(AddLayers ev) {
      for (EntityType<?> type : ev.getEntityTypes()) {
         add(ev.getRenderer(type));
      }

      for (Model skin : ev.getSkins()) {
         add(ev.getSkin(skin));
      }
   }

   private static void add(EntityRenderer<?> renderer) {
      if (renderer instanceof LivingEntityRenderer<?, ?> living) {
         install(living);
      }
   }

   private static <T extends LivingEntity, M extends EntityModel<T>> void install(LivingEntityRenderer<T, M> r) {
      r.addLayer(new Gilding<>(r));
   }

   public void render(PoseStack pose, MultiBufferSource out, int light, T entity, float swing, float amount, float pt, float age, float yaw, float pitch) {
      if (!entity.isInvisible()) {
         float amountGold = Effects.gilding(entity, pt);
         if (!(amountGold <= 0.005F)) {
            VertexConsumer buffer = out.getBuffer(amountGold >= 1.0F ? RenderType.entityCutoutNoCull(GOLD) : RenderType.entityTranslucent(GOLD));
            int ambient = LightTexture.pack(Math.max(10, LightTexture.block(light)), LightTexture.sky(light));
            this.getParentModel().renderToBuffer(pose, buffer, ambient, OverlayTexture.NO_OVERLAY, Math.round(amountGold * 255.0F) << 24 | 16777215);
         }
      }
   }
}
