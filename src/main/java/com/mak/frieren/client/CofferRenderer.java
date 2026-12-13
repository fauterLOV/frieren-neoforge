package com.mak.frieren.client;

import com.mak.frieren.entity.CofferMimic;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;

/** Use the current resource pack's chest and block materials. */
final class CofferRenderer extends EntityRenderer<CofferMimic> {
    private final ModelPart chest;
    private final net.minecraft.client.renderer.block.BlockRenderDispatcher blocks;
    CofferRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        chest = ctx.bakeLayer(ModelLayers.CHEST);
        blocks = ctx.getBlockRenderDispatcher();
    }
    @Override public ResourceLocation getTextureLocation(CofferMimic mob) { return Sheets.CHEST_LOCATION.atlasLocation(); }

    @Override public void render(CofferMimic mob, float yaw, float partial, PoseStack pose, MultiBufferSource buf, int light) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-90 * Math.round(yaw / 90)));
        pose.translate(-.5, 0, -.5);
        float angle = mob.open() ? -1.44F + .09F * (float)Math.sin((mob.tickCount + partial) * .55) : 0;
        chest.getChild("lid").xRot = chest.getChild("lock").xRot = angle;
        chest.render(pose, Sheets.CHEST_LOCATION.buffer(buf, RenderType::entityCutout), light, OverlayTexture.NO_OVERLAY);
        if (mob.open()) {
            pose.pushPose();
            pose.translate(.12, .622, .12);
            pose.scale(.76F, .015F, .76F);
            blocks.renderSingleBlock(Blocks.NETHER_WART_BLOCK.defaultBlockState(), pose, buf, light, OverlayTexture.NO_OVERLAY);
            pose.popPose();
            for (int i = 0; i < 7; i++) {
                pose.pushPose();
                pose.translate(.102 + .12*i, .616, .855);
                pose.scale(.068F, i % 2 == 0 ? .15F : .1F, .055F);
                blocks.renderSingleBlock(Blocks.BONE_BLOCK.defaultBlockState(), pose, buf, light, OverlayTexture.NO_OVERLAY);
                pose.popPose();
            }
        }
        pose.popPose();
        super.render(mob, yaw, partial, pose, buf, light);
    }
}
