package dev.xelking.frieren.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.xelking.frieren.Frieren;
import dev.xelking.frieren.Mimic;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class MimicRenderer extends EntityRenderer<Mimic> {
   private static final ResourceLocation SKIN = Frieren.id("textures/entity/mimic.png");
   private final ModelPart chest;
   private final ModelPart lid;
   private final ModelPart jaw;
   private final ModelPart tongue;
   private final ModelPart eyes;

   MimicRenderer(Context context) {
      super(context);
      this.shadowRadius = 0.43F;
      MeshDefinition mesh = new MeshDefinition();
      PartDefinition root = mesh.getRoot();
      root.addOrReplaceChild("box", CubeListBuilder.create().texOffs(0, 0).addBox(-7.0F, -8.0F, -7.0F, 14.0F, 8.0F, 14.0F), PartPose.ZERO);
      PartDefinition cap = root.addOrReplaceChild(
         "lid",
         CubeListBuilder.create().texOffs(0, 22).addBox(-7.0F, -5.0F, -14.0F, 14.0F, 5.0F, 14.0F).texOffs(0, 42).addBox(-1.5F, -2.5F, -15.0F, 3.0F, 4.0F, 2.0F),
         PartPose.offset(0.0F, -8.0F, 7.0F)
      );
      CubeListBuilder lower = CubeListBuilder.create();
      CubeListBuilder upper = CubeListBuilder.create();
      CubeListBuilder lamps = CubeListBuilder.create();

      for (int i = -5; i <= 5; i += 2) {
         lower.texOffs(10, 42).addBox((float)i - 0.5F, -2.0F, -6.0F, 1.0F, 2.0F, 1.0F);
         upper.texOffs(10, 42).addBox((float)i - 0.5F, 0.0F, -13.0F, 1.0F, 2.0F, 1.0F);
      }

      for (int side : new int[]{-1, 1}) {
         for (int z = -3; z < 4; z += 3) {
            upper.texOffs(10, 42).addBox((float)side * 5.5F - 0.5F, 0.0F, (float)(z - 7), 1.0F, 2.0F, 1.0F);
            lower.texOffs(10, 42).addBox((float)side * 5.5F - 0.5F, -2.0F, (float)z, 1.0F, 2.0F, 1.0F);
         }

         lamps.texOffs(16, 51).addBox((float)side * 2.75F - 1.0F, 0.06F, -9.0F, 2.0F, 1.0F, 1.0F);
      }

      root.addOrReplaceChild("jaw", lower, PartPose.offset(0.0F, -8.0F, 0.0F));
      cap.addOrReplaceChild("fangs", upper, PartPose.ZERO);
      root.addOrReplaceChild(
         "tongue", CubeListBuilder.create().texOffs(14, 42).addBox(-2.0F, -1.0F, -7.0F, 4.0F, 1.0F, 7.0F), PartPose.offset(0.0F, -8.26F, -3.0F)
      );
      root.addOrReplaceChild("eyes", lamps, PartPose.offset(0.0F, -8.0F, 7.0F));
      ModelPart parts = LayerDefinition.create(mesh, 64, 64).bakeRoot();
      this.chest = parts.getChild("box");
      this.lid = parts.getChild("lid");
      this.jaw = parts.getChild("jaw");
      this.tongue = parts.getChild("tongue");
      this.eyes = parts.getChild("eyes");
   }

   public ResourceLocation getTextureLocation(Mimic e) {
      return SKIN;
   }

   public void render(Mimic e, float yaw, float pt, PoseStack pose, MultiBufferSource out, int light) {
      float age = (float)e.tickCount + pt;
      float open = e.lid(pt);
      open = open * open * (3.0F - 2.0F * open);
      float bite = Mth.sin((float) Math.PI * e.getAttackAnim(pt));
      float reach = open * (1.0F - 0.83F * bite);
      VertexConsumer buf = out.getBuffer(RenderType.entityCutoutNoCull(SKIN));
      int uv = OverlayTexture.pack(0.0F, e.hurtTime > 0 || e.deathTime > 0);
      pose.pushPose();
      pose.mulPose(Axis.YP.rotationDegrees(180.0F - yaw));
      float bounce = Mth.sin(e.walkAnimation.position(pt) * 1.3F) * e.walkAnimation.speed(pt) * reach;
      pose.translate(0.0, 0.16 * (double)Math.abs(bounce), 0.0);
      pose.mulPose(Axis.ZP.rotation(0.15F * bounce));
      pose.scale(-1.0F, -1.0F, 1.0F);
      this.chest.render(pose, buf, light, uv);
      this.eyes.xRot = this.lid.xRot = -reach * (0.97F + 0.115F * Mth.sin(age * 0.36F));
      ModelPart fangs = this.lid.getChild("fangs");
      fangs.visible = reach > 0.12F;
      fangs.yScale = this.jaw.yScale = reach;
      this.lid.render(pose, buf, light, uv);
      if (reach > 0.12F) {
         this.jaw.render(pose, buf, light, uv);
         this.eyes.render(pose, buf, 15728880, uv);
         this.tongue.zScale = reach * (1.0F + 0.19F * Mth.sin(age * 0.26F));
         this.tongue.xRot = -0.23F * reach + 0.07F * Mth.sin(age * 0.44F);
         this.tongue.yRot = 0.15F * Mth.sin(age * 0.23F);
         this.tongue.render(pose, buf, light, uv);
      }

      pose.popPose();
      super.render(e, yaw, pt, pose, out, light);
   }
}
