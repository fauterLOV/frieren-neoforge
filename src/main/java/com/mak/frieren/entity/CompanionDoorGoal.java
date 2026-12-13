package com.mak.frieren.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Operate only the wooden door on the current route, never an already open door. */
final class CompanionDoorGoal extends Goal {
    private final FrierenEntity mage;
    private BlockPos door;
    private BlockState closed;
    private int age;
    private boolean opened;

    CompanionDoorGoal(FrierenEntity mage) { this.mage = mage; }

    @Override public boolean canUse() {
        var path = mage.getNavigation().getPath();
        if (path == null || path.isDone() || mage.isFlying() || mage.isSleeping() || mage.isKneeling()
                || mage.testPose() != FrierenEntity.TestPose.OFF) return false;
        for (int i = Math.max(0, path.getNextNodeIndex()-1); i < Math.min(path.getNodeCount(),path.getNextNodeIndex()+2); i++) {
            var pos = path.getNodePos(i);
            if (!pos.closerToCenterThan(mage.position(),1.65) || !DoorBlock.isWoodenDoor(mage.level(),pos)) continue;
            var state = mage.level().getBlockState(pos);
            if (state.getValue(DoorBlock.OPEN) || state.getValue(DoorBlock.POWERED)) continue;
            door = pos;
            closed = state;
            return true;
        }
        return false;
    }

    @Override public void start() {
        age = 0;
        opened = false;
        var normal = closed.getValue(DoorBlock.FACING);
        var side = closed.getValue(DoorBlock.HINGE) == DoorHingeSide.LEFT ? normal.getClockWise() : normal.getCounterClockWise();
        Vec3 handle = door.getCenter().add(0,.46,0).relative(normal,-.4).relative(side,.31);
        mage.reachFor(handle);
        mage.getLookControl().setLookAt(handle.x,handle.y,handle.z);
    }

    @Override public boolean requiresUpdateEveryTick() { return true; }
    @Override public boolean canContinueToUse() {
        return age < 55 && !mage.isSleeping() && !mage.isFlying() && mage.level().hasChunkAt(door)
                && mage.level().getBlockState(door) == closed.setValue(DoorBlock.OPEN, opened);
    }

    @Override public void tick() {
        age++;
        if (age == 4 && mage.level().getBlockState(door) == closed && door.closerToCenterThan(mage.position(), 1.8)) {
            ((DoorBlock)closed.getBlock()).setOpen(mage,mage.level(),closed,door,true);
            opened = true;
        }
        if (opened && age >= 18 && mage.level().getEntities(null,new AABB(door).expandTowards(0,1,0).inflate(.3)).isEmpty()) {
            var state = mage.level().getBlockState(door);
            if (state == closed.setValue(DoorBlock.OPEN,true)) ((DoorBlock)state.getBlock()).setOpen(mage,mage.level(),state,door,false);
            age = 55;
        }
    }
}
