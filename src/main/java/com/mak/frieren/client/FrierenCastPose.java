package com.mak.frieren.client;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Companion only. The rear hand draws the shaft past the hip while the front arm leads. */
public record FrierenCastPose(FrierenPoseMath.ArmPose rear, FrierenPoseMath.ArmPose front,
                              Matrix4f staff, float torsoYaw) {
    private static final float GRIP_SPAN = 10.7F; // model pixels between palm centres
    private static final float TILT = (float) Math.toRadians(31);

    public static FrierenCastPose solve(boolean slim, float phase, float pitch, float yaw,
                                        float size, boolean airborne, float twist) {
        float t = StaffPoseMath.ease(phase);
        float armY = slim ? 2.5F : 2F;
        // Work in the turned torso frame. The shaft stays beside the ribs even
        // while tracking sideways; only the final turn takes it into model space.
        float side = Math.clamp((float) Math.toRadians(56) + twist, 1.10F, 1.34F);
        float turn = (yaw + side) * t;
        float elevation = pitch - TILT * (float) Math.cos(pitch);
        float start = airborne ? -.26F : -(float) Math.PI / 2;
        float angle = start + (elevation - start) * t;
        float heading = airborne ? -1.26F : -.55F;
        float roll = airborne ? -.85F : 0;
        Quaternionf rotation = new Quaternionf().rotationY(heading + (-side - heading) * t)
                .rotateX(angle - (float) Math.PI / 2).rotateY(roll + (-1.35F - roll) * t);
        Vector3f axis = new Vector3f(0, 1, 0).rotate(rotation);

        float span = Math.min(GRIP_SPAN, size * 16F * 1.05F);
        float height = axis.y;
        float level = 1 - height * height;
        Vector3f middle = new Vector3f(2.8F * level, armY + (4.45F - 1.65F * height) * level,
                -4.95F - 2F * level);
        var rest = t < 1 ? StaffGripPose.thirdPerson(slim, 0, 0, 0, size, airborne) : null;
        if (airborne && rest != null) {
            // She already holds the staff with both hands in flight. Rotate it
            // about their midpoint so neither wrist lets go during the lift.
            float oldSpan = rest.rightPalm().distance(rest.leftPalm()) * 16F;
            span = oldSpan + (span - oldSpan) * t;
            middle = new Vector3f(rest.rightPalm()).add(rest.leftPalm()).mul(8).lerp(middle, t);
        }
        Vector3f right = new Vector3f(middle).fma(-span / 2, axis);
        Vector3f left = new Vector3f(middle).fma(span / 2, axis);
        // Keep both elbows within reach by sliding the pair together, never
        // stretching a sleeve or moving one palm off the shaft.
        float pull = Math.max(0, Math.max(pullback(right, -5, armY), pullback(left, 5, armY)));
        right.z += pull;
        left.z += pull;
        if (!airborne && rest != null) {
            float catchUp = StaffPoseMath.ease(phase / .72F);
            right.lerp(new Vector3f(rest.rightPalm()).mul(16), 1 - catchUp);
            left.lerp(new Vector3f(rest.leftPalm()).mul(16), 1 - catchUp);
        }
        var rear = FrierenPoseMath.reach(false, slim, new Vector3f(-5, armY, 0), right,
                new Vector3f(-1.45F, .85F, 0), turn);
        var front = FrierenPoseMath.reach(true, slim, new Vector3f(5, armY, 0), left,
                new Vector3f(.65F, 1, 0), turn);

        // Keep the front palm clear of the ring's gold collar. Leave enough
        // wood for both hands on smaller configured models as well.
        float restGrip = airborne ? -.22F : Math.min(.15F, StaffGripPose.SHAFT_MIN + .77F / size);
        float grip = Math.min(.27F, StaffGripPose.SHAFT_MAX - .06F - span / (16F * size));
        float along = restGrip + (grip - restGrip) * t;
        if (!airborne && height < 0) {
            float clearance = (1.49F - rear.palm().y) / (-height * size);
            along = Math.min(along, StaffGripPose.SHAFT_MIN + clearance);
        }
        Matrix4f staff = new Matrix4f().translation(rear.palm()).rotateY(turn).rotate(rotation)
                .scale(size).translate(0, -along, 0);
        return new FrierenCastPose(rear, front, staff, turn);
    }

    private static float pullback(Vector3f target, float x, float y) {
        float dx = target.x - x, dy = target.y - y;
        return -target.z - (float) Math.sqrt(Math.max(0, 9 * 9 - dx * dx - dy * dy));
    }
}
