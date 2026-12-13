package com.mak.frieren.client;

import com.mak.frieren.FrierenMod;
import com.mak.frieren.item.FrierenItems;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Draws the first-person staff in the level pass instead of the hand pass.
 *
 * Why this exists: player-animation-lib injects at the HEAD of
 * {@code ItemInHandRenderer.renderHandsWithItems} and can cancel it outright. When
 * its first-person mode is active — which is what Iron's cast does — the vanilla
 * hand pass never runs, and our BEWLR is called from inside that pass. The staff
 * was therefore not "hidden behind the arm"; it was never drawn, while the arm
 * itself came from player-animation-lib rendering the entity during the level pass.
 *
 * Drawing here puts us in the same pass as that arm, after it, so the staff appears
 * at all and lands on top.
 *
 * Off by default: it is a second path for the same thing, and the hand pass is still
 * correct whenever player-animation-lib leaves it alone.
 */
@EventBusSubscriber(modid = FrierenMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class StaffWorldPass {

    private StaffWorldPass() {}

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;

        StaffRenderConfig.ensureLoaded();
        if (!StaffRenderConfig.fpWorldPass || StaffRenderConfig.fpOwnArm) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        if (!mc.options.getCameraType().isFirstPerson()) return;
        if (!mc.player.getMainHandItem().is(FrierenItems.STAFF.get())) return;

        float phase = StaffItemRenderer.playerCastPhase();
        float eased = phase * phase * (3.0F - 2.0F * phase);

        Camera camera = event.getCamera();
        PoseStack pose = event.getPoseStack();

        pose.pushPose();

        Matrix4f arm = StaffRenderConfig.fpFollowArm ? ArmCapture.take() : null;

        if (arm != null) {
            // In the hand that is actually on screen: the same frame the third-person
            // path uses, so the staff sits in the palm and travels with the arm
            // through the cast instead of standing at fixed offsets.
            pose.last().pose().set(arm);

            StaffRenderConfig.Pose shape = StaffRenderConfig.of(false);
            pose.translate(0.5F, 0.5F, 0.5F);
            pose.translate(shape.tpX, shape.tpY, shape.tpZ);
            pose.mulPose(Axis.XP.rotationDegrees(shape.restTilt));
            pose.scale(StaffRenderConfig.fpScale, StaffRenderConfig.fpScale,
                    StaffRenderConfig.fpScale);

            if (phase > 0.0F) {
                pose.mulPose(Axis.XP.rotationDegrees(
                        (shape.castTilt - shape.restTilt) * eased));
                pose.translate(0.0F, -shape.castSlide * eased, 0.0F);
            }
        } else {
            // Fallback: fixed offsets from the camera, for frames where the entity
            // pass did not run.
            float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
            Vec3 eye = mc.player.getEyePosition(partialTick);
            Vec3 cam = camera.getPosition();
            pose.translate(eye.x - cam.x, eye.y - cam.y, eye.z - cam.z);
            pose.mulPose(camera.rotation());

            pose.translate(0.56F, -0.52F, -0.72F);
            pose.translate(StaffRenderConfig.fpX, StaffRenderConfig.fpY, StaffRenderConfig.fpZ);
            pose.mulPose(Axis.ZP.rotationDegrees(StaffRenderConfig.fpRotZ));
            pose.mulPose(Axis.XP.rotationDegrees(
                    StaffRenderConfig.fpRotX + StaffRenderConfig.fpCastTilt * eased));
            pose.mulPose(Axis.YP.rotationDegrees(StaffRenderConfig.fpRotY));
            pose.scale(StaffRenderConfig.fpScale, StaffRenderConfig.fpScale,
                    StaffRenderConfig.fpScale);
        }

        // The BEWLR path returns before it can capture this when the level pass owns
        // first person, which left the beam anchored to a stale position — it fired
        // from beside the staff instead of from the gem.
        StaffItemRenderer.captureAnchorFrom(pose, mc.player.getId(), camera.getPosition());

        // Normal world lighting: the staff must darken in a cave like everything
        // else, not stay full bright just because it is drawn in a level pass.
        int light = net.minecraft.client.renderer.LevelRenderer.getLightColor(
                mc.level, mc.player.blockPosition());

        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        StaffTeleportClient.renderHeld(pose, buffers, light, mc.player.getId());
        buffers.endBatch();

        pose.popPose();
    }
}
