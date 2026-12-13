package com.mak.frieren.mixin;

import com.mak.frieren.client.StaffGripPose;
import com.mak.frieren.client.StaffHandFit;
import com.mak.frieren.client.StaffPoseMath;
import com.mak.frieren.client.StaffMotion;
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
        float partial = ageInTicks - entity.tickCount;
        float phase = com.mak.frieren.util.StaffAimState.phase(entity, partial);

        PlayerModel<?> model = (PlayerModel<?>) (Object) this;
        StaffHandFit.resetPivot(model.rightArm, false);
        StaffHandFit.resetPivot(model.leftArm, true);
        float flight = StaffMotion.flight(player, partial);
        boolean slim = model.rightArm.getInitialPose().y > 2.25F;
        var grip = StaffGripPose.thirdPerson(slim, phase,
                (float) Math.toRadians(headPitch), (float) Math.toRadians(net.minecraft.util.Mth.wrapDegrees(netHeadYaw)),
                com.mak.frieren.client.StaffRenderConfig.scale, flight, StaffMotion.draw(player, partial));
        var right = StaffPoseMath.eulerZYX(grip.right());
        var left = StaffPoseMath.eulerZYX(grip.left());
        model.rightArm.setRotation(right.x, right.y, right.z);
        float support = StaffPoseMath.ease(Math.max(phase, flight) * 3);
        model.leftArm.xRot += (left.x - model.leftArm.xRot) * support;
        model.leftArm.yRot += (left.y - model.leftArm.yRot) * support;
        model.leftArm.zRot += (left.z - model.leftArm.zRot) * support;
        float weight = StaffPoseMath.ease(phase);
        model.body.xRot += .10F * weight;
        model.body.yRot += StaffHandFit.torsoYaw(phase);
        // Vanilla doesn't reset all the Z rotations between frames.
        model.body.zRot = .025F * weight;
        float ground = 1 - flight;
        model.rightLeg.setRotation((model.rightLeg.xRot + .05F * weight) * ground + .22F * flight,
                model.rightLeg.yRot * ground, .10F * weight * ground);
        model.leftLeg.setRotation((model.leftLeg.xRot - .035F * weight) * ground + .05F * flight,
                model.leftLeg.yRot * ground, -.10F * weight * ground);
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
