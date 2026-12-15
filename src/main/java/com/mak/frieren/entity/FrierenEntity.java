package com.mak.frieren.entity;

import com.mak.frieren.ai.Dialogue;
import com.mak.frieren.ai.FrierenAi;
import com.mak.frieren.ai.Intent;
import com.mak.frieren.ai.Mind;
import com.mak.frieren.ai.Personality;
import com.mak.frieren.ai.SpellJudgment;
import com.mak.frieren.FrierenMod;
import com.mak.frieren.compat.Compat;
import com.mak.frieren.compat.DefenseMagic;
import com.mak.frieren.event.FrierenEvents;
import com.mak.frieren.config.FrierenConfig;
import com.mak.frieren.config.StaffSpellConfig;
import com.mak.frieren.util.FrierenLang;
import com.mak.frieren.util.FrierenText;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The companion herself.
 *
 * She is not a pet: she has an owner, a mood, a memory of the dead, and a
 * habit of talking about all three. Most of her intelligence lives in
 * {@link Mind}; this class is her body and her bookkeeping.
 */
public class FrierenEntity extends PathfinderMob {

    /** Visual states forced by /frieren pose for inspection; OFF restores the AI. */
    public enum TestPose {
        OFF, STAND, SIT, CAST, FLY, WALK
    }

