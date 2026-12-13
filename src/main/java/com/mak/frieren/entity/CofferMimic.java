package com.mak.frieren.entity;

import com.mak.frieren.config.FrierenConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;

/** A disguised cave creature, never a replacement for a world container. */
public final class CofferMimic extends PathfinderMob {
    private static final EntityDataAccessor<Boolean> OPEN = SynchedEntityData.defineId(CofferMimic.class, EntityDataSerializers.BOOLEAN);
    private FrierenEntity captive;
    private int cooldown;

    public CofferMimic(EntityType<? extends CofferMimic> type, Level level) {
        super(type, level);
        xpReward = 4;
    }

    public static boolean spawnAllowed(EntityType<CofferMimic> type, ServerLevelAccessor world, MobSpawnType reason,
                                       BlockPos pos, RandomSource random) {
        return FrierenConfig.mimics() && world.getDifficulty() != Difficulty.PEACEFUL && pos.getY() < 40
                && !world.canSeeSky(pos) && Monster.isDarkEnoughToSpawn(world, pos, random)
                && Mob.checkMobSpawnRules(type, world, reason, pos, random);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(OPEN, false);
    }
    @Override protected boolean shouldDespawnInPeaceful() { return true; }
    @Override public boolean isPushable() { return false; }
    public boolean open() { return entityData.get(OPEN); }
    public boolean disguised() { return cooldown == 0 && !open(); }
    boolean holds(FrierenEntity mage) { return mage == captive; }

    boolean catchMage(FrierenEntity mage) {
        if (!disguised()) return false;
        captive = mage;
        entityData.set(OPEN, true);
        playSound(SoundEvents.CHEST_OPEN, .8F, .7F);
        return true;
    }

    void release() {
        captive = null;
        cooldown = 600;
        entityData.set(OPEN, false);
        playSound(SoundEvents.CHEST_CLOSE, .8F, .8F);
    }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide()) return;
        if (cooldown > 0) cooldown--;
        if (captive != null && (!captive.isAlive() || !captive.isSwallowed() || captive.level() != level())) release();
        if (captive == null && open() && cooldown <= 580) entityData.set(OPEN, false);
    }

    @Override public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!level().isClientSide() && !player.isSpectator()) {
            if (captive != null) release();
            else if (disguised()) {
                cooldown = 600;
                entityData.set(OPEN, true);
                playSound(SoundEvents.GENERIC_EAT, .9F, .7F);
                player.hurt(damageSources().mobAttack(this), 2);
            }
        }
        return InteractionResult.sidedSuccess(level().isClientSide());
    }

    @Override public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && captive != null) release();
        return hurt;
    }
}
