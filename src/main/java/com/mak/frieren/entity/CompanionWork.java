package com.mak.frieren.entity;

import com.mak.frieren.event.FrierenEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.util.TriState;

import java.util.EnumSet;

/** A short-lived order. Never holds inventory: cancellation needs no refund. */
final class CompanionWork extends Goal {
    private final FrierenEntity mage;
    private record Order(ServerPlayer owner, BlockEntity block, ItemStack main, ItemStack off, int deadline) {}
    private Order order;
    private int reaching;

    CompanionWork(FrierenEntity mage) {
        this.mage = mage;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    boolean pending() { return order != null; }
    boolean cooking() { return order != null && order.block instanceof FurnaceBlockEntity; }
    void cancel() {
        if (order != null) mage.getNavigation().stop();
        order = null;
        reaching = 0;
    }

    private boolean ready(ServerPlayer player) {
        return player.isAlive() && !player.isRemoved() && !player.isSpectator() && player.mayBuild()
                && player.getUUID().equals(mage.ownerUuid()) && player.level() == mage.level()
                && player.containerMenu == player.inventoryMenu && mage.distanceToSqr(player) < 144
                && !FrierenEvents.isDowned(player.getUUID()) && mage.isAlive() && !mage.isNoAi()
                && !mage.isFlying() && !mage.isKneeling() && !mage.isSwallowed() && !mage.isPassenger()
                && mage.combatTarget() == null && mage.riteTargetPos() == null && !mage.isOnFire()
                && mage.testPose() == FrierenEntity.TestPose.OFF;
    }

    private static BlockHitResult target(ServerPlayer p) {
        return p.pick(Math.min(6, p.blockInteractionRange()), 1, false) instanceof BlockHitResult h
                && h.getType() == HitResult.Type.BLOCK ? h : null;
    }

    boolean request(ServerPlayer player, boolean cook) {
        if (!player.getUUID().equals(mage.ownerUuid())) return false;
        if (pending() || !ready(player)) return report(player, "busy");
        var hit = target(player);
        if (hit == null) return report(player, cook ? "aim_furnace" : "aim_chest");
        BlockPos pos = hit.getBlockPos();
        var level = player.serverLevel();
        var block = level.getBlockEntity(pos);
        if (cook ? !(block instanceof FurnaceBlockEntity && level.getBlockState(pos).is(Blocks.FURNACE))
                : !(block instanceof ChestBlockEntity && level.getBlockState(pos).is(Blocks.CHEST))) {
            return report(player, cook ? "aim_furnace" : "aim_chest");
        }
        if (!level.mayInteract(player, pos)) return report(player, "blocked");
        mage.interruptSleep();
        order = new Order(player, block, player.getMainHandItem().copy(), player.getOffhandItem().copy(), mage.tickCount + 160);
        return true;
    }

    private boolean report(ServerPlayer player, String key) {
        mage.sayKeyToChat(player, "frieren.work." + key);
        return false;
    }

    @Override public boolean canUse() { return pending(); }
    @Override public boolean requiresUpdateEveryTick() { return true; }
    @Override public void stop() { cancel(); }

    boolean valid() {
        if (order == null || !ready(order.owner) || mage.tickCount >= order.deadline) return false;
        var p = order.owner;
        var pos = order.block.getBlockPos();
        return mage.level().hasChunkAt(pos) && !order.block.isRemoved() && mage.level().getBlockEntity(pos) == order.block
                && p.canInteractWithBlock(pos, 0) && p.level().mayInteract(p, pos)
                && ItemStack.matches(order.main, p.getMainHandItem()) && ItemStack.matches(order.off, p.getOffhandItem());
    }

    void interrupt() {
        if (order != null && !order.owner.isRemoved()) report(order.owner, "cancel");
        cancel();
    }

    @Override public void tick() {
        if (!valid()) { interrupt(); return; }
        BlockPos pos = order.block.getBlockPos();
        var p = order.owner;
        var center = pos.getCenter();
        var ray = mage.level().clip(new ClipContext(mage.getEyePosition(), center,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mage));
        mage.getLookControl().setLookAt(center.x, center.y, center.z, 40, 35);
        if (!mage.onGround()) return;
        if (mage.getEyePosition().distanceToSqr(center) > 3.4 || ray.getType() != HitResult.Type.BLOCK
                || !ray.getBlockPos().equals(pos)) {
            reaching = 0;
            if (mage.tickCount % 10 == 0) {
                // GroundPathNavigation redirects a solid furnace to its top. Aim for a standing space instead.
                var spaces = new java.util.HashSet<BlockPos>();
                for (var side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                    BlockPos near = pos.relative(side);
                    spaces.add(near);
                    spaces.add(near.below());
                }
                var path = mage.getNavigation().createPath(spaces, 0);
                if (path == null || !path.canReach()) return;
                mage.getNavigation().moveTo(path, 1.05);
            }
            return;
        }
        mage.getNavigation().stop();
        if (reaching++ == 0) mage.reachFor(ray.getLocation());
        if (reaching < 9) return;
        var hit = target(p);
        if (hit == null || !hit.getBlockPos().equals(pos)) { interrupt(); return; }
        var event = CommonHooks.onRightClickBlock(p, InteractionHand.MAIN_HAND, pos, hit);
        if (event.isCanceled() || event.getUseBlock() == TriState.FALSE || !valid()) { interrupt(); return; }
        if (order.block instanceof FurnaceBlockEntity furnace) {
            report(p, loadFurnace(p, furnace));
        } else {
            // Vanilla handles double chests, cats, locks, loot, piglins, lid and closing.
            p.level().getBlockState(pos).useWithoutItem(p.level(), p, hit);
            report(p, p.containerMenu == p.inventoryMenu ? "blocked" : "opened");
        }
        cancel();
    }

    private static String loadFurnace(ServerPlayer p, FurnaceBlockEntity furnace) {
        if (!furnace.canOpen(p) || !furnace.stillValid(p)) return "blocked";
        if (!furnace.getItem(0).isEmpty() || !furnace.getItem(2).isEmpty()) return "occupied";
        ItemStack input = p.getMainHandItem(), fuel = p.getOffhandItem();
        if (input.isEmpty() || !furnace.canPlaceItem(0, input)
                || p.serverLevel().getRecipeManager().getRecipeFor(RecipeType.SMELTING,
                new SingleRecipeInput(input.copyWithCount(1)), p.level()).isEmpty()) return "input";
        boolean lit = furnace.getBlockState().getValue(net.minecraft.world.level.block.FurnaceBlock.LIT);
        boolean supply = !lit && furnace.getItem(1).isEmpty();
        ItemStack heat = supply ? fuel : furnace.getItem(1);
        if (!lit && (heat.getBurnTime(RecipeType.SMELTING) <= 0 || !furnace.canPlaceItem(1, heat))) return "fuel";
        // Both validations precede both transfers, on the same server tick. Vanilla cooks and awards XP.
        if (supply) furnace.setItem(1, fuel.split(1));
        furnace.setItem(0, input.split(1));
        furnace.setChanged();
        p.getInventory().setChanged();
        return "cooking";
    }
}
