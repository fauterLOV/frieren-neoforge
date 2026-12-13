package com.mak.frieren.mixin;

import com.mak.frieren.client.StaffGripPose;
import com.mak.frieren.client.StaffHandFit;
import com.mak.frieren.client.StaffPoseMath;
import com.mak.frieren.item.StaffFlightSpell;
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
        if (!(entity instanceof net.minecraft.world.entity.player.Player player)) return;
        // Clear the previous entity's item matrix even when this player is idle.
        StaffItemRenderer.thirdPersonPose(null);

        // Do not reset Fresh/other mods' pivots in ordinary play. This mixin
        // owns the bones only during an actual cast with OUR staff equipped.
        if (!entity.getMainHandItem().is(FrierenItems.STAFF.get())) return;
        if (!com.mak.frieren.client.StaffRenderConfig.castArmPose) return;
        float phase = com.mak.frieren.util.StaffAimState.phase(entity, ageInTicks - entity.tickCount);

        PlayerModel<?> model = (PlayerModel<?>) (Object) this;
        StaffHandFit.resetPivot(model.rightArm, false);
        StaffHandFit.resetPivot(model.leftArm, true);
        boolean airborne = StaffFlightSpell.active(player) && !entity.onGround();
        boolean slim = model.rightArm.getInitialPose().y > 2.25F;
        var grip = StaffGripPose.thirdPerson(slim, phase,
                (float) Math.toRadians(headPitch), (float) Math.toRadians(netHeadYaw),
                com.mak.frieren.client.StaffRenderConfig.scale, airborne);
        var right = StaffPoseMath.eulerZYX(grip.right());
        var left = StaffPoseMath.eulerZYX(grip.left());
        model.rightArm.setRotation(right.x, right.y, right.z);
        if (phase > 0 || airborne) model.leftArm.setRotation(left.x, left.y, left.z);
        float weight = StaffPoseMath.ease(phase);
        model.body.xRot += .10F * weight;
        model.body.yRot += StaffHandFit.torsoYaw(phase);
        // Vanilla doesn't reset all the Z rotations between frames.
        model.body.zRot = .025F * weight;
        if (airborne) {
            model.rightLeg.setRotation(.22F, 0, 0);
            model.leftLeg.setRotation(.05F, 0, 0);
        } else {
            model.rightLeg.zRot = .10F * weight;
            model.leftLeg.zRot = -.10F * weight;
            model.rightLeg.xRot += .05F * weight;
            model.leftLeg.xRot -= .035F * weight;
        }
        model.jacket.copyFrom(model.body);
        model.rightPants.copyFrom(model.rightLeg);
        model.leftPants.copyFrom(model.leftLeg);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        StaffItemRenderer.thirdPersonPose(StaffGripPose.itemTransform(grip, slim));

        if (!frieren$reported) {
            frieren$reported = true;
            org.slf4j.LoggerFactory.getLogger("Frieren/pose")
                    .info("Player cast pose active: arm={} bodyYaw={}",
                            model.rightArm.xRot, model.body.yRot);
        }
    }
}