    private static final EntityDataAccessor<Boolean> KNEELING =
            SynchedEntityData.defineId(FrierenEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<org.joml.Vector3f> CONTACT =
            SynchedEntityData.defineId(FrierenEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Integer> CONTACT_STAMP =
            SynchedEntityData.defineId(FrierenEntity.class, EntityDataSerializers.INT);
    private int contactStart = -100, nextCuriosity;

    public Vec3 contactPoint() {
        var p = entityData.get(CONTACT);
        return new Vec3(p.x, p.y, p.z);
    }

    public int contactAge() { return tickCount - contactStart; }

    void reachFor(Vec3 point) {
        if (hasStaffOut() || isSleeping() || isFlying() || isKneeling() || combatTarget() != null) return;
        contactStart = tickCount;
        entityData.set(CONTACT, point.toVector3f());
        entityData.set(CONTACT_STAMP, entityData.get(CONTACT_STAMP) + 1);
    }

    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (CONTACT_STAMP.equals(key) && level().isClientSide()) contactStart = tickCount;
    }

    private void noticeNearby() {
        if (tickCount < nextCuriosity || contactAge() < 18 || !onGround() || hasStaffOut()
                || !getNavigation().isDone() || isPassenger() || owner() == null) return;
        nextCuriosity = tickCount + 20;
        var animals = level().getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class,
                getBoundingBox().inflate(1.2), a -> a.isAlive() && !a.isSleeping() && hasLineOfSight(a));
        Vec3 point = null;
        for (var animal : animals) {
            var near = animal.getBoundingBox().getCenter();
            var toward = position().subtract(near).multiply(1, 0, 1).normalize();
            var p = new Vec3(near.x, animal.getY() + animal.getBbHeight() * .84, near.z)
                    .add(toward.scale(animal.getBbWidth() * .48));
            if (p.distanceToSqr(position().add(0, .92, 0)) < 1.0) { point = p; break; }
        }
        if (point == null) {
            for (var pos : BlockPos.betweenClosed(blockPosition().offset(-1,0,-1),blockPosition().offset(1,1,1))) {
                if (!level().getBlockState(pos).is(net.minecraft.tags.BlockTags.FLOWERS)) continue;
                var p = pos.getCenter().add(0,.16,0);
                if (p.distanceToSqr(position().add(0,.92,0)) > 1.12) continue;
                var ray = level().clip(new net.minecraft.world.level.ClipContext(getEyePosition(),p,
                        net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,this));
                if (ray.getType() == net.minecraft.world.phys.HitResult.Type.MISS) { point = p; break; }
            }
        }
        if (point == null) return;
        getLookControl().setLookAt(point.x,point.y,point.z,45,35);
        reachFor(point);
        nextCuriosity = tickCount + 120;
    }
    /** Debug visual state set by /frieren pose; OFF returns control to the AI. */
    private static final EntityDataAccessor<Integer> TEST_POSE =
            SynchedEntityData.defineId(FrierenEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> TEST_YAW =
            SynchedEntityData.defineId(FrierenEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> INTENT_ORDINAL =
            SynchedEntityData.defineId(FrierenEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> COMPANION_NAME =
            SynchedEntityData.defineId(FrierenEntity.class, EntityDataSerializers.STRING);

    /** What she is saying right now — drawn above her head as a speech bubble. */
    private static final EntityDataAccessor<String> SPEECH =
            SynchedEntityData.defineId(FrierenEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> SPEECH_STAMP =
            SynchedEntityData.defineId(FrierenEntity.class, EntityDataSerializers.INT);
    /** Staff state: out during a fight, gone the rest of the time. */
    private static final EntityDataAccessor<Boolean> STAFF_OUT =
            SynchedEntityData.defineId(FrierenEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> STAFF_STAMP =
            SynchedEntityData.defineId(FrierenEntity.class, EntityDataSerializers.INT);

    /** Airborne flag, synced: the renderer needs it for the flying pose. */
    private static final EntityDataAccessor<Boolean> FLYING =
            SynchedEntityData.defineId(FrierenEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DEFENDING =
            SynchedEntityData.defineId(FrierenEntity.class, EntityDataSerializers.BOOLEAN);
    private Entity barrier;
    private long nextBarrierTick;

    /** Bumped on every cast; the client turns it into a short pose timer. */
    private static final EntityDataAccessor<Integer> CASTING_STAMP =
            SynchedEntityData.defineId(FrierenEntity.class, EntityDataSerializers.INT);

    /** The exact point the beam must reach, synced so the client can draw it. */
    private static final EntityDataAccessor<org.joml.Vector3f> BEAM_AIM =
            SynchedEntityData.defineId(FrierenEntity.class, EntityDataSerializers.VECTOR3);

    private int speechCounter;
    private int clientSpeechStamp = -1;
    private int clientSpeechUntil;
    private int speechQueueTicks;
    private java.util.ArrayDeque<Speech> speechQueue = new java.util.ArrayDeque<>();

    private final Personality personality = new Personality();
    private final Set<UUID> rememberedSouls = new HashSet<>();
    private final Set<String> discussed = new HashSet<>();
    private final List<String> history = new ArrayList<>();

    @Nullable
    private UUID ownerUuid;
    @Nullable
    private BlockPos riteTargetPos;
    private int riteTicks;
    private int soulCooldown;
    private int talkCooldown = 200;
    private int mobChatCooldown;
    private java.util.UUID mobChatLast;
    private int spellCooldown;
    private int healCooldown;
    private int kneelTicks;
    int nextBedSearch;
    boolean goingToBed;
    /** Yaw captured when a test pose starts, so inspection poses do not turn. */
    private float poseTestYaw = Float.NaN;
    private int lastDay = -1;
    private int followOffsetSide;
    /** True while the rite in progress is the one for her own companion. */
    private boolean riteForOwner;

    /** She has opinions about chests. The chests have teeth. */
    private CompanionWork work;
    private TreasureGoal treasure;
    private int mimicCooldown;
    private static final EntityDataAccessor<Integer> CAUGHT =
            SynchedEntityData.defineId(FrierenEntity.class, EntityDataSerializers.INT);
    @Nullable
    private UUID swallowedBy;
    private int swallowedTicks;
    private boolean staying;
    private int demonCooldown;
    private enum Footwork { HOLD, APPROACH, RETREAT }
    private Footwork footwork = Footwork.HOLD;
    private int nextCombatPath;
    private int pathClearCooldown;

    /** Last aimed point, kept on the client so the addon's beam follows the real target. */
    private Vec3 beamAim;
    private LivingEntity pendingCast;

    /**
     * Shots in the air. The beam is drawn the instant she casts, so the damage
     * waits for it to arrive — otherwise the mob loses health from a shot that is
     * still travelling, which reads as the hit landing before the beam.
     */
    private static final double BEAM_SPEED = 1.6D;
    private final java.util.List<PendingHit> pendingHits = new java.util.ArrayList<>();

    private static final class PendingHit {
        final LivingEntity target;
        final Vec3 aim;
        int ticksLeft;

        PendingHit(LivingEntity target, Vec3 aim, int ticksLeft) {
            this.target = target;
            this.aim = aim;
            this.ticksLeft = ticksLeft;
        }
    }
    private LivingEntity focus;
    private int interceptedMobId = -1;
    private int interceptedUntil;
    private int targetLockTicks;
    private int lastFaceTick = -100;
    private int aimLockTicks;
    private float aimYaw;
    private float aimPitch;
    private int flightTicks;
    private int lastLandingTick = -1000;
    private int flightCooldown;
    private double flightSpeed;
    private Vec3 flightTarget;
    private LivingEntity flightEnemy;

    public FrierenEntity(EntityType<? extends FrierenEntity> type, Level level) {
        super(type, level);
        // Vanilla levels the head on every AI tick. Combat uses a stepped
        // controller, so it needs the previous pitch to reach a high/low target.
        this.lookControl = new net.minecraft.world.entity.ai.control.LookControl(this) {
            @Override protected boolean resetXRotOnTick() {
                return combatTarget() == null;
            }
        };
        // Vanilla turns the body up to 90 degrees towards a path node each tick.
        // Keep its jump and speed handling, but walk sideways/backwards relative to aim.
        this.moveControl = new net.minecraft.world.entity.ai.control.MoveControl(this) {
            @Override public void tick() {
                boolean steering = hasWanted() || operation == Operation.JUMPING;
                float facing = mob.getYRot();
                double dx = wantedX - mob.getX(), dz = wantedZ - mob.getZ();
                super.tick();
                if (footwork == Footwork.HOLD) return;
                mob.setXxa(0);
                if (!steering) return;
                mob.setYRot(facing);
                double length = Math.hypot(dx, dz);
                if (length < 1.0e-4) { mob.setZza(0); return; }
                double yaw = Math.toRadians(facing);
                double scale = mob.getSpeed() / length;
                mob.setXxa((float)((dx * Math.cos(yaw) + dz * Math.sin(yaw)) * scale));
                mob.setZza((float)((dz * Math.cos(yaw) - dx * Math.sin(yaw)) * scale));
            }
        };
        this.setPersistenceRequired();
        this.xpReward = 0;
        this.followOffsetSide = this.random.nextInt(2) == 0 ? 1 : -1;
        if (this.getAttribute(Attributes.FOLLOW_RANGE) != null) {
            this.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(40.0D);
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        // Speed is tied to her height: she is roughly 1.35 blocks tall against the
        // player's 1.8, so she walks at about three quarters of a human's pace and
        // has to step up rather than stride over a block.
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 40.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.21D)
                .add(Attributes.FOLLOW_RANGE, 40.0D)
                .add(Attributes.ATTACK_DAMAGE, 4.0D)
                .add(Attributes.ARMOR, 2.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.3D)
                .add(Attributes.STEP_HEIGHT, 0.6D);
    }

    // ---------------------------------------------------------------- data

    private static final EntityDataAccessor<String> OUTFIT = SynchedEntityData.defineId(FrierenEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Long> BLOOM_START = SynchedEntityData.defineId(FrierenEntity.class, EntityDataSerializers.LONG);
    private boolean seasonalOutfit = true;
    private Outfit requestedOutfit;
    private Outfit.Season observedSeason;

    public Outfit outfit() { return Outfit.parse(entityData.get(OUTFIT)); }
    public boolean seasonalOutfit() { return seasonalOutfit; }
    public boolean chooseOutfit(Outfit choice, boolean auto) {
        if (level().isClientSide || entityData.get(BLOOM_START)>=0) return false;
        var current = auto ? Outfit.currentSeason(level()) : null;
        if (auto && current == null) return false;
        seasonalOutfit = auto;
        observedSeason = current;
        requestedOutfit = auto ? current.clothes : choice;
        return true;
    }

    private void tickOutfit() {
        long start = entityData.get(BLOOM_START);
        long age = level().getGameTime()-start;
        if (level().isClientSide) {
            if (start>=0 && age>=0 && age<Outfit.PETAL_TICKS) Outfit.petals(this,(int)age);
            return;
        }
        if (start<0 && seasonalOutfit && (tickCount==1 || tickCount%100==0)) {
            observedSeason = Outfit.currentSeason(level());
            requestedOutfit = observedSeason == null ? null : observedSeason.clothes;
        }
        if (start<0 && (requestedOutfit==null || requestedOutfit==outfit())) return;
        if (isSleeping() || isSwallowed() || isFlying() || combatTarget()!=null || !isAlive() || isCastingNow() || isDefending()) {
            if (start>=0) entityData.set(BLOOM_START,-1L);
            return;
        }
        if (start<0) {
            if (!onGround()) return;
            if (seasonalOutfit && Outfit.currentSeason(level()) != observedSeason) {
                requestedOutfit = null;
                return;
            }
            entityData.set(BLOOM_START,level().getGameTime());
            playSound(net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME, .75F, 1.3F);
        } else {
            if (age>=18 && requestedOutfit!=null) {
                entityData.set(OUTFIT,requestedOutfit.name());
                requestedOutfit=null;
                Player companion = owner();
                if (seasonalOutfit && observedSeason != null && companion != null && distanceToSqr(companion)<144
                        && speechQueue.isEmpty() && speechQueueTicks==0 && talkCooldown<=0) {
                    FrierenAi.replyAmbient(this,companion,"Ты только что сменила наряд по сезону. Коротко прокомментируй свой выбор.",observedSeason.line());
                    talkCooldown = 200;
                }
            }
            if (age>=Outfit.PETAL_TICKS || age<0) entityData.set(BLOOM_START,-1L);
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(KNEELING, false);
        b.define(CAUGHT, -1);
        b.define(CONTACT, new org.joml.Vector3f());
        b.define(CONTACT_STAMP, 0);
        b.define(TEST_POSE, TestPose.OFF.ordinal());
        b.define(TEST_YAW, 0.0F);
        b.define(INTENT_ORDINAL, Intent.IDLE.ordinal());
        b.define(COMPANION_NAME, "traveler");
        b.define(SPEECH, "");
        b.define(SPEECH_STAMP, 0);
        b.define(CASTING_STAMP, 0);
        b.define(BEAM_AIM, new org.joml.Vector3f());
        b.define(FLYING, false);
        b.define(DEFENDING, false);
        b.define(STAFF_OUT, false);
        b.define(STAFF_STAMP, 0);
        b.define(OUTFIT, Outfit.CUSTOM.name());
        b.define(BLOOM_START, -1L);
    }

    /** Pose forced by the test command; never persisted. */
    public TestPose testPose() {
        TestPose[] all = TestPose.values();
        int i = this.entityData.get(TEST_POSE);
        return all[Mth.clamp(i, 0, all.length - 1)];
    }

    public void setTestPose(TestPose pose) {
        if (pose == null) pose = TestPose.OFF;
        this.entityData.set(TEST_POSE, pose.ordinal());
        if (pose != TestPose.OFF) {
            interruptSleep();
            dismissBarrier();
            landIfFlying();
            // Freeze the inspection pose. Goal selectors still run inside
            // super.tick(), so the yaw is re-applied every tick below.
            poseTestYaw = this.getYRot();
            this.entityData.set(TEST_YAW, poseTestYaw);
            this.yBodyRot = this.yBodyRotO = poseTestYaw;
            this.setYHeadRot(poseTestYaw);
            this.setXRot(0.0F);
            this.getNavigation().stop();
            Vec3 d = this.getDeltaMovement();
            this.setDeltaMovement(0.0D, d.y, 0.0D);
        } else {
            poseTestYaw = Float.NaN;
        }
        // Cast/fly are staff poses: show the staff so the pose can be judged.
        if (pose == TestPose.CAST || pose == TestPose.FLY) {
            if (!hasStaffOut()) {
                this.entityData.set(STAFF_OUT, true);
                this.entityData.set(STAFF_STAMP, ++staffCounter);
            }
            this.setItemInHand(InteractionHand.MAIN_HAND,
                    new net.minecraft.world.item.ItemStack(com.mak.frieren.item.FrierenItems.STAFF.get()));
        }
    }

    /** A safe phase for the model when a cast is forced by the test command. */
    public float visualCastPhase() {
        TestPose test = testPose();
        return test == TestPose.CAST ? 1.0F : test == TestPose.OFF && !isKneeling() && !isSleeping() ? castPose() : 0;
    }

    public boolean isKneeling() {
        return this.entityData.get(KNEELING);
    }

    public void setKneeling(boolean v) {
        boolean was = isKneeling();
        this.entityData.set(KNEELING, v);
        if (v && !was) {
            dismissBarrier();
            // The goal selector runs inside super.tick(), before our kneeling
            // branch, so stopping here is what actually kills the old path.
            this.getNavigation().stop();
            Vec3 d = this.getDeltaMovement();
            this.setDeltaMovement(0.0D, d.y, 0.0D);
        }
    }

    /**
     * A sitting companion cannot be pushed along by a leftover path. This is
     * checked inside LivingEntity.travel(), after goal selection, so even a goal
     * that starts during the same tick cannot walk her while she is seated.
     */
    @Override
    protected boolean isImmobile() {
        return isSleeping() || isKneeling() || testPose() == FrierenEntity.TestPose.SIT
                || super.isImmobile();
    }

    public Intent intent() {
        int o = this.entityData.get(INTENT_ORDINAL);
        Intent[] all = Intent.values();
        return all[Mth.clamp(o, 0, all.length - 1)];
    }

    public void setIntent(Intent i) {
        this.entityData.set(INTENT_ORDINAL, i.ordinal());
    }

    public String companionName() {
        return this.entityData.get(COMPANION_NAME);
    }

    public void setCompanionName(String name) {
        this.entityData.set(COMPANION_NAME, name);
    }

    public Personality personality() {
        return personality;
    }

    public boolean rememberedSoul(UUID id) {
        return rememberedSouls.contains(id);
    }

    public void rememberSoul(UUID id) {
        if (rememberedSouls.size() > 256) {
            rememberedSouls.clear();
        }
        rememberedSouls.add(id);
    }

    @Nullable
    public BlockPos riteTargetPos() {
        return riteTargetPos;
    }

    /** Sends her to a spot to perform the rite, whatever else she was doing. */
    public void beginRiteAt(BlockPos pos, int ticks, boolean forOwner) {
        this.riteTargetPos = pos;
        this.riteTicks = ticks;
        this.riteForOwner = forOwner;
        this.soulCooldown = FrierenConfig.soulCooldown();
    }

    /**
     * You died. She was there, so she walks to where you fell and does for you
     * what she does for everyone else — and then waits for you to come back.
     */
    /** Drops a rite that should not have started — used when a death was cancelled. */
    public void cancelRite() {
        this.riteTargetPos = null;
        if (personality.mood() == Personality.Mood.GRIEVING) {
            personality.setMood(Personality.Mood.CALM, 200);
        }
    }

    public void onOwnerDied(Player player) {
        personality.adjustAffinity(-6);
        personality.setMood(Personality.Mood.GRIEVING, 6000);
        beginRiteAt(player.blockPosition(), 80, true);
        say("frieren.line.ownerDeath");
    }

    @Nullable
    public UUID ownerUuid() {
        return ownerUuid;
    }

    public void setOwnerUuid(@Nullable UUID id) {
        this.ownerUuid = id;
    }

    @Nullable
    public Player owner() {
        if (ownerUuid == null || !(this.level() instanceof ServerLevel sl)) return null;
        return sl.getServer().getPlayerList().getPlayer(ownerUuid);
    }

    public boolean needsRescue() {
        Player player = owner();
        return player != null && player.isAlive() && player.level() == level()
                && FrierenEvents.isDowned(player.getUUID());
    }

    // ---------------------------------------------------------------- goals

    @Override
    protected void registerGoals() {
        if (getNavigation() instanceof net.minecraft.world.entity.ai.navigation.GroundPathNavigation ground) {
            ground.setCanOpenDoors(true);
            goalSelector.addGoal(0, new CompanionDoorGoal(this));
        }
        this.goalSelector.addGoal(0, new FloatGoal(this));
        work = new CompanionWork(this);
        this.goalSelector.addGoal(1, work);
        treasure = new TreasureGoal(this);
        this.goalSelector.addGoal(1, treasure);
        this.goalSelector.addGoal(1, new CompanionBedGoal(this));
        this.goalSelector.addGoal(2, new CompanionFollowGoal(this));
        this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 10.0F) {
            @Override
            public boolean canUse() {
                return combatTarget() == null && super.canUse();
            }
        });
        this.goalSelector.addGoal(8, new WaterAvoidingRandomStrollGoal(this, 0.7D) {
            private boolean freeToWalk() {
                return combatTarget() == null && !isStaying() && !isFlying() && !isKneeling()
                        && !needsRescue() && riteTargetPos == null && testPose() == TestPose.OFF;
            }
            @Override public boolean canUse() { return freeToWalk() && super.canUse(); }
            @Override public boolean canContinueToUse() { return freeToWalk() && super.canContinueToUse(); }
        });
    }

    // ---------------------------------------------------------------- tick

    @Override
    public void tick() {
        if (!level().isClientSide() && footwork != Footwork.HOLD
                && (combatTarget() == null || needsRescue() || isStaying() || isKneeling()
                || isSwallowed() || isFlying() || testPose() != TestPose.OFF)) stopFootwork();
        super.tick();
        personality.tick();
        tickOutfit();

        if (aimLockTicks > 0) {
            aimLockTicks--;
            this.setYRot(aimYaw);
            this.setYHeadRot(aimYaw);
            this.setXRot(aimPitch);
        }

        if (this.level().isClientSide()) {
            clientTicks();
            return;
        }

        // Hits that were fired earlier and have now reached their target.
        if (!pendingHits.isEmpty()) {
            for (java.util.Iterator<PendingHit> it = pendingHits.iterator(); it.hasNext(); ) {
                PendingHit hit = it.next();
                if (--hit.ticksLeft > 0) continue;
                it.remove();
                if (canEngage(hit.target) && hasLineOfSight(hit.target)) strike(hit.target, hit.aim);
            }
        }

        personality.slowTick(this.level().isNight());

        if (soulCooldown > 0) soulCooldown--;
        if (this.tickCount % 10 == 0) {
            if (targetLockTicks > 0) targetLockTicks -= 10;
            if (!isSwallowed() && !isKneeling() && testPose() == TestPose.OFF) updateTargeting();
        }


        if (spellCooldown > 0) spellCooldown--;
        if (talkCooldown > 0) talkCooldown--;
        if (speechQueueTicks > 0) speechQueueTicks--;
        flushSpeech();
        if (mobChatCooldown > 0) mobChatCooldown--;
        if (mimicCooldown > 0) mimicCooldown--;
        if (demonCooldown > 0) demonCooldown--;
        if (flightCooldown > 0) flightCooldown--;
        if (healCooldown > 0) healCooldown--;
        if (pathClearCooldown > 0) pathClearCooldown--;

        if (work.pending() && !work.valid()) work.interrupt();
        if (treasure.active() && !treasure.canContinueToUse()) treasure.stop();
        if (swallowedTicks > 0) {
            tickSwallowed();
            return;
        }
        if (testPose() != TestPose.OFF) {
            // Test poses are visual only: keep the AI from replacing them, and
            // keep the entity still so a cast/sit can be inspected from code.
            if (!Float.isNaN(poseTestYaw)) {
                this.setYRot(poseTestYaw);
                this.setYHeadRot(poseTestYaw);
                this.yBodyRot = this.yBodyRotO = poseTestYaw;
                this.setXRot(0.0F);
            }
            this.getNavigation().stop();
            Vec3 d = this.getDeltaMovement();
            this.setDeltaMovement(0.0D, d.y, 0.0D);
            updateStaff();
            return;
        }

        // Days together.
        int day = (int) (this.level().getDayTime() / 24000L);
        if (lastDay == -1) {
            lastDay = day;
        } else if (day != lastDay) {
            lastDay = day;
            personality.addDay();
            if (personality.daysTogether() % 10 == 0) {
                say("frieren.line.milestone.day", personality.daysTogether());
            }
        }

        if (isKneeling()) {
            // super.tick() already let the goal selector run this tick; cancel
            // any path it just set before returning.
            this.getNavigation().stop();
            Vec3 d = this.getDeltaMovement();
            if (d.x != 0.0D || d.z != 0.0D) {
                this.setDeltaMovement(0.0D, d.y, 0.0D);
            }
            kneelTicks--;
            if (kneelTicks <= 0) {
                setKneeling(false);
                this.setHealth(this.getMaxHealth());
            }
            setIntent(Intent.REST);
            updateStaff();
            return;
        }

        if (isSleeping()) {
            if (CompanionBedGoal.peacefulNight(this)) {
                setIntent(Intent.SLEEP);
                return;
            }
            stopSleeping();
        }
        if (goingToBed && CompanionBedGoal.peacefulNight(this)) {
            setIntent(Intent.BED);
            updateStaff();
            return;
        }
        tickDefense();
        updateStaff();
        if (work.pending()) {
            setIntent(Intent.CHEST);
            return;
        }
        if (treasure.active()) {
            setIntent(treasure.intent());
            return;
        }

        if (needsRescue()) {
            landIfFlying();
            setIntent(Intent.PROTECT);
            act(Intent.PROTECT);
            return;
        }

        // Flight: she is a mage, not a walker. Airborne beats pathfinding.
        if (isFlying()) {
            tickFlight();
            return;
        }
        if (shouldTakeOff()) {
            takeOff();
            tickFlight();
            return;
        }

        // Pause the rite while fighting; preserve its destination and remaining time.
        Intent intent = Mind.decide(this);
        if (intent == Intent.RITE) {
            runRite();
        } else {
            if (intent == Intent.COMBAT && intent() == Intent.RITE) getNavigation().stop();
            setIntent(intent);
            act(intent);
        }

        if (talkCooldown <= 0 && this.random.nextInt(600) == 0) {
            if (personality.grimoireHunger() > 70 && this.random.nextBoolean()) {
                say("frieren.line.grimoire");
            } else {
                ambientTalk();
            }
        }
    }

    @Override public void startSleeping(BlockPos pos) {
        dismissBarrier();
        super.startSleeping(pos);
        setIntent(Intent.SLEEP);
        updateStaff();
    }

    @Override public void stopSleeping() {
        super.stopSleeping();
        nextBedSearch = tickCount + 100;
        personality.rested();
        setIntent(Intent.IDLE);
    }

    public void interruptSleep() {
        if (goingToBed) {
            goingToBed = false;
            getNavigation().stop();
            nextBedSearch = tickCount + 100;
        }
        if (isSleeping()) stopSleeping();
    }

    @Override public void remove(RemovalReason reason) {
        if (treasure != null && treasure.active()) treasure.stop();
        if (work != null) work.cancel();
        if (!level().isClientSide() && reason.shouldDestroy() && isSleeping()) stopSleeping();
        super.remove(reason);
    }

    /**
     * Her own idea of a good time: she sits down, and stays down.
     * Canon Frieren sleeps through decades; a nap here is only a few seconds.
     */
    private void nap() {
        if (isKneeling() || combatTarget() != null) return;
        if (this.random.nextInt(240) != 0) return;

        setKneeling(true);
        kneelTicks = 240;
        personality.rested();
        personality.setMood(Personality.Mood.SLEEPY, 400);
        say("frieren.line.nap");
    }

    private boolean canEngage(LivingEntity target) {
        if (target == null || target == this || target instanceof Player || !target.isAlive()
                || target.level() != level() || target.isSpectator() || target.isInvulnerable()
                || isAlliedTo(target) || target.isAlliedTo(this)) return false;
        Player player = owner();
        if (player != null && (player.isAlliedTo(target) || target.isAlliedTo(player))) return false;
        if (target instanceof net.minecraft.world.entity.OwnableEntity pet && pet.getOwnerUUID() != null
                && (pet.getOwnerUUID().equals(ownerUuid) || pet.getOwnerUUID().equals(getUUID()))) return false;
        return true;
    }

    private static boolean recentlyHurtBy(LivingEntity victim, Mob mob) {
        return victim.getLastHurtByMob() == mob && victim.tickCount - victim.getLastHurtByMobTimestamp() <= 80;
    }

    /** Passive mobs only become targets when they actually threaten the party. */
    private boolean threat(Mob mob, Player player) {
        if (mob instanceof FrierenEntity || !canEngage(mob)) return false;
        if (mob.getTarget() == this || recentlyHurtBy(this, mob)
                || player != null && (mob.getTarget() == player || recentlyHurtBy(player, mob))) return true;
        if (mob instanceof net.minecraft.world.entity.NeutralMob
                || mob instanceof net.minecraft.world.entity.monster.Spider
                || mob instanceof net.minecraft.world.entity.monster.piglin.Piglin
                || mob instanceof net.minecraft.world.entity.monster.warden.Warden) return false;
        return mob instanceof Enemy;
    }

    /** Only intercept a real attack on her own player, while able to intervene. */
    public boolean canIntercept(Mob mob, Player player) {
        return player.getUUID().equals(ownerUuid) && player.level() == level() && player.isAlive()
                && !player.isSpectator() && isAlive()
                && !isSleeping() && !isSwallowed() && !isKneeling() && !isNoAi() && testPose() == TestPose.OFF
                && canEngage(mob) && mob.canAttack(this) && mob.hasLineOfSight(this);
    }

    // Redirecting aggro replaces mob.getTarget(), which would otherwise erase
    // the reason to interrupt a less urgent fight on the next scan.
    public void rememberOwnerThreat(Mob mob) {
        interceptedMobId = mob.getId();
        interceptedUntil = tickCount + 40;
    }

    private int urgency(Mob mob, Player player) {
        boolean ownerDanger = player != null && (mob.getTarget() == player || recentlyHurtBy(player, mob)
                || mob.getTarget() == this && mob.getId() == interceptedMobId && tickCount < interceptedUntil);
        boolean engaged = ownerDanger || mob.getTarget() == this || recentlyHurtBy(this, mob);
        if (mob instanceof net.minecraft.world.entity.monster.Creeper creeper
                && (creeper.getSwellDir() > 0 || creeper.isIgnited())) return 4;
        if (ownerDanger || engaged && SpellJudgment.formidable(mob)) return 3;
        if (engaged && (distanceToSqr(mob) <= 36 || mob instanceof net.minecraft.world.entity.monster.Creeper)) return 2;
        return engaged ? 1 : 0;
    }

    private void selectTarget(@Nullable Mob next) {
        stopFootwork();
        setTarget(next);
        focus = next;
        targetLockTicks = next == null ? 0 : 100;
        pendingCast = null;
        aimLockTicks = 0;
        if (next != null) noticeMob(next);
    }

    /** Reconsider urgent threats every ten ticks. A lock only protects a visible, valid target. */
    private void updateTargeting() {
        Player owner = owner();
        Mob current = combatTarget() instanceof Mob mob ? mob : null;
        boolean keep = current != null && distanceToSqr(current) <= 900 && threat(current, owner) && hasLineOfSight(current);
        Mob best = keep ? current : null;
        int rank = keep ? urgency(current, owner) : -1;
        double bestScore = keep ? threatScore(current, owner) : Double.MAX_VALUE;
        for (Mob candidate : level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(24),
                m -> m != current && distanceToSqr(m) <= 24 * 24 && threat(m, owner))) {
            int priority = urgency(candidate, owner);
            if (priority < rank) continue;
            double score = threatScore(candidate, owner);
            if (priority == rank && (score >= bestScore || best == current &&
                    (targetLockTicks > 0 || score >= bestScore - 100))) continue;
            if (!hasLineOfSight(candidate)) continue;
            bestScore = score;
            best = candidate;
            rank = priority;
        }
        if (best != current || best == null && (getTarget() != null || focus != null)) {
            if (current != null || focus != null) getNavigation().stop();
            selectTarget(best);
        }
        // Only alert the enemy she is engaging. No global entity sweep, no
        // stealing another player's fight and no waking up neutral bystanders.
        if (best instanceof Enemy && best.getTarget() == null && distanceToSqr(best) <= 256
                && !isSleeping() && !isNoAi() && best.canAttack(this) && best.hasLineOfSight(this)) {
            best.setTarget(this);
        }
    }

    /**
     * How worth attacking something is. Lower is better.
     *
     * She picks the strongest thing in reach, not the nearest: a thousand years of
     * fighting taught her that the small ones are not the problem. Distance still
     * counts, but only as a tiebreaker between targets of similar weight, and
     * anything already chewing on her owner jumps the queue.
     */
    private double threatScore(LivingEntity candidate, Player owner) {
        double score = this.distanceToSqr(candidate);
        score -= candidate.getMaxHealth() * 2.0D;
        if (owner != null && candidate instanceof Mob mob && mob.getTarget() == owner) {
            score -= 200.0D;
        }
        // Already hurt: finish it instead of starting a second fight.
        if (candidate.getHealth() < candidate.getMaxHealth() * 0.5F) score -= 40.0D;
        return score;
    }

    /**
     * A short line when a new threat is spotted. The model writes the words; the
     * fallback shelf keeps her talking when the provider is offline.
     */
    private void noticeMob(LivingEntity mob) {
        Player o = owner();
        if (o == null || mobChatCooldown > 0) return;
        // Mid-conversation she listens, she does not narrate the surroundings.
        if (talkCooldown > 0) return;
        if (mob.getUUID().equals(mobChatLast)) return;

        mobChatLast = mob.getUUID();
        mobChatCooldown = 600;

        String name = mob.getName().getString();
        String situation = "Появился враг: " + name + ". Коротко прокомментируй вслух, "
                + "как ответила бы Фрирен. Ни к кому не обращайся.";

        String fallback = com.mak.frieren.compat.Compat.isDemon(mob)
                ? "frieren.line.demon" : "frieren.line.danger";

        // Ambient: a comment on a mob must never take the single free AI slot
        // away from a question the player is about to ask.
        com.mak.frieren.ai.FrierenAi.replyAmbient(this, o, situation, fallback);
    }

    /**
     * Who she is fighting, whether or not the vanilla target system agreed.
     * Some modded mobs never become a valid target; the focus list ignores that.
     */
    public LivingEntity combatTarget() {
        LivingEntity t = getTarget();
        if (t != null && t.isAlive() && t.level() == level() && distanceToSqr(t) <= 900) return t;
        if (focus != null && focus.isAlive() && focus.level() == level() && this.distanceToSqr(focus) <= 900) return focus;
        return null;
    }

    /**
     * Our own beam, drawn from the staff tip.
     *
     * The addon's shot is fired but its renderer only draws for casts it recognises,
     * and a mob is not one of them. This is the same shape the spell has in the
     * manga: a white core with a cold halo and a ring at the mouth of the staff.
     */
    private void beamFromStaff(Vec3 aim) {
        if (!(this.level() instanceof ServerLevel level)) return;

        Vec3 from = staffTip();
        Vec3 delta = aim.subtract(from);
        double length = delta.length();
        if (length < 0.01D) return;

        Vec3 dir = delta.normalize();

        // Perpendicular axes for the ring at the staff mouth.
        Vec3 up = Math.abs(dir.y) > 0.95D ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 side = dir.cross(up).normalize();
        Vec3 upPerp = side.cross(dir).normalize();

        for (int i = 0; i < 24; i++) {
            double angle = i * Math.PI * 2.0D / 24.0D;
            Vec3 p = from.add(side.scale(Math.cos(angle) * 0.42D)).add(upPerp.scale(Math.sin(angle) * 0.42D));
            level.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 1, 0.0, 0.0, 0.0, 0.0);
        }

        for (double travelled = 0.0D; travelled < length; travelled += 0.25D) {
            Vec3 p = from.add(dir.scale(travelled));
            level.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 1, 0.02, 0.02, 0.02, 0.0);
            if (((int) (travelled * 4)) % 2 == 0) {
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.x, p.y, p.z, 1, 0.05, 0.05, 0.05, 0.0);
            }
        }

        level.sendParticles(ParticleTypes.FLASH, from.x, from.y, from.z, 1, 0.0, 0.0, 0.0, 0.0);
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, aim.x, aim.y, aim.z, 10, 0.2, 0.2, 0.2, 0.02);
    }

    /** A nearby visible threat blocking the rescue. */
    private LivingEntity nearestEnemy(double radius) {
        LivingEntity best = null;
        double bestDistance = radius * radius;

        Player player = owner();
        for (Mob candidate : this.level().getEntitiesOfClass(Mob.class, this.getBoundingBox().inflate(radius),
                e -> threat(e, player) && hasLineOfSight(e))) {
            double d = this.distanceToSqr(candidate);
            if (d < bestDistance) {
                bestDistance = d;
                best = candidate;
            }
        }
        return best;
    }

    private void act(Intent intent) {
        switch (intent) {
            case COMBAT -> {
                LivingEntity t = combatTarget();
                if (t == null) return;

                // Keep the enemy in sight the whole time, not just on the frame she
                // fires. This replaces getLookControl().setLookAt(t, 30, 30): at
                // 30° a tick the head chased the target's bobbing eye height and
                // nodded up and down for the whole fight.
                aimAt(t);

                positionForCast(t);
                // Casting no longer waits for distance: she fires while stepping back.
                if (spellCooldown <= 0) {
                    castZoltraak(t);
                }
            }
            case PROTECT -> {
                Player o = owner();
                if (o != null && Mind.ownerIsHurt(o)) {
                    healOwner(o);
                }
                // Get to them: the revive timer only counts while she is close.
                if (o != null && this.distanceToSqr(o) > 9.0D) {
                    this.getNavigation().moveTo(o, 1.25D);
                }

                // Clearing the road is not a duel: it ignores the spell cooldown and
                // the addon, and hits anything hostile close enough to slow her down.
                if (o != null && FrierenEvents.isDowned(o.getUUID())) {
                    LivingEntity blocker = nearestEnemy(12.0D);

                    if (blocker != null && pathClearCooldown <= 0) {
                        Vec3 aim = aimPoint(blocker);
                        facePoint(aim);
                        strike(blocker, aim);
                        pathClearCooldown = 15;
                    }
                }
            }
            case REST -> nap();
            case IDLE -> {
                noticeNearby();
                if (demonCooldown <= 0 && Mind.demonDiedNearby(this)) {
                    demonCooldown = 1200;
                    say("frieren.line.demon");
                } else if (soulCooldown <= 0) {
                    BlockPos p = Mind.findSoulToGuide(this);
                    if (p != null) {
                        riteTargetPos = p;
                        riteTicks = 60;
                        soulCooldown = FrierenConfig.soulCooldown();
                        personality.setMood(Personality.Mood.GRIEVING, 1200);
                        say("frieren.line.rite.start");
                    }
                }
            }
            default -> { }
        }
    }

    /**
     * Points her whole body at a spot, so anything reading her look angle agrees.
     *
     * The turn is stepped, not snapped: setting the yaw outright made the whole
     * body — and with it both arms — jump on every cast, which read as twitching.
     */
    private void facePoint(Vec3 point) {
        double dx = point.x - this.getX();
        double dy = point.y - this.getEyeY();
        double dz = point.z - this.getZ();

        float yaw = (float) (Mth.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F;
        float pitch = (float) (-(Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * (180.0D / Math.PI)));

        this.setYRot(turnToward(this.getYRot(), yaw, 9.0F));
        this.setYHeadRot(this.getYRot());
        this.setXRot(turnToward(this.getXRot(), pitch, 6.0F));

        // Without this the body keeps its old bearing while the head turns: the
        // model looks away, and the staff in her hand stays on the old line.
        this.yBodyRot = this.getYRot();

        aimYaw = this.getYRot();
        aimPitch = this.getXRot();
        aimLockTicks = 10;
    }

    /**
     * Keeps her eyes on the target every tick, on the ground and in the air.
     *
     * Small steps plus a deadzone. The old LookControl turned at 30° a tick and
     * chased the target's bobbing eye height, so the head nodded up and down for
     * the whole fight instead of settling on it. One controller for both states
     * also stops the head from being pulled two ways at once.
     */
    private void aimAt(LivingEntity target) {
        if (target == null || !target.isAlive()) return;

        Vec3 p = aimPoint(target);
        this.entityData.set(BEAM_AIM, new org.joml.Vector3f((float)p.x, (float)p.y, (float)p.z));
        double dx = p.x - this.getX();
        double dy = p.y - this.getEyeY();
        double dz = p.z - this.getZ();

        float yaw = (float) (Mth.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F;
        float pitch = (float) (-(Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * (180.0D / Math.PI)));

        if (Math.abs(Mth.wrapDegrees(yaw - this.getYRot())) > 1.0F) {
            this.setYRot(turnToward(this.getYRot(), yaw, 7.0F));
        }
        if (Math.abs(pitch - this.getXRot()) > 1.5F) {
            this.setXRot(turnToward(this.getXRot(), pitch, 4.0F));
        }

        this.setYHeadRot(this.getYRot());
        this.yBodyRot = this.getYRot();
        this.aimLockTicks = 0;
    }

    // ---------------------------------------------------------------- flight

    private enum FlightMode { COMBAT, TRAVEL }

    private FlightMode flightMode = FlightMode.TRAVEL;
    /** Bearing of her holding pattern, kept between ticks so the target point is stable. */
    private float flightAngle;
    private double flightBestDistance = Double.MAX_VALUE;
    private int flightStuck;

    public boolean isFlying() {
        return flightTicks > 0;
    }

    public void landIfFlying() {
        if (isFlying()) land();
    }

    private int lastCastTick = -1000;
    private int staffCounter;
    private int clientStaffStamp = -1;
    private int clientStaffBorn;

    /** True while the staff is summoned. */
    public boolean hasStaffOut() {
        return this.entityData.get(STAFF_OUT);
    }

    /** Grows out of her palm, and dissolves back into it when the fight ends. */
    public float staffScale() {
        int age = this.tickCount - clientStaffBorn;
        if (hasStaffOut()) return Math.min(1.0F, age / 10.0F);
        return Math.max(0.0F, 1.0F - age / 8.0F);
    }

    /**
     * The staff is conjured: it appears when a fight starts and dissolves a few
     * seconds after the last spell, exactly like she pulls it out of the air.
     */
    private void updateStaff() {
        // wantsFlight() is part of this on purpose: flight is a staff spell, so
        // the staff has to be out before she can leave the ground — including the
        // long walk back to an owner who has gone on ahead.
        //
        // isFlying() is here for the opposite reason: as she closes the distance
        // wantsFlight() turns false (she is near enough now), the staff was
        // dismissed in mid-air and popped out of her hand. While airborne it stays.
        TestPose test = testPose();
        boolean wanted = test != TestPose.OFF
                ? test == TestPose.CAST || test == TestPose.FLY
                : !isKneeling() && !isSleeping() && ((combatTarget() != null) || isDefending()
                    || this.tickCount - lastCastTick < 100
                    || this.tickCount - lastLandingTick < 14
                    || isFlying()
                    || wantsFlight());

        boolean out = hasStaffOut();
        if (wanted == out) return;

        if (wanted) {
            this.entityData.set(STAFF_OUT, true);
            this.entityData.set(STAFF_STAMP, ++staffCounter);
            this.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                    new net.minecraft.world.item.ItemStack(com.mak.frieren.item.FrierenItems.STAFF.get()));

            // The ward unfolds one cell at a time. Keep the staff's separate
            // conjuring burst out of that effect when the barrier calls it up.
            if (!isDefending() && this.level() instanceof ServerLevel sl) {
                Vec3 tip = staffTip();
                sl.sendParticles(ParticleTypes.END_ROD, tip.x, tip.y, tip.z, 12, 0.12, 0.25, 0.12, 0.02);
                sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, tip.x, tip.y, tip.z, 8, 0.1, 0.2, 0.1, 0.01);
            }
            this.level().playSound(null, this.blockPosition(), SoundEvents.EVOKER_CAST_SPELL,
                    this.getSoundSource(), 0.5F, 1.8F);
        } else {
            this.entityData.set(STAFF_OUT, false);
            this.entityData.set(STAFF_STAMP, ++staffCounter);
            this.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                    net.minecraft.world.item.ItemStack.EMPTY);
        }
    }

