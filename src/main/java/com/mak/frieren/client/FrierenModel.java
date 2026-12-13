package com.mak.frieren.client;

import com.mak.frieren.entity.FrierenEntity;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;

/**
 * Her model on the vanilla player skeleton.
 *
 * The staff is heavy for her, so whenever it is summoned both hands support it:
 * the right hand holds the grip and the left hand steadies the shaft. The sleeves
 * copy the arm rotations, otherwise the second layer looks torn off.
 */
public class FrierenModel extends PlayerModel<FrierenEntity> {

    public static final ModelLayerLocation CLASSIC_LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath("frieren", "player"), "classic");
    public static final ModelLayerLocation SLIM_LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath("frieren", "player"), "slim");
    private final ModelPart rightForearm;
    private final ModelPart leftForearm;
    private final ModelPart rightForeSleeve;
    private final ModelPart leftForeSleeve;
    private final ModelPart rightSeatedUpper;
    private final ModelPart leftSeatedUpper;
    private final ModelPart rightSeatedSleeve;
    private final ModelPart leftSeatedSleeve;
    private final boolean slimArms;
    private org.joml.Matrix4f heldStaff;
    private static int sitHeartbeat;

    /** Same skin/skeleton as PlayerModel, but each arm has an actual elbow. */
    public static LayerDefinition createBodyLayer(boolean slim) {
        MeshDefinition mesh = PlayerModel.createMesh(CubeDeformation.NONE, slim);
        PartDefinition root = mesh.getRoot();
        addArm(root, "right_arm", 40, 16, slim ? -2.0F : -3.0F, slim, false);
        addArm(root, "left_arm", 32, 48, -1.0F, slim, false);
        addArm(root, "right_sleeve", 40, 32, slim ? -2.0F : -3.0F, slim, true);
        addArm(root, "left_sleeve", 48, 48, -1.0F, slim, true);
        addLeg(root, "right_leg", 0, 16, false);
        addLeg(root, "left_leg", 16, 48, false);
        addLeg(root, "right_pants", 0, 32, true);
        addLeg(root, "left_pants", 0, 48, true);
        return LayerDefinition.create(mesh, 64, 64);
    }

    private static void addArm(PartDefinition root, String name, int u, int v,
                               float minX, boolean slim, boolean sleeve) {
        float width = slim ? 3.0F : 4.0F;
        CubeDeformation expansion = new CubeDeformation(sleeve ? 0.25F : 0.0F);
        // Keep the ORIGINAL twelve-pixel cube for every non-seated action.
        // Only sitting hides it and draws the two articulated child segments.
        PartDefinition arm = root.getChild(name);
        arm.addOrReplaceChild("seated_upper", CubeListBuilder.create().texOffs(u, v)
                        .addBox(minX, -2.0F, -2.0F, width, 6.0F, 4.0F, expansion),
                PartPose.ZERO);
        // Side UVs continue at the sixth row of the original twelve-pixel arm.
        arm.addOrReplaceChild("forearm", CubeListBuilder.create().texOffs(u, v + 6)
                        .addBox(minX, 0.0F, -2.0F, width, 6.0F, 4.0F, expansion),
                PartPose.offset(0.0F, FrierenPoseMath.ELBOW_Y, 0.0F));
    }

    private static void addLeg(PartDefinition root, String name, int u, int v, boolean pants) {
        CubeDeformation expansion = new CubeDeformation(pants ? 0.25F : 0.0F);
        PartDefinition leg = root.getChild(name);
        leg.addOrReplaceChild("seated_upper", CubeListBuilder.create().texOffs(u, v)
                        .addBox(-2.0F, 0.0F, -2.0F, 4.0F, 6.0F, 4.0F, expansion), PartPose.ZERO);
        leg.addOrReplaceChild("lower_leg", CubeListBuilder.create().texOffs(u, v + 6)
                        .addBox(-2.0F, 0.0F, -2.0F, 4.0F, 6.0F, 4.0F, expansion),
                PartPose.offset(0.0F, FrierenPoseMath.KNEE_HINGE, 0.0F));
    }

    public FrierenModel(ModelPart root, boolean slim) {
        super(root, slim);
        this.slimArms = slim;
        this.rightForearm = this.rightArm.getChild("forearm");
        this.leftForearm = this.leftArm.getChild("forearm");
        this.rightForeSleeve = this.rightSleeve.getChild("forearm");
        this.leftForeSleeve = this.leftSleeve.getChild("forearm");
        this.rightSeatedUpper = this.rightArm.getChild("seated_upper");
        this.leftSeatedUpper = this.leftArm.getChild("seated_upper");
        this.rightSeatedSleeve = this.rightSleeve.getChild("seated_upper");
        this.leftSeatedSleeve = this.leftSleeve.getChild("seated_upper");
        setSeatedArms(false);
        setSeatedLegs(false);

        // Second layer on. It is a detail layer — hair wisps, collar trim, boot cuffs
        // — and it is meant to be sparse. The skin file is used exactly as drawn.
        this.hat.visible = true;
        this.jacket.visible = true;
        this.leftSleeve.visible = true;
        this.rightSleeve.visible = true;
        this.leftPants.visible = true;
        this.rightPants.visible = true;
    }

    @Override
    public void setupAnim(FrierenEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        // Restore the baked skeleton, including the new elbow children. Sitting
        // may move the hips, but none of those changes may leak into fly/cast.
        resetSeatedGeometry();
        heldStaff = null;
        StaffRenderConfig.ensureLoaded();

        // Test poses reuse the exact same animation methods as the real
        // actions. They only force the state that would normally come from
        // combat/HP/flight, so /frieren pose can be compared with the real
        // behaviour instead of showing a separate visual approximation.
        var forced = entity.testPose();
        if (forced != com.mak.frieren.entity.FrierenEntity.TestPose.OFF) {
            boolean testWalk = forced == FrierenEntity.TestPose.WALK;
            float testSwing = testWalk ? 0.65F : 0.0F;
            holdStandPose();
            if (testWalk) holdWalkPose(ageInTicks * 0.65F, testSwing);
            switch (forced) {
                case STAND -> holdStandPose();
                case WALK -> { }
                case SIT -> holdSittingPose();
                case CAST -> holdCastPose(1.0F);
                case FLY -> holdAirbornePose();
                default -> { }
            }
            syncClothing();
            return;
        }

        // In the air there is no walk cycle to play. She moves fast while flying,
        // and the vanilla animation read that as running — which is why her legs
        // twitched the whole time she hovered and cast.
        float swing = entity.isAirborne() || entity.isKneeling() ? 0.0F : limbSwingAmount;
        super.setupAnim(entity, limbSwing, swing, ageInTicks, netHeadYaw, headPitch);
        restoreArmPivots();

        // Sitting is not a lowered standing pose: the renderer already lowers
        // the model, so here the legs must fold and the arms rest on the knees.
        // It has priority over casting/flying — the entity stops both when it
        // sits down, but client-side stamps can linger for a few ticks.
        if (entity.isKneeling()) {
            holdSittingPose();
            if (++sitHeartbeat % 100 == 1) {
                org.slf4j.LoggerFactory.getLogger("Frieren/pose")
                        .info("Frieren sitting pose: knees raised, boots grounded, hands resting on knees");
            }
            return;
        }

        if (entity.isCastingNow()) {
            float phase = com.mak.frieren.util.StaffAimState.phase(entity, ageInTicks - entity.tickCount);
            if (entity.isAirborne()) {
                holdAirborneLegs();
                holdStaffPose(phase, headPitch, netHeadYaw, true);
                braceTorso(phase);
            } else holdCastPose(phase, headPitch, netHeadYaw);
            syncClothing();
            return;
        }

        if (entity.isAirborne()) {
            holdAirbornePose();
        } else if (entity.hasStaffOut()) {
            holdStaffPose(0, headPitch, 0, false);
        }
        if (entity.isDefending() && entity.hasStaffOut()) {
            // The other hand guides the ward. A simultaneous offensive cast
            // takes precedence above and keeps both palms on the shaft.
            this.leftArm.setRotation(-1.47F + (float) Math.toRadians(headPitch),
                    (float) Math.toRadians(netHeadYaw) + .10F, -.08F);
        }
        syncClothing();
    }

    private void resetSeatedGeometry() {
        this.body.resetPose();
        this.head.resetPose();
        this.hat.resetPose();
        this.jacket.resetPose();
        this.rightArm.resetPose();
        this.leftArm.resetPose();
        this.rightSleeve.resetPose();
        this.leftSleeve.resetPose();
        for (ModelPart leg : new ModelPart[]{this.rightLeg, this.leftLeg, this.rightPants, this.leftPants}) {
            leg.resetPose();
            leg.getChild("lower_leg").resetPose();
        }
        this.rightForearm.resetPose();
        this.leftForearm.resetPose();
        this.rightForeSleeve.resetPose();
        this.leftForeSleeve.resetPose();
        setSeatedArms(false);
        setSeatedLegs(false);
        StaffHandFit.resetPivot(this.rightArm, false, true);
        StaffHandFit.resetPivot(this.rightSleeve, false, true);
        StaffHandFit.resetPivot(this.leftArm, true, true);
        StaffHandFit.resetPivot(this.leftSleeve, true, true);
    }

    private void restoreArmPivots() {
        // HumanoidModel.setupAnim writes y=2 even for the Alex mesh. Restore
        // the baked 2.5 pivot after it, before either actual or test posing.
        StaffHandFit.resetPivot(this.rightArm, false, true);
        StaffHandFit.resetPivot(this.leftArm, true, true);
        this.rightSleeve.copyFrom(this.rightArm);
        this.leftSleeve.copyFrom(this.leftArm);
    }

    private void syncClothing() {
        this.hat.copyFrom(this.head);
        this.jacket.copyFrom(this.body);
        this.rightSleeve.copyFrom(this.rightArm);
        this.leftSleeve.copyFrom(this.leftArm);
        this.rightPants.copyFrom(this.rightLeg);
        this.leftPants.copyFrom(this.leftLeg);
    }

    public org.joml.Matrix4f heldStaffTransform() { return heldStaff; }

    private void setSeatedArms(boolean seated) {
        this.rightArm.skipDraw = this.leftArm.skipDraw = seated;
        this.rightSleeve.skipDraw = this.leftSleeve.skipDraw = seated;
        this.rightForearm.visible = this.leftForearm.visible = seated;
        this.rightForeSleeve.visible = this.leftForeSleeve.visible = seated;
        this.rightSeatedUpper.visible = this.leftSeatedUpper.visible = seated;
        this.rightSeatedSleeve.visible = this.leftSeatedSleeve.visible = seated;
    }

    private void setSeatedLegs(boolean seated) {
        for (ModelPart leg : new ModelPart[]{this.rightLeg, this.leftLeg, this.rightPants, this.leftPants}) {
            leg.skipDraw = seated;
            leg.getChild("seated_upper").visible = seated;
            leg.getChild("lower_leg").visible = seated;
        }
    }

    /** Neutral inspection pose: no walk cycle, no rest/cast/fly leftovers. */
    private void holdStandPose() {
        this.body.xRot = 0.0F;
        this.body.yRot = 0.0F;
        this.body.zRot = 0.0F;
        this.head.xRot = 0.0F;
        this.head.yRot = 0.0F;
        this.head.zRot = 0.0F;

        this.rightArm.xRot = 0.0F;
        this.leftArm.xRot = 0.0F;
        this.rightArm.yRot = 0.0F;
        this.leftArm.yRot = 0.0F;
        this.rightArm.zRot = 0.06F;
        this.leftArm.zRot = -0.06F;
        this.rightLeg.xRot = 0.0F;
        this.leftLeg.xRot = 0.0F;
        this.rightLeg.yRot = 0.0F;
        this.leftLeg.yRot = 0.0F;
        this.rightLeg.zRot = 0.0F;
        this.leftLeg.zRot = 0.0F;

        this.rightArm.yScale = 1.0F;
        this.leftArm.yScale = 1.0F;
        this.rightSleeve.yScale = 1.0F;
        this.leftSleeve.yScale = 1.0F;
        this.rightSleeve.copyFrom(this.rightArm);
        this.leftSleeve.copyFrom(this.leftArm);
        this.rightPants.copyFrom(this.rightLeg);
        this.leftPants.copyFrom(this.leftLeg);
        this.jacket.copyFrom(this.body);
        this.hat.copyFrom(this.head);
    }

    private void holdWalkPose(float swing, float amount) {
        this.rightLeg.xRot = (float) Math.cos(swing * 0.6662F) * 1.4F * amount;
        this.leftLeg.xRot = (float) Math.cos(swing * 0.6662F + Math.PI) * 1.4F * amount;
        this.rightArm.xRot = (float) Math.cos(swing * 0.6662F + Math.PI) * amount;
        this.leftArm.xRot = (float) Math.cos(swing * 0.6662F) * amount;
        syncClothing();
    }

    /** Shared by real casting and its phase-1 inspection pose. */
    private void holdCastPose(float phase) { holdCastPose(phase, 0, 0); }

    private void holdCastPose(float phase, float pitch, float yaw) {
        holdStaffPose(phase, pitch, yaw, false);
        braceTorso(phase);
        float weight = StaffPoseMath.ease(phase);
        this.rightLeg.zRot = 0.10F * weight;
        this.leftLeg.zRot = -0.10F * weight;
        this.rightLeg.xRot += 0.05F * weight;
        this.leftLeg.xRot -= 0.035F * weight;
        syncClothing();
    }

    private void braceTorso(float phase) {
        float weight = StaffPoseMath.ease(phase);
        this.body.xRot = .10F * weight;
        this.body.yRot = StaffHandFit.torsoYaw(phase);
        this.body.zRot = .025F * weight;
    }

    private void holdStaffPose(float phase, float pitch, float yaw, boolean airborne) {
        StaffGripPose.Pose grip = StaffGripPose.thirdPerson(this.slimArms, phase,
                (float) Math.toRadians(pitch), (float) Math.toRadians(yaw),
                StaffRenderConfig.scale / FrierenRenderer.SCALE, airborne);
        org.joml.Vector3f r = StaffPoseMath.eulerZYX(grip.right());
        org.joml.Vector3f l = StaffPoseMath.eulerZYX(grip.left());
        this.rightArm.setRotation(r.x, r.y, r.z);
        this.leftArm.setRotation(l.x, l.y, l.z);
        this.heldStaff = StaffGripPose.itemTransform(grip, this.slimArms);
    }

    /**
     * Reference pose: knees pulled up together, boots planted side by side,
     * wrists resting on the knees. Articulated limbs are local to this mesh;
     * the original twelve-pixel cubes remain unchanged for all other actions.
     */
    private void holdSittingPose() {
        setSeatedArms(true);
        setSeatedLegs(true);
        org.joml.Vector3f torso = FrierenPoseMath.torso().getTranslation(new org.joml.Vector3f()).mul(16.0F);
        this.body.setPos(torso.x, torso.y, torso.z);
        this.body.xRot = FrierenPoseMath.BODY_PITCH;
        this.body.yRot = 0.0F;
        this.body.zRot = 0.0F;
        this.head.setPos(torso.x, torso.y, torso.z);
        this.head.xRot = FrierenPoseMath.BODY_PITCH + FrierenPoseMath.HEAD_PITCH;
        this.head.yRot = 0.0F;
        this.head.zRot = 0.0F;

        this.rightLeg.x = -FrierenPoseMath.LEG_X;
        this.leftLeg.x = FrierenPoseMath.LEG_X;
        this.rightLeg.y = FrierenPoseMath.HIP_Y;
        this.leftLeg.y = FrierenPoseMath.HIP_Y;
        this.rightLeg.xRot = FrierenPoseMath.LEG_PITCH;
        this.leftLeg.xRot = FrierenPoseMath.LEG_PITCH;
        this.rightLeg.yRot = this.leftLeg.yRot = 0.0F;
        this.rightLeg.zRot = this.leftLeg.zRot = 0.0F;
        this.rightLeg.getChild("lower_leg").setRotation(-FrierenPoseMath.LEG_PITCH, 0.0F, 0.0F);
        this.leftLeg.getChild("lower_leg").setRotation(-FrierenPoseMath.LEG_PITCH, 0.0F, 0.0F);
        this.rightPants.getChild("lower_leg").copyFrom(this.rightLeg.getChild("lower_leg"));
        this.leftPants.getChild("lower_leg").copyFrom(this.leftLeg.getChild("lower_leg"));

        poseSeatedArm(this.rightArm, this.rightForearm, false);
        poseSeatedArm(this.leftArm, this.leftForearm, true);
        this.rightForeSleeve.copyFrom(this.rightForearm);
        this.leftForeSleeve.copyFrom(this.leftForearm);

        // Sitting has no long staff reach, so restore normal arm length.
        this.rightArm.yScale = 1.0F;
        this.leftArm.yScale = 1.0F;
        this.rightSleeve.yScale = 1.0F;
        this.leftSleeve.yScale = 1.0F;

        this.rightSleeve.copyFrom(this.rightArm);
        this.leftSleeve.copyFrom(this.leftArm);
        this.rightPants.copyFrom(this.rightLeg);
        this.leftPants.copyFrom(this.leftLeg);
        this.jacket.copyFrom(this.body);
        // HumanoidModel.setupAnim copies hat from head BEFORE our override.
        // Sitting tilts the head afterwards, so the hair layer must recopy.
        this.hat.copyFrom(this.head);
    }

    private void poseSeatedArm(ModelPart upper, ModelPart lower, boolean left) {
        FrierenPoseMath.ArmPose arm = FrierenPoseMath.arm(left, this.slimArms);
        upper.setPos(arm.shoulder().x * 16.0F, arm.shoulder().y * 16.0F, arm.shoulder().z * 16.0F);
        org.joml.Vector3f angles = arm.upperAngles();
        upper.setRotation(angles.x, angles.y, angles.z);
        angles = arm.elbowAngles();
        lower.setRotation(angles.x, angles.y, angles.z);
    }

    /** A still, slightly tucked stance: nothing swings, nothing twitches. */
    private void holdAirbornePose() {
        holdAirborneLegs();
        holdStaffPose(0, 0, 0, true);
        syncClothing();
    }

    private void holdAirborneLegs() {
        this.rightLeg.xRot = 0.22F;
        this.leftLeg.xRot = 0.05F;
        this.rightLeg.yRot = 0.0F;
        this.leftLeg.yRot = 0.0F;
        this.rightLeg.zRot = 0.0F;
        this.leftLeg.zRot = 0.0F;

        this.body.setRotation(0.0F, 0.0F, 0.0F);
    }
}
