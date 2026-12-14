package com.mak.frieren.client;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Companion only. The rear hand draws the shaft past the hip while the front arm leads. */
public record FrierenCastPose(FrierenPoseMath.ArmPose rear, FrierenPoseMath.ArmPose front,
                              Matrix4f staff, float torsoYaw) {
    private static final float GRIP_SPAN = 10.7F; // model pixels between palm centres

    private static float sideAngle(float twist) {
        return Math.clamp((float) Math.toRadians(56) + twist, 1.10F, 1.34F);
    }

    /** Keep the luggage shoulder back and give the staff arm room to extend. */
    public static float turn(float yaw, float twist, boolean luggage) {
        return yaw + (luggage ? -.22F : sideAngle(twist));
    }

    public static FrierenCastPose solve(boolean slim, float phase, float pitch, float yaw,
                                        float size, boolean airborne, float twist) {
        return solve(slim, phase, pitch, yaw, size, airborne ? 1 : 0, 1, twist);
    }

    public static FrierenCastPose solve(boolean slim, float phase, float pitch, float yaw,
                                        float size, float flight, float draw, float twist) {
        float t = StaffPoseMath.ease(phase);
        float armY = slim ? 2.5F : 2F;
        // Work in the turned torso frame. The shaft stays beside the ribs even
        // while tracking sideways; only the final turn takes it into model space.
        float side = sideAngle(twist);
        float turn = turn(yaw, twist, false) * t;
        // At full extension the torso turn cancels the local heading. Pitch is
        // already the angle to the target, including when the caster hovers.
        float start = StaffGripPose.restPitch(flight, draw);
        float angle = start + (pitch - start) * t;
        float heading = StaffGripPose.restYaw(flight);
        float roll = -.85F * flight;
        Quaternionf rotation = new Quaternionf().rotationY(heading + (-side - heading) * t)
                .rotateX(angle - (float) Math.PI / 2).rotateY(roll + (-1.35F - roll) * t);
        Vector3f axis = new Vector3f(0, 1, 0).rotate(rotation);

        float span = Math.min(GRIP_SPAN, size * 16F * 1.05F);
        float height = axis.y;
        float level = 1 - height * height;
        Vector3f middle = new Vector3f(1.45F * level, armY + (4.45F - 1.65F * height) * level,
                -4.95F - 2F * level);
        var rest = t < 1 ? StaffGripPose.thirdPerson(slim, 0, 0, 0, size, flight, draw) : null;
        if (flight > 0 && rest != null) {
            // She already holds the staff with both hands in flight. Rotate it
            // about their midpoint so neither wrist lets go during the lift.
            float oldSpan = Math.min(.54F, size * 1.1F) * 16F;
            span += (oldSpan - span) * flight * (1 - t);
            middle.lerp(new Vector3f(rest.rightPalm()).add(rest.leftPalm()).mul(8), flight * (1 - t));
        }
        Vector3f right = new Vector3f(middle).fma(-span / 2, axis);
        Vector3f left = new Vector3f(middle).fma(span / 2, axis);
        // Keep both elbows within reach by sliding the pair together, never
        // stretching a sleeve or moving one palm off the shaft.
        float pull = Math.max(0, Math.max(pullback(right, -5, armY), pullback(left, 5, armY)));
        right.z += pull;
        left.z += pull;
        if (flight < 1 && rest != null) {
            float approach = 1 - StaffPoseMath.ease(phase / .72F);
            float follow = approach * (1 - flight) / Math.max(1e-5F, 1 - flight * approach);
            right.lerp(new Vector3f(rest.rightPalm()).mul(16), follow);
            left.lerp(new Vector3f(rest.leftPalm()).mul(16), follow);
        }
        var rear = FrierenPoseMath.reach(false, slim, new Vector3f(-5, armY, 0), right,
                new Vector3f(-1.45F, .85F, 0), turn);
        var front = FrierenPoseMath.reach(true, slim, new Vector3f(5, armY, 0), left,
                new Vector3f(.65F, 1, 0), turn);

        // Keep the front palm clear of the ring's gold collar. Leave enough
        // wood for both hands on smaller configured models as well.
        float restGrip = StaffGripPose.restGrip(size, flight);
        float grip = Math.min(.27F, StaffGripPose.SHAFT_MAX - .06F - span / (16F * size));
        float along = restGrip + (grip - restGrip) * t;
        if (flight < 1 && height < 0) {
            float clearance = (1.49F - rear.palm().y) / (-height * size);
            float grounded = Math.min(along, StaffGripPose.SHAFT_MIN + clearance);
            along = grounded + (along - grounded) * flight;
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