    /** What the client sees — the server-side timer is not synced. */
    public boolean isAirborne() {
        return this.entityData.get(FLYING);
    }

    /**
     * Two reasons to leave the ground: a fight worth taking to the air, or you
     * walked off and the road is long. Nothing else.
     *
     * Note that this does not look at the staff. It used to, and that made the
     * travel half unreachable: the staff is only summoned when there is an enemy
     * or a fresh spell, so "far from the owner" could never summon it, and
     * without the staff she was not allowed to fly. She now asks for the staff
     * first (see {@link #updateStaff()}) and takes off on the next tick.
     */
    private boolean wantsFlight() {
        if (flightCooldown > 0 || isKneeling() || swallowedTicks > 0) return false;
        if (needsRescue()) return false;

        LivingEntity enemy = combatTarget();
        if (enemy != null) {
            return !isStaying() && worthFlyingAgainst(enemy) && this.distanceToSqr(enemy) > 25.0D;
        }

        if (riteTargetPos != null || isStaying()) return false;

        Player o = owner();
        if (o == null || !o.isAlive() || o.isSpectator()) return false;
        if (o.level() != this.level()) return false;

        double distance = Math.sqrt(this.distanceToSqr(o));
        if (distance > 24.0D) return true;
        return distance > 10.0D && (!this.hasLineOfSight(o) || Math.abs(o.getY() - this.getY()) > 3.0D);
    }

