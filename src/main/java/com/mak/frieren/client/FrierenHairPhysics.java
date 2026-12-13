package com.mak.frieren.client;

import com.mak.frieren.entity.FrierenEntity;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import java.util.WeakHashMap;

/** Two damped pendulums in head space. Sample the finished pose, including EMF/Fresh Touch. */
final class FrierenHairPhysics {
    private final WeakHashMap<FrierenEntity, Motion> actors = new WeakHashMap<>();

    private static final class Motion {
        final Spring left = new Spring(), right = new Spring();
        float lastTime = Float.NaN, lastYaw, lastPitch;
    }

    private static final class Spring {
        float pitch, roll, pitchVelocity, rollVelocity;

        void apply(ModelPart lock, int side, float dt, float back, float swing, float turn, float nod) {
            // Push both tails back on acceleration; the trailing side lags on turns.
            float targetPitch = Mth.clamp(back + side * swing * .45F - nod * .05F, -.075F, .52F);
            float targetRoll = Mth.clamp(swing + turn * .06F, -.23F, .23F);
            int steps = Math.max(1, Mth.ceil(dt * 120));
            float h = dt / steps;
            float stiffness = 108 + side * 10;
            for (int n = 0; n < steps; n++) {
                pitchVelocity += ((targetPitch - pitch) * stiffness - 12 * pitchVelocity) * h;
                rollVelocity += ((targetRoll - roll) * stiffness - 11 * rollVelocity) * h;
                pitch += pitchVelocity * h;
                roll += rollVelocity * h;
            }
            var rest = lock.getInitialPose();
            lock.setRotation(rest.xRot + Mth.clamp(pitch, -.09F, .57F),
                    -.5F * roll, rest.zRot + Mth.clamp(roll, -.25F, .25F));
        }
    }

    void update(FrierenEntity actor, float partial, FrierenModel model, ModelPart left, ModelPart right) {
        Motion motion = actors.computeIfAbsent(actor, ignored -> new Motion());
        float time = actor.tickCount + partial;
        float dt = (time - motion.lastTime) * .05F;
        float yaw = Mth.rotLerp(partial, actor.yBodyRotO, actor.yBodyRot) * Mth.DEG_TO_RAD + model.head.yRot;
        float pitch = model.head.xRot;
        if (!Float.isFinite(yaw + pitch + time)) return;
        if (!Float.isFinite(dt) || dt < 0 || dt > .35F) {
            motion = new Motion();
            actors.put(actor, motion);
            dt = 0;
        }
        float turn = dt > 0 ? Mth.wrapDegrees((yaw - motion.lastYaw) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD / dt : 0;
        float nod = dt > 0 ? (pitch - motion.lastPitch) / dt : 0;
        motion.lastTime = time;
        motion.lastYaw = yaw;
        motion.lastPitch = pitch;

        var pose = actor.testPose();
        boolean preview = pose == FrierenEntity.TestPose.WALK;
        boolean walking = preview || (pose == FrierenEntity.TestPose.OFF && !actor.isKneeling()
                && !actor.isSleeping() && !actor.isAirborne() && !actor.isPassenger());
        float speed = preview ? CompanionMotion.WALK_PREVIEW_SPEED : walking ? actor.walkAnimation.speed(partial) : 0;
        float stride = Mth.clamp((model.leftLeg.xRot - model.rightLeg.xRot) * .85F, -1, 1);
        float weight = Mth.clamp(speed * 2, 0, 1);
        float swing = weight * (.175F * stride + .25F * model.body.zRot);
        float back = .22F * speed + .08F * Math.abs(stride) * weight;
        if (actor.isAirborne() || pose == FrierenEntity.TestPose.FLY) back += .28F;
        if (!actor.isSleeping()) back += Mth.clamp(-pitch * .55F, -.04F, .3F);
        if (!Float.isFinite(swing + back + turn + nod)) return;
        float idle = actor.isSleeping() ? 0 : .022F;
        motion.left.apply(left, 1, dt, back + idle * Mth.sin(time * .13F), swing, turn, nod);
        motion.right.apply(right, -1, dt, back + idle * Mth.sin(time * .13F + 1.1F), swing, turn, nod);
    }
}
