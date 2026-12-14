package com.mak.frieren.entity;

import com.mak.frieren.config.FrierenConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.Vec3;

/** A disguised cave creature, never a replacement for a world container. */
public final class CofferMimic extends PathfinderMob {
    public static final int MAX_HEALTH = 8;
    private static final EntityDataAccessor<Boolean> OPEN = SynchedEntityData.defineId(CofferMimic.class, EntityDataSerializers.BOOLEAN);
    private FrierenEntity captive;
    private int cooldown;
    private int holdTicks;
    private MobEffectInstance blindness;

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
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor world, net.minecraft.world.DifficultyInstance difficulty,
                                                   MobSpawnType reason, SpawnGroupData group) {
        var data = super.finalizeSpawn(world, difficulty, reason, group);
        if (reason == MobSpawnType.SPAWN_EGG || reason == MobSpawnType.STRUCTURE || reason == MobSpawnType.DISPENSER)
            setPersistenceRequired();
        return data;
    }

    @Override protected boolean shouldDespawnInPeaceful() { return !isPersistenceRequired(); }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        // Existing mimics may have the old default cached in their saved attributes.
        var hp = getAttribute(Attributes.MAX_HEALTH);
        if (hp != null && hp.getBaseValue() == 16) {
            hp.setBaseValue(MAX_HEALTH);
            setHealth(Math.min(getHealth(), getMaxHealth()));
        }
    }

    // Keep gravity when the floor is removed, but never slide or bounce like a mob.
    @Override public boolean isPushable() { return false; }
    @Override public boolean isPushedByFluid() { return false; }
    @Override public PushReaction getPistonPushReaction() { return PushReaction.IGNORE; }
    @Override public void knockback(double strength, double x, double z) {}
    @Override public void push(double x, double y, double z) {}
    @Override public void setDeltaMovement(Vec3 velocity) {
        super.setDeltaMovement(new Vec3(0, Math.min(velocity.y, 0), 0));
    }
    @Override public void move(MoverType type, Vec3 movement) {
        if (type == MoverType.SELF) super.move(type, new Vec3(0, Math.min(movement.y, 0), 0));
    }
    public boolean open() { return entityData.get(OPEN); }
    public boolean disguised() { return cooldown == 0 && !open() && !isVehicle(); }
    boolean holds(FrierenEntity mage) { return mage == captive; }

    boolean catchMage(FrierenEntity mage) {
        if (!disguised() || mage.recognizesMimic(this)) return false;
        captive = mage;
        entityData.set(OPEN, true);
        playSound(SoundEvents.CHEST_OPEN, .8F, .7F);
        return true;
    }

    void release() {
        if (isVehicle()) { ejectPassengers(); return; }
        captive = null;
        holdTicks = 0;
        cooldown = 600;
        entityData.set(OPEN, false);
        playSound(SoundEvents.CHEST_CLOSE, .8F, .8F);
    }

    @Override public boolean shouldRiderSit() { return false; }

    @Override protected boolean canAddPassenger(Entity passenger) {
        return passenger instanceof Player && disguised() && super.canAddPassenger(passenger);
    }

    @Override public Vec3 getPassengerRidingPosition(Entity passenger) {
        return position().add(passenger.getVehicleAttachmentPoint(this));
    }

    @Override public Vec3 getDismountLocationForPassenger(LivingEntity rider) {
        for (var side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            var next = blockPosition().relative(side);
            if (!level().hasChunkAt(next) || !level().getWorldBorder().isWithinBounds(next)
                    || !level().getBlockState(next.below()).isFaceSturdy(level(), next.below(), net.minecraft.core.Direction.UP)
                    || !level().getFluidState(next).isEmpty()) continue;
            Vec3 point = Vec3.atBottomCenterOf(next);
            if (level().noCollision(rider, rider.getDimensions(Pose.STANDING).makeBoundingBox(point))) return point;
        }
        return position();
    }

    @Override protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        if (!level().isClientSide() && !isVehicle()) {
            if (passenger instanceof Player player && ownsBlindness(player)) player.removeEffect(MobEffects.BLINDNESS);
            blindness = null;
            release();
        }
    }

    // Vanilla merges effects in-place. Leave an existing or subsequently upgraded effect alone.
    private boolean ownsBlindness(Player player) {
        return blindness != null && player.getEffect(MobEffects.BLINDNESS) == blindness
                && blindness.getAmplifier() == 0 && !blindness.isInfiniteDuration()
                && !blindness.isVisible() && blindness.getDuration() <= 40;
    }

    private void blind(Player player) {
        if (player.hasEffect(MobEffects.BLINDNESS) && (!ownsBlindness(player) || blindness.getDuration() > 25)) return;
        if (player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, false, false, true), this))
            blindness = player.getEffect(MobEffects.BLINDNESS);
    }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide()) return;
        if (isVehicle()) {
            if (--holdTicks <= 0 || !isAlive() || !getFirstPassenger().isAlive()) release();
            else if (getFirstPassenger() instanceof Player player) blind(player);
            return;
        }
        if (cooldown > 0) cooldown--;
        if (captive != null && (!captive.isAlive() || !captive.isSwallowed() || captive.level() != level())) release();
        if (captive == null && open() && cooldown <= 580) entityData.set(OPEN, false);
    }

    @Override public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!level().isClientSide() && !player.isSpectator()) {
            if (captive != null || isVehicle()) release();
            else if (disguised()) {
                if (player.isPassenger() || !player.isAlive() || !level().noCollision(player,
                        player.getDimensions(Pose.STANDING).makeBoundingBox(position())) || !player.startRiding(this))
                    return InteractionResult.FAIL;
                holdTicks = 200;
                blind(player);
                cooldown = 600;
                entityData.set(OPEN, true);
                playSound(SoundEvents.GENERIC_EAT, .9F, .7F);
                if (level().getDifficulty() != Difficulty.PEACEFUL) player.hurt(damageSources().mobAttack(this), 2);
            }
        }
        return InteractionResult.sidedSuccess(level().isClientSide());
    }

    @Override public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && (captive != null || isVehicle())) release();
        return hurt;
    }
}
