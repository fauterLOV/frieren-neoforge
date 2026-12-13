package com.mak.frieren.client;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Render-independent staff geometry, also exercised by the headless pose tests. */
public final class StaffPoseMath {
    public record Placement(boolean legacy, float size, float restTilt, float castTilt,
                            float castSlide, float x, float y, float z) {}

    public record Contact(Vector3f point, float along, float clearance, boolean reachable) {}

    private StaffPoseMath() {}

    public static float ease(float phase) {
        float p = Math.clamp(phase, 0.0F, 1.0F);
        return p * p * (3.0F - 2.0F * p);
    }

    /** Inverse of ModelPart.rotationZYX, checked by reconstructing the matrix. */
    public static Vector3f eulerZYX(Quaternionf rotation) {
        // Turned shoulders pass through +/-90 degrees. asin in single precision
        // loses the remaining rotation there, visibly separating a wrist at scale.
        double x = rotation.x, y = rotation.y, z = rotation.z, w = rotation.w;
        double m00 = w*w + x*x - y*y - z*z, m10 = 2*(x*y + z*w);
        double cosY = Math.hypot(m00, m10);
        double pitch = Math.atan2(2*(w*y - z*x), cosY);
        if (cosY < 1e-7) return new Vector3f((float)(2 * Math.atan2(x, w)), (float)pitch, 0);
        return new Vector3f((float)Math.atan2(2*(w*x + y*z), w*w - x*x - y*y + z*z),
                (float)pitch, (float)Math.atan2(m10, m00));
    }

    /** BEWLR transform after ItemRenderer's -0.5 has been cancelled. */
    public static Matrix4f meshTransform(Placement p, float phase) {
        float e = ease(phase);
        Matrix4f result = new Matrix4f();
        if (p.legacy()) {
            return result.translate(0.0F, 0.25F, 0.03125F)
                    .rotateZ((float) Math.toRadians(55.0))
                    .rotateY((float) Math.toRadians(-90.0)).scale(p.size())
                    .rotateZ((float) Math.toRadians(-38.0F * e))
                    .rotateX((float) Math.toRadians(-10.0F * e));
        }
        return result.translate(p.x(), p.y(), p.z())
                .rotateX((float) Math.toRadians(p.restTilt())).scale(p.size())
                .rotateX((float) Math.toRadians((p.castTilt() - p.restTilt()) * e))
                .translate(0.0F, -p.castSlide() * e, 0.0F);
    }

    /** ItemInHandLayer -> ItemRenderer -> BEWLR, in model space. */
    public static Matrix4f shaftMatrix(Matrix4f hand, Placement p, float phase) {
        return new Matrix4f(hand).rotateX((float) (-Math.PI / 2.0))
                .rotateY((float) Math.PI).translate(1.0F / 16.0F, 0.125F, -0.625F)
                .mul(meshTransform(p, phase));
    }

    public static Vector3f axis(Matrix4f shaft) {
        return shaft.transformDirection(new Vector3f(0.0F, 1.0F, 0.0F)).normalize();
    }

    /** Pre-multiply in view space while keeping the visible palm welded in place. */
    public static Matrix4f aimAtView(Matrix4f held, Vector3f grip, float weight) {
        Quaternionf rotation = new Quaternionf().setFromUnnormalized(held).normalize();
        Quaternionf align = new Quaternionf().rotateTo(axis(held), new Vector3f(0,0,-1));
        Quaternionf blend = new Quaternionf().slerp(align, Math.clamp(weight,0F,1F));
        return new Matrix4f().translation(grip).rotate(blend.mul(rotation));
    }

    /** Intersect the real finite shaft with the sphere of an UNSTRETCHED arm. */
    public static Contact contact(Matrix4f shaft, Vector3f shoulder, float reach,
                                  float wanted, float minAlong, float maxAlong) {
        Vector3f grip = shaft.getTranslation(new Vector3f());
        Vector3f axis = axis(shaft);
        Vector3f delta = new Vector3f(shoulder).sub(grip);
        float centre = axis.dot(delta);
        float perpendicular2 = Math.max(0.0F, delta.lengthSquared() - centre * centre);
        float clearance = (float) Math.sqrt(perpendicular2);
        float discriminant = reach * reach - perpendicular2;
        float chosen = Math.clamp(centre, minAlong, maxAlong);
        boolean reachable = false;
        if (Float.isFinite(discriminant) && discriminant >= -1.0E-6F) {
            float root = (float) Math.sqrt(Math.max(0.0F, discriminant));
            float a = centre - root;
            float b = centre + root;
            boolean validA = a >= minAlong && a <= maxAlong;
            boolean validB = b >= minAlong && b <= maxAlong;
            if (validA || validB) {
                chosen = validA && (!validB || Math.abs(a - wanted) < Math.abs(b - wanted)) ? a : b;
                reachable = true;
            }
        }
        return new Contact(new Vector3f(grip).fma(chosen, axis), chosen, clearance, reachable);
    }

    /**
     * Bring the held shaft inward by rotating the RIGHT arm, not by extending
     * the left one. The smallest roll with a little reach margin wins. The
     * shoulder pivots, item size and both arm scales stay unchanged.
     */
    public static float supportingRoll(Vector3f pivot, float handOffset, float xRot,
                                       float yRot, float baseRoll, Vector3f leftShoulder,
                                       float reach, Placement p, float phase,
                                       float minAlong, float maxAlong, float wanted) {
        float best = baseRoll;
        float bestClearance = Float.POSITIVE_INFINITY;
        for (int step = 0; step <= 75; step++) {
            float roll = baseRoll - step * 0.02F;
            Matrix4f hand = new Matrix4f().translation(pivot.x + handOffset, pivot.y, pivot.z)
                    .rotateZYX(roll, yRot, xRot);
            Contact c = contact(shaftMatrix(hand, p, phase), leftShoulder, reach,
                    wanted, minAlong, maxAlong);
            if (c.clearance() < bestClearance) {
                bestClearance = c.clearance();
                best = roll;
            }
            if (c.reachable() && c.clearance() <= reach * 0.90F) {
                best = roll;
                break;
            }
        }
        float catchWeight = ease(Math.min(1.0F, Math.max(0.0F, phase) * 5.0F));
        return baseRoll + (best - baseRoll) * catchWeight;
    }
}