    /** Flight is a staff spell: no staff in hand, no flight. */
    private boolean shouldTakeOff() {
        return hasStaffOut() && wantsFlight();
    }

    private void takeOff() {
        stopFootwork();
        LivingEntity enemy = combatTarget();

        if (enemy != null) {
            flightMode = FlightMode.COMBAT;
            flightEnemy = enemy;
            flightSpeed = 0.55D;
            flightTicks = 1200;

            // Bearing away from the enemy, fixed at takeoff and orbited slowly after.
            flightAngle = (float) Math.atan2(this.getZ() - enemy.getZ(), this.getX() - enemy.getX());
            flightTarget = orbitPoint(enemy, flightAngle);
            say("frieren.line.fly.combat");
        } else {
            Player o = owner();
            if (o == null) return;

            flightMode = FlightMode.TRAVEL;
            flightEnemy = null;

            double distance = Math.sqrt(this.distanceToSqr(o));
            flightSpeed = distance > 25.0D ? 0.85D : 0.55D;
            flightTicks = 2000;
            flightTarget = o.position().add(0.0D, 1.2D, 0.0D);
            say("frieren.line.fly");
        }

        flightBestDistance = Double.MAX_VALUE;
        flightStuck = 0;

        this.setNoGravity(true);
        this.entityData.set(FLYING, true);
        this.getNavigation().stop();
        this.fallDistance = 0.0F;
    }

