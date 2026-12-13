package com.mak.frieren.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mak.frieren.client.StaffItemRenderer;
import com.mak.frieren.item.FrierenItems;

/**
 * Lifts the player's arm when they cast with the staff.
 *
 * This is the whole difference between her animation and the player's. Her model
 * raises rightArm in FrierenModel.setupAnim, so the staff in her hand is carried
 * up by the arm and reads as aiming. The player's arm stayed down, so the only
 * thing that moved was the shaft rotating around the grip — which looks like the
 * staff is spinning on its own, because it is.
 *
 * The numbers are copied from her model on purpose: same pose, same timing, so
 * the two look identical. PlayerModel copies rightArm into rightSleeve at the end
 * of its own setupAnim, so the sleeve has to be copied again here.
 */
@Mixin(PlayerModel.class)
public abstract class PlayerAimPoseMixin {

    /** Logged once, so the log can prove this actually ran instead of guessing. */
    private static boolean frieren$reported;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void frieren$raiseArmWhileCasting(LivingEntity entity, float limbSwing, float limbSwingAmount,
                                              float ageInTicks, float netHeadYaw, float headPitch,
                                              CallbackInfo ci) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || entity != minecraft.player) return;

        // Do not reset Fresh/other mods' pivots in ordinary play. This mixin
        // owns the bones only during an actual cast with OUR staff equipped.
        if (!entity.getMainHandItem().is(FrierenItems.STAFF.get())) return;
        if (!com.mak.frieren.client.StaffRenderConfig.castArmPose) return;
        float phase = StaffItemRenderer.playerCastPhase();
        if (phase <= 0.0F) return;

        // Reset the solver's pivot every frame, including when casting is off or
        // the staff is not equipped — otherwise the free hand stays displaced.
        PlayerModel<?> poseModel = (PlayerModel<?>) (Object) this;
        com.mak.frieren.client.StaffHandFit.resetPivot(poseModel.rightArm, false);
        com.mak.frieren.client.StaffHandFit.resetPivot(poseModel.rightSleeve, false);
        com.mak.frieren.client.StaffHandFit.resetPivot(poseModel.leftArm, true);
        com.mak.frieren.client.StaffHandFit.resetPivot(poseModel.leftSleeve, true);
        poseModel.rightSleeve.copyFrom(poseModel.rightArm);
        poseModel.leftSleeve.copyFrom(poseModel.leftArm);

        PlayerModel<?> model = (PlayerModel<?>) (Object) this;
        float eased = phase * phase * (3.0F - 2.0F * phase);

        // One formula, shared with her model and with the staff transform.
        com.mak.frieren.client.StaffRenderConfig.Pose shape =
                com.mak.frieren.client.StaffRenderConfig.of(false);
        model.rightArm.xRot = shape.armX(eased);
        model.rightArm.yRot = -0.10F * eased;
        model.rightArm.zRot = shape.armZ(eased);

        model.rightSleeve.copyFrom(model.rightArm);

        // Free hand across the shaft, mirroring Frieren's two-handed cast. Same
        // formula, the player's own Pose numbers, so tuning one cannot move hers.
        if (shape.leftHand) {
            model.leftArm.xRot = shape.leftArmX(phase);
            model.leftArm.yRot = shape.leftArmY(phase);
            model.leftArm.zRot = shape.leftArmZ(phase);
            // Same solver as her model: the fist is placed on the actual shaft
            // instead of trusting three hand-picked angles to get close.
            com.mak.frieren.client.StaffHandFit.fit(model.leftArm, model.rightArm,
                    shape, false, phase);
            model.leftSleeve.copyFrom(model.leftArm);
            model.rightSleeve.copyFrom(model.rightArm);
        }

        // The torso turn her model does as well. Without it only the arm moves and
        // the cast reads as a limb twitch; with it the whole upper body commits to
        // the shot. The jacket is a copy of the body, and PlayerModel made that
        // copy before this runs, so it has to be redone here.
        model.body.xRot = 0.05F * eased;
        model.body.yRot = -0.12F * eased
                + com.mak.frieren.client.StaffHandFit.torsoYaw(phase);
        model.jacket.copyFrom(model.body);

        if (!frieren$reported) {
            frieren$reported = true;
            org.slf4j.LoggerFactory.getLogger("Frieren/pose")
                    .info("Player cast pose active: arm={} bodyYaw={}",
                            model.rightArm.xRot, model.body.yRot);
        }
    }
}
