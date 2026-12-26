package dev.xelking.frieren;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.EntityType.Builder;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent.Operation;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class Mimic extends Monster {
   private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, "frieren_magic");
   public static final DeferredHolder<EntityType<?>, EntityType<Mimic>> TYPE = TYPES.register(
      "mimic",
      () -> Builder.of(Mimic::new, MobCategory.MONSTER).sized(0.875F, 0.875F).eyeHeight(0.625F).clientTrackingRange(8).updateInterval(2).build("frieren_magic:mimic")
   );
   private static final EntityDataAccessor<Boolean> OPEN = SynchedEntityData.defineId(Mimic.class, EntityDataSerializers.BOOLEAN);
   private int alert;
   private float lid;
   private float lidO;

   static void register(IEventBus bus) {
      TYPES.register(bus);
      bus.addListener(
         (net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent e) -> e.put(
               TYPE.get(),
               Monster.createMonsterAttributes()
                  .add(Attributes.MAX_HEALTH, 26.0)
                  .add(Attributes.ATTACK_DAMAGE, 5.0)
                  .add(Attributes.ARMOR, 3.0)
                  .add(Attributes.MOVEMENT_SPEED, 0.27)
                  .add(Attributes.FOLLOW_RANGE, 17.0)
                  .build()
            )
      );
      bus.addListener(
         (net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent e) -> e.register(
               TYPE.get(),
               SpawnPlacementTypes.ON_GROUND,
               Types.MOTION_BLOCKING_NO_LEAVES,
               (type, w, reason, pos, rng) -> pos.getY() < 32
                     && !w.canSeeSky(pos)
                     && w.getBlockState(pos.below()).is(BlockTags.BASE_STONE_OVERWORLD)
                     && Monster.checkMonsterSpawnRules(type, w, reason, pos, rng),
               Operation.REPLACE
            )
      );
   }

   public Mimic(EntityType<? extends Mimic> type, Level level) {
      super(type, level);
      this.xpReward = 6;
   }

   protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder b) {
      super.defineSynchedData(b);
      b.define(OPEN, false);
   }

   protected void registerGoals() {
      this.goalSelector.addGoal(0, new FloatGoal(this));
      this.goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.04, false) {
         public boolean canUse() {
            return Mimic.this.ready() && super.canUse();
         }

         public boolean canContinueToUse() {
            return Mimic.this.ready() && super.canContinueToUse();
         }
      });
   }

   private boolean ready() {
      return this.open() && this.alert <= 112 && !Systems.stopped(this);
   }

   public boolean open() {
      return (Boolean)this.entityData.get(OPEN);
   }

   public float lid(float pt) {
      return Mth.lerp(pt, this.lidO, this.lid);
   }

   private void reveal(LivingEntity target) {
      if (this.isAlive() && !Systems.stopped(this) && target != this && this.canAttack(target)) {
         this.setTarget(target);
         if (this.getTarget() == target) {
            if (!this.open()) {
               this.entityData.set(OPEN, true);
               this.alert = 120;
               this.playSound(SoundEvents.BARREL_OPEN, 1.0F, 0.72F);
            } else if (this.alert < 95) {
               this.alert = 95;
            }
         }
      }
   }

   protected InteractionResult mobInteract(Player player, InteractionHand hand) {
      if (!(player.getItemInHand(hand).getItem() instanceof Frieren.Staff) && !this.open() && this.isAlive()) {
         if (!this.level().isClientSide) {
            this.reveal(player);
         }

         return InteractionResult.sidedSuccess(this.level().isClientSide);
      } else {
         return InteractionResult.PASS;
      }
   }

   public boolean hurt(DamageSource source, float damage) {
      if (!super.hurt(source, damage)) {
         return false;
      } else {
         if (!this.level().isClientSide && source.getEntity() instanceof LivingEntity actor) {
            this.reveal(actor);
         }

         return true;
      }
   }

   public boolean doHurtTarget(Entity e) {
      if (!this.ready()) {
         return false;
      } else {
         this.playSound(SoundEvents.IRON_TRAPDOOR_CLOSE, 0.88F, 0.82F);
         return super.doHurtTarget(e);
      }
   }

   protected void customServerAiStep() {
      super.customServerAiStep();
      if (!Systems.stopped(this)) {
         if (!this.open()) {
            this.setYRot((float)(90 * Mth.floor(this.getYRot() / 90.0F + 0.5F)));
            this.setYHeadRot(this.getYRot());
            this.setYBodyRot(this.getYRot());
            if (this.tickCount % 4 == 0) {
               Player player = this.level().getNearestPlayer(this, 1.45);
               if (player != null && !player.isShiftKeyDown() && this.hasLineOfSight(player)) {
                  this.reveal(player);
               }
            }
         } else {
            LivingEntity t = this.getTarget();
            if (t != null && t.isAlive() && this.canAttack(t) && this.distanceToSqr(t) < 289.0) {
               this.getLookControl().setLookAt(t, 34.0F, 30.0F);
               if (this.hasLineOfSight(t) && this.alert < 95) {
                  this.alert = 95;
               }
            }

            if (--this.alert <= 0) {
               this.setTarget(null);
               this.getNavigation().stop();
               this.entityData.set(OPEN, false);
               this.playSound(SoundEvents.BARREL_CLOSE, 0.64F, 0.82F);
            }
         }
      }
   }

   public void tick() {
      super.tick();
      if (this.level().isClientSide) {
         this.lidO = this.lid;
         this.lid = Mth.clamp(this.lid + (this.open() ? 0.15F : -0.105F), 0.0F, 1.0F);
      }
   }

   protected SoundEvent getHurtSound(DamageSource source) {
      return SoundEvents.WOOD_HIT;
   }

   protected SoundEvent getDeathSound() {
      return SoundEvents.WOOD_BREAK;
   }
}