    private Vec3 orbitPoint(LivingEntity enemy, float angle) {
        return enemy.position().add(
                Math.cos(angle) * 9.0D, 5.0D, Math.sin(angle) * 9.0D);
    }

    private void tickFlight() {
        if (flightTicks <= 0) {
            land();
            return;
        }
        flightTicks--;

        // A long fight must not end with her dropping out of the sky because the
        // take-off timer ran out. As long as there is someone to fight, she stays up.
        if (flightMode == FlightMode.COMBAT && flightEnemy != null && flightEnemy.isAlive()) {
            flightTicks = Math.max(flightTicks, 200);
        }

        if (flightMode == FlightMode.TRAVEL && combatTarget() != null) {
            land();
            return;
        }

        if (flightMode == FlightMode.COMBAT) {
            setIntent(Intent.COMBAT);
            LivingEntity enemy = combatTarget();
            if (enemy == null) {
                updateTargeting();
                enemy = combatTarget();
                if (enemy == null) {
                    land();
                    return;
                }
            }
            if (flightEnemy != enemy) {
                flightAngle = (float) Math.atan2(this.getZ() - enemy.getZ(), this.getX() - enemy.getX());
                flightBestDistance = Double.MAX_VALUE;
                flightStuck = 0;
            }

            flightEnemy = enemy;

            // Track even when the orbit point is close enough to hover in place.
            aimAt(enemy);
            // A slow orbit: the point moves smoothly instead of being recomputed
            // from her own position every tick, which is what caused the shudder.
            flightAngle += 0.012F;
            flightTarget = orbitPoint(enemy, flightAngle);
            pendingCast = spellCooldown <= 0 ? enemy : null;
        } else {
            Player o = owner();
            if (o == null) {
                land();
                return;
            }
            flightTarget = o.position().add(0.0D, 1.2D, 0.0D);
            pendingCast = null;

            if (this.distanceToSqr(o) < 9.0D) {
                land();
                return;
            }
        }

        if (flightTarget == null) {
            land();
            return;
        }

        Vec3 toTarget = flightTarget.subtract(this.position());
        double distance = toTarget.length();

        // Arrived: hold position with almost no motion.
        if (distance < 1.8D) {
            this.setDeltaMovement(this.getDeltaMovement().scale(0.5D));
            this.fallDistance = 0.0F;
            if (pendingCast != null && pendingCast.isAlive()) castZoltraak(pendingCast);
            pendingCast = null;
            return;
        }

        // Nothing left to give up: the move control would fight us otherwise.
        this.getNavigation().stop();
        this.setSpeed(0.0F);
        this.setZza(0.0F);
        this.setXxa(0.0F);

        Vec3 desired = toTarget.scale(Math.min(flightSpeed, distance) / distance);
        Vec3 current = this.getDeltaMovement();
        Vec3 next = current.add(desired.subtract(current).scale(0.35D));

        // Stone ahead: rise instead of grinding into the wall.
        BlockPos ahead = BlockPos.containing(this.position().add(next.scale(3.0D)));
        if (!this.level().getBlockState(ahead).getCollisionShape(this.level(), ahead).isEmpty()) {
            next = new Vec3(next.x * 0.35D, Math.max(0.28D, next.y), next.z * 0.35D);
        }

        this.setDeltaMovement(next);
        this.fallDistance = 0.0F;

        if (flightMode == FlightMode.TRAVEL) {
            float yaw = (float) (Mth.atan2(next.z, next.x) * (180.0D / Math.PI)) - 90.0F;
            this.setYRot(turnToward(this.getYRot(), yaw, 7.0F));
            this.setYHeadRot(this.getYRot());
            // The body has to follow, otherwise only the head turns and the arms —
            // and the staff they hold — keep pointing where she used to face.
            this.yBodyRot = this.getYRot();
            this.setXRot(turnToward(this.getXRot(), 0.0F, 3.0F));
        }

        // Stuck against something: give up and walk.
        if (distance < flightBestDistance - 0.05D) {
            flightBestDistance = distance;
            flightStuck = 0;
        } else if (++flightStuck > 60) {
            if (flightMode == FlightMode.COMBAT) {
                // Never drop out of a fight: swing the orbit to the other side and
                // try again from there.
                flightAngle += (float) Math.PI;
                flightBestDistance = Double.MAX_VALUE;
                flightStuck = 0;
            } else {
                land();
                return;
            }
        }

        if (pendingCast != null && pendingCast.isAlive()) {
            castZoltraak(pendingCast);
        }
        pendingCast = null;
    }

    private static float turnToward(float from, float to, float step) {
        float difference = Mth.wrapDegrees(to - from);
        return from + Mth.clamp(difference, -step, step);
    }

    /** Big, demonic, airborne or simply out of her league on the ground. */
    private boolean worthFlyingAgainst(LivingEntity enemy) {
        // "Not on the ground" was wrong: slimes bounce, so every slime looked like
        // an airborne threat. Only true fliers count now.
        boolean airborne = enemy instanceof net.minecraft.world.entity.FlyingMob
                || enemy.getPose() == net.minecraft.world.entity.Pose.FALL_FLYING;

        return enemy.getMaxHealth() >= 40.0F
                || Compat.isDemon(enemy)
                || airborne
                || enemy.getType().getDescriptionId().contains("dragon");
    }

    private void land() {
        // Let the flight grip settle back into her hand before dismissal.
        lastLandingTick = tickCount;
        flightTicks = 0;
        flightEnemy = null;
        flightCooldown = 80;
        flightTarget = null;
        pendingCast = null;
        this.setNoGravity(false);
        this.entityData.set(FLYING, false);
        this.setDeltaMovement(this.getDeltaMovement().multiply(0.2D, 0.0D, 0.2D));
        this.fallDistance = 0.0F;
    }

