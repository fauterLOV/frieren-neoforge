package com.mak.frieren;

import com.mak.frieren.client.StaffGripPose;
import com.mak.frieren.client.FrierenCastPose;
import com.mak.frieren.client.FrierenPoseMath;
import com.mak.frieren.client.StaffPoseMath;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Includes pitched/sideways aiming, not just the straight-ahead mock pose. */
public final class StaffGripGeometrySmoke {
    private static int checks;

    public static void main(String[] args) {
        com.mak.frieren.client.StaffMeshSmoke.verify();
        float maxGap = 0;
        for (boolean slim : new boolean[]{false, true}) {
            verifyTransition(slim);
            verifyMovingChest(slim);
            verifyPlayerDirections(slim);
            for (boolean air : new boolean[]{false,true}) verifyCompanion(slim, air);
            for (float size : new float[]{.85F, 1.0F}) {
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
                var rendered = StaffGripPose.firstPerson(aimed, false, phase, 0, .85F, 1F, .35F).staff();
                check(StaffPoseMath.axis(rendered).distance(StaffPoseMath.axis(aimed))<1e-5F,
                        "opening correction changed aim");
                if (phase==1) check(rendered.equals(aimed,1e-5F), "full aim must preserve the wrist roll");
                check(aimed.getTranslation(new Vector3f()).distance(grip)<1e-6F, "view aim moves main palm");
                if (phase==1) check(StaffPoseMath.axis(aimed).distance(new Vector3f(0,0,-1))<1e-5F,
                        "first-person rotation composed in wrong coordinate frame");
            }
        }
        System.out.println("GRIP PASS: " + checks + " checks; pitched/yawed Alex/Steve player/Frieren, max support gap=" + maxGap);
    }

    private static void verifyPlayerDirections(boolean slim) {
        for (boolean luggage : new boolean[]{true,false}) for (float flight : new float[]{0,.5F,1})
            for (int y : new int[]{-85,-45,0,45,85}) for (int p : new int[]{-90,-45,0,45,90}) {
                float yaw = (float)Math.toRadians(y), pitch = (float)Math.toRadians(p);
                Vector3f last = null;
                for (int i=0;i<=80;i++) {
                    float phase = i/80F, t = StaffPoseMath.ease(phase);
                    float turn = FrierenCastPose.turn(yaw,.21F,luggage)*t;
                    var chest = new Matrix4f().rotateZYX(-.04F*t,turn,.05F*t);
                    var main = chest.transformPosition(new Vector3f(-5,slim?2.5F:2F,0)).div(16);
                    var off = chest.transformPosition(new Vector3f(5,slim?2.5F:2F,0)).div(16);
                    var pose = StaffGripPose.thirdPerson(slim,phase,pitch,yaw,.85F,flight,1,main,off,luggage,turn);
                    String key = " luggage="+luggage+" yaw="+y+" pitch="+p+" phase="+phase+" flight="+flight;
                    check(pose.staff().isFinite() && onWood(new Matrix4f(pose.staff()).invert().transformPosition(new Vector3f(pose.rightPalm())),.85F),"palm detached"+key);
                    check(last == null || last.distance(pose.rightPalm())<.10F,"wrist jumped"+key);
                    last = pose.rightPalm();
                    if (i==80) {
                        var gaze = new Vector3f(0,0,-1).rotateX(pitch).rotateY(yaw);
                        check(StaffPoseMath.axis(pose.staff()).distance(gaze)<.00001F,"incorrect heading"+key);
                        if (!luggage) check(pose.supportGap()<.00001F,"lost second hand"+key);
                    }
                }
            }
    }

    private static void verifyMovingChest(boolean slim) {
        for (int i = 0; i <= 20; i++) {
            float t = i / 20F;
            var chest = new Matrix4f().translation(0, 3.2F*t, 0).rotateZYX(.07F*t, -.15F*t, .5F*t);
            float y = slim ? 2.5F : 2F;
            var main = chest.transformPosition(new Vector3f(-5,y,0)).div(16);
            var off = chest.transformPosition(new Vector3f(5,y,0)).div(16);
            for (float phase : new float[]{0,.5F,1}) {
                var pose = StaffGripPose.thirdPerson(slim,phase,.2F,.4F,.85F,0,1,main,off);
                var item = new Matrix4f().translation(main).rotate(pose.right());
                if (slim) item.m30(item.m30()+.5F/16);
                item.rotateX(-(float)Math.PI/2).rotateY((float)Math.PI).translate(1/16F,.125F,-.625F)
                        .mul(StaffGripPose.itemTransform(pose,slim,main));
                check(item.equals(pose.staff(),1e-5F),"crouch applied twice to held item");
                if (phase == 0) check(item.transformPosition(new Vector3f(0,StaffGripPose.SHAFT_MIN,0)).y <= 1.501F,
                        "crouching plants staff below floor");
                if (phase == 1) {
                    var support = StaffGripPose.palm(true,slim).rotate(pose.left()).add(off);
                    var local = item.invert().transformPosition(support);
                    check(Math.hypot(local.x,local.z)<1e-5 && local.y>StaffGripPose.SHAFT_MIN && local.y<StaffGripPose.SHAFT_MAX,
                            "support hand left shaft during crouch");
                }
            }
        }
    }

