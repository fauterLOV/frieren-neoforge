package com.mak.frieren.client;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.item.FrierenItems;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import org.joml.Matrix4f;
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

    /** Centre of the last pixels of the unchanged vanilla arm cube. */
    private static final float FIST_ALONG_ARM = 9.0F / 16.0F;

    private OwnFirstPersonArm() {}

    // The shared player renderer can still have animated children and hidden cubes
    // from the empty-hand pass. Use only vanilla skin geometry for the view arms.
    private record Arms(ModelPart rightArm, ModelPart rightSleeve, ModelPart leftArm, ModelPart leftSleeve) {
        static final Arms CLASSIC = bake(false), SLIM = bake(true);

        private static Arms bake(boolean slim) {
            var root = PlayerModel.createMesh(CubeDeformation.NONE, slim).getRoot();
            return new Arms(root.getChild("right_arm").bake(64, 64), root.getChild("right_sleeve").bake(64, 64),
                    root.getChild("left_arm").bake(64, 64), root.getChild("left_sleeve").bake(64, 64));
        }
    }

    @SubscribeEvent
    public static void hideVanillaHand(RenderHandEvent event) {
        // The vanilla equip animation can still be drawing the previous item
        // for three ticks after a slot change. Do not draw it over the new hand.
        var player = Minecraft.getInstance().player;
        if (event.getHand() == InteractionHand.OFF_HAND) {
            if (event.getItemStack().is(FrierenItems.SUITCASE.get())) event.setCanceled(true);
            return;
        }
        if (player != null && StaffRenderConfig.fpOwnArm && player.getMainHandItem().is(FrierenItems.STAFF.get()))
            event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;

        StaffRenderConfig.ensureLoaded();
        if (!StaffRenderConfig.fpOwnArm) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        if (!mc.options.getCameraType().isFirstPerson()) return;
        if (mc.player.getVehicle() instanceof com.mak.frieren.entity.CofferMimic) return;
        if (!mc.player.getMainHandItem().is(FrierenItems.STAFF.get())) {
            if (++skipLog % 200 == 1) {
                FrierenMod.LOG.info("Own first-person arm skipped: mainHand={} "
                        + "(vanilla/animation library owns the hand)",
                        mc.player.getMainHandItem().getItem());
            }
            return;
        }

        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float phase = StaffItemRenderer.playerCastPhase(partial);
        float eased = StaffPoseMath.ease(phase);
        boolean luggage = mc.player.getOffhandItem().is(FrierenItems.SUITCASE.get());
        float flight = StaffMotion.flight(mc.player, partial);
        float carry = flight * (1 - eased);
        float draw = StaffMotion.draw(mc.player, partial);
        float reachIn = (1 - draw) * (1 - eased);
        float lift = 4 * draw * reachIn;

        if (!(mc.getEntityRenderDispatcher().getRenderer(mc.player) instanceof PlayerRenderer renderer)) {
            return;
        }

        boolean slim = mc.player.getSkin().model() == PlayerSkin.Model.SLIM;
        Arms model = slim ? Arms.SLIM : Arms.CLASSIC;
        // The view rig uses mirrored pivots compared with third person.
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
        model.rightArm.zRot = shape.armZ(eased) + .15F * carry + .28F * lift;
        model.rightSleeve.copyFrom(model.rightArm);

        ResourceLocation skin = mc.player.getSkin().texture();
        var buffers = mc.renderBuffers().bufferSource();
        // The first-person rig used FULL_BRIGHT, so the hand and staff stayed
        // white-hot at night while the world was dark. Use the same packed
        // light the player renderer already computes for this exact frame.
        int light = renderer.getPackedLightCoords(mc.player,
                event.getPartialTick().getGameTimeDeltaPartialTick(false));

        // Measure the palm before translating the rig. The wrist, staff and
        // crystal must follow the same path throughout equip and takeoff.
        PoseStack local = new PoseStack();
        rightArmChain(local, phase);
        model.rightArm.translateAndRotate(local);
        // The staff is held by the fist, not by the shoulder-side part origin.
        local.translate(0.0F, FIST_ALONG_ARM, 0.0F);
        float handX = slim ? -0.5F / 16.0F : -1.0F / 16.0F;
        local.translate(handX, 0, 0);
        local.translate(StaffRenderConfig.fpGripX, StaffRenderConfig.fpGripY,
                StaffRenderConfig.fpGripZ);
        Vector3f grip = local.last().pose().getTranslation(new Vector3f());
        // Pull the entire flight rig toward the chest. Both palms and the beam anchor
        // are solved from this point so they stay together throughout the cast.
        Vector3f targetGrip = new Vector3f(grip).lerp(new Vector3f(.29F + StaffRenderConfig.fpSceneX, -.57F, -.97F), carry)
                .add(-.018F * eased * flight, -.056F * eased * flight, .07F * eased * flight)
                .add(.19F * reachIn, -.64F * reachIn + .15F * lift, .08F * reachIn);
        // Keep the single-handed grip slightly further right. Move the wrist
        // before solving the shaft so the gem and beam follow the same curve.
        if (luggage) targetGrip.add(.075F * eased, .028F * eased, -.055F * eased);
        Vector3f shiftRight = new Vector3f(targetGrip).sub(grip);
        grip = targetGrip;
        PoseStack pose = new PoseStack();
        pose.mulPose(event.getCamera().rotation());
        pose.translate(shiftRight.x, shiftRight.y, shiftRight.z);
        rightArmChain(pose, phase);
        model.rightArm.render(pose, buffers.getBuffer(RenderType.entitySolid(skin)), light, OverlayTexture.NO_OVERLAY);
        if (mc.player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE))
            model.rightSleeve.render(pose, buffers.getBuffer(RenderType.entityTranslucent(skin)), light, OverlayTexture.NO_OVERLAY);
        buffers.endBatch();

        // Staff angle: upright at rest, laid along the forearm during the cast.
        float staffX = StaffRenderConfig.fpStaffRestRotX
                + (StaffRenderConfig.fpStaffRotX - StaffRenderConfig.fpStaffRestRotX) * eased;
        float staffY = StaffRenderConfig.fpStaffRestRotY
                + (StaffRenderConfig.fpStaffRotY - StaffRenderConfig.fpStaffRestRotY) * eased;
        float staffZ = StaffRenderConfig.fpStaffRestRotZ
                + (StaffRenderConfig.fpStaffRotZ - StaffRenderConfig.fpStaffRestRotZ) * eased;

        local.mulPose(Axis.ZP.rotationDegrees(staffZ));
        local.mulPose(Axis.YP.rotationDegrees(staffY));
        local.mulPose(Axis.XP.rotationDegrees(staffX));

        // Aim: rotate the shaft toward where the player is looking. The rotation
        // has to be PRE-multiplied in view space. mulPose() post-multiplies, so
        // the old code applied it in the hand's frame and the gem ended up in the
        // upper-left corner while the simulation (which rotated in view space)
        // insisted it pointed at the crosshair.
        Matrix4f staffLocalMatrix = new Matrix4f(local.last().pose()).setTranslation(grip);
        if (phase > 0.0F && StaffRenderConfig.fpStaffAim > 0.0F) {
            // Rebuild T(grip) * R: the grip must not rotate around the origin.
            staffLocalMatrix = StaffPoseMath.aimAtView(staffLocalMatrix, grip, eased * StaffRenderConfig.fpStaffAim);
        }

        var view = StaffGripPose.firstPerson(staffLocalMatrix, slim, phase, flight,
                StaffRenderConfig.scale, StaffRenderConfig.fpScale, StaffRenderConfig.fpLeftShaft);

        // Draw the staff: camera rotation first, then the view-space matrix.
        PoseStack staffPose = new PoseStack();
        staffPose.mulPose(event.getCamera().rotation());
        staffPose.mulPose(view.staff());
        StaffTeleportClient.renderHeld(staffPose, buffers, light, mc.player.getId());
        buffers.endBatch();

        // In flight the support hand is already on the shaft. Sliding it along
        // the wood avoids a second catch each time the player aims in the air.
        if (!luggage && StaffRenderConfig.fpLeftHand && (phase > 0 || flight > 0)) {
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
            lp += (-24F - lp) * carry;
            ly += (8F - ly) * carry;
            // The mirrored first-person chain makes local Z the sweep across
            // the screen and local Y the twist around the arm's long axis.
            model.leftArm.xRot = (float) Math.toRadians(lp);
            model.leftArm.yRot = (float) Math.toRadians(lt);
            model.leftArm.zRot = (float) Math.toRadians(ly);
            model.leftSleeve.copyFrom(model.leftArm);

            // Probe the visible palm, not the end of an imaginary longer cube.
            PoseStack probe = new PoseStack();
            leftArmChain(probe);
            probe.pushPose();
            model.leftArm.translateAndRotate(probe);
            probe.translate(0.0F, FIST_ALONG_ARM, 0.0F);
            probe.translate(-handX, 0, 0);
            Vector3f naturalFist = probe.last().pose().getTranslation(new Vector3f());
            probe.popPose();

            // The hand must not materialise in the middle of the screen. It
            // starts tucked down/right near the visible fist and travels to the
            // shaft as the catch rises, so the eye follows the motion inward.
            Vector3f stow = new Vector3f(grip).add(new Vector3f(
                    StaffRenderConfig.fpLeftStowX,
                    StaffRenderConfig.fpLeftStowY,
                    StaffRenderConfig.fpLeftStowZ));
            stow.lerp(new Vector3f(-.62F, -1.28F, -.96F), StaffPoseMath.ease(flight * 5));
            float approach = 1 - (1 - eased) * (1 - StaffPoseMath.ease((flight - .15F) / .78F));
            Vector3f target = stow.lerp(view.support(), approach);
            // The support offsets describe the entry path only. Keeping an X
            // offset at full aim left the visible fist beside the real shaft.
            Vector3f shift = target.sub(naturalFist).add(new Vector3f(
                    StaffRenderConfig.fpLeftX, StaffRenderConfig.fpLeftY,
                    StaffRenderConfig.fpLeftZ).mul(1.0F - approach));

            PoseStack left = new PoseStack();
            left.mulPose(event.getCamera().rotation());
            left.translate(shift.x, shift.y, shift.z);
            leftArmChain(left);
            model.leftArm.render(left, buffers.getBuffer(RenderType.entitySolid(skin)),
                    light, OverlayTexture.NO_OVERLAY);
            if (mc.player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE)) {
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

        StaffItemRenderer.captureAnchorFrom(staffPose, mc.player.getId(), event.getCamera().getPosition());
    }

    /** Vanilla first-person arm placement for the main hand. */
    private static void rightArmChain(PoseStack pose, float phase) {
        // At rest the hand sits on the right, where vanilla keeps it. Only the
        // cast pulls it inward to the staff grip, smoothly with the beat.
        float smooth = StaffPoseMath.ease(phase);
        float armX = StaffRenderConfig.fpArmX
                + (StaffRenderConfig.fpArmXCast - StaffRenderConfig.fpArmX) * smooth;
        pose.translate(0.64F + armX + StaffRenderConfig.fpSceneX,
                -0.6F + StaffRenderConfig.fpArmY + .14F * smooth,
                -0.72F + StaffRenderConfig.fpArmZ - .16F * (1 - smooth));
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
