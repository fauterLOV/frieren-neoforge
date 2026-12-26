package dev.xelking.frieren.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.xelking.frieren.Familiar;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

final class FamiliarRenderer extends EntityRenderer<Familiar> {
   private final BlockRenderDispatcher blocks;

   FamiliarRenderer(Context context) {
      super(context);
      this.blocks = context.getBlockRenderDispatcher();
      this.shadowRadius = 0.34F;
   }

   public ResourceLocation getTextureLocation(Familiar e) {
      return TextureAtlas.LOCATION_BLOCKS;
   }

   public void render(Familiar e, float yaw, float pt, PoseStack pose, MultiBufferSource out, int light) {
      boolean rescue = e.kind().equals("rescue");
      boolean stone = e.kind().equals("stone");
      Entity source = e.level().getEntity(e.source());
      float age = (float)e.tickCount + pt;
      if (!stone && !rescue && source instanceof LivingEntity living && !(living instanceof Familiar)) {
         pose.pushPose();
         float size = Math.min(1.0F, 1.9F / Math.max(0.1F, living.getBbHeight()));
         pose.scale(size, size, size);
         pose.mulPose(Axis.YP.rotationDegrees(Mth.rotLerp(pt, living.yBodyRotO, living.yBodyRot) - yaw));
         this.entityRenderDispatcher.getRenderer(living).render(living, yaw, pt, pose, out, light);
         pose.popPose();
         return;
      }

      pose.pushPose();
      pose.mulPose(Axis.YP.rotationDegrees(180.0F - yaw));
      Block main = stone ? Blocks.POLISHED_ANDESITE : (rescue ? Blocks.SMOOTH_QUARTZ : Blocks.CALCITE);
      Block accent = stone ? Blocks.CHISELED_STONE_BRICKS : (rescue ? Blocks.PRISMARINE_BRICKS : Blocks.AMETHYST_BLOCK);
      if (!stone) {
         pose.translate(0.0, 0.32 + 0.075 * Math.sin((double)age * 0.15), 0.0);
         pose.scale(0.73F, 0.73F, 0.73F);
      }

      FamiliarRenderer.Frame frame = new FamiliarRenderer.Frame(pose, out, light);
      frame.piece(main, 0.0, 0.58, 0.0, 0.58F, 0.69F, 0.42F);
      frame.piece(accent, 0.0, 0.61, 0.0, 0.62F, 0.13F, 0.46F);
      frame.piece(Blocks.GOLD_BLOCK, 0.0, 1.11, 0.0, 0.68F, 0.11F, 0.49F);
      frame.piece(Blocks.GOLD_BLOCK, 0.0, 0.82, -0.23, 0.24F, 0.24F, 0.05F);
      frame.piece(Blocks.SEA_LANTERN, 0.0, 0.855, -0.27, 0.17F, 0.17F, 0.04F);
      pose.pushPose();
      pose.translate(0.0, 1.29, 0.0);
      pose.mulPose(Axis.YP.rotationDegrees(yaw - Mth.rotLerp(pt, e.yHeadRotO, e.yHeadRot)));
      frame.piece(main, 0.0, 0.0, 0.0, 0.51F, 0.45F, 0.46F);
      frame.piece(accent, 0.0, 0.34, 0.0, 0.56F, 0.135F, 0.49F);
      frame.piece(Blocks.POLISHED_BLACKSTONE, 0.0, 0.116, -0.23, 0.48F, 0.145F, 0.055F);

      for (int side : new int[]{-1, 1}) {
         frame.piece(Blocks.SEA_LANTERN, (double)side * 0.126, 0.14, -0.255, 0.092F, 0.083F, 0.035F);
      }

      pose.popPose();
      float step = Mth.sin(e.walkAnimation.position(pt) * 0.85F) * Math.min(1.0F, e.walkAnimation.speed(pt)) * 0.69F;

      for (int side : new int[]{-1, 1}) {
         pose.pushPose();
         pose.translate((double)side * 0.43, 1.17, 0.0);
         pose.mulPose(Axis.XP.rotation((float)side * step));
         pose.mulPose(Axis.ZP.rotation((float)side * (stone ? 0.045F : 0.42F + 0.25F * Mth.sin(age * 0.23F))));
         frame.piece(accent, 0.0, -0.33, 0.0, 0.293F, 0.39F, 0.46F);
         frame.piece(main, 0.0, -0.72, 0.0, 0.24F, 0.43F, 0.36F);
         frame.piece(Blocks.GOLD_BLOCK, 0.0, -0.61, 0.0, 0.26F, 0.08F, 0.38F);
         pose.popPose();
         pose.pushPose();
         pose.translate((double)side * 0.165, 0.6, 0.0);
         pose.mulPose(Axis.XP.rotation((float)(-side) * step));
         frame.piece(main, 0.0, -0.52, 0.0, 0.245F, 0.53F, 0.31F);
         frame.piece(accent, 0.0, -0.6, -0.025, 0.28F, 0.22F, 0.39F);
         pose.popPose();
      }

      pose.popPose();
      super.render(e, yaw, pt, pose, out, light);
   }

   private final class Frame {
      final PoseStack pose;
      final MultiBufferSource out;
      final int light;

      Frame(PoseStack pose, MultiBufferSource out, int light) {
         this.pose = pose;
         this.out = out;
         this.light = light;
      }

      void piece(Block block, double x, double y, double z, float w, float h, float d) {
         this.pose.pushPose();
         this.pose.translate(x - (double)w * 0.5, y, z - (double)d * 0.5);
         this.pose.scale(w, h, d);
         FamiliarRenderer.this.blocks
            .renderSingleBlock(block.defaultBlockState(), this.pose, this.out, block == Blocks.SEA_LANTERN ? 15728880 : this.light, OverlayTexture.NO_OVERLAY);
         this.pose.popPose();
      }
   }
}
