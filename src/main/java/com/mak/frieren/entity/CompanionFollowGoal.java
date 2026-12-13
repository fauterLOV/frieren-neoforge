package com.mak.frieren.entity;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

import java.util.EnumSet;
import java.util.Set;

/**
 * How she walks with you: behind and a little to the side, never crowding,
 * and she stops trying once she is close enough to talk.
 */
public class CompanionFollowGoal extends Goal {

    private static final double STOP_DISTANCE = 2.6D;

    private final FrierenEntity companion;
    private Player owner;
    private int repath;

    public CompanionFollowGoal(FrierenEntity companion) {
        this.companion = companion;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        Player o = companion.owner();
        if (o == null || !o.isAlive() || o.isSpectator()) return false;
        if (companion.isKneeling()) return false;
        if (companion.testPose() != FrierenEntity.TestPose.OFF || companion.isStaying()) return false;
        if (companion.getTarget() != null && companion.getTarget().isAlive()) return false;
        // In the air she steers herself; a goal fighting her delta makes her twitch.
        if (companion.isFlying()) return false;
        if (companion.riteTargetPos() != null) return false;
        if (o.level() != companion.level()) return true;
        return companion.distanceToSqr(o) > STOP_DISTANCE * STOP_DISTANCE;
    }

    @Override
    public boolean canContinueToUse() {
        return owner != null && owner.isAlive() && canUse()
                && companion.distanceToSqr(owner) > (STOP_DISTANCE * STOP_DISTANCE) * 0.7D;
    }

    @Override
    public void start() {
        owner = companion.owner();
        repath = 0;
    }

    @Override
    public void stop() {
        companion.getNavigation().stop();
        owner = null;
    }

    @Override
    public void tick() {
        if (owner == null) return;

        companion.getLookControl().setLookAt(owner, 10.0F, companion.getMaxHeadXRot());

        // She does not walk to the Nether. She simply arrives.
        if (owner.level() != companion.level()) {
            if (owner.level() instanceof ServerLevel target && companion.tickCount % 20 == 0) {
                companion.landIfFlying();
                companion.teleportTo(target,
                        owner.getX() + 1.5D, owner.getY(), owner.getZ() + 1.5D,
                        Set.<RelativeMovement>of(), owner.getYRot(), 0.0F);
            }
            return;
        }

        if (--repath <= 0) {
            repath = 8 + companion.getRandom().nextInt(6);

            double distanceSqr = companion.distanceToSqr(owner);
            double side = distanceSqr > 64.0D ? 0.0D : 1.6D;
            double tx = owner.getX() - Math.sin(Math.toRadians(owner.getYRot())) * 2.0D
                    + Math.cos(Math.toRadians(owner.getYRot())) * side;
            double tz = owner.getZ() + Math.cos(Math.toRadians(owner.getYRot())) * 2.0D
                    + Math.sin(Math.toRadians(owner.getYRot())) * side;

            // Long distances are the flight system's job. Teleporting here used to
            // cancel every takeoff before it happened.
            companion.getNavigation().moveTo(tx, owner.getY(), tz, 1.1D);
        }
    }
}
