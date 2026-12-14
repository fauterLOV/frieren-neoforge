package com.mak.frieren.client;

import com.mak.frieren.entity.CofferMimic;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidArmorModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerModelPart;

/** Draw just the part above the jaws, independent of riding animations and held items. */
final class MimicPose {
    private MimicPose() {}

    // The companion atlas is twice as wide as a regular skin. Both use the same leg UVs.
    private static final PlayerModel<AbstractClientPlayer> PLAYER = legs(64);
    private static final PlayerModel<AbstractClientPlayer> MAGE = legs(128);
    private static PlayerModel<AbstractClientPlayer> legs(int width) {
        var mesh = PlayerModel.createMesh(CubeDeformation.NONE, false);
        return new PlayerModel<>(LayerDefinition.create(mesh, width, 64).bakeRoot(), false);
    }

    private static HumanoidArmorModel<AbstractClientPlayer> armor(float offset) {
        var mesh = HumanoidArmorModel.createBodyLayer(new CubeDeformation(offset));
        return new HumanoidArmorModel<>(LayerDefinition.create(mesh, 64, 32).bakeRoot());
    }

    private static final HumanoidArmorLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>, HumanoidArmorModel<AbstractClientPlayer>> ARMOR =
            new HumanoidArmorLayer<>(new RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>>() {
                @Override public PlayerModel<AbstractClientPlayer> getModel() { return PLAYER; }
                @Override public ResourceLocation getTextureLocation(AbstractClientPlayer p) { return p.getSkin().texture(); }
            }, armor(.5F), armor(1F), Minecraft.getInstance().getModelManager()) {
                @Override protected void setPartVisibility(HumanoidArmorModel<AbstractClientPlayer> model, EquipmentSlot slot) {
                    model.setAllVisible(false);
                    model.leftLeg.visible = model.rightLeg.visible = slot == EquipmentSlot.LEGS || slot == EquipmentSlot.FEET;
                }
            };

    static void render(LivingEntity actor, CofferMimic chest, float partial, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        var player = actor instanceof AbstractClientPlayer p ? p : null;
        var model = player == null ? MAGE : PLAYER;
        float scale = player == null ? FrierenRenderer.SCALE : .9375F;
        float age = chest.tickCount + partial;
        float kick = Mth.sin(age * .65F);
        float rock = Mth.sin(age * .32F);
        model.leftLeg.setRotation(.20F * kick, 0, -.095F - .035F * rock);
        model.rightLeg.setRotation(-.20F * kick, 0, .095F - .035F * rock);
        model.leftPants.copyFrom(model.leftLeg);
        model.rightPants.copyFrom(model.rightLeg);
        pose.pushPose();
        try {
            // The usual Y-down skin coordinates point the boots up. Pivot at the rim, not the soles.
            pose.mulPose(Axis.YP.rotationDegrees(-90 * Math.round(chest.getYRot() / 90)));
            pose.translate(0, .59F + .018F * kick, .055F);
            pose.mulPose(Axis.ZP.rotationDegrees(9 * rock));
            pose.scale(scale, scale, scale);
            pose.translate(0, -.75, 0);
            if (!actor.isInvisible()) {
                var skin = actor instanceof com.mak.frieren.entity.FrierenEntity f ? FrierenSkinLoader.texture(f) : player.getSkin().texture();
                var vertices = buffers.getBuffer(RenderType.entityTranslucent(skin));
                int overlay = LivingEntityRenderer.getOverlayCoords(actor, 0);
                model.leftLeg.render(pose, vertices, light, overlay);
                model.rightLeg.render(pose, vertices, light, overlay);
                if (player == null || player.isModelPartShown(PlayerModelPart.LEFT_PANTS_LEG))
                    model.leftPants.render(pose, vertices, light, overlay);
                if (player == null || player.isModelPartShown(PlayerModelPart.RIGHT_PANTS_LEG))
                    model.rightPants.render(pose, vertices, light, overlay);
            }
            if (player != null) ARMOR.render(pose, buffers, light, player, 0, 0, partial, age, 0, 0);
        } finally { pose.popPose(); }
    }
}
