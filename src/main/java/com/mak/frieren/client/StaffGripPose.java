package com.mak.frieren.client;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Canonical grip in model/view coordinates. Neither arm is scaled or detached. */
public final class StaffGripPose {
    // Bundled mesh body bounds, in blocks before the holder's uniform scale.
    public static final float SHAFT_MIN = -0.55F;
    public static final float SHAFT_MAX = 1.085F;
    public record Pose(Quaternionf right, Quaternionf left, Matrix4f staff,
                       Vector3f rightPalm, Vector3f leftPalm, float supportGap) {}
    public record ViewPose(Matrix4f staff, Vector3f support) {}

    private StaffGripPose() {}

    public static Vector3f palm(boolean left, boolean slim) {
        return new Vector3f((left ? 1 : -1) * (slim ? 0.5F : 1.0F) / 16.0F, 9.0F / 16.0F, 0);
    }

    public static Matrix4f arm(boolean left, boolean slim, Quaternionf rotation) {
        return new Matrix4f().translation((left ? 5 : -5) / 16.0F,
                (slim ? 2.5F : 2.0F) / 16.0F, 0).rotate(rotation);
    }

    public static Pose thirdPerson(boolean slim, float phase, float pitch, float yaw, float size) {
        return thirdPerson(slim, phase, pitch, yaw, size, false);
    }

    public static Pose thirdPerson(boolean slim, float phase, float pitch, float yaw, float size, boolean airborne) {
        return thirdPerson(slim, phase, pitch, yaw, size, airborne ? 1 : 0, 1);
    }

    static float restPitch(float flight, float draw) {
        float ground = -(float)Math.PI / 2 + .50F + .18F * (1 - draw);
        return ground + (-.26F - ground) * flight;
    }

    static float restYaw(float flight) { return .57F - 1.83F * flight; }

    /** Mesh +X is the wrap, -X the open arc. At rest Rx(-PI) reverses Y and Z,
     * so cancel the carry heading before turning the wrap toward the holder. */
    static float ringRoll(float flight, float weight, float yaw) {
        // As the shaft levels, lower the wrap below the sight line. Keep the
        // rotation continuous even if the camera passes through straight ahead.
        float start = (float) (Math.PI / 2) + restYaw(flight) - yaw;
        return start + ((float) (Math.PI * 1.5) - start) * weight;
    }

    static float restGrip(float size, float flight) {
        float ground = Math.min(.15F, SHAFT_MIN + .77F / size);
        return ground + (-.22F - ground) * flight;
    }

    /** Interpolate grip inputs, then solve the arms. Blending finished item matrices
     *  would shorten the shaft and move it out of the palm during takeoff. */
    public static Pose thirdPerson(boolean slim, float phase, float pitch, float yaw, float size, float flight, float draw) {
        float armY = (slim ? 2.5F : 2.0F) / 16.0F;
        return thirdPerson(slim, phase, pitch, yaw, size, flight, draw,
                new Vector3f(-5 / 16.0F, armY, 0), new Vector3f(5 / 16.0F, armY, 0));
    }

    /** Shoulder centres are in model space, including the current crouch or jump. */
    public static Pose thirdPerson(boolean slim, float phase, float pitch, float yaw, float size, float flight, float draw,
                                   Vector3f rightShoulder, Vector3f leftShoulder) {
        return thirdPerson(slim, phase, pitch, yaw, size, flight, draw, rightShoulder, leftShoulder, false, 0);
    }

    /** Rigid player arms follow the same torso turn as the articulated companion.
     * Yaw is already relative to the feet, not the newly rotated chest. */
    public static Pose thirdPerson(boolean slim, float phase, float pitch, float yaw, float size, float flight, float draw,
                                   Vector3f rightShoulder, Vector3f leftShoulder, boolean luggage, float turn) {
        float weight = StaffPoseMath.ease(phase);
        float catchWeight = 1 - (1 - flight) * (1 - StaffPoseMath.ease(phase / .75F));
        Vector3f rp = palm(false, slim), lp = palm(true, slim);
        // Interpolate the actual direction, including at straight up/down, where
        // shortest-arc rotationTo(+Y, -Y) has no unique axis of rotation.
        float restPitch = restPitch(flight, draw);
        float restYaw = restYaw(flight);
        Quaternionf staffRotation = new Quaternionf().rotationY(restYaw + (yaw - restYaw) * weight)
                .rotateX(restPitch + (pitch - restPitch) * weight - (float) Math.PI / 2);
        Vector3f axis = new Vector3f(0, 1, 0).rotate(staffRotation).normalize();

        // Require L = R + spacing * axis. The right wrist must then be on BOTH
        // reach spheres (left shoulder shifted back by the spacing). The common
        // circle gives two real contacts with no root swap or overlapping fists.
        float carry = flight * (1 - weight);
        float spacing = Math.min(.31F + .23F * carry, 1.1F * size);
        Vector3f normal = new Vector3f(leftShoulder).sub(rightShoulder).fma(-spacing, axis);
        float radius = (float) Math.sqrt(rp.lengthSquared() - normal.lengthSquared() * .25F);
        Vector3f centre = new Vector3f(rightShoulder).fma(.5F, normal);
        normal.normalize();
        Vector3f forward = new Vector3f(0, .36F + .68F * carry, -1).rotateY(turn);
        forward.fma(-forward.dot(normal), normal).normalize();
        Vector3f rightTarget = centre.fma(radius, forward);
        Vector3f leftTarget = new Vector3f(rightTarget).fma(spacing, axis);
        float lift = 4 * draw * (1 - draw);
        Quaternionf restRight = new Quaternionf().rotationZYX(.11F + .12F * lift, -.18F * lift,
                -.74F * draw - .25F * lift);
        Quaternionf restLeft = new Quaternionf().rotationZYX(-0.06F, 0, -0.05F);
        Vector3f reach = rightTarget.sub(rightShoulder);
        if (luggage) {
            // Aim with the shoulder rather than solving a nonexistent second contact.
            // Keep a small bend below the line of sight, even for a steep cast.
            Vector3f single = new Vector3f(0, 0, -1).rotateX(Math.clamp(pitch * .78F + .22F, -1.35F, 1.40F))
                    .rotateY(yaw + .08F).mul(rp.length());
            reach.lerp(single, weight);
        }
        Quaternionf right = restRight.slerp(aim(rp, reach), catchWeight);
        Quaternionf left = restLeft.slerp(aim(lp, leftTarget.sub(leftShoulder)), catchWeight);
        Vector3f rightPalm = new Vector3f(rp).rotate(right).add(rightShoulder);
        Vector3f leftPalm = new Vector3f(lp).rotate(left).add(leftShoulder);
        float restGrip = restGrip(size, flight);
        // A lower hand slides down the shaft rather than pushing the tip into the floor.
        if (axis.y < -.01F) {
            float clearance = Math.max(.04F, 1.5F - rightPalm.y);
            restGrip += (1 - flight) * Math.min(0, SHAFT_MIN + clearance / (-axis.y * size) - restGrip);
        }
        float gripAlong = restGrip + ((luggage ? -.08F : SHAFT_MIN + .045F / size) - restGrip) * weight;
        staffRotation.rotateY(ringRoll(flight, weight, yaw));
        Matrix4f staff = new Matrix4f().translation(rightPalm).rotate(staffRotation)
                .scale(size).translate(0, -gripAlong, 0);
        Vector3f delta = new Vector3f(leftPalm).sub(rightPalm);
        float along = delta.dot(axis);
        float gap = new Vector3f(delta).fma(-along, axis).length();
        return new Pose(right, left, staff, rightPalm, leftPalm, gap);
    }

