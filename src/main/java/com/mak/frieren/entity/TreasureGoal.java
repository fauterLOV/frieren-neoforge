package com.mak.frieren.entity;

import com.mak.frieren.ai.Intent;
import com.mak.frieren.ai.Mind;
import com.mak.frieren.config.FrierenConfig;
import com.mak.frieren.event.FrierenEvents;
import com.mak.frieren.item.Mikheit;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.HitResult;

import java.util.EnumSet;

/** One movement owner for the approach, reach and inspection. Never materialise a loot table. */
final class TreasureGoal extends Goal {
    private final FrierenEntity mage;
    private Mob mimic;
    private ChestBlockEntity chest;
    private int nextScan, deadline, reach, nextRemark;
    private boolean open;

    TreasureGoal(FrierenEntity mage) {
        this.mage = mage;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    boolean active() { return mimic != null || chest != null; }
    Intent intent() { return mimic == null ? Intent.CHEST : Intent.MIMIC; }

    private boolean curious() {
        var owner = mage.owner();
        return owner != null && owner.isAlive() && !owner.isSpectator() && owner.level() == mage.level()
                && mage.distanceToSqr(owner) < 324 && !FrierenEvents.isDowned(owner.getUUID())
                && !mage.hasOrder() && !mage.isStaying() && !mage.isSwallowed() && !mage.isFlying()
                && !mage.hasStaffOut() && !mage.isSleeping() && !mage.isKneeling() && !mage.isPassenger()
                && mage.combatTarget() == null && mage.riteTargetPos() == null && !mage.isOnFire()
                && mage.testPose() == FrierenEntity.TestPose.OFF;
    }

    private boolean visible(BlockPos pos) {
        var hit = mage.level().clip(new ClipContext(mage.getEyePosition(), pos.getCenter(),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mage));
        return hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos);
    }

    private boolean eligible(ChestBlockEntity box) {
        var pos = box.getBlockPos();
        var world = mage.level();
        return !box.isRemoved() && world.hasChunkAt(pos) && world.getBlockEntity(pos) == box
                && box.getLootTable() != null && box.getLootTable().location().getPath().startsWith("chests/")
                && box.getBlockState().is(Blocks.CHEST) && box.getBlockState().getValue(ChestBlock.TYPE) == ChestType.SINGLE
                && !ChestBlock.isChestBlockedAt(world, pos) && ChestBlockEntity.getOpenCount(world, pos) == 0
                && mage.owner() instanceof ServerPlayer player && world.mayInteract(player, pos);
    }

    private ChestBlockEntity nearest(ServerLevel world) {
        var here = mage.blockPosition();
        double best = 12 * 12;
        ChestBlockEntity result = null;
        for (int x = (here.getX()-12)>>4; x <= (here.getX()+12)>>4; x++) {
            for (int z = (here.getZ()-12)>>4; z <= (here.getZ()+12)>>4; z++) {
                var chunk = world.getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                for (var block : chunk.getBlockEntities().values()) {
                    if (!(block instanceof ChestBlockEntity box)) continue;
                    var pos = box.getBlockPos();
                    double d = pos.distToCenterSqr(mage.position());
                    if (d >= best || !eligible(box) || box.getPersistentData().getBoolean("frieren_inspected") || !visible(pos)) continue;
                    best = d;
                    result = box;
                }
            }
        }
        return result;
    }

    @Override public boolean canUse() {
        if (mage.tickCount < nextScan || !mage.onGround() || !curious() || !(mage.level() instanceof ServerLevel world)) return false;
        nextScan = mage.tickCount + 20;
        if (FrierenConfig.mimics() && mage.mimicReady()) mimic = Mind.findMimic(mage);
        if (mimic == null) chest = nearest(world);
        return active();
    }

    @Override public void start() {
        deadline = mage.tickCount + 160;
        mage.setIntent(intent());
        if (mage.tickCount >= nextRemark) {
            mage.say("frieren.line.treasure");
            nextRemark = mage.tickCount + 400;
        }
    }

    @Override public boolean canContinueToUse() {
        if (!active() || !curious() || mage.tickCount >= deadline) return false;
        if (mimic != null) return mimic.isAlive() && mimic.level() == mage.level() && mage.distanceToSqr(mimic) < 324
                && !mage.recognizesMimic(mimic) && (!(mimic instanceof CofferMimic c) || c.disguised());
        return eligible(chest);
    }

    @Override public boolean requiresUpdateEveryTick() { return true; }

    @Override public void tick() {
        if (!canContinueToUse()) { stop(); return; }
        var point = mimic == null ? chest.getBlockPos().getCenter() : mimic.getBoundingBox().getCenter();
        mage.getLookControl().setLookAt(point.x, point.y, point.z, 45, 40);
        if (mage.getEyePosition().distanceToSqr(point) > 3.25 ||
                !(mimic == null ? visible(chest.getBlockPos()) : mage.hasLineOfSight(mimic))) {
            if (open) { stop(); return; }
            reach = 0;
            if (mage.tickCount % 10 == 0 || mage.getNavigation().isDone()) {
                // Use the neighbouring floor, not the top of the chest.
                var path = mage.getNavigation().createPath(java.util.Set.of(BlockPos.containing(point)), 1);
                if (path == null || !path.canReach()) { stop(); return; }
                mage.getNavigation().moveTo(path, 1.05);
            }
            return;
        }
        mage.getNavigation().stop();
        if (++reach == 1) {
            mage.reachFor(point.add(0, .15, 0));
            // Mikheit: she reads the target before opening it. She knows a mimic
            // when she sees one — and opens it anyway for the remaining percent.
            if (mimic != null) {
                if (mimic instanceof CofferMimic coffer && mage.level() instanceof ServerLevel world) {
                    Mikheit.revealMimic(world, coffer);
                }
                mage.say("frieren.line.mikheit.mimic");
            } else if (chest != null && mage.level() instanceof ServerLevel world) {
                Mikheit.revealChest(world, chest, mage.owner() instanceof ServerPlayer player ? player : null);
            }
        }
        if (reach == 9) {
            if (mimic != null) {
                mage.swallow(mimic);
                stop();
                return;
            }
            if (!chest.canOpen(mage.owner())) { stop(); return; }
            chest.getPersistentData().putBoolean("frieren_inspected", true);
            chest.setChanged();
            lid(true);
        }
        if (reach >= 47) {
            mage.say("frieren.line.treasure.safe");
            stop();
        }
    }

    // The normal menu would roll loot and take control of a player's screen. Only animate the lid.
    private void lid(boolean up) {
        open = up;
        var world = mage.level();
        var pos = chest.getBlockPos();
        if (!world.hasChunkAt(pos) || world.getBlockEntity(pos) != chest || ChestBlockEntity.getOpenCount(world, pos) > 0) return;
        world.blockEvent(pos, Blocks.CHEST, 1, up ? 1 : 0);
        world.playSound(null, pos, up ? SoundEvents.CHEST_OPEN : SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, .5F, 1);
    }

    @Override public void stop() {
        if (!active()) return;
        if (open) lid(false);
        mage.getNavigation().stop();
        nextScan = mage.tickCount + 40;
        mimic = null;
        chest = null;
        reach = 0;
    }
}
