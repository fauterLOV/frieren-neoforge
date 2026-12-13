package com.mak.frieren;

import com.mak.frieren.client.StaffGripPose;
import com.mak.frieren.client.StaffPoseMath;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Includes pitched/sideways aiming, not just the straight-ahead mock pose. */
public final class StaffGripGeometrySmoke {
    private static int checks;

    public static void main(String[] args) {
        float maxGap = 0;
        for (boolean slim : new boolean[]{false, true}) {
            for (float size : new float[]{.85F, .85F / .78F}) {
                for (int pitch : new int[]{-89, -70, -35, 0, 35, 70, 89}) {
                    for (int yaw : new int[]{-85, -45, 0, 45, 85}) {
                        for (int frame = 0; frame <= 20; frame++) {
                            float phase = frame / 20F;
                            var hover = StaffGripPose.thirdPerson(slim, phase,
                                    (float) Math.toRadians(pitch), (float) Math.toRadians(yaw), size, true);
                            check(hover.supportGap() < 1e-5F && hover.leftPalm().distance(hover.rightPalm()) > .28F,
                                    "hovering must maintain two spaced contacts throughout the cast");
                            if (frame == 0) check(StaffPoseMath.axis(hover.staff()).x > .85F,
                                    "hovering staff must rest across the body");
                            var pose = StaffGripPose.thirdPerson(slim, phase,
                                    (float) Math.toRadians(pitch), (float) Math.toRadians(yaw), size);
                            String key = "slim=" + slim + " pitch=" + pitch + " yaw=" + yaw + " phase=" + phase;
                            check(pose.staff().isFinite() && pose.right().isFinite() && pose.left().isFinite(), key + " nonfinite");
                            Matrix4f right = renderedArm(false, slim, pose.right());
                            Matrix4f left = renderedArm(true, slim, pose.left());
                            Vector3f rp = right.transformPosition(StaffGripPose.palm(false, slim));
                            Vector3f lp = left.transformPosition(StaffGripPose.palm(true, slim));
                            check(rp.distance(pose.rightPalm()) < 1e-5F, key + " right Euler roundtrip");
                            check(lp.distance(pose.leftPalm()) < 1e-5F, key + " left Euler roundtrip");
                            Vector3f mainLocal = new Matrix4f(pose.staff()).invert().transformPosition(rp);
                            check(Math.abs(mainLocal.x)<1e-5F && Math.abs(mainLocal.z)<1e-5F
                                    && mainLocal.y>=StaffGripPose.SHAFT_MIN && mainLocal.y<=StaffGripPose.SHAFT_MAX,
                                    key + " right grip detached: " + mainLocal);
                            check(Math.abs(right.getScale(new Vector3f()).y - 1) < 1e-5F, key + " arm scaled");
                            if (frame == 0) {
                                Vector3f butt = pose.staff().transformPosition(new Vector3f(0,StaffGripPose.SHAFT_MIN,0));
                                check(butt.y <= 1.501F, key + " resting staff sinks through ground");
                            }
                            if (frame == 20) {
                                Vector3f expected = new Vector3f(0, 0, -1)
                                        .rotateX((float) Math.toRadians(pitch)).rotateY((float) Math.toRadians(yaw));
                                check(expected.distance(StaffPoseMath.axis(pose.staff())) < 1e-5F, key + " wrong aim direction");
                                for (int bodyYaw : new int[]{0,90,180,270}) {
                                    Matrix4f world = new Matrix4f().rotateY((float)Math.toRadians(180-bodyYaw)).scale(-1,-1,1);
                                    Vector3f actualWorld = world.transformDirection(StaffPoseMath.axis(pose.staff()));
                                    double worldYaw = Math.toRadians(bodyYaw+yaw), worldPitch = Math.toRadians(pitch);
                                    Vector3f vanillaLook = new Vector3f((float)(-Math.sin(worldYaw)*Math.cos(worldPitch)),
                                            (float)-Math.sin(worldPitch),(float)(Math.cos(worldYaw)*Math.cos(worldPitch)));
                                    check(actualWorld.distance(vanillaLook)<1e-5F,key + " renderer mirror points away from target");
                                }
                                check(pose.supportGap() < .001F, key + " supporting hand gap=" + pose.supportGap());
                                Vector3f local = new Matrix4f(pose.staff()).invert().transformPosition(lp);
                                check((local.y-mainLocal.y)*size >= .28F && local.y <= StaffGripPose.SHAFT_MAX,
                                        key + " hand outside wooden shaft: " + local.y);
                                if (yaw == 0 && pitch == 0) {
                                    Vector3f butt = pose.staff().transformPosition(new Vector3f(0, StaffGripPose.SHAFT_MIN, 0));
                                    check(butt.z < -.16F, key + " staff butt intersects torso: " + butt);
                                }
                                maxGap = Math.max(maxGap, pose.supportGap());
                            }
                            if (frame > 0) {
                                var before = StaffGripPose.thirdPerson(slim, phase - .001F,
                                        (float) Math.toRadians(pitch), (float) Math.toRadians(yaw), size);
                                check(before.leftPalm().distance(pose.leftPalm()) < .025F, key + " support hand jumps during lift");
                            }
                        }
                    }
                }
            }
        }
        for (int x : new int[]{-150,-60,0,60,150}) for (int y : new int[]{-120,0,120}) {
            Matrix4f held = new Matrix4f().translation(.31F,-.42F,-.7F)
                    .rotateZYX(.6F,(float)Math.toRadians(y),(float)Math.toRadians(x));
            Vector3f grip = held.getTranslation(new Vector3f());
            for (float phase : new float[]{0,.25F,.5F,.75F,1}) {
                Matrix4f aimed = StaffPoseMath.aimAtView(held,grip,phase);
                check(aimed.isFinite(), "first-person finite");
                check(aimed.getTranslation(new Vector3f()).distance(grip)<1e-6F, "view aim moves main palm");
                if (phase==1) check(StaffPoseMath.axis(aimed).distance(new Vector3f(0,0,-1))<1e-5F,
                        "first-person rotation composed in wrong coordinate frame");
            }
        }
        System.out.println("GRIP PASS: " + checks + " checks; pitched/yawed Alex/Steve player/Frieren, max support gap=" + maxGap);
    }

    private static Matrix4f renderedArm(boolean left, boolean slim, Quaternionf q) {
        Vector3f euler = StaffPoseMath.eulerZYX(q);
        return new Matrix4f().translation((left ? 5 : -5) / 16F, (slim ? 2.5F : 2F) / 16F, 0)
                .rotateZYX(euler.z, euler.y, euler.x);
    }

    private static void check(boolean pass, String why) {
        checks++;
        if (!pass) throw new AssertionError(why);
    }
}
