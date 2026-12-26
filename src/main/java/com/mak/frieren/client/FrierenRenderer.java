package com.mak.frieren.client;

import com.mak.frieren.entity.FrierenEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.scores.Team;

import java.util.List;

/**
 * Renders her on the player skeleton: her own texture, her own pose.
 * At rest she sits with raised knees and hands resting on them.
 *
 * Everything she says is drawn above her head as a bubble — no chat spam, and
 * it reads like a manga panel.
 */
public class FrierenRenderer extends HumanoidMobRenderer<FrierenEntity, PlayerModel<FrierenEntity>> {

    /** She is shorter than the player, like in the anime. 1.0 = player height. */
    public static final float SCALE = 0.78F;

    private static final float BUBBLE_SCALE = 0.0225F;
    private static final int BUBBLE_WIDTH = 150;
    /** Nameplates use world space, independently of her smaller model and seated offset. */
    private PoseStack.Pose nameTagPose;

    public FrierenRenderer(EntityRendererProvider.Context ctx, boolean slim) {
        super(ctx, new FrierenModel(ctx.bakeLayer(slim ? FrierenModel.SLIM_LAYER : FrierenModel.CLASSIC_LAYER), slim), 0.5F);
        // HumanoidMobRenderer already installs the head, elytra and hand layers.
        // Replace only the vanilla hand pass; otherwise the fallback and the
        // solved pose draw two different staffs and both write the gem anchor.
        this.layers.removeIf(layer -> layer.getClass() == ItemInHandLayer.class);
        this.addLayer(new ItemInHandLayer<>(this, ctx.getItemInHandRenderer()) {
            @Override
            protected void renderArmWithItem(net.minecraft.world.entity.LivingEntity holder, net.minecraft.world.item.ItemStack stack,
                                             net.minecraft.world.item.ItemDisplayContext context, net.minecraft.world.entity.HumanoidArm arm,
                                             PoseStack pose, MultiBufferSource buffers, int light) {
                if (holder instanceof FrierenEntity mage && stack.is(com.mak.frieren.item.FrierenItems.SUITCASE.get())
                        && (mage.testPose() == FrierenEntity.TestPose.SIT || (mage.testPose() == FrierenEntity.TestPose.OFF && mage.isKneeling()))) {
                    // Both hands rest on the knees. Offset from the seated floor, not the arm.
                    pose.pushPose();
                    pose.translate(.61F, FrierenPoseMath.GROUND_Y / 16F - .45F, 0);
                    pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(180));
                    pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(70));
                    pose.scale(.9F, .9F, .9F);
                    Minecraft.getInstance().getItemRenderer().renderStatic(stack, net.minecraft.world.item.ItemDisplayContext.NONE,
                            light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, pose, buffers, mage.level(), mage.getId());
                    pose.popPose();
                    return;
                }
                super.renderArmWithItem(holder, stack, context, arm, pose, buffers, light);
            }

            @Override
            public void render(PoseStack pose, MultiBufferSource buffers, int light,
                               FrierenEntity entity, float swing, float amount, float partial,
                               float age, float yaw, float pitch) {
                if (entity.isSleeping()) return;
                // setupAnim only calculates geometry. Scope the item override to
                // the held-item layer, so head/inventory draws cannot inherit it.
                StaffItemRenderer.thirdPersonPose(((FrierenModel) getParentModel()).heldStaffTransform());
                try {
                    super.render(pose, buffers, light, entity, swing, amount, partial, age, yaw, pitch);
                } finally {
                    StaffItemRenderer.thirdPersonPose(null);
                }
            }
        });
        this.shadowRadius = 0.4F;
    }

    @Override
    public ResourceLocation getTextureLocation(FrierenEntity entity) {
        return FrierenSkinLoader.texture(entity);
    }

    @Override
    protected boolean shouldShowName(FrierenEntity entity) {
        Minecraft minecraft = Minecraft.getInstance();
        var viewer = minecraft.player;
        if (viewer == null || !Minecraft.renderNames() || entity == minecraft.getCameraEntity()
                || entity.isVehicle() || entity.captor() != null) return false;
        double range = entity.isDiscrete() ? 32.0D : 64.0D;
        if (entityRenderDispatcher.distanceToSqr(entity) >= range * range) return false;

        // Match the living/player nameplate rules without MobRenderer's
        // custom-name-and-crosshair requirement. Entity.getDisplayName supplies
        // the localized name or a name tag's custom text, including team styling.
        boolean visible = !entity.isInvisibleTo(viewer);
        Team team = entity.getTeam();
        Team viewerTeam = viewer.getTeam();
        if (team == null) return visible;
        return switch (team.getNameTagVisibility()) {
            case ALWAYS -> visible;
            case NEVER -> false;
            case HIDE_FOR_OTHER_TEAMS -> viewerTeam == null ? visible
                    : team.isAlliedTo(viewerTeam) && (team.canSeeFriendlyInvisibles() || visible);
            case HIDE_FOR_OWN_TEAM -> (viewerTeam == null || !team.isAlliedTo(viewerTeam)) && visible;
        };
    }

    @Override
    protected void renderNameTag(FrierenEntity entity, Component text, PoseStack pose,
                                 MultiBufferSource buffers, int light, float partialTicks) {
        if (nameTagPose == null) return;
        PoseStack unscaled = new PoseStack();
        unscaled.last().pose().set(nameTagPose.pose());
        unscaled.last().normal().set(nameTagPose.normal());
        if (entity.testPose() == FrierenEntity.TestPose.SIT
                || (entity.testPose() == FrierenEntity.TestPose.OFF && entity.isKneeling())) {
            unscaled.translate(0, -FrierenPoseMath.sittingDrop() * SCALE, 0);
        }
        // Vanilla retains the readable font size, configured background opacity,
        // sneaking depth behavior and NeoForge nameplate distance hooks.
        super.renderNameTag(entity, text, unscaled, buffers, light, partialTicks);
    }

    @Override
    public void render(FrierenEntity entity, float entityYaw, float partialTicks,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        var chest = entity.captor();
        if (chest != null) {
            MimicPose.render(entity, chest, partialTicks, poseStack, buffer, packedLight);
            if (entity.isSpeaking()) renderBubble(entity, poseStack, buffer, packedLight);
            return;
        }
        PoseStack.Pose previousNameTagPose = nameTagPose;
        nameTagPose = poseStack.last();
        poseStack.pushPose();
        poseStack.scale(SCALE, SCALE, SCALE);
        if (entity.isSwallowed()) {
            poseStack.translate(0, .74, 0);
            poseStack.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(180 + 10 * (float)Math.sin((entity.tickCount + partialTicks) * .65)));
            poseStack.translate(0, -1.05, 0);
        }
        if (entity.isSleeping() && entity.getBedOrientation() != null) {
            // Vanilla offsets by standing eye height before rotating the model.
            // Our mesh is 1.75 model blocks from sole to the middle of the head.
            var dir = entity.getBedOrientation();
            float correction = entity.getEyeHeight(net.minecraft.world.entity.Pose.STANDING) - .1F - 1.75F;
            poseStack.translate(dir.getStepX() * correction, .125F, dir.getStepZ() * correction);
        }
        // Fold her down while she rests after being "defeated", or when the
        // seated pose is forced by /frieren pose sit.
        FrierenEntity.TestPose forced = entity.testPose();
        if (forced == FrierenEntity.TestPose.SIT
                || (forced == FrierenEntity.TestPose.OFF && entity.isKneeling())) {
            // Derived from the hem and boot vertices, BEFORE the 0.78 scale.
            // Lowering by a guessed constant left the whole seated mesh afloat.
            poseStack.translate(0.0D, -FrierenPoseMath.sittingDrop(), 0.0D);
        }
        // Scoped, not a static flag: her pose must not be able to reach the
        // player's staff, and a throw in the middle of the render must not leave
        // either of them stuck with it.
        StaffItemRenderer.pushHolder(true, entity.visualCastPhase(), entity.getId());
        StaffItemRenderer.thirdPersonPose(null);
        try {
            super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
        } finally {
            StaffItemRenderer.popHolder();
            poseStack.popPose();
            nameTagPose = previousNameTagPose;
        }

        if (entity.isSpeaking()) {
            renderBubble(entity, poseStack, buffer, packedLight);
        }
    }




    /** Her words, floating above her head and always facing the camera. */
    private void renderBubble(FrierenEntity entity, PoseStack pose, MultiBufferSource buffer, int light) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options.hideGui) return;

        List<FormattedCharSequence> lines = minecraft.font.split(
                Component.literal(entity.speech()), BUBBLE_WIDTH);

        pose.pushPose();
        double base = entity.getBbHeight() + .55D;
        if (entity.testPose() == FrierenEntity.TestPose.SIT
                || (entity.testPose() == FrierenEntity.TestPose.OFF && entity.isKneeling())) {
            base -= FrierenPoseMath.sittingDrop() * SCALE;
        }
        pose.translate(0.0D, base, 0.0D);
        pose.mulPose(minecraft.getEntityRenderDispatcher().cameraOrientation());
        pose.scale(-BUBBLE_SCALE, -BUBBLE_SCALE, BUBBLE_SCALE);

        float fade = entity.speechFade();
        int textColor = ((int) (255 * fade) << 24) | 0xF2EEDF;
        int background = ((int) (0x8C * fade) << 24);

        // Stack upwards from the nameplate, including for multi-line dialogue.
        float y = -10.0F * lines.size();
        for (FormattedCharSequence line : lines) {
            float width = minecraft.font.width(line);
            minecraft.font.drawInBatch(line, -width / 2.0F, y, textColor, false,
                    pose.last().pose(), buffer, Font.DisplayMode.SEE_THROUGH, background, light);
            y += 10.0F;
        }
        pose.popPose();
    }
}
