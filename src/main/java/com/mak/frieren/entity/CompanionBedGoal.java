package com.mak.frieren.entity;

import com.mak.frieren.event.FrierenEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.pathfinder.Path;
import java.util.EnumSet;

/** Walk to a reachable pillow. Minecraft owns occupancy, positioning and wake-up. */
final class CompanionBedGoal extends Goal {
    private final FrierenEntity mage;
    private Path route;
    private int deadline;

    CompanionBedGoal(FrierenEntity mage) {
        this.mage = mage;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    static boolean peacefulNight(FrierenEntity f) {
        var owner = f.owner();
        return f.level().isNight() && f.level().dimensionType().bedWorks()
                && owner != null && owner.level() == f.level() && owner.isAlive() && !owner.isSpectator()
                && !FrierenEvents.isDowned(owner.getUUID()) && owner.getPose() != Pose.SWIMMING
                && f.distanceToSqr(owner) < 144 && f.combatTarget() == null && f.riteTargetPos() == null
                && !f.isFlying() && !f.isStaying() && !f.isSwallowed() && !f.isKneeling()
                && !f.isPassenger() && !f.isOnFire() && !f.isInWaterOrBubble() && f.hurtTime == 0
                && f.testPose() == FrierenEntity.TestPose.OFF;
    }

    private boolean free(BlockPos head) {
        var world = mage.level();
        if (!world.hasChunkAt(head) || !head.closerToCenterThan(mage.owner().position(), 11)) return false;
        var bed = world.getBlockState(head);
        if (!(bed.getBlock() instanceof BedBlock) || bed.getValue(BedBlock.PART) != BedPart.HEAD
                || bed.getValue(BedBlock.OCCUPIED)) return false;
        var facing = bed.getValue(BedBlock.FACING);
        var foot = head.relative(facing.getOpposite());
        if (!world.hasChunkAt(foot)) return false;
        var end = world.getBlockState(foot);
        return end.is(bed.getBlock()) && end.getValue(BedBlock.PART) == BedPart.FOOT
                && end.getValue(BedBlock.FACING) == facing && !end.getValue(BedBlock.OCCUPIED)
                && world.isEmptyBlock(head.above()) && world.isEmptyBlock(foot.above());
    }

    @Override public boolean canUse() {
        if (mage.tickCount < mage.nextBedSearch || !mage.onGround() || mage.isSleeping()
                || !peacefulNight(mage) || !(mage.level() instanceof ServerLevel world)) return false;
        mage.nextBedSearch = mage.tickCount + 40;
        var beds = world.getPoiManager().findAll(t -> t.is(PoiTypes.HOME), this::free,
                mage.blockPosition(), 10, PoiManager.Occupancy.HAS_SPACE);
        route = mage.getNavigation().createPath(beds, 1);
        return route != null && route.canReach();
    }

    @Override public void start() {
        deadline = mage.tickCount + 160;
        mage.goingToBed = true;
        mage.getNavigation().moveTo(route, 1.0);
    }

    @Override public boolean canContinueToUse() {
        return mage.goingToBed && mage.tickCount < deadline && peacefulNight(mage)
                && !mage.getNavigation().isDone() && free(route.getTarget());
    }

    @Override public boolean requiresUpdateEveryTick() { return true; }

    @Override public void tick() {
        if (!mage.goingToBed || !peacefulNight(mage)) return;
        var head = route.getTarget();
        if (head.closerToCenterThan(mage.position(), 1.55) && free(head)) {
            mage.getNavigation().stop();
            mage.goingToBed = false;
            mage.startSleeping(head);
        }
    }

    @Override public void stop() {
        if (mage.getNavigation().getPath() == route) mage.getNavigation().stop();
        mage.goingToBed = false;
        route = null;
    }
}
