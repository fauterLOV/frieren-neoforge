package com.mak.frieren.mixin;

import com.mak.frieren.client.StaffGripPose;
import com.mak.frieren.client.StaffPoseMath;
import com.mak.frieren.client.StaffMotion;
import com.mak.frieren.client.SuitcasePose;
import com.mak.frieren.client.FrierenCastPose;
import com.mak.frieren.client.StaffHandFit;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mak.frieren.client.StaffItemRenderer;
import com.mak.frieren.item.FrierenItems;
import org.joml.Vector3f;
import org.joml.Quaternionf;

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

        PlayerModel<?> model = (PlayerModel<?>) (Object) this;
        boolean luggage = player.getOffhandItem().is(FrierenItems.SUITCASE.get());
        if (luggage && player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT
                && !player.isSwimming() && !player.isFallFlying() && !player.isSleeping()) {
            SuitcasePose.carry(model);
        }

        // Do not reset Fresh/other mods' pivots in ordinary play. This mixin
        // owns the bones only during an actual cast with OUR staff equipped.
        if (!entity.getMainHandItem().is(FrierenItems.STAFF.get())) return;
        if (!com.mak.frieren.client.StaffRenderConfig.castArmPose) return;
        float partial = ageInTicks - entity.tickCount;
        float phase = com.mak.frieren.util.StaffAimState.phase(entity, partial);

        float flight = StaffMotion.flight(player, partial);
        boolean slim = model.rightArm.getInitialPose().y > 2.25F;
        // Preserve Fresh's crouch and locomotion. Only twist the upper body;
        // solving from the turned sockets avoids doubling the head's yaw.
        var chest = model.body;
        float pitch = (float) Math.toRadians(headPitch);
        float yaw = (float) Math.toRadians(net.minecraft.util.Mth.wrapDegrees(netHeadYaw));
        float weight = StaffPoseMath.ease(phase);
        float turn = FrierenCastPose.turn(yaw, StaffHandFit.torsoYaw(1), luggage) * weight;
        chest.yRot = chest.yRot * (1 - weight) + turn;
        chest.xRot += .05F * weight;
        chest.zRot -= .04F * weight;
        var rotation = new Quaternionf().rotationZYX(chest.zRot, chest.yRot, chest.xRot);
        float shoulderY = slim ? 2.5F : 2F;
        var main = new Vector3f(-5, shoulderY, 0).rotate(rotation).add(chest.x, chest.y, chest.z);
        var off = new Vector3f(5, shoulderY, 0).rotate(rotation).add(chest.x, chest.y, chest.z);
        model.rightArm.setPos(main.x, main.y, main.z);
        model.leftArm.setPos(off.x, off.y, off.z);
        main.div(16F);
        off.div(16F);
        // The head and arms are siblings, not children of the torso. Blend out
        // cosmetic head lag during aim so the gaze tracks the actual cast.
        model.head.xRot += (pitch - model.head.xRot) * weight;
        model.head.yRot += (yaw - model.head.yRot) * weight;
        model.hat.copyFrom(model.head);
        var grip = StaffGripPose.thirdPerson(slim, phase, pitch, yaw,
                com.mak.frieren.client.StaffRenderConfig.scale, flight, StaffMotion.draw(player, partial), main, off, luggage, turn);
        var right = StaffPoseMath.eulerZYX(grip.right());
        var left = StaffPoseMath.eulerZYX(grip.left());
        model.rightArm.setRotation(right.x, right.y, right.z);
        float support = luggage ? 0 : StaffPoseMath.ease(Math.max(phase, flight) * 3);
        model.leftArm.xRot += (left.x - model.leftArm.xRot) * support;
        model.leftArm.yRot += (left.y - model.leftArm.yRot) * support;
        model.leftArm.zRot += (left.z - model.leftArm.zRot) * support;
        if (flight > 0 || phase > 0) {
            float ground = 1 - flight;
            float stance = weight * ground * (1 - Math.clamp(limbSwingAmount, 0, 1));
            model.rightLeg.setRotation(model.rightLeg.xRot * ground + .21F * stance + .22F * flight,
                    model.rightLeg.yRot * ground, model.rightLeg.zRot * ground + .10F * stance);
            model.leftLeg.setRotation(model.leftLeg.xRot * ground - .19F * stance + .05F * flight,
                    model.leftLeg.yRot * ground, model.leftLeg.zRot * ground - .10F * stance);
        }
        model.jacket.copyFrom(model.body);
        model.rightPants.copyFrom(model.rightLeg);
        model.leftPants.copyFrom(model.leftLeg);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        var hand = new com.mojang.blaze3d.vertex.PoseStack();
        model.translateToHand(net.minecraft.world.entity.HumanoidArm.RIGHT, hand);
        StaffItemRenderer.thirdPersonPose(StaffGripPose.itemTransform(hand.last().pose(), grip.staff()));

        if (!frieren$reported) {
            frieren$reported = true;
            org.slf4j.LoggerFactory.getLogger("Frieren/pose")
                    .info("Player cast pose active: arm={} bodyYaw={}",
                            model.rightArm.xRot, model.body.yRot);
        }
    }
}
