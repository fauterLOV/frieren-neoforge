package com.mak.frieren.client;

import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Two-handed third-person contact, with fixed shoulders and normal arm lengths. */
public final class StaffHandFit {
    /** Centre of the visible hand (cube ends at +10, hand occupies its last pixels). */
    public static final float FIST_ALONG_ARM = 9.0F / 16.0F;
    public static final float RIGHT_X = -5.0F;
    public static final float LEFT_X = 5.0F;
    public static final float ARM_Y = 2.0F;
    public static final float ARM_Z = 0.0F;
    public static final float FP_RIGHT_X = 5.0F;
    public static final float FP_LEFT_X = -5.0F;

    public record Fit(Vector3f grip, Vector3f axis, Vector3f target,
                      Vector3f fist, float error, boolean fallback) {}

    private static final float MAX_REACH = 1.10F;
    private static int fallbacks;
    private static int lastFallbackTick = -1;

    private StaffHandFit() {}

    public static String diagnostics() {
        return "Решатель кисти: откатов=" + fallbacks + " | длина рук=1.0"
                + " | пивоты R=" + RIGHT_X + " L=" + LEFT_X + " | защита включена";
    }

    public static float torsoYaw(float phase) {
        return (float) Math.toRadians(StaffRenderConfig.tpTorsoYaw) * StaffPoseMath.ease(phase);
    }

    public static void resetPivot(ModelPart part, boolean left) {
        resetPivot(part, left, false);
    }

    public static void resetPivot(ModelPart part, boolean left, boolean frieren) {
        // Alex's shoulders are at y=2.5, Steve's at y=2. Do not flatten both
        // skeletons to the same pivot; translateToHand also knows about Alex.
        part.setPos(left ? LEFT_X : RIGHT_X, part.getInitialPose().y, ARM_Z);
        part.xScale = 1.0F;
        part.yScale = 1.0F;
        part.zScale = 1.0F;
    }

    /** Keep the already-tuned first-person rig separate from third-person pivots. */
    public static void resetPivotFirstPerson(ModelPart part, boolean left) {
        part.setPos(left ? FP_LEFT_X : FP_RIGHT_X, ARM_Y, ARM_Z);
        part.xScale = 1.0F;
        part.yScale = 1.0F;
        part.zScale = 1.0F;
    }

    public static Fit fit(ModelPart leftArm, ModelPart rightArm,
                          StaffRenderConfig.Pose shape, boolean frieren, float phase) {
        StaffRenderConfig.ensureLoaded();
        if (!shape.leftHand || phase <= 0.0F) return null;

        // No length compensation on either arm. Only the STAFF compensates for
        // Frieren's 0.78 body scale; both hands must reach through actual posing.
        leftArm.xScale = leftArm.yScale = leftArm.zScale = 1.0F;
        boolean slim = rightArm.getInitialPose().y > 2.25F;
        Vector3f palm = new Vector3f((slim ? 0.5F : 1.0F) / 16.0F, FIST_ALONG_ARM, 0.0F);
        float reach = palm.length();
        Vector3f shoulder = new Vector3f(leftArm.x / 16.0F, leftArm.y / 16.0F, leftArm.z / 16.0F);
        Vector3f rightPivot = new Vector3f(rightArm.x / 16.0F, rightArm.y / 16.0F, rightArm.z / 16.0F);
        float handOffset = slim ? 0.5F / 16.0F : 0.0F;
        StaffPoseMath.Placement placement = StaffItemRenderer.placement(shape, frieren);
        StaffModel mesh = StaffModel.get();
        float minimum = mesh.shaftBottom() * placement.size() + 0.04F;
        float maximum = mesh.shaftTop() * placement.size() - 0.04F;
        float wanted = StaffRenderConfig.tpLeftShaft * placement.size();

        rightArm.zRot = StaffPoseMath.supportingRoll(rightPivot, handOffset,
                rightArm.xRot, rightArm.yRot, rightArm.zRot, shoulder, reach,
                placement, phase, minimum, maximum, wanted);
        Matrix4f hand = new Matrix4f().translation(rightPivot.x + handOffset, rightPivot.y, rightPivot.z)
                .rotateZYX(rightArm.zRot, rightArm.yRot, rightArm.xRot);
        Matrix4f staff = StaffPoseMath.shaftMatrix(hand, placement, phase);
        StaffPoseMath.Contact contact = StaffPoseMath.contact(staff, shoulder, reach,
                wanted, minimum, maximum);
        Vector3f toFist = new Vector3f(contact.point()).sub(shoulder);
        float distance = toFist.length();
        boolean fallback = !contact.reachable() || !Float.isFinite(distance)
                || distance < 1.0E-4F || distance > MAX_REACH;
        Quaternionf original = new Quaternionf().rotationZYX(leftArm.zRot, leftArm.yRot, leftArm.xRot);
        Quaternionf chosen = original;
        if (!fallback) {
            Quaternionf aim = new Quaternionf().rotationTo(new Vector3f(palm).normalize(), toFist.normalize());
            chosen = new Quaternionf(original).slerp(aim, StaffPoseMath.ease(Math.min(1.0F, phase * 5.0F)));
            Vector3f euler = StaffPoseMath.eulerZYX(chosen);
            leftArm.setRotation(euler.x, euler.y, euler.z);
        } else if (phase >= 0.2F) {
            reportFallback(distance);
        }
        Vector3f fist = new Vector3f(palm).rotate(chosen).add(shoulder);
        return new Fit(staff.getTranslation(new Vector3f()), StaffPoseMath.axis(staff),
                contact.point(), fist, fist.distance(contact.point()), fallback);
    }

    private static void reportFallback(float distance) {
        fallbacks++;
        var player = net.minecraft.client.Minecraft.getInstance().player;
        int tick = player == null ? 0 : player.tickCount;
        if (lastFallbackTick < 0 || tick - lastFallbackTick > 200) {
            lastFallbackTick = tick;
            com.mak.frieren.FrierenMod.LOG.warn(
                    "Staff contact unreachable ({} blocks): keeping normal arm length", distance);
        }
    }
}
