package com.mak.frieren;

import com.mak.frieren.client.FrierenModel;
import com.mak.frieren.client.FrierenPoseMath;
import com.mak.frieren.client.StaffGripPose;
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
            check(model.hasElfFeatures(), "missing pointed ears or original-style twin hair locks");
            ModelPart bridge = model.head.getChild("frieren_headwear_bridge");
            ModelPart leftLocks = bridge.getChild("hair").getChild("left_long_hair_locks");
            ModelPart rightLocks = bridge.getChild("hair").getChild("right_long_hair_locks");
            for (String bone : new String[]{"lock_0", "lock_1", "lock_2", "lock_3", "lock_4"}) {
                check(!leftLocks.getChild(bone).isEmpty(), "left Blockbench lock missing: " + bone);
                check(!rightLocks.getChild(bone).isEmpty(), "right Blockbench lock missing: " + bone);
            }
            check(leftLocks.getInitialPose().x == -rightLocks.getInitialPose().x,
                    "twin lock pivots are not mirrored");
            for (String name : new String[]{"left_ear", "right_ear"}) {
                var sheets = new java.util.ArrayList<ModelPart.Cube>();
                model.head.getChild(name).visit(new PoseStack(), (pose, path, i, cube) -> sheets.add(cube));
                check(sheets.size() == 1 && sheets.getFirst().minZ == sheets.getFirst().maxZ,
                        "flat skin-UV ears must each remain a single sheet");
                var polygons = ModelPart.Cube.class.getDeclaredField("polygons");
                polygons.setAccessible(true);
                check(((Object[]) polygons.get(sheets.getFirst())).length == 1,
                        "ear must have exactly one double-sided face; overlapping faces flicker");
            }

            var bridgeMethod = FrierenModel.class.getDeclaredMethod("copyHeadwearBridge", ModelPart.class, ModelPart.class);
            bridgeMethod.setAccessible(true);
            var bridgeInitial = bridge.getInitialPose();
            var source = new FrierenModel(FrierenModel.createBodyLayer(slim).bakeRoot(), slim);
            source.head.setPos(1.25F, -2.75F, .5F);
            source.head.setRotation(.13F, -.42F, .08F);
            source.hat.setPos(-3.0F, 4.0F, 1.5F);
            source.hat.setRotation(-.2F, .11F, -.31F);
            source.hat.xScale = 1.03F;
            model.head.copyFrom(source.head);
            bridgeMethod.invoke(model, source.head, source.hat);
            PoseStack bridged = new PoseStack();
            model.head.translateAndRotate(bridged);
            bridge.translateAndRotate(bridged);
            PoseStack reference = new PoseStack();
            source.hat.translateAndRotate(reference);
            if (!bridged.last().pose().equals(reference.last().pose(), 1e-5F)) {
                System.err.println("BRIDGE actual=" + bridged.last().pose() + " expected=" + reference.last().pose());
                throw new AssertionError("headwear-to-lock bridge must preserve the FA animated headwear transform");
            }
            source.hat.copyFrom(source.head);
            bridgeMethod.invoke(model, source.head, source.hat);
            PoseStack identity = new PoseStack();
            bridge.translateAndRotate(identity);
            check(identity.last().pose().equals(new Matrix4f(), 1e-5F), "duplicate FA head rotation");
            model.head.resetPose();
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
            var seated = FrierenModel.class.getDeclaredMethod("setBentArms", boolean.class);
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
            bridge.xScale = 1.03F;
            bridge.setRotation(.2F, -.1F, .3F);
            bridge.setPos(.5F, 1, 2);
            reset.invoke(model);
            check(bridgeInitial.x == bridge.x && bridgeInitial.y == bridge.y && bridgeInitial.z == bridge.z
                            && bridgeInitial.xRot == bridge.xRot && bridgeInitial.yRot == bridge.yRot
                            && bridgeInitial.zRot == bridge.zRot && bridge.xScale == 1 && bridge.yScale == 1 && bridge.zScale == 1,
                    "FA headwear bridge transform leaked into vanilla pose");
            for (String next : new String[]{"holdStandPose", "holdAirbornePose", "holdCastPose", "holdWalkPose"}) {
                sitting.invoke(model);
                reset.invoke(model);
                var action = next.equals("holdCastPose")
                        ? FrierenModel.class.getDeclaredMethod(next, float.class)
                        : next.equals("holdWalkPose")
                        ? FrierenModel.class.getDeclaredMethod(next, float.class, float.class)
                        : FrierenModel.class.getDeclaredMethod(next);
                action.setAccessible(true);
                if (next.equals("holdCastPose")) action.invoke(model, 1F);
                else if (next.equals("holdWalkPose")) action.invoke(model, 5F, .65F);
                else action.invoke(model);
                check(model.body.y==0 && model.body.z==0,"seated torso offset leaked to "+next);
                check(model.head.y==0 && model.head.z==0,"seated head offset leaked to "+next);
                check(model.rightLeg.y==12 && model.leftLeg.y==12,"seated hips leaked to "+next);
                if (!next.equals("holdCastPose")) {
                    check(model.rightArm.x==-5 && model.leftArm.x==5,"seated shoulder offset leaked to "+next);
                    check(!model.rightArm.skipDraw && !model.rightArm.getChild("forearm").visible,"arm segments leaked to "+next);
                }
                check(!model.rightLeg.skipDraw,"seated leg flags leaked to "+next);
                check(!model.rightLeg.getChild("lower_leg").visible,"seated shin leaked to "+next);
                check(samePose(model.hat, model.head), "hair pose leaked to " + next);
                check(samePose(model.rightSleeve, model.rightArm), "right sleeve detached in " + next);
                check(samePose(model.leftSleeve, model.leftArm), "left sleeve detached in " + next);
            }
            // Actual vanilla translateToHand -> ItemInHandLayer -> ItemRenderer
            // chain, not a separately authored 2D simulation.
            var cast = FrierenModel.class.getDeclaredMethod("holdCastPose", float.class, float.class, float.class);
            cast.setAccessible(true);
            for (float pitch : new float[]{-70, -31, 0, 31, 70}) for (float yaw : new float[]{-60, 0, 60}) {
                reset.invoke(model);
                cast.invoke(model, 1F, pitch, yaw);
                PoseStack item = new PoseStack();
                model.translateToHand(net.minecraft.world.entity.HumanoidArm.RIGHT, item);
                item.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-90));
                item.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180));
                item.translate(1F/16, .125F, -.625F);
                item.translate(-.5F,-.5F,-.5F); // ItemRenderer
                item.translate(.5F,.5F,.5F);    // BEWLR cancellation
                item.mulPose(model.heldStaffTransform());
                Vector3f rp = hand(model.rightArm, model.rightSleeve, false, slim);
                Vector3f main = new Matrix4f(item.last().pose()).invert().transformPosition(new Vector3f(rp));
                check(Math.abs(main.x)<1e-5 && Math.abs(main.z)<1e-5
                                && main.y>=StaffGripPose.SHAFT_MIN && main.y<=StaffGripPose.SHAFT_MAX,
                        "actual right hand/item chain detached");
                Vector3f lp = hand(model.leftArm, model.leftSleeve, true, slim);
                Vector3f local = new Matrix4f(item.last().pose()).invert().transformPosition(new Vector3f(lp));
                check(Math.abs(local.x)<1e-5 && Math.abs(local.z)<1e-5
                        && local.y > main.y && local.y <= StaffGripPose.SHAFT_MAX,
                        "support hand must touch the forward section of the staff");
                check(lp.distance(rp) > .6F, "fists too close in final pose");
                Vector3f aim = new Vector3f(0,0,-1).rotateX((float)Math.toRadians(pitch))
                        .rotateY((float)Math.toRadians(yaw));
                check(item.last().pose().transformDirection(new Vector3f(0,1,0)).normalize().distance(aim) < 1e-5,
                        "rendered shaft does not follow pitch=" + pitch + " yaw=" + yaw);
                if (pitch == 0 && yaw == 0) {
                    Vector3f tail = item.last().pose().transformPosition(new Vector3f(0,StaffGripPose.SHAFT_MIN,0));
                    check(tail.z > .55F && Math.abs(tail.y - rp.y) < 1e-5, "shaft must extend straight behind her back");
                    check(rp.y > .39F && rp.y < .55F && Math.abs(lp.y - rp.y) < 1e-5, "level waist-high grip");
                }
                check(Math.abs(Math.hypot(model.leftArm.x,model.leftArm.z)-5)<1e-5
                        && model.leftArm.x == -model.rightArm.x && model.leftArm.z == -model.rightArm.z,
                        "shoulders must turn with the torso without changing width");
            }
            System.out.println("MODEL PASS: " + (slim ? "Alex" : "Steve")
                    + " baked; all seated exits, cloth/hair, actual item chain and angled two-hand grip verified");
        }
    }

    private static Vector3f hand(ModelPart upper, ModelPart sleeve, boolean left, boolean slim) {
        var forearm = upper.getChild("forearm");
        var cuff = sleeve.getChild("forearm");
        check(upper.skipDraw && sleeve.skipDraw && forearm.visible && cuff.visible, "duplicate or missing arm");
        check(samePose(upper, sleeve) && samePose(forearm, cuff), "sleeve detached during cast");
        check(upper.yScale == 1 && forearm.yScale == 1, "casting arm stretched");
        PoseStack pose = new PoseStack();
        upper.translateAndRotate(pose);
        forearm.translateAndRotate(pose);
        return pose.last().pose().transformPosition(FrierenPoseMath.palmLocal(left, slim).div(16));
    }

    private static void check(boolean pass, String why) {
        if (!pass) throw new AssertionError(why);
    }

    private static boolean samePose(ModelPart a, ModelPart b) {
        return a.x==b.x && a.y==b.y && a.z==b.z
                && a.xRot==b.xRot && a.yRot==b.yRot && a.zRot==b.zRot;
    }
}
