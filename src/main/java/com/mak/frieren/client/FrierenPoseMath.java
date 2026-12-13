package com.mak.frieren.client;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Articulated poses. Joint lengths are in model pixels, returned positions in blocks. */
public final class FrierenPoseMath {
    public static final float LEG_PITCH = -2.45F;
    public static final float BODY_PITCH = 0.08F;
    public static final float HEAD_PITCH = 0.10F;
    public static final float LEG_X = 2.35F;
    public static final float KNEE_HINGE = 6.0F;
    public static final float ELBOW_Y = 4.0F;
    public static final float MODEL_ORIGIN_Y = 1.501F;
    public static final float HEM_BOTTOM = 12.25F;
    public static final float GROUND_CLEARANCE = 0.004F;

    // Solve hem and sole contact together, including the 0.25-pixel clothing
    // expansion and the torso's small forward lean around the seated pelvis.
    private static final float HIP_TO_SOLE = 6.25F + KNEE_HINGE * (float) Math.cos(LEG_PITCH);
    public static final float GROUND_Y = HEM_BOTTOM
            - HIP_TO_SOLE * (1.0F / (float) Math.cos(BODY_PITCH) - 1.0F)
            + 2.25F * (float) Math.tan(BODY_PITCH);
    public static final float KNEE_Y = GROUND_Y - 6.25F;
    public static final float HIP_Y = KNEE_Y - KNEE_HINGE * (float) Math.cos(LEG_PITCH);
    public static final float KNEE_Z = KNEE_HINGE * (float) Math.sin(LEG_PITCH);

    public record ArmPose(Vector3f shoulder, Vector3f upperAngles, Vector3f elbowAngles,
                          Vector3f palm) {}

    private FrierenPoseMath() {}

    public static float sittingDrop() {
        return MODEL_ORIGIN_Y - GROUND_Y / 16.0F - GROUND_CLEARANCE;
    }

    public static Matrix4f torso() {
        return new Matrix4f().translation(0.0F, HIP_Y / 16.0F, 0.0F)
                .rotateX(BODY_PITCH).translate(0.0F, -HIP_Y / 16.0F, 0.0F);
    }

    public static Vector3f palmLocal(boolean left, boolean slim) {
        return new Vector3f((left ? 1.0F : -1.0F) * (slim ? 0.5F : 1.0F), 5.0F, 0.0F);
    }

    /** Fixed-length two-bone solve: wrists rest on the raised knees, elbows relax outside. */
    public static ArmPose arm(boolean left, boolean slim) {
        float sign = left ? 1.0F : -1.0F;
        Vector3f shoulder = torso().transformPosition(new Vector3f(sign * 5.0F / 16.0F,
                (slim ? 2.5F : 2.0F) / 16.0F, 0.0F)).mul(16.0F);
        Vector3f target = new Vector3f(sign * LEG_X, KNEE_Y - 2.65F, KNEE_Z - 0.30F);
        // Elbows outside the knees, not below them.
        return reach(left, slim, shoulder, target, new Vector3f(sign, 0.15F, 0.0F), 0);
    }

    /** Two fixed-length segments, solved in torso space, then turned with the shoulders. */
    static ArmPose reach(boolean left, boolean slim, Vector3f shoulder, Vector3f target,
                         Vector3f pole, float turn) {
        Vector3f palm = palmLocal(left, slim);
        Vector3f direction = new Vector3f(target).sub(shoulder);
        float distance = direction.length();
        direction.div(distance);
        float along = (ELBOW_Y * ELBOW_Y - palm.lengthSquared() + distance * distance)
                / (2.0F * distance);
        float height = (float) Math.sqrt(Math.max(0.0F, ELBOW_Y * ELBOW_Y - along * along));
        pole.sub(new Vector3f(direction).mul(pole.dot(direction))).normalize();
        Vector3f elbow = new Vector3f(shoulder).fma(along, direction).fma(height, pole);
        Quaternionf upper = new Quaternionf().rotationTo(new Vector3f(0, 1, 0),
                new Vector3f(elbow).sub(shoulder).normalize());
        Quaternionf lower = new Quaternionf().rotationTo(new Vector3f(palm).normalize(),
                new Vector3f(target).sub(elbow).normalize());
        Quaternionf joint = new Quaternionf(upper).invert().mul(lower);
        return new ArmPose(shoulder.rotateY(turn).div(16.0F), StaffPoseMath.eulerZYX(upper.rotateLocalY(turn)),
                StaffPoseMath.eulerZYX(joint), target.rotateY(turn).div(16.0F));
    }
}