    private static void verifyTransition(boolean slim) {
        for (float phase : new float[]{0, .2F, .5F, .8F, 1}) {
            Vector3f previous = null;
            Vector3f previousSupport = null;
            for (int i = 0; i <= 80; i++) {
                float flight = StaffPoseMath.ease(i / 80F);
                float draw = StaffPoseMath.ease(i / 50F);
                var grip = StaffGripPose.thirdPerson(slim, phase, .6F, -.5F, .85F, flight, draw);
                var inverse = new Matrix4f(grip.staff()).invert();
                var right = inverse.transformPosition(new Vector3f(grip.rightPalm()));
                check(onWood(right, .85F * .78F), "draw detaches staff from right palm");
                if (flight == 1 || phase >= .75F) check(grip.supportGap() < 1e-5F, "lost support during flight");
                var cast = FrierenCastPose.solve(slim, phase, .6F, -.5F, .85F / .78F, flight, draw, .21F);
                var rear = palm(cast.rear(), false, slim);
                var front = palm(cast.front(), true, slim);
                check(rear.distance(cast.rear().palm()) < .0005F && front.distance(cast.front().palm()) < .0005F,
                        "joint unreachable in transition " + phase + "/" + flight);
                check(previous == null || (rear.distance(previous) < .055F && front.distance(previousSupport) < .055F),
                        "wrist jump in transition " + phase + "/" + flight);
                previous = rear;
                previousSupport = front;
            }
        }
        // The palm-to-palm vector, orientation, gem and tail must all be the
        // same rigid pose from either camera, even in the middle of aiming.
        var hand = new Vector3f(.30F,-.57F,-1.09F);
        for (float size : new float[]{.75F, .85F, 1F}) for (int i=0; i<=32; ++i) {
            float phase = i / 32F;
            var third = StaffGripPose.thirdPerson(slim, phase, 0, 0, size, true);
            var first = StaffGripPose.firstPerson(new Matrix4f().translation(hand), slim, phase, 1, size, 1, .35F);
            var basis = new Matrix4f().translation(hand).scale(-1,-1,1).translate(new Vector3f(third.rightPalm()).negate());
            check(first.staff().equals(new Matrix4f(basis).mul(third.staff()), 1e-5F), "camera changes staff or grip point");
            check(basis.transformPosition(third.leftPalm()).distance(first.support()) < 1e-5F, "camera changes support hand");
        }
    }

    private static void verifyCompanion(boolean slim, boolean airborne) {
        for (float scale : new float[]{.2F, .85F, 2.5F}) {
            for (int pitch = -90; pitch <= 90; pitch += 10) for (int yaw : new int[]{-80,0,80}) {
                Vector3f last = null;
                for (int frame = 0; frame <= 40; frame++) {
                    float phase = frame / 40F;
                    var cast = FrierenCastPose.solve(slim, phase, (float)Math.toRadians(pitch),
                            (float)Math.toRadians(yaw), scale / .78F, airborne, (float)Math.toRadians(12));
                    String id = "companion slim="+slim+" air="+airborne+" scale="+scale+" pitch="+pitch+" yaw="+yaw+" phase="+phase;
                    var rear = palm(cast.rear(), false, slim);
                    var front = palm(cast.front(), true, slim);
                    // Quaternionf.rotationZYX reconstructs cos from sin near pi.
                    // Measure the error in model space, including for tiny staffs.
                    check(rear.distance(cast.rear().palm()) < .0005F && front.distance(cast.front().palm()) < .0005F,
                            id + " hand unreachable: " + rear.distance(cast.rear().palm()) + "/" + front.distance(cast.front().palm()));
                    check(last == null || rear.distance(last) < .14F, id + " wrist jumps");
                    last = rear;
                    Matrix4f inv = new Matrix4f(cast.staff()).invert();
                    var a = inv.transformPosition(new Vector3f(rear));
                    check(onWood(a, scale), id + " rear hand off shaft: " + a);
                    if (airborne || phase >= .75F) {
                        var b = inv.transformPosition(front);
                        check(onWood(b, scale) && b.y > a.y, id + " support hand off shaft: " + b);
                    }
                    if (!airborne) {
                        var tail = cast.staff().transformPosition(new Vector3f(0, StaffGripPose.SHAFT_MIN, 0));
                        check(tail.y <= 1.501F, id + " tail below floor");
                    }
                    if (frame == 40) {
                        var axis = StaffPoseMath.axis(cast.staff()).rotateY(-(float) Math.toRadians(yaw));
                        var aim = new Vector3f(0,0,-1).rotateX((float)Math.toRadians(pitch));
                        check(axis.distance(aim) < 1e-5, id + " shaft diverges from the target");
                    }
                    if (frame == 40 && pitch == 0 && scale == .85F) {
                        check(a.y > .25F && a.y < .5F, id + " main hand must be near the middle of the staff");
                        for (int i = 0; i <= 30; i++) {
                            var p = cast.staff().transformPosition(new Vector3f(0, -.55F + i*.055F, 0)).rotateY(-cast.torsoYaw());
                            check(Math.abs(p.x) > .30F || Math.abs(p.z) > .19F, id + " shaft crosses torso");
                        }
                    }
                }
            }
        }
    }

    private static boolean onWood(Vector3f local, float scale) {
        return Math.hypot(local.x,local.z) * scale / .78F < .0005F
                && local.y >= StaffGripPose.SHAFT_MIN && local.y <= StaffGripPose.SHAFT_MAX;
    }

    private static Vector3f palm(FrierenPoseMath.ArmPose arm, boolean left, boolean slim) {
        var upper = arm.upperAngles();
        var lower = arm.elbowAngles();
        // ModelPart.translateAndRotate goes through Quaternionf, not Matrix4f.rotateZYX.
        return new Matrix4f().translation(arm.shoulder()).rotate(new Quaternionf().rotationZYX(upper.z, upper.y, upper.x))
                .translate(0,FrierenPoseMath.ELBOW_Y / 16,0).rotate(new Quaternionf().rotationZYX(lower.z, lower.y, lower.x))
                .transformPosition(FrierenPoseMath.palmLocal(left, slim).div(16));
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
