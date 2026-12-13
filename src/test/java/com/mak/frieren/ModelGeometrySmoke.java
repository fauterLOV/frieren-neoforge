package com.mak.frieren;

import com.mak.frieren.client.FrierenModel;
import com.mak.frieren.client.FrierenPoseMath;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Bakes the actual Minecraft model and inspects its real ModelPart transforms. */
public final class ModelGeometrySmoke {
    public static void main(String[] args) throws Exception {
        var personality = new com.mak.frieren.ai.Personality();
        personality.restoreTotals(400, 8, 15);
        check(personality.affinity() == 100 && personality.soulsGuided() == 8 && personality.daysTogether() == 15,
                "personality persistence bounds");
        personality.restoreTotals(-400, -5, -1);
        check(personality.affinity() == -100 && personality.soulsGuided() == 0 && personality.daysTogether() == 0,
                "negative persisted totals");
        var chain = new com.mak.frieren.ai.FrierenAi.Settings();
        chain.providers = null;
        check(chain.chain().size() == 1, "null AI provider list must fall back safely");
        for (boolean slim : new boolean[]{false, true}) {
            ModelPart root = FrierenModel.createBodyLayer(slim).bakeRoot();
            FrierenModel model = new FrierenModel(root, slim);
            check(model.rightArm.getInitialPose().x == -5, "right shoulder mirrored");
            check(model.leftArm.getInitialPose().x == 5, "left shoulder mirrored");
            check(model.rightArm.getChild("forearm") != null, "missing elbow");
            check(model.rightSleeve.getChild("forearm") != null, "missing sleeve elbow");
            check(model.rightLeg.getChild("lower_leg") != null, "missing knee");
            check(model.leftPants.getChild("lower_leg") != null, "missing pants knee");
            check(!model.rightArm.skipDraw && !model.rightArm.getChild("forearm").visible,
                    "new elbow geometry leaked into non-seated pose");
            var sitting = FrierenModel.class.getDeclaredMethod("holdSittingPose");
            sitting.setAccessible(true);
            sitting.invoke(model);
            for (boolean left : new boolean[]{false, true}) {
                ModelPart upper=left?model.leftArm:model.rightArm;
                PoseStack pose = new PoseStack();
                upper.translateAndRotate(pose);
                upper.getChild("forearm").translateAndRotate(pose);
                Vector3f palm=pose.last().pose().transformPosition(FrierenPoseMath.palmLocal(left,slim).div(16));
                check(palm.distance(FrierenPoseMath.arm(left,slim).palm())<1e-5,
                        "actual ModelPart hand misses reference knee");
                check(upper.yScale == 1, "stretched arm");
                ModelPart leg=left?model.leftLeg:model.rightLeg;
                pose=new PoseStack();
                leg.translateAndRotate(pose);
                leg.getChild("lower_leg").translateAndRotate(pose);
                Vector3f direction=pose.last().pose().transformDirection(new Vector3f(0,1,0));
                check(direction.distance(new Vector3f(0,1,0))<1e-5,"actual shin not vertical");
                check(leg.skipDraw && leg.getChild("lower_leg").visible,"original leg overlaps bent leg");
                check(leg.yScale==1,"stretched seated leg");
            }
            check(Math.abs(model.rightPants.y - FrierenPoseMath.HIP_Y) < 1e-5, "pants do not follow seated hip");
            check(Math.abs(model.hat.xRot - model.head.xRot) < 1e-5, "hair detached");
            check(model.rightArm.yScale == model.leftArm.yScale, "unequal arms");
            // Verify the exact Minecraft multiplication, not just JOML alone.
            PoseStack p = new PoseStack();
            model.leftArm.translateAndRotate(p);
            Matrix4f expected = new Matrix4f().translation(model.leftArm.x / 16, model.leftArm.y / 16, model.leftArm.z / 16)
                    .rotateZYX(model.leftArm.zRot, model.leftArm.yRot, model.leftArm.xRot);
            check(p.last().pose().equals(expected, 1e-5F), "ModelPart order differs from test math");
            var seated = FrierenModel.class.getDeclaredMethod("setSeatedArms", boolean.class);
            seated.setAccessible(true);
            seated.invoke(model, false);
            var seatedLegs=FrierenModel.class.getDeclaredMethod("setSeatedLegs",boolean.class);
            seatedLegs.setAccessible(true);
            seatedLegs.invoke(model,false);
            check(!model.rightArm.skipDraw && !model.leftArm.skipDraw, "original arms not restored");
            check(!model.rightArm.getChild("forearm").visible, "second forearm drawn in standing pose");
            check(!model.rightLeg.skipDraw && !model.leftLeg.skipDraw,"original legs not restored");
            check(!model.rightLeg.getChild("lower_leg").visible,"second shin drawn in standing pose");
            var reset=FrierenModel.class.getDeclaredMethod("resetSeatedGeometry");
            reset.setAccessible(true);
            for (String next : new String[]{"holdStandPose", "holdAirbornePose"}) {
                sitting.invoke(model);
                reset.invoke(model);
                var action=FrierenModel.class.getDeclaredMethod(next);
                action.setAccessible(true);
                action.invoke(model);
                check(model.body.y==0 && model.body.z==0,"seated torso offset leaked to "+next);
                check(model.head.y==0 && model.head.z==0,"seated head offset leaked to "+next);
                check(model.rightLeg.y==12 && model.leftLeg.y==12,"seated hips leaked to "+next);
                check(model.rightArm.x==-5 && model.leftArm.x==5,"seated shoulder offset leaked to "+next);
                check(!model.rightLeg.skipDraw && !model.rightArm.skipDraw,"seated segment flags leaked to "+next);
                check(!model.rightLeg.getChild("lower_leg").visible,"seated shin leaked to "+next);
            }
            System.out.println("MODEL PASS: " + (slim ? "Alex" : "Steve")
                    + " baked, elbows/knees/sleeves/hat/scales and sit-to-stand/fly reset verified");
        }
    }

    private static void check(boolean pass, String why) {
        if (!pass) throw new AssertionError(why);
    }
}
