package com.mak.frieren.client;

import com.mak.frieren.entity.FrierenEntity;
import com.mojang.blaze3d.vertex.PoseStack;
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
import net.minecraft.world.entity.HumanoidArm;

/**
 * Her model on the vanilla player skeleton.
 *
 * The left hand steadies the shaft unless it is carrying luggage.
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
    private final CompanionMotion movement;
    private final FrierenHairPhysics hairPhysics = new FrierenHairPhysics();
    private final ModelPart leftElfEar;
    private final ModelPart rightElfEar;
    private final ModelPart headwearBridge;
    private final ModelPart leftHairLocks;
    private final ModelPart rightHairLocks;
    private boolean freshPose;
    private FrierenEntity contactActor;
    private float contactPartial;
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
        PartDefinition scarf = root.getChild("body").addOrReplaceChild("winter_scarf",
                CubeListBuilder.create(), PartPose.ZERO);
        for (var box : FrierenHairAtlas.SCARF) {
            scarf.addOrReplaceChild(box.name(), CubeListBuilder.create().texOffs(box.u(), 48)
                    .addBox(box.x(), box.y(), box.z(), box.w(), box.h(), box.d()), PartPose.ZERO);
        }
        PartDefinition head = root.getChild("head");
        addEar(head, "left_ear", false);
        addEar(head, "right_ear", true);
        PartDefinition bridge = head.addOrReplaceChild("frieren_headwear_bridge",
                CubeListBuilder.create(), PartPose.ZERO);
        PartDefinition hair = bridge.addOrReplaceChild("hair", CubeListBuilder.create(),
                PartPose.offset(0.0F, -6.0F, 3.0F));
        addHairLocks(hair, "right_long_hair_locks", -1);
        addHairLocks(hair, "left_long_hair_locks", 1);
        return LayerDefinition.create(mesh, 128, 64);
    }

    private static void addEar(PartDefinition head, String name, boolean right) {
        // Blockbench -> Java: (-x, 24-y, z). The first north UV column is at Java minX.
        float side = right ? -1.0F : 1.0F;
        float yaw = -side * 12.0F * net.minecraft.util.Mth.DEG_TO_RAD;
        float roll = -side * 12.0F * net.minecraft.util.Mth.DEG_TO_RAD;
        head.addOrReplaceChild(name,
                CubeListBuilder.create().texOffs(right ? 66 : 78, 2)
                        // PlayerModel draws both sides. Two coplanar quads would compete in the depth buffer.
                        .addBox(right ? -3.85F : -0.15F, -0.95F, 0.0F, 4.0F, 3.0F, 0.0F,
                                java.util.EnumSet.of(net.minecraft.core.Direction.NORTH)),
                PartPose.offsetAndRotation(4.0F * side, -2.0F, 0.0F, 0.0F, yaw, roll));
    }

    /** Blockbench v6 lock bones, converted to Minecraft's Y-down head space. */
    private static void addHairLocks(PartDefinition hair, String name, int side) {
        PartDefinition locks = hair.addOrReplaceChild(name, CubeListBuilder.create(),
                PartPose.offsetAndRotation(3.55F * side, -0.1F, 1.4F,
                        (float) Math.toRadians(10.0), 0.0F, (float) Math.toRadians(-7.0 * side)));
        int v = side < 0 ? 10 : 31;
        addLockCube(locks, "lock_0", -1.5F, 0.0F, -1.5F, 3.0F, 11.0F, 3.0F, 66, v);
        addLockCube(locks, "lock_1", 0.9F, -0.35F, -1.9F, 1.0F, 12.0F, 1.0F, 81, v);
        addLockCube(locks, "lock_2", 0.9F, -0.35F, 0.9F, 1.0F, 12.0F, 1.0F, 87, v);
        addLockCube(locks, "lock_3", -1.9F, -0.35F, -1.9F, 1.0F, 12.0F, 1.0F, 93, v);
        addLockCube(locks, "lock_4", -1.9F, -0.35F, 0.9F, 1.0F, 12.0F, 1.0F, 99, v);
    }

    private static void addLockCube(PartDefinition parent, String name, float x, float y, float z,
                                    float width, float height, float depth, int u, int v) {
        parent.addOrReplaceChild(name, CubeListBuilder.create().texOffs(u, v)
                        .addBox(x, y, z, width, height, depth), PartPose.ZERO);
    }

    private static void addArm(PartDefinition root, String name, int u, int v,
                               float minX, boolean slim, boolean sleeve) {
        float width = slim ? 3.0F : 4.0F;
        CubeDeformation expansion = new CubeDeformation(sleeve ? 0.25F : 0.0F);
        // Rest and casting share the elbow. Other actions keep the vanilla cube.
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
        this.body.getChild("winter_scarf").visible = false;
        movement = new CompanionMotion(slim);
        leftElfEar = head.getChild("left_ear");
        rightElfEar = head.getChild("right_ear");
        headwearBridge = head.getChild("frieren_headwear_bridge");
        ModelPart hair = headwearBridge.getChild("hair");
        leftHairLocks = hair.getChild("left_long_hair_locks");
        rightHairLocks = hair.getChild("right_long_hair_locks");
        this.rightForearm = this.rightArm.getChild("forearm");
        this.leftForearm = this.leftArm.getChild("forearm");
        this.rightForeSleeve = this.rightSleeve.getChild("forearm");
        this.leftForeSleeve = this.leftSleeve.getChild("forearm");
        this.rightSeatedUpper = this.rightArm.getChild("seated_upper");
        this.leftSeatedUpper = this.leftArm.getChild("seated_upper");
        this.rightSeatedSleeve = this.rightSleeve.getChild("seated_upper");
        this.leftSeatedSleeve = this.leftSleeve.getChild("seated_upper");
        setBentArms(false);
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
        contactActor = entity;
        contactPartial = ageInTicks - entity.tickCount;
        freshPose = false;
        heldStaff = null;
        StaffRenderConfig.ensureLoaded();
        if (entity.isSleeping()) {
            holdStandPose();
            freshPose = movement.animate(entity, this, ageInTicks - entity.tickCount);
            syncClothing();
            return;
        }

        // Test poses reuse the exact same animation methods as the real
        // actions. They only force the state that would normally come from
        // combat/HP/flight, so /frieren pose can be compared with the real
        // behaviour instead of showing a separate visual approximation.
        var forced = entity.testPose();
        if (forced != com.mak.frieren.entity.FrierenEntity.TestPose.OFF) {
            boolean testWalk = forced == FrierenEntity.TestPose.WALK;
            float testSwing = testWalk ? CompanionMotion.WALK_PREVIEW_SPEED : 0.0F;
            holdStandPose();
            if (testWalk) {
                freshPose = movement.animate(entity, this, ageInTicks - entity.tickCount);
                if (!freshPose) holdWalkPose(ageInTicks * testSwing, testSwing);
            }
            switch (forced) {
                case STAND -> { }
                case WALK -> { }
                case SIT -> holdSittingPose();
                case CAST -> holdCastPose(1.0F);
                case FLY -> holdAirbornePose();
                default -> { }
            }
            if ((forced == FrierenEntity.TestPose.STAND || testWalk)
                    && entity.getMainHandItem().is(com.mak.frieren.item.FrierenItems.STAFF.get())) {
                holdStaffPose(0, 0, 0, 0, 1);
            }
            syncClothing();
            return;
        }

        // In the air there is no walk cycle to play. She moves fast while flying,
        // and the vanilla animation read that as running — which is why her legs
        // twitched the whole time she hovered and cast.
        float partial = ageInTicks - entity.tickCount;
        float flight = StaffMotion.flight(entity, partial);
        float swing = entity.isKneeling() ? 0 : limbSwingAmount * (1 - flight);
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

        float phase = com.mak.frieren.util.StaffAimState.phase(entity, partial);
        if (!entity.hasStaffOut() && !entity.isAirborne() && !entity.isPassenger() && entity.isAlive()) {
            freshPose = movement.animate(entity, this, partial);
        }
        if (entity.hasStaffOut() || entity.isAirborne()) {
            holdStaffPose(phase, headPitch, netHeadYaw, flight, StaffMotion.draw(entity, partial));
            if (phase > 0) braceTorso(phase);
            stance(phase, flight);
        }
        if (phase == 0 && entity.isDefending() && entity.hasStaffOut()) {
            // The other hand guides the ward. A simultaneous offensive cast
            // takes precedence above and keeps both palms on the shaft.
            this.leftArm.setRotation(-1.47F + (float) Math.toRadians(headPitch),
                    (float) Math.toRadians(netHeadYaw) + .10F, -.08F);
        }
        syncClothing();
    }

    @Override public void renderToBuffer(PoseStack pose, com.mojang.blaze3d.vertex.VertexConsumer vertices,
                                         int light, int overlay, int color) {
        pose.pushPose();
        try {
            if (freshPose) {
                movement.ground(pose, this);
                syncClothing();
            }
            if (contactActor != null) {
                ContactPose.companion(contactActor, this, contactPartial);
                if (carryingCase() && !contactActor.isSleeping() && !leftArm.skipDraw) {
                    // Apply after Fresh Touch so walk/ward animation cannot take the handle.
                    SuitcasePose.carry(this);
                }
                hairPhysics.update(contactActor, contactPartial, this, leftHairLocks, rightHairLocks);
            }
            body.getChild("winter_scarf").visible = FrierenSkinLoader.scarfVisible(contactActor);
            super.renderToBuffer(pose, vertices, light, overlay, color);
        } finally { pose.popPose(); }
    }

    void copyFreshPoseFrom(PlayerModel<?> source) {
        head.copyFrom(source.head);
        body.copyFrom(source.body);
        rightArm.copyFrom(source.rightArm);
        leftArm.copyFrom(source.leftArm);
        rightLeg.copyFrom(source.rightLeg);
        leftLeg.copyFrom(source.leftLeg);
        copyHeadwearBridge(source.head, source.hat);
        syncClothing();
    }

    /** Transfer FA+Player's separate headwear bone relative to its animated head. */
    private void copyHeadwearBridge(ModelPart sourceHead, ModelPart sourceHeadwear) {
        PoseStack headPose = new PoseStack();
        sourceHead.translateAndRotate(headPose);
        org.joml.Matrix4f headMatrix = new org.joml.Matrix4f(headPose.last().pose());

        PoseStack headwearPose = new PoseStack();
        sourceHeadwear.translateAndRotate(headwearPose);
        headwearBridge.resetPose();
        if (headMatrix.equals(headwearPose.last().pose(), 1e-6F) || Math.abs(headMatrix.determinant()) < 1e-6F) return;
        org.joml.Matrix4f delta = headMatrix.invert().mul(headwearPose.last().pose());
        if (!delta.isFinite() || delta.determinant() < 1e-6F) return;
        org.joml.Vector3f translation = delta.getTranslation(new org.joml.Vector3f()).mul(16);
        org.joml.Vector3f scale = delta.getScale(new org.joml.Vector3f());
        org.joml.Quaternionf rotation = delta.getUnnormalizedRotation(new org.joml.Quaternionf()).normalize();
        org.joml.Vector3f angles = StaffPoseMath.eulerZYX(rotation);
        if (!angles.isFinite() || !translation.isFinite() || !scale.isFinite()) return;

        headwearBridge.setPos(translation.x, translation.y, translation.z);
        headwearBridge.setRotation(angles.x, angles.y, angles.z);
        headwearBridge.xScale = scale.x;
        headwearBridge.yScale = scale.y;
        headwearBridge.zScale = scale.z;
    }

    public boolean hasElfFeatures() {
        return leftElfEar != null && rightElfEar != null && headwearBridge != null
                && leftHairLocks != null && rightHairLocks != null
                && leftHairLocks.getChild("lock_0") != null && leftHairLocks.getChild("lock_4") != null
                && rightHairLocks.getChild("lock_0") != null && rightHairLocks.getChild("lock_4") != null;
    }

    private void resetSeatedGeometry() {
        this.body.resetPose();
        this.head.resetPose();
        this.headwearBridge.resetPose();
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
        setBentArms(false);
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
        this.rightForeSleeve.copyFrom(this.rightForearm);
        this.leftForeSleeve.copyFrom(this.leftForearm);
        this.rightPants.copyFrom(this.rightLeg);
        this.leftPants.copyFrom(this.leftLeg);
    }

    public org.joml.Matrix4f heldStaffTransform() { return heldStaff; }

    private void setBentArms(boolean bent) {
        this.rightArm.skipDraw = this.leftArm.skipDraw = bent;
        this.rightSleeve.skipDraw = this.leftSleeve.skipDraw = bent;
        this.rightForearm.visible = this.leftForearm.visible = bent;
        this.rightForeSleeve.visible = this.leftForeSleeve.visible = bent;
        this.rightSeatedUpper.visible = this.leftSeatedUpper.visible = bent;
        this.rightSeatedSleeve.visible = this.leftSeatedSleeve.visible = bent;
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
        holdStaffPose(phase, pitch, yaw, 0, 1);
        braceTorso(phase);
        stance(phase, 0);
        syncClothing();
    }

    private void stance(float phase, float flight) {
        float ground = 1 - flight;
        float weight = StaffPoseMath.ease(phase) * ground;
        this.rightLeg.setRotation(rightLeg.xRot * ground + .21F * weight + .22F * flight,
                rightLeg.yRot * ground, .10F * weight);
        this.leftLeg.setRotation(leftLeg.xRot * ground - .19F * weight + .05F * flight,
                leftLeg.yRot * ground, -.10F * weight);
    }

    private void braceTorso(float phase) {
        float weight = StaffPoseMath.ease(phase);
        this.body.xRot = .05F * weight;
        this.body.zRot = -.04F * weight;
    }

    private boolean carryingCase() {
        return contactActor != null && contactActor.getOffhandItem().is(com.mak.frieren.item.FrierenItems.SUITCASE.get());
    }

    private void holdStaffPose(float phase, float pitch, float yaw, float flight, float draw) {
        if (phase > 0 && !carryingCase()) {
            FrierenCastPose cast = FrierenCastPose.solve(slimArms, phase,
                    (float) Math.toRadians(pitch), (float) Math.toRadians(net.minecraft.util.Mth.wrapDegrees(yaw)),
                    StaffRenderConfig.scale / FrierenRenderer.SCALE, flight, draw, StaffHandFit.torsoYaw(1));
            setBentArms(true);
            this.body.yRot = cast.torsoYaw();
            poseArm(rightArm, rightForearm, cast.rear());
            poseArm(leftArm, leftForearm, cast.front());
            // Vanilla's item layer knows only the upper arm. Relate the solved
            // staff to that exact frame (including Alex's half-pixel offset).
            PoseStack hand = new PoseStack();
            translateToHand(HumanoidArm.RIGHT, hand);
            this.heldStaff = StaffGripPose.itemTransform(hand.last().pose(), cast.staff());
            return;
        }
        float heading = (float) Math.toRadians(net.minecraft.util.Mth.wrapDegrees(yaw));
        boolean luggage = carryingCase();
        float turn = luggage ? FrierenCastPose.turn(heading, 0, true) * StaffPoseMath.ease(phase) : 0;
        if (luggage) {
            body.yRot = turn;
            rightArm.setPos(-5F * (float)Math.cos(turn), rightArm.y, 5F * (float)Math.sin(turn));
            leftArm.setPos(-rightArm.x, leftArm.y, -rightArm.z);
        }
        var main = new org.joml.Vector3f(rightArm.x, rightArm.y, rightArm.z).div(16F);
        var off = new org.joml.Vector3f(leftArm.x, leftArm.y, leftArm.z).div(16F);
        StaffGripPose.Pose grip = StaffGripPose.thirdPerson(this.slimArms, phase, (float)Math.toRadians(pitch), heading,
                StaffRenderConfig.scale / FrierenRenderer.SCALE, flight, draw, main, off, luggage, turn);
        org.joml.Vector3f r = StaffPoseMath.eulerZYX(grip.right());
        org.joml.Vector3f l = StaffPoseMath.eulerZYX(grip.left());
        this.rightArm.setRotation(r.x, r.y, r.z);
        this.leftArm.setRotation(l.x, l.y, l.z);
        this.heldStaff = StaffGripPose.itemTransform(grip, this.slimArms, main);
    }

    /**
     * Reference pose: knees pulled up together, boots planted side by side,
     * wrists resting on the knees. Articulated limbs are local to this mesh;
     * walking and standing still use the original twelve-pixel cubes.
     */
    private void holdSittingPose() {
        setBentArms(true);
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

        poseArm(this.rightArm, this.rightForearm, FrierenPoseMath.arm(false, slimArms));
        poseArm(this.leftArm, this.leftForearm, FrierenPoseMath.arm(true, slimArms));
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

    private static void poseArm(ModelPart upper, ModelPart lower, FrierenPoseMath.ArmPose arm) {
        upper.setPos(arm.shoulder().x * 16.0F, arm.shoulder().y * 16.0F, arm.shoulder().z * 16.0F);
        org.joml.Vector3f angles = arm.upperAngles();
        upper.setRotation(angles.x, angles.y, angles.z);
        angles = arm.elbowAngles();
        lower.setRotation(angles.x, angles.y, angles.z);
    }

    /** A still, slightly tucked stance: nothing swings, nothing twitches. */
    private void holdAirbornePose() {
        stance(0, 1);
        holdStaffPose(0, 0, 0, 1, 1);
        syncClothing();
    }
}