    private void runRite() {
        setIntent(Intent.RITE);
        if (riteTargetPos == null) return;

        double dist = this.distanceToSqr(Vec3.atCenterOf(riteTargetPos));
        if (dist > 9.0D) {
            this.getNavigation().moveTo(riteTargetPos.getX() + 0.5, riteTargetPos.getY(), riteTargetPos.getZ() + 0.5, 0.9D);
            this.getLookControl().setLookAt(riteTargetPos.getX() + 0.5, riteTargetPos.getY() + 1, riteTargetPos.getZ() + 0.5);
        } else {
            this.getNavigation().stop();
            this.getLookControl().setLookAt(riteTargetPos.getX() + 0.5, riteTargetPos.getY() + 1, riteTargetPos.getZ() + 0.5);
            riteTicks--;
            if (riteTicks % 10 == 0 && this.level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                        riteTargetPos.getX() + 0.5, riteTargetPos.getY() + 0.3, riteTargetPos.getZ() + 0.5,
                        3, 0.2, 0.2, 0.2, 0.005);
            }
            if (riteTicks <= 0) {
                BlockPos done = riteTargetPos;
                boolean forOwner = riteForOwner;
                riteTargetPos = null;
                riteForOwner = false;
                Mind.performRite(this, done, !forOwner);
                if (forOwner) {
                    Player o = owner();
                    if (o != null) {
                        o.displayClientMessage(FrierenLang.line("frieren.rite.owner"), false);
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- mimics

    public boolean isSwallowed() {
        return entityData.get(CAUGHT) != -1;
    }

    @Nullable public CofferMimic captor() {
        return isSwallowed() && level().getEntity(entityData.get(CAUGHT)) instanceof CofferMimic chest ? chest : null;
    }

    @Override public boolean isPickable() { return !isSwallowed() && super.isPickable(); }

    public boolean requestChest(ServerPlayer player) {
        if (!work.request(player)) return false;
        if (treasure.active()) treasure.stop();
        return true;
    }

    boolean hasOrder() { return work.pending(); }

    public boolean mimicReady() {
        return swallowedTicks <= 0 && mimicCooldown <= 0;
    }

    // Keep the memory with the trap, so it survives reloads but disappears with that mob.
    private static final String MIMIC_MEMORY = "frieren:caught_mage";

    public boolean recognizesMimic(Mob mimic) {
        var data = mimic.getPersistentData();
        return data.hasUUID(MIMIC_MEMORY) && getUUID().equals(data.getUUID(MIMIC_MEMORY));
    }

    /** She opens the chest. The chest opens back. */
    void swallow(Mob mimic) {
        if (!mimicReady() || recognizesMimic(mimic)) return;
        if (mimic instanceof CofferMimic coffer && !coffer.catchMage(this)) return;
        mimic.getPersistentData().putUUID(MIMIC_MEMORY, getUUID());
        entityData.set(CAUGHT, mimic.getId());
        dismissBarrier();
        landIfFlying();
        this.swallowedBy = mimic.getUUID();
        this.swallowedTicks = mimic instanceof CofferMimic ? 200 : 600;
        this.setNoAi(true);
        this.getNavigation().stop();
        selectTarget(null);
        this.moveTo(mimic.getX(), mimic.getY(), mimic.getZ());
        say("frieren.line.mimic.eaten");
        personality.adjustAffinity(1);
    }

    private void tickSwallowed() {
        swallowedTicks--;

        Mob mimic = mimic();
        if (mimic == null || !mimic.isAlive() || mimic instanceof CofferMimic c && !c.holds(this)) {
            freeFromMimic(mimic != null && !mimic.isAlive());
            return;
        }

        // Stay inside it, so it still looks like what it is.
        if (this.tickCount % 10 == 0) {
            this.moveTo(mimic.getX(), mimic.getY(), mimic.getZ());
        }
        if (swallowedTicks % 60 == 0) {
            if (!(mimic instanceof CofferMimic) && getHealth() > getMaxHealth() * .4F)
                this.setHealth(Math.max(this.getHealth() - 1.0F, this.getMaxHealth() * 0.4F));
            this.level().playSound(null, this.blockPosition(), SoundEvents.GENERIC_EAT,
                    this.getSoundSource(), 0.6F, 0.8F);
        }
        if (swallowedTicks <= 0) {
            freeFromMimic(false);
        }
    }

    @Nullable
    private Mob mimic() {
        if (swallowedBy == null) return null;
        if (!(this.level() instanceof ServerLevel server)) return null;
        Entity e = server.getEntity(swallowedBy);
        return e instanceof Mob m ? m : null;
    }

    private void freeFromMimic(boolean mimicDied) {
        if (mimic() instanceof CofferMimic c && c.holds(this)) c.release();
        entityData.set(CAUGHT, -1);
        swallowedTicks = 0;
        swallowedBy = null;
        this.setNoAi(false);
        this.mimicCooldown = 200;
        this.setHealth(Math.max(this.getHealth(), this.getMaxHealth() * 0.6F));
        say("frieren.line.mimic.free");

        if (mimicDied) {
            Player o = owner();
            if (o != null && personality.affinity() > 30 && this.random.nextInt(3) == 0) {
                o.addItem(Mind.travelGift(this));
            }
        }
    }

    /** Release the combat path without cancelling a newly started non-combat goal. */
    private void stopFootwork() {
        if (footwork != Footwork.HOLD) stopInPlace();
        footwork = Footwork.HOLD;
        nextCombatPath = 0;
    }

    private void positionForCast(LivingEntity enemy) {
        double d = distanceToSqr(enemy);
        // Different start/stop distances keep her from shuffling at a threshold.
        Footwork wanted = Footwork.HOLD;
        if (!isStaying() && canEngage(enemy) && hasLineOfSight(enemy)) {
            if (d < 20 || footwork == Footwork.RETREAT && d < 36) wanted = Footwork.RETREAT;
            else if (d > 144 || footwork == Footwork.APPROACH && d > 121) wanted = Footwork.APPROACH;
        }
        if (wanted != footwork) {
            stopFootwork();
            footwork = wanted;
        }
        var navigation = getNavigation();
        if (wanted == Footwork.HOLD) {
            // An earlier follow or stroll goal can still own the path on entry.
            if (!navigation.isDone()) stopInPlace();
            return;
        }
        if (tickCount < nextCombatPath) return;
        nextCombatPath = tickCount + 8;
        if (wanted == Footwork.APPROACH) {
            navigation.moveTo(enemy, 0.9D);
            return;
        }
        // The highest-priority spell target need not be the only nearby attacker.
        // Scan once per path refresh, not once per candidate or per tick.
        Player player = owner();
        var others = level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(8, 3, 8),
                m -> m != enemy && threat(m, player) && hasLineOfSight(m));
        var active = navigation.getPath();
        if (active != null && !active.isDone() && safeRetreat(active, enemy, others)) return;
        stopInPlace();
        Vec3 away = position().subtract(enemy.position()).multiply(1,0,1).normalize();
        if (away.lengthSqr() < .01) away = new Vec3(1,0,0);
        for (int length : new int[]{5,3}) {
            for (int angle : new int[]{0,45,-45,90,-90}) {
                var dest = BlockPos.containing(position().add(away.yRot((float)Math.toRadians(angle)).scale(length)));
                if (!level().hasChunkAt(dest) || !level().getWorldBorder().isWithinBounds(dest)
                        || !level().getBlockState(dest.below()).isFaceSturdy(level(), dest.below(), net.minecraft.core.Direction.UP)
                        || !level().getFluidState(dest).isEmpty() || !level().noCollision(this,
                        getBoundingBox().move(Vec3.atBottomCenterOf(dest).subtract(position())))) continue;
                var path = navigation.createPath(dest, 0);
                if (path != null && path.canReach() && safeRetreat(path, enemy, others) && navigation.moveTo(path,1.1D)) return;
            }
        }
    }

    // A valid destination behind a wall can still send her through the attacker.
    private boolean safeRetreat(net.minecraft.world.level.pathfinder.Path path, LivingEntity enemy, List<Mob> others) {
        double initial = distanceToSqr(enemy);
        if (path.getNodeCount() > 9 || path.getNodeCount() == 0) return false;
        for (int i=path.getNextNodeIndex(); i<path.getNodeCount(); i++) {
            var node = path.getNode(i);
            var step = path.getEntityPosAtNode(this,i);
            if (node.costMalus > 0 || Math.abs(node.y-getBlockY()) > 1
                    || step.distanceToSqr(enemy.position()) + .5 < initial) return false;
            for (Mob other : others) {
                double clearance = 2.0 + other.getBbWidth() * .5;
                if (step.distanceToSqr(other.position()) + .25 < Math.min(distanceToSqr(other), clearance * clearance)) return false;
            }
        }
        return path.getEntityPosAtNode(this,path.getNodeCount()-1).distanceToSqr(enemy.position()) > initial + 1;
    }

    /**
     * Where the target will be by the time the spell arrives. A thousand years of
     * practice means she leads moving targets instead of shooting at where they were.
     */
    private Vec3 aimPoint(LivingEntity target) {
        // The hit is instant (hurt() below), so the beam must end exactly on the
        // target. It used to lead moving targets by up to 2.5 blocks, which made
        // every shot at a walking mob look like a miss — the damage landed, the
        // line did not.
        return target.getBbHeight() < 1.2F
                ? target.getBoundingBox().getCenter()
                : target.getEyePosition();
    }

    /**
     * World position of the staff tip. Spells start here, not at her eyes — the
     * staff is the focus, exactly like in the manga.
     */
    public Vec3 staffTip() {
        // Fallback when the client has no rendered crystal anchor. A level
        // cast keeps the crystal at hand height, with no extra lift on firing.
        Vec3 look = this.getLookAngle();
        Vec3 right = new Vec3(-look.z, 0.0D, look.x).normalize();

        Vec3 hand = this.getEyePosition()
                .add(right.scale(0.30D))
                .add(0.0D, -0.30D, 0.0D);

        return hand.add(look.scale(1.10D));
    }

    /**
     * One Zoltraak: aim and launch the addon's shot when available.
     *
     * The addon handles both the beam and damage for any living caster. Only a
     * failed/unavailable launch uses our particle beam and delayed scripted hit.
     */
    private void castZoltraak(LivingEntity target) {
        // Shared by hovering, orbiting and ground casts, including point-blank shots.
        if (!canEngage(target) || !hasLineOfSight(target)) return;
        if (Compat.hasActiveBeam(this)) return;
        // Aiming snaps the body; do it at most every four ticks so the head is calm.
        if (this.tickCount - lastFaceTick < 4) return;

        // Fire only once she is actually looking at the target. Turning is stepped
        // (9 degrees a tick) and used to finish after the shot had already left,
        // so the beam hit mobs she was still facing away from. Keep turning until
        // the head is on target, then cast on the next eligible tick.
        Vec3 sight = aimPoint(target);
        double sdx = sight.x - this.getX();
        double sdy = sight.y - this.getEyeY();
        double sdz = sight.z - this.getZ();
        float wantYaw = (float) (Mth.atan2(sdz, sdx) * (180.0D / Math.PI)) - 90.0F;
        float wantPitch = (float) (-(Mth.atan2(sdy, Math.sqrt(sdx * sdx + sdz * sdz))
                * (180.0D / Math.PI)));
        if (Math.abs(Mth.wrapDegrees(wantYaw - this.getYRot())) > 12.0F
                || Math.abs(wantPitch - this.getXRot()) > 12.0F) {
            facePoint(sight);
            return;
        }

        // Charge only for a shot that is actually ready, not while turning.
        if (!Compat.ironSpellsLoaded() && FrierenConfig.charges() && !consumeCharge()) return;
        lastFaceTick = this.tickCount;
        spellCooldown = 60;
        this.lastCastTick = this.tickCount;
        com.mak.frieren.util.StaffAimState.shot(this);
        this.entityData.set(CASTING_STAMP, ++castCounter);

        Vec3 aim = aimPoint(target);
        facePoint(aim);
        this.entityData.set(BEAM_AIM, new org.joml.Vector3f(
                (float) aim.x, (float) aim.y, (float) aim.z));

        boolean fired = Compat.castCompanionSpell(this, StaffSpellConfig.ZOLTRAAK, target, 0);

        FrierenMod.LOG.debug("Zoltraak: target={} dist={} addon-shot={}",
                target.getName().getString(),
                String.format("%.1f", Math.sqrt(this.distanceToSqr(target))), fired);

        // The installed addon applies ZoltraakDamage to LivingEntity casters,
        // not just players. Do not stack a second scripted hit on that shot.
        if (fired) return;
        beamFromStaff(aim);

        // The beam leaves the staff now; the damage lands when it gets there.
        // It used to be applied on this very tick, so a mob standing 20 blocks
        // away lost health before the shot had crossed a single block.
        double travel = staffTip().distanceTo(aim);
        int delay = Math.max(2, (int) Math.ceil(travel / BEAM_SPEED));
        pendingHits.add(new PendingHit(target, aim, delay));
    }

    /**
     * The hit itself. No particles of our own: the addon draws the beam, and a
     * second set of sparks only made it look like two different spells.
     */
    private void strike(LivingEntity target, Vec3 aim) {
        boolean hit = target.hurt(this.damageSources().magic(), 8.0F);
        com.mak.frieren.FrierenMod.LOG.info("Zoltraak hit {} -> {} hp={}",
                target.getName().getString(), hit, String.format("%.1f", target.getHealth()));
        target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.WEAKNESS, 100, 0), this);
    }

    private boolean consumeCharge() {
        Player o = owner();
        if (o == null) return true;
        if (o.getAbilities().instabuild) return true;
        for (int i = 0; i < o.getInventory().getContainerSize(); i++) {
            ItemStack s = o.getInventory().getItem(i);
            if (s.is(com.mak.frieren.item.FrierenItems.ZOLTRAAK_CHARGE.get())) {
                s.shrink(1);
                return true;
            }
        }
        return false;
    }

    private void healOwner(Player o) {
        if (this.healCooldown > 0) return;
        // Nobody bleeds in creative or spectator: no point wasting a spell on them.
        if (o.isCreative() || o.isSpectator()) return;
        this.healCooldown = 300;
        o.heal(4.0F);
        if (this.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.HEART, o.getX(), o.getY() + 1.4, o.getZ(), 5, 0.3, 0.3, 0.3, 0.0);
        }
        this.level().playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                this.getSoundSource(), 0.8F, 1.5F);
        say("frieren.line.heal");
    }

    private void ambientTalk() {
        talkCooldown = 400 + this.random.nextInt(600);
        if (this.random.nextInt(3) != 0) return;

        Player o = owner();
        if (o == null) return;

        if (Mind.hasAnimalNearby(this) && this.random.nextBoolean()) {
            say("frieren.line.animal");
        } else if (!Mind.isPeacefulArea(this)) {
            say("frieren.line.danger");
        } else if (this.level().isNight() || this.level().getSkyDarken() > 11) {
            say("frieren.line.night");
        } else {
            say("frieren.line.calm");
        }
    }

    /** Says a line, choosing the variant that matches her mood. */
    public void say(String topicKey) {
        if (this.level().isClientSide()) return;
        Player o = owner();
        if (o == null || this.distanceToSqr(o) > 900.0D) return;

        String key = topicKey + "." + personality.mood().name().toLowerCase();
        Component line = FrierenLang.line(key);
        if (line.getString().equals(key)) {
            line = FrierenLang.line(topicKey);
        }
        if (line.getString().equals(topicKey)) return;

        // One channel: the chat echo rides the same queue as the bubble, so the
        // two never drift out of order (which is what made lines look like they
        // were talking over each other).
        sayLine(o, line.getString(), true);
    }

    public void say(String topicKey, int number) {
        if (this.level().isClientSide()) return;
        Player o = owner();
        if (o == null) return;
        String key = topicKey + "." + personality.mood().name().toLowerCase();
        String text = FrierenLang.line(key, number).getString();
        if (text.equals(key)) text = FrierenLang.line(topicKey, number).getString();
        speak(text);
    }

    /** A queued line: the words, who should also see it in chat, and whether to. */
    private record Speech(String text, @Nullable UUID to, boolean chat) {}

    /** Queues words in the bubble only. */
    public void speak(String text) {
        enqueue(new Speech(text, null, false));
    }

    /** Queues words in the bubble and, at the same instant, in chat. */
    public void sayLine(Player player, String text, boolean chat) {
        enqueue(new Speech(text, player == null ? null : player.getUUID(), chat));
    }

    private void enqueue(Speech speech) {
        if (this.level().isClientSide()) return;
        if (speech.text() == null || speech.text().isBlank()) return;

        // A direct answer should not wait behind three ambient remarks.
        while (speechQueue.size() >= 4) speechQueue.poll();
        speechQueue.add(speech);
        flushSpeech();
    }

    /** Shows the next queued line when the previous bubble has had its time. */
    private void flushSpeech() {
        if (speechQueueTicks > 0 || speechQueue.isEmpty()) return;

        Speech speech = speechQueue.poll();
        String text = speech.text();

        this.entityData.set(SPEECH, text);
        this.entityData.set(SPEECH_STAMP, ++speechCounter);

        // The chat echo is released in the exact same tick as the bubble, so the
        // two lists are always in step.
        if (speech.chat() && speech.to() != null && this.getServer() != null) {
            ServerPlayer to = this.getServer().getPlayerList().getPlayer(speech.to());
            if (to != null) {
                to.displayClientMessage(FrierenLang.speech(getNameForSpeech(), text), false);
            }
        }

        // Longer lines stay a little longer, but nothing blocks the queue forever.
        speechQueueTicks = Math.max(80, Math.min(260, 40 + text.length() * 3));
    }

    private int clientCastStamp = -1;
    private int castCounter;

    /** True for a few ticks around a cast, so the arms and staff come up. */
    public Vec3 beamAim() {
        org.joml.Vector3f v = this.entityData.get(BEAM_AIM);
        return new Vec3(v.x, v.y, v.z);
    }

    public boolean isCastingNow() {
        return visualCastPhase() > 0.0F;
    }

    /**
     * 0..1 cast animation phase. It rises fast, fires in the middle, then settles:
     * the same beat for her arms and for the staff, so they never disagree.
     */
    public float castPose() {
        return com.mak.frieren.util.StaffAimState.phase(this);
    }

    public String speech() {
        return this.entityData.get(SPEECH);
    }

    /** True while the bubble should still be on screen. */
    public boolean isSpeaking() {
        return !speech().isEmpty() && this.tickCount < clientSpeechUntil;
    }

    /** 0..1, for the fade at the end of the bubble. */
    public float speechFade() {
        int left = clientSpeechUntil - this.tickCount;
        return Math.max(0.0F, Math.min(1.0F, left / 30.0F));
    }

    /**
     * The label in front of every line she says.
     *
     * This must be *her* name, not the player's. It used to return the owner's
     * nickname, so every bubble read "maksi: …" — which looked exactly like her
     * addressing the player by nick. She speaks in her own voice now.
     */
    public String getNameForSpeech() {
        String name = com.mak.frieren.util.FrierenText.raw("entity.frieren.frieren");
        return name == null || name.isBlank() ? "Фрирен" : name;
    }

    private void clientTicks() {
        if (testPose() != TestPose.OFF) {
            poseTestYaw = this.entityData.get(TEST_YAW);
            // The server owns the frozen yaw; the client must not interpolate
            // a goal-selected rotation on top of it.
            this.setYRot(poseTestYaw);
            this.setYHeadRot(poseTestYaw);
            this.yRotO = this.yHeadRotO = poseTestYaw;
            this.yBodyRot = this.yBodyRotO = poseTestYaw;
            this.setXRot(0.0F);
            this.xRotO = 0.0F;
        }

        int stamp = this.entityData.get(SPEECH_STAMP);
        if (stamp != clientSpeechStamp) {
            clientSpeechStamp = stamp;
            clientSpeechUntil = this.tickCount + 260;
        }

        int staff = this.entityData.get(STAFF_STAMP);
        if (staff != clientStaffStamp) {
            clientStaffStamp = staff;
            clientStaffBorn = this.tickCount;
        }

        int cast = this.entityData.get(CASTING_STAMP);
        if (cast != clientCastStamp) {
            if (clientCastStamp >= 0) com.mak.frieren.util.StaffAimState.shot(this);
            clientCastStamp = cast;
        }

        if (isKneeling()) {
            if (this.random.nextInt(4) == 0) {
                this.level().addParticle(ParticleTypes.END_ROD,
                        this.getX() + (this.random.nextDouble() - 0.5),
                        this.getY() + this.random.nextDouble() * 1.5,
                        this.getZ() + (this.random.nextDouble() - 0.5),
                        0, 0.01, 0);
            }
        }
        if (intent() == Intent.RITE) {
            this.level().addParticle(ParticleTypes.SOUL,
                    this.getX() + (this.random.nextDouble() - 0.5) * 2,
                    this.getY() + this.random.nextDouble() * 2,
                    this.getZ() + (this.random.nextDouble() - 0.5) * 2,
                    0, 0.02, 0);
        }
    }

    // ---------------------------------------------------------------- conversation

    public boolean hasDiscussed(String id) {
        return discussed.contains(id);
    }

    /** Pushes one of her lines into chat, prefixed with her name. */
    public void sayToChat(Player player, String text) {
        player.displayClientMessage(FrierenLang.speech(getNameForSpeech(), text), false);
    }

    /** A line from the text file, said in chat and in the bubble at once. */
    public void speakLocal(Player player, String key) {
        String text = FrierenLang.line(key).getString();
        sayLine(player, text, true);
    }

    public void sayKeyToChat(Player player, String key, Object... args) {
        sayToChat(player, FrierenLang.line(key, args).getString());
    }

    /** Opens the conversation: a greeting, then the topics she is willing to raise. */
    public void openConversation(Player player) {
        interruptSleep();
        // Nothing ambient while the player is talking to her: a passing comment
        // about a slime used to land in the middle of the greeting.
        talkCooldown = 400;

        // The topic list is printed only after the greeting is actually out.
        // Firing both at once put the menu above her hello, because the model
        // answers a second or two later.
        FrierenAi.replyPlayer(this, player,
                "Игрок подошёл к тебе и хочет поговорить. Поздоровайся коротко, по-своему.",
                "frieren.line.greeting", () -> offerTopics(player));
    }

    /** The window is gone, but the topics stay: clickable lines in chat. */
    public void offerTopics(Player player) {
        String offer = FrierenText.raw("frieren.talk.offer");
        MutableComponent menu = Component.literal(offer == null ? "Можно спросить:" : offer);

        for (Dialogue.Topic topic : Dialogue.available(this)) {
            String label = FrierenText.raw(topic.labelKey());
            if (label == null) label = topic.id();
            boolean done = discussed.contains(topic.id());

            // Vanilla chat has no highlight of its own — hovering a clickable run
            // only reacts if it carries a hover event. Without one the topic was
            // invisible under the cursor. This adds a tooltip and an underline so
            // it reads as a link before you even hover it.
            String hint = done
                    ? FrierenText.raw("frieren.talk.hover.done")
                    : FrierenText.raw("frieren.talk.hover");
            if (hint == null) hint = done ? "Уже обсуждали — повторить" : "Спросить";
            final String hoverText = hint.replace("%s", label);

            Component entry = Component.literal(" [" + label + "]").withStyle(style -> style
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/frieren talk " + topic.id()))
                    .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                            Component.literal(hoverText)
                                    .withStyle(done ? ChatFormatting.GRAY : ChatFormatting.AQUA)))
                    .withUnderlined(true)
                    .withColor(done ? ChatFormatting.DARK_GRAY : ChatFormatting.AQUA));
            menu.append(entry);
        }
        player.displayClientMessage(menu, false);
    }

    // ---------------------------------------------------------------- memory of talks

    /** Last few things that were actually said, for the model to stay in context. */
    public List<String> conversationHistory() {
        return history;
    }

    public void rememberExchange(String situation, String answer) {
        history.add("игрок: " + shorten(situation));
        history.add("Фрирен: " + answer);
        while (history.size() > 8) {
            history.remove(0);
        }
    }

    /** Where the staff ends: 1.75 blocks of staff, measured from her feet. */

    private static String shorten(String s) {
        return s.length() <= 90 ? s : s.substring(0, 90) + "…";
    }

    /** One topic of the conversation. The first time is worth more than the tenth. */
    public void talkAbout(Player player, String topicId) {
        Optional<Dialogue.Topic> found = Dialogue.byId(topicId);
        if (found.isEmpty()) return;
        Dialogue.Topic topic = found.get();

        if (personality.affinity() < topic.minAffinity()) {
            sayKeyToChat(player, "frieren.talk.refuse");
            return;
        }

        boolean firstTime = discussed.add(topic.id());
        String moodKey = topic.lineKey(personality.mood());
        String key = FrierenLang.has(moodKey) ? moodKey : topic.baseKey();

        personality.adjustAffinity(firstTime ? topic.firstGain() : 1);
        talkCooldown = 600;

        String label = FrierenText.raw(topic.labelKey());
        String shown = label == null ? topic.id() : label;

        // The chosen topic is echoed in gold, then the list comes back with it
        // marked as already discussed.
        player.displayClientMessage(Component.literal("› " + shown)
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
        offerTopics(player);

        FrierenAi.reply(this, player,
                "Тема разговора: " + (label == null ? topic.id() : label)
                        + ". Ответь на неё так, как ответила бы ты.",
                key, true);

        if (this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 2.0, this.getZ(),
                    3, 0.2, 0.1, 0.2, 0.0);
        }
    }

    /** Something said in chat that was not meant for her — she may still answer. */
    public void hearOverheard(Player player, String text) {
        if (isSleeping()) return;
        FrierenAi.reply(this, player,
                "В общем чате сказали: «" + text + "». Если тебе есть что добавить — добавь коротко.",
                "frieren.line.calm", true);
    }

    /** Words typed straight to her. Plain orders are obeyed; everything else goes to the model. */
    public void hearCommand(Player player, String text) {
        hearCommand(player, text, false);
    }

    public void hearCommand(Player player, String text, boolean fromChat) {
        interruptSleep();
        String t = text.toLowerCase(java.util.Locale.ROOT).strip();

        String order = t.replaceFirst("^@?(фрирен|frieren|friren|фр)[\\s,:!—-]+", "").replaceFirst("[.!]+$", "").strip();
        if (player instanceof net.minecraft.server.level.ServerPlayer sp) {
            if (order.matches("(открой|проверь) (этот )?сундук")) { requestChest(sp); return; }
        }
        if (t.matches("(?U).*\\b(стой|жди|подожди|оставайся)\\b.*")) {
            work.cancel();
            staying = true;
            stopFootwork();
            landIfFlying();
            stopInPlace();
            sayKeyToChat(player, "frieren.line.stay");
            return;
        }
        if (t.matches("(?U).*\\b(иди|пошли|за мной|догоняй|пойд[её]м)\\b.*")) {
            work.cancel();
            staying = false;
            sayKeyToChat(player, "frieren.line.follow");
            return;
        }

        FrierenAi.reply(this, player,
                "Игрок говорит тебе: «" + text + "». Ответь ему одной-двумя фразами.",
                localAnswer(t), fromChat, FrierenAi.Priority.PLAYER);
    }

    /** Without a model she still answers, just from a short shelf of lines. */
    private String localAnswer(String t) {
        if (isSwallowed()) return "frieren.line.mimic.eaten";
        String wardrobe = outfit().answer(level(), t);
        if (wardrobe != null) return wardrobe;
        if (t.contains("мимик") || t.contains("сундук")) return "frieren.talk.mimic";
        if (t.contains("гиммел") || t.contains("химмел")) return "frieren.talk.himmel";
        if (t.contains("заклинан") || t.contains("маги")) return "frieren.talk.magic";
        if (t.contains("дорог") || t.contains("путешеств")) return "frieren.talk.journey";
        if (t.contains("что делаешь") || t.contains("чем занят")) return intent().key();
        if (t.contains("привет") || t.contains("здравств") || t.contains("хай")) return "frieren.line.greeting";
        if (t.contains("как дела") || t.contains("как ты") || t.contains("как жизнь")) return "frieren.line.calm";
        if (t.contains("спасибо")) return "frieren.line.thanks";
        if (t.contains("гримуар") || t.contains("книг")) return "frieren.line.grimoire";
        if (t.contains("спать") || t.contains("сон") || t.contains("устал")) return "frieren.line.nap";
        if (t.contains("умр") || t.contains("смерт")) return "frieren.talk.death";
        if (combatTarget() != null) return "frieren.line.danger";
        if (level().isNight()) return "frieren.line.night";
        String mood = "frieren.line.calm." + personality.mood().name().toLowerCase(java.util.Locale.ROOT);
        return FrierenLang.has(mood) ? mood : "frieren.line.calm";
    }

    public boolean isStaying() {
        return staying;
    }

    // ---------------------------------------------------------------- interaction

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (this.level().isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (ownerUuid == null) {
            ownerUuid = player.getUUID();
            setCompanionName(player.getGameProfile().getName());
            player.displayClientMessage(FrierenLang.line("frieren.spawn.greeting"), false);
            return InteractionResult.CONSUME;
        }
        if (!ownerUuid.equals(player.getUUID())) {
            player.displayClientMessage(FrierenLang.line("frieren.interact.stranger"), false);
            return InteractionResult.CONSUME;
        }

        if (player.isShiftKeyDown()) {
            showStatus(player);
        } else {
            if (personality.affinity() > 40 && this.random.nextInt(3) == 0) {
                ItemStack gift = Mind.travelGift(this);
                player.addItem(gift);
                player.displayClientMessage(FrierenLang.line("frieren.interact.gift", gift.getHoverName().getString()), false);
            } else {
                personality.adjustAffinity(1);
            }
            openConversation(player);
        }
        return InteractionResult.CONSUME;
    }

    private void showStatus(Player player) {
        player.displayClientMessage(FrierenLang.line("frieren.status.header"), false);
        player.displayClientMessage(FrierenLang.line("frieren.status.intent", FrierenLang.line(intent().key()).getString()), false);
        player.displayClientMessage(FrierenLang.line("frieren.mood." + personality.mood().name().toLowerCase()), false);
        player.displayClientMessage(FrierenLang.line("frieren.status.souls", personality.soulsGuided()), false);
        player.displayClientMessage(FrierenLang.line("frieren.status.days", personality.daysTogether()), false);
        player.displayClientMessage(FrierenLang.line("frieren.status.bond", personality.affinity()), false);
    }

    // ---------------------------------------------------------------- survival

    public boolean isDefending() { return this.entityData.get(DEFENDING); }

    private boolean canDefend() {
        return !level().isClientSide() && isAlive() && !isKneeling() && !isSwallowed()
                && testPose() == TestPose.OFF && FrierenConfig.autoDefense() && DefenseMagic.available();
    }

    private void dismissBarrier() {
        if (level().isClientSide()) return;
        if (barrier != null && !barrier.isRemoved()) barrier.discard();
        barrier = null;
        entityData.set(DEFENDING, false);
    }

    private void tickDefense() {
        if (!canDefend()) {
            if (barrier != null) dismissBarrier();
            return;
        }
        if (barrier != null && !DefenseMagic.active(barrier)) {
            barrier = null;
            entityData.set(DEFENDING, false);
        }
        if (barrier != null || tickCount % 4 != 0 || level().getGameTime() < nextBarrierTick) return;
        LivingEntity enemy = combatTarget();
        if (enemy == null || enemy.level() != level() || distanceToSqr(enemy) > 24 * 24) return;
        boolean threatening = distanceToSqr(enemy) <= 25 || enemy instanceof Mob mob && mob.getTarget() == this;
        if (threatening && hasLineOfSight(enemy)) raiseBarrier(enemy, false, 0);
    }

    private boolean raiseBarrier(LivingEntity attacker, boolean reflex, float incomingHit) {
        if (DefenseMagic.active(barrier)) return true;
        long now = level().getGameTime();
        if (!reflex && now < nextBarrierTick) return false;
        // Reuse a barrier restored with the world. Never share cooldowns with
        // Zoltraak, or turn an in-progress cast away from its target.
        barrier = DefenseMagic.find(this);
        if (barrier == null) {
            if (!isCastingNow() && combatTarget() == null) facePoint(attacker.getEyePosition());
            nextBarrierTick = now + 40;
            if (!Compat.castCompanionSpell(this, StaffSpellConfig.DEFENSE, attacker, incomingHit)) return false;
            barrier = DefenseMagic.find(this);
        }
        entityData.set(DEFENDING, barrier != null);
        if (barrier != null) updateStaff();
        return barrier != null;
    }

    /** A master can catch an ordinary attack even at point-blank range. Against
     * bosses and powerful hits only the addon's normal directional ward applies. */
    private boolean defend(DamageSource source, float amount) {
        if (!(amount > 0) || !Float.isFinite(amount) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || !canDefend()) return false;
        Entity cause = source.getEntity();
        if (cause == null && source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.Projectile p)
            cause = p.getOwner();
        if (!(cause instanceof LivingEntity attacker) || attacker == this || attacker.level() != level()
                || isAlliedTo(attacker) || attacker.getUUID().equals(ownerUuid)) return false;
        boolean strong = SpellJudgment.formidable(attacker) || amount >= FrierenConfig.strongHitDamage();
        if (!raiseBarrier(attacker, !strong, amount) || strong) return false;
        // A successful interception ends here so DefenseEvents cannot bill the
        // same hit again. A missing/disabled addon never grants passive immunity.
        return DefenseMagic.intercept(barrier, amount);
    }

    @Override
    public boolean isAlliedTo(Entity other) {
        return (ownerUuid != null && ownerUuid.equals(other.getUUID())) || super.isAlliedTo(other);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!level().isClientSide() && amount > 0) interruptSleep();
        Entity src = source.getEntity();
        if (src instanceof Player p && ownerUuid != null && ownerUuid.equals(p.getUUID())) {
            personality.adjustAffinity(-2);
            if (this.random.nextInt(3) == 0) {
                say("frieren.line.hurtByOwner");
            }
        }
        if (defend(source, amount)) return false;
        return super.hurt(source, amount);
    }

    @Override
    public void die(DamageSource source) {
        dismissBarrier();
        landIfFlying();
        if (!FrierenConfig.canDie()) {
            // A Warden must not turn a fight into a nap: recover and keep going.
            LivingEntity enemy = combatTarget();
            if (enemy != null && enemy.isAlive()) {
                this.setHealth(Math.max(6.0F, this.getMaxHealth() * 0.25F));
                this.getNavigation().stop();
                return;
            }

            boolean wasKneeling = isKneeling();
            setKneeling(true);
            kneelTicks = 200;
            this.setHealth(1.0F);
            this.getNavigation().stop();
            selectTarget(null);
            if (!wasKneeling) {
                say("frieren.line.kneel");
            }
            return;
        }
        Player o = owner();
        if (o != null) {
            personality.adjustAffinity(-10);
            o.displayClientMessage(FrierenLang.line("frieren.death"), false);
        }
        super.die(source);
    }

    @Override
    public boolean isPersistenceRequired() {
        return true;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return null;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource src) {
        return SoundEvents.PLAYER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.PLAYER_DEATH;
    }

    // ---------------------------------------------------------------- nbt

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (ownerUuid != null) tag.putUUID("Owner", ownerUuid);
        tag.putInt("Affinity", personality.affinity());
        tag.putString("Outfit",outfit().name());
        tag.putBoolean("SeasonalOutfit",seasonalOutfit);
        tag.putInt("Souls", personality.soulsGuided());
        tag.putInt("Days", personality.daysTogether());
        tag.putString("Mood", personality.mood().name());
        tag.putString("CompanionName", companionName());
        tag.putInt("LastDay", lastDay);
        tag.putBoolean("Kneeling", isKneeling());
        tag.putString("Discussed", String.join(",", discussed));
        tag.putString("History", String.join("\n", history));
        tag.putBoolean("Staying", staying);
        tag.putInt("MimicCooldown", mimicCooldown);
        // The encounter is transient. Never leave her frozen by Mob's persisted NoAI.
        if (isSwallowed()) tag.remove("NoAI");
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("Owner")) ownerUuid = tag.getUUID("Owner");
        entityData.set(OUTFIT,Outfit.parse(tag.getString("Outfit")).name());
        seasonalOutfit = !tag.contains("SeasonalOutfit") || tag.getBoolean("SeasonalOutfit");
        observedSeason = null;
        requestedOutfit = null;
        entityData.set(BLOOM_START,-1L);
        personality.restoreTotals(tag.getInt("Affinity"), tag.getInt("Souls"), tag.getInt("Days"));
        try {
            personality.setMood(Personality.Mood.valueOf(tag.getString("Mood")), 400);
        } catch (IllegalArgumentException ignored) {
        }
        if (tag.contains("CompanionName")) setCompanionName(tag.getString("CompanionName"));
        lastDay = tag.contains("LastDay") ? tag.getInt("LastDay") : -1;
        setKneeling(tag.getBoolean("Kneeling"));
        for (String topic : tag.getString("Discussed").split(",")) {
            if (!topic.isBlank()) discussed.add(topic);
        }
        staying = tag.getBoolean("Staying");
        mimicCooldown = tag.getInt("MimicCooldown");
        for (String line : tag.getString("History").split("\n")) {
            if (!line.isBlank()) history.add(line);
        }
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        if (target instanceof Player p && ownerUuid != null && ownerUuid.equals(p.getUUID())) return false;
        return super.canAttack(target);
    }
}