    private static Quaternionf aim(Vector3f palm, Vector3f direction) {
        return new Quaternionf().rotationTo(new Vector3f(palm).normalize(), direction.normalize());
    }

    /** The camera already carries the player's pitch/yaw. Map model right/down
     * to camera left/up and move the entire flight rig to the visible palm.
     * Interpolate the rotation and both contacts, never the scaled matrices. */
    public static ViewPose firstPerson(Matrix4f held, boolean slim, float phase, float flight,
                                       float scale, float viewScale, float groundSupport) {
        Vector3f grip = held.getTranslation(new Vector3f());
        // Carry the open arc forward at rest. Keep the wrist roll supplied by
        // aimAtView at full draw: it already points the shaft down the reticle,
        // and shows the crystal and wrap in profile rather than edge-on.
        Vector3f shaft = StaffPoseMath.axis(held);
        Quaternionf rotation = held.getUnnormalizedRotation(new Quaternionf());
        if (phase < 1 && flight < 1) {
            Vector3f back = new Vector3f(1, 0, 0).cross(shaft);
            if (back.lengthSquared() > 1e-6F) {
                back.normalize();
                Vector3f face = new Vector3f(back).cross(shaft);
                Quaternionf carry = new Quaternionf().setFromNormalized(new org.joml.Matrix3f(back, shaft, face));
                rotation = carry.slerp(rotation, StaffPoseMath.ease(phase));
            }
        }
        // Hold higher on the wood while idle. The gold cap stays in the frame
        // at normal FOV without shrinking the aimed staff or moving the hand.
        float gripLocal = Math.clamp(1.90F - 1.19F / viewScale, .08F, .94F)
                * (1 - StaffPoseMath.ease(phase)) * (1 - flight);
        float distance = groundSupport * viewScale;
        if (flight > 0) {
            Pose air = thirdPerson(slim, phase, 0, 0, scale, true);
            var view = new Matrix4f().scaling(-1, -1, 1).mul(air.staff());
            rotation.slerp(view.getUnnormalizedRotation(new Quaternionf()), flight);
            // The right palm is NOT at mesh zero in the third-person rig.
            gripLocal += new Matrix4f(air.staff()).invert().transformPosition(new Vector3f(air.rightPalm())).y * flight;
            distance += (air.rightPalm().distance(air.leftPalm()) - distance) * flight;
        }
        var staff = new Matrix4f().translation(grip).rotate(rotation).scale(viewScale + (scale - viewScale) * flight)
                .translate(0, -gripLocal, 0);
        return new ViewPose(staff, grip.fma(distance, StaffPoseMath.axis(staff)));
    }

    /** Relative to the exact vanilla item frame, including Alex's half-pixel shift. */
    public static Matrix4f itemTransform(Pose pose, boolean slim) {
        return itemTransform(pose, slim, new Vector3f(-5, slim ? 2.5F : 2F, 0).div(16));
    }

    public static Matrix4f itemTransform(Pose pose, boolean slim, Vector3f shoulder) {
        Matrix4f hand = new Matrix4f().translation(shoulder).rotate(pose.right());
        if (slim) hand.m30(hand.m30() + 0.5F / 16.0F);
        return itemTransform(hand, pose.staff());
    }

    /** The articulated model supplies its actual translateToHand frame, including torso turn. */
    public static Matrix4f itemTransform(Matrix4f hand, Matrix4f staff) {
        Matrix4f item = new Matrix4f(hand).rotateX((float) (-Math.PI / 2)).rotateY((float) Math.PI)
                .translate(1 / 16.0F, 0.125F, -0.625F);
        return item.invert().mul(staff);
    }
}
