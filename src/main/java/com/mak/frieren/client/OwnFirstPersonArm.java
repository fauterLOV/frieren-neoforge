package com.mak.frieren.client;

import com.mak.frieren.FrierenMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Our own first-person arm, staff and second hand, drawn in one pass.
 *
 * Everything here is built from scratch on a PoseStack that starts with the
 * camera rotation. No PlayerAnimator or Iron matrix is read, which is why none
 * of their layers can fight with what is drawn here.
 *
 * The key idea for the two-handed pose: the staff's shaft axis is computed in
 * view space, and the left arm is translated so its hand lands on a point of
 * that shaft. Both hands therefore follow the staff as it aims, the way she
 * holds it in the anime — instead of one hand gripping while the other hangs
 * in the corner.
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class OwnFirstPersonArm {

    private static int logTick;
    private static int skipLog;

    /** Shoulder to fist on the player arm, twelve model pixels in blocks. */
    private static final float FIST_ALONG_ARM = 12.0F / 16.0F;

    private OwnFirstPersonArm() {}

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;

        StaffRenderConfig.ensureLoaded();
        if (!StaffRenderConfig.fpOwnArm) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        if (!mc.options.getCameraType().isFirstPerson()) return;
        if (!mc.player.getMainHandItem().is(com.mak.frieren.item.FrierenItems.STAFF.get())) {
            if (++skipLog % 200 == 1) {
                FrierenMod.LOG.info("Own first-person arm skipped: mainHand={} "
                        + "(vanilla/animation library owns the hand)",
                        mc.player.getMainHandItem().getItem());
            }
            return;
        }

        float phase = StaffItemRenderer.playerCastPhase();
        float eased = phase * phase * (3.0F - 2.0F * phase);

        if (!(mc.getEntityRenderDispatcher().getRenderer(mc.player) instanceof PlayerRenderer renderer)) {
            return;
        }

        PlayerModel<AbstractClientPlayer> model = renderer.getModel();
        if (model.rightArm == null || model.leftArm == null
                || model.rightSleeve == null || model.leftSleeve == null) return;

        ArmState rightState = new ArmState(model.rightArm);
        ArmState leftState = new ArmState(model.leftArm);
        ArmState rightSleeveState = new ArmState(model.rightSleeve);
        ArmState leftSleeveState = new ArmState(model.leftSleeve);
        try {

        // setupAnim now restores the true vanilla pivots for third person.
        // This hand-built rig was tuned with the opposite signs, so reapply them
        // before reading translateToHand(); otherwise the grip jumps sides.
        StaffHandFit.resetPivotFirstPerson(model.rightArm, false);
        StaffHandFit.resetPivotFirstPerson(model.rightSleeve, false);
        StaffHandFit.resetPivotFirstPerson(model.leftArm, true);
        StaffHandFit.resetPivotFirstPerson(model.leftSleeve, true);

        StaffRenderConfig.Pose shape = StaffRenderConfig.of(false);
        model.rightArm.xRot = shape.armX(eased)
                + (float) Math.toRadians(StaffRenderConfig.fpArmPitch
                        + StaffRenderConfig.fpRightAim * eased);
        model.rightArm.yRot = (float) Math.toRadians(StaffRenderConfig.fpArmTwist)
                - 0.10F * eased;
        model.rightArm.zRot = shape.armZ(eased);
        model.rightSleeve.copyFrom(model.rightArm);

        // The right arm: vanilla first-person chain, with fpArm* pulling it toward
        // the middle of the screen instead of parking it against the right edge.
        PoseStack pose = new PoseStack();
        pose.mulPose(event.getCamera().rotation());
        rightArmChain(pose);

        ResourceLocation skin = mc.player.getSkin().texture();
        var buffers = mc.renderBuffers().bufferSource();
        // The first-person rig used FULL_BRIGHT, so the hand and staff stayed
        // white-hot at night while the world was dark. Use the same packed
        // light the player renderer already computes for this exact frame.
        int light = renderer.getPackedLightCoords(mc.player,
                event.getPartialTick().getGameTimeDeltaPartialTick(false));

        pose.pushPose();
        model.rightArm.render(pose, buffers.getBuffer(RenderType.entitySolid(skin)),
                light, OverlayTexture.NO_OVERLAY);
        model.rightSleeve.render(pose, buffers.getBuffer(RenderType.entityTranslucent(skin)),
                light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
        buffers.endBatch();

        // The same chain WITHOUT the camera rotation, so the grip and the shaft
        // axis are measured in view space and stay fixed as the head turns.
        PoseStack local = new PoseStack();
        rightArmChain(local);
        local.pushPose();
        model.rightArm.translateAndRotate(local);
        // The staff is held by the fist, not by the shoulder-side part origin.
        local.translate(0.0F, FIST_ALONG_ARM, 0.0F);
        local.translate(StaffRenderConfig.fpGripX, StaffRenderConfig.fpGripY,
                StaffRenderConfig.fpGripZ);
        Vector3f grip = local.last().pose().getTranslation(new Vector3f());
        local.popPose();

        // The visible right fist is twelve model pixels down the arm from the
        // part origin. The staff is drawn from the origin, but both hands must
        // be measured at the fist or they will sit beside the shaft.
        PoseStack rightProbe = new PoseStack();
        rightArmChain(rightProbe);
        rightProbe.pushPose();
        model.rightArm.translateAndRotate(rightProbe);
        rightProbe.translate(0.0F, FIST_ALONG_ARM, 0.0F);
        Vector3f rightFist = rightProbe.last().pose().getTranslation(new Vector3f());
        rightProbe.popPose();

        // Staff angle: upright at rest, laid along the forearm during the cast.
        float staffX = StaffRenderConfig.fpStaffRestRotX
                + (StaffRenderConfig.fpStaffRotX - StaffRenderConfig.fpStaffRestRotX) * eased;
        float staffY = StaffRenderConfig.fpStaffRestRotY
                + (StaffRenderConfig.fpStaffRotY - StaffRenderConfig.fpStaffRestRotY) * eased;
        float staffZ = StaffRenderConfig.fpStaffRestRotZ
                + (StaffRenderConfig.fpStaffRotZ - StaffRenderConfig.fpStaffRestRotZ) * eased;

        local.pushPose();
        model.rightArm.translateAndRotate(local);
        local.translate(0.0F, FIST_ALONG_ARM, 0.0F);
        local.translate(StaffRenderConfig.fpGripX, StaffRenderConfig.fpGripY,
                StaffRenderConfig.fpGripZ);
        local.mulPose(Axis.ZP.rotationDegrees(staffZ));
        local.mulPose(Axis.YP.rotationDegrees(staffY));
        local.mulPose(Axis.XP.rotationDegrees(staffX));

        // Aim: rotate the shaft toward where the player is looking. The rotation
        // has to be PRE-multiplied in view space. mulPose() post-multiplies, so
        // the old code applied it in the hand's frame and the gem ended up in the
        // upper-left corner while the simulation (which rotated in view space)
        // insisted it pointed at the crosshair.
        Matrix4f staffLocalMatrix = new Matrix4f(local.last().pose());
        Quaternionf staffRot = new Quaternionf()
                .setFromUnnormalized(staffLocalMatrix).normalize();
        if (phase > 0.0F && StaffRenderConfig.fpStaffAim > 0.0F) {
            Vector3f axis = new Vector3f(0.0F, 1.0F, 0.0F).rotate(staffRot).normalize();
            Quaternionf align = new Quaternionf().rotateTo(axis, new Vector3f(0.0F, 0.0F, -1.0F));
            Quaternionf blend = new Quaternionf().slerp(align,
                    eased * StaffRenderConfig.fpStaffAim);
            staffRot = blend.mul(staffRot);
            // Rebuild T(grip) * R: the grip must not rotate around the origin.
            staffLocalMatrix = new Matrix4f().translation(grip).rotate(staffRot);
        }

        Vector3f shaft = new Vector3f(0.0F, 1.0F, 0.0F).rotate(staffRot).normalize();
        local.popPose();

        // Draw the staff: camera rotation first, then the view-space matrix.
        PoseStack staffPose = new PoseStack();
        staffPose.mulPose(event.getCamera().rotation());
        staffPose.mulPose(staffLocalMatrix);
        staffPose.scale(StaffRenderConfig.fpScale, StaffRenderConfig.fpScale,
                StaffRenderConfig.fpScale);
        StaffModel.get().renderWith(staffPose, buffers, light, StaffRenderConfig.thickness);
        buffers.endBatch();

        // Second hand, only while casting. Its target is a point on the staff
        // shaft, so both hands travel together as the staff swings to the aim.
        if (StaffRenderConfig.fpLeftHand && phase > 0.0F && model.leftArm != null) {
            float reach = StaffRenderConfig.catchCurve
                    ? StaffCatch.reach(phase, StaffRenderConfig.catchWindup) : phase;
            float gripW = StaffRenderConfig.catchCurve
                    ? StaffCatch.grip(phase, StaffRenderConfig.catchGripLag) : phase;
            float lp = StaffRenderConfig.fpLeftRestPitch
                    + (StaffRenderConfig.fpLeftCastPitch - StaffRenderConfig.fpLeftRestPitch) * reach;
            float ly = StaffRenderConfig.fpLeftRestYaw
                    + (StaffRenderConfig.fpLeftCastYaw - StaffRenderConfig.fpLeftRestYaw) * gripW;
            float lt = StaffRenderConfig.fpLeftRestTwist
                    + (StaffRenderConfig.fpLeftCastTwist - StaffRenderConfig.fpLeftRestTwist) * gripW;
            model.leftArm.xRot = (float) Math.toRadians(lp);
            model.leftArm.yRot = (float) Math.toRadians(ly);
            model.leftArm.zRot = (float) Math.toRadians(lt);
            if (model.leftSleeve != null) model.leftSleeve.copyFrom(model.leftArm);

            // Where the FIST would sit on the untouched mirrored chain. The part
            // origin is at the shoulder; the visible hand is twelve model pixels
            // down the arm, so placing the origin on the shaft leaves the fist
            // 0.75 blocks short — which is exactly what "не дотягивается" was.
            PoseStack probe = new PoseStack();
            leftArmChain(probe);
            probe.pushPose();
            model.leftArm.translateAndRotate(probe);
            probe.translate(0.0F, FIST_ALONG_ARM, 0.0F);
            Vector3f naturalFist = probe.last().pose().getTranslation(new Vector3f());
            probe.popPose();

            // The hand must not materialise in the middle of the screen. It
            // starts tucked down/right near the visible fist and travels to the
            // shaft as the catch rises, so the eye follows the motion inward.
            Vector3f onShaft = new Vector3f(grip)
                    .add(new Vector3f(shaft).mul(
                            StaffRenderConfig.fpLeftShaft * StaffRenderConfig.fpScale));
            Vector3f stow = new Vector3f(grip).add(new Vector3f(
                    StaffRenderConfig.fpLeftStowX,
                    StaffRenderConfig.fpLeftStowY,
                    StaffRenderConfig.fpLeftStowZ));
            float approach = StaffRenderConfig.catchCurve
                    ? StaffCatch.reach(phase, StaffRenderConfig.catchWindup) : phase;
            approach = Math.max(0.0F, Math.min(1.0F, approach));
            Vector3f target = stow.lerp(onShaft, approach);
            Vector3f shift = target.sub(naturalFist).add(new Vector3f(
                    StaffRenderConfig.fpLeftX, StaffRenderConfig.fpLeftY,
                    StaffRenderConfig.fpLeftZ));

            PoseStack left = new PoseStack();
            left.mulPose(event.getCamera().rotation());
            left.translate(shift.x, shift.y, shift.z);
            leftArmChain(left);
            model.leftArm.render(left, buffers.getBuffer(RenderType.entitySolid(skin)),
                    light, OverlayTexture.NO_OVERLAY);
            if (model.leftSleeve != null) {
                model.leftSleeve.render(left, buffers.getBuffer(RenderType.entityTranslucent(skin)),
                        light, OverlayTexture.NO_OVERLAY);
            }
            buffers.endBatch();
        }

        if (++logTick % 100 == 1) {
            float tan = (float) Math.tan(Math.toRadians(35.0));
            float aspect = (float) mc.getWindow().getWidth() / mc.getWindow().getHeight();
            float u = 0.5F + (grip.x / -grip.z) / (2.0F * tan * aspect);
            float v = 0.5F - (grip.y / -grip.z) / (2.0F * tan);
            FrierenMod.LOG.info("Own first-person arm: grip=({}, {}, {}) on screen {}% / {}%",
                    grip.x, grip.y, grip.z, Math.round(u * 100), Math.round(v * 100));
        }

        // The beam must leave the crystal, not the eye. The eye anchor made the
        // held staff look detached: the shot came from the middle of the screen.
        StaffModel mesh = StaffModel.get();
        org.joml.Vector4f gem = new org.joml.Vector4f(
                -2.5F * mesh.unit(), mesh.gemY() * mesh.unit(), 0.0F, 1.0F);
        gem.mul(staffPose.last().pose());
        net.minecraft.world.phys.Vec3 camPos = event.getCamera().getPosition();
        // staffPose already starts with camera.rotation(), so the point above is
        // already expressed in world axes, only relative to the camera origin.
        // Rotating it here again was a second camera transform: the anchor landed
        // near the hand instead of on the rendered crystal, and the beam followed.
        Vector3f world = new Vector3f(gem.x, gem.y, gem.z)
                .add(new Vector3f((float) camPos.x, (float) camPos.y, (float) camPos.z));
        StaffItemRenderer.setBeamAnchor(
                new net.minecraft.world.phys.Vec3(world.x, world.y, world.z), mc.player.getId());
        } finally {
            rightState.restore(model.rightArm);
            leftState.restore(model.leftArm);
            rightSleeveState.restore(model.rightSleeve);
            leftSleeveState.restore(model.leftSleeve);
        }
    }

    /** Our world-pass pose must not leak back into Fresh/vanilla's player model. */
    private record ArmState(net.minecraft.client.model.geom.PartPose pose, float x, float y, float z) {
        private ArmState(net.minecraft.client.model.geom.ModelPart part) {
            this(part.storePose(), part.xScale, part.yScale, part.zScale);
        }

        private void restore(net.minecraft.client.model.geom.ModelPart part) {
            part.loadPose(pose);
            part.xScale = x;
            part.yScale = y;
            part.zScale = z;
        }
    }

    /** Vanilla first-person arm placement for the main hand. */
    private static void rightArmChain(PoseStack pose) {
        // At rest the hand sits on the right, where vanilla keeps it. Only the
        // cast pulls it inward to the staff grip, smoothly with the beat.
        float beat = StaffItemRenderer.playerCastPhase();
        float smooth = beat * beat * (3.0F - 2.0F * beat);
        float armX = StaffRenderConfig.fpArmX
                + (StaffRenderConfig.fpArmXCast - StaffRenderConfig.fpArmX) * smooth;
        pose.translate(0.64F + armX + StaffRenderConfig.fpSceneX,
                -0.6F + StaffRenderConfig.fpArmY,
                -0.72F + StaffRenderConfig.fpArmZ);
        pose.mulPose(Axis.YP.rotationDegrees(45.0F));
        pose.translate(-1.0F / 16.0F, 3.6F / 16.0F, 3.5F / 16.0F);
        pose.mulPose(Axis.ZP.rotationDegrees(120.0F));
        pose.mulPose(Axis.XP.rotationDegrees(200.0F));
        pose.mulPose(Axis.YP.rotationDegrees(-135.0F));
        pose.translate(5.6F / 16.0F, 0.0F, 0.0F);
    }

    /** Mirrored chain for the free hand. */
    private static void leftArmChain(PoseStack pose) {
        pose.translate(-0.64F, -0.6F, -0.72F);
        pose.mulPose(Axis.YP.rotationDegrees(-45.0F));
        pose.translate(1.0F / 16.0F, 3.6F / 16.0F, 3.5F / 16.0F);
        pose.mulPose(Axis.ZP.rotationDegrees(-120.0F));
        pose.mulPose(Axis.XP.rotationDegrees(200.0F));
        pose.mulPose(Axis.YP.rotationDegrees(135.0F));
        pose.translate(-5.6F / 16.0F, 0.0F, 0.0F);
    }
}
