package dev.xelking.frieren;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent.Post;
import net.spell_power.api.SpellPowerMechanics;

final class Systems {
   private static final AttributeModifier RESTRAINT = new AttributeModifier(Frieren.id("restraint"), -1.0, Operation.ADD_MULTIPLIED_TOTAL);

   static void register(IEventBus bus) {
      bus.addListener(Systems::levelTick);
      bus.addListener(Systems::entityTick);
      bus.addListener(Systems::playerTick);
      bus.addListener(Systems::hurt);
      bus.addListener(Systems::target);
      bus.addListener(Seals::use);
      bus.addListener(Seals::destroy);
      bus.addListener((net.neoforged.neoforge.event.entity.living.LivingDeathEvent ev) -> {
         if (ev.getEntity() instanceof ServerPlayer p) {
            Seals.death(p);
            State.flight(p, false);
            Echoes.leave(p);
         }
      });
      bus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent ev) -> {
         if (ev.getEntity() instanceof ServerPlayer p) {
            State.flight(p, false);
            Network.sync(p, false);
            Auras.replay(p, p);
         }
      });
      bus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.StartTracking ev) -> {
         if (ev.getEntity() instanceof ServerPlayer p) {
            Auras.replay(p, ev.getTarget());
         }
      });
      bus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent ev) -> {
         if (ev.getEntity() instanceof ServerPlayer p) {
            State.flight(p, false);
            State.end(p, "reflect");
            Echoes.leave(p);
            Network.forget(p);
         }
      });
      bus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent ev) -> {
         if (ev.getEntity() instanceof ServerPlayer p) {
            Network.sync(p, false);
         }
      });
      bus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent ev) -> {
         if (ev.getEntity() instanceof ServerPlayer p) {
            Echoes.leave(p);
            Network.sync(p, false);
            Auras.replay(p, p);
         }
      });
      bus.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent ev) -> {
         Echoes.reset();
         Fields.ACTIVE.clear();
         SpellsInMotion.ACTIVE.clear();
      });
   }

   static void levelTick(Post ev) {
      if (ev.getLevel() instanceof ServerLevel level) {
         Fields.tick(level);
         SpellsInMotion.tick(level);
         Echoes.tick(level);
      }
   }

   static void playerTick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post ev) {
      if (ev.getEntity() instanceof ServerPlayer p && p.isAlive()) {
         CompoundTag n = State.data(p);
         ServerLevel w = p.serverLevel();
         long now = State.now(p);
         if (State.has(p, "deflect")) {
            Fields.projectiles(p, w, Cast.center(p), 3.0, true);
         }

         if (State.has(p, "flight") && !p.getAbilities().mayfly && !p.isSpectator()) {
            State.flight(p, false);
         }

         if (n.getBoolean("resting")) {
            if (!State.here(p, n, "camp") || p.distanceToSqr(State.point(n, "camp")) > 1.8 || p.isInWater() || !p.onGround()) {
               State.end(p, "rest", "resting");
               State.tell(p, "rest_cancel");
            } else if (!State.has(p, "rest")) {
               p.heal(6.0F);
               p.resetStat(Stats.CUSTOM.get(Stats.TIME_SINCE_REST));
               State.end(p, "resting");
               State.tell(p, "rested");
            }
         }

         if (n.contains("alarmAt") && w.getDayTime() >= n.getLong("alarmAt")) {
            State.end(p, "alarmAt");
            Cast.buff(p, MobEffects.MOVEMENT_SPEED, 400, 0);
            State.tell(p, "morning");
            w.playSound(null, p.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 0.6F, 1.4F);
         }

         if (p.tickCount % 5 != 0) {
            return;
         }

         boolean flying = State.has(p, "flight");
         boolean reflective = State.has(p, "reflect");
         if ((flying || reflective) && !p.isCreative() && p.tickCount % 20 == 0) {
            int rate = (flying ? 3 : 0) + (reflective ? 4 : 0);
            State.mana(p, State.mana(p) - rate);
            if (State.mana(p) == 0) {
               State.flight(p, false);
               State.end(p, "reflect");
               State.tell(p, "exhausted");
            }
         } else if (!flying && !reflective && !State.has(p, "restMana")) {
            State.mana(p, State.mana(p) + 2);
         }

         if (State.has(p, "full") || State.has(p, "sustain")) {
            FoodData food = p.getFoodData();
            food.setExhaustion(Math.max(0.0F, food.getExhaustionLevel() - 0.1F));
         }

         if (p.tickCount % 10 == 0) {
            Mini.expire(p, Attributes.SCALE, "tall");
            Mini.expire(p, Attributes.BLOCK_INTERACTION_RANGE, "reach");
            Mini.expire(p, SpellPowerMechanics.HASTE.attributeEntry, "quick");
            if (State.has(p, "hair")) {
               for (LivingEntity e : Cast.near(w, p.position(), 3.5, x -> Cast.hostile(p, x))) {
                  Cast.bind(e, "root", 15);
                  Network.fx(w, "thread", Cast.center(p), Cast.center(e), 16374192, 0.055, 11, -1);
                  if (p.tickCount % 20 == 0) {
                     Cast.hit(p, e, 3.0F);
                  }
               }
            }

            if (State.has(p, "scent")) {
               for (Animal animal : w.getEntitiesOfClass(Animal.class, p.getBoundingBox().inflate(9.0))) {
                  if (animal.distanceToSqr(p) > 4.0 && !animal.isPassenger()) {
                     animal.getNavigation().moveTo(p, 1.12);
                  }
               }
            }

            if (State.has(p, "clean") || State.has(p, "scent")) {
               w.sendParticles(ParticleTypes.CHERRY_LEAVES, p.getX(), p.getY() + 1.0, p.getZ(), 3, 0.4, 0.55, 0.4, 0.03);
            }

            if (State.has(p, "playful")) {
               w.sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 0.6, p.getZ(), 2, 0.5, 0.3, 0.5, 0.02);
            }
         }

         Network.tick(p);
         return;
      }
   }

   static boolean asleep(LivingEntity e) {
      return State.has(e, "sleep") && !State.has(e, "awake");
   }

   static boolean stopped(LivingEntity e) {
      return State.has(e, "gold")
         || State.has(e, "seal")
         || asleep(e)
         || State.has(e, "stun")
         || State.has(e, "bird")
         || State.has(e, "sorganeil")
         || State.has(e, "wire")
         || State.has(e, "root");
   }

   static void updateRestraint(LivingEntity e) {
      if (e instanceof Player) {
         AttributeInstance speed = e.getAttribute(Attributes.MOVEMENT_SPEED);
         if (speed != null) {
            boolean active = speed.hasModifier(RESTRAINT.id());
            if (stopped(e)) {
               if (!active) {
                  speed.addTransientModifier(RESTRAINT);
               }
            } else if (active) {
               speed.removeModifier(RESTRAINT.id());
            }
         }
      }
   }

   static void entityTick(net.neoforged.neoforge.event.tick.EntityTickEvent.Post ev) {
      if (ev.getEntity() instanceof LivingEntity e && e.level() instanceof ServerLevel w && e.getPersistentData().contains("frieren_magic") && e.isAlive()) {
         CompoundTag n = State.data(e);
         if (State.has(e, "warm")) {
            e.setTicksFrozen(0);
         }

         if (State.has(e, "antidote")) {
            e.removeEffect(MobEffects.POISON);
         }

         if (State.has(e, "sorganeil")
            && e.tickCount % 2 == 0
            && (!n.hasUUID("binder") || !(w.getEntity(n.getUUID("binder")) instanceof ServerPlayer p) || !p.isAlive() || !Control.sight(p, e))) {
            State.end(e, "sorganeil");
            Network.fx(w, "release", e.position(), Cast.center(e), 15584740, 0.8, 9, e.getId());
         }

         if (State.has(e, "wire") && e.tickCount % 5 == 0) {
            if (n.hasUUID("wireCaster")
               && w.getEntity(n.getUUID("wireCaster")) instanceof ServerPlayer p
               && !(p.distanceToSqr(e) > 289.0)
               && p.hasLineOfSight(e)) {
               Network.fx(w, "thread", p.getEyePosition(), Cast.center(e), 16766687, 0.03, 7, p.getId());
               if (e.tickCount % 20 == 0) {
                  Cast.hit(p, e, 3.0F);
               }
            } else {
               State.end(e, "wire");
            }
         }

         updateRestraint(e);
         if (stopped(e)) {
            if (e instanceof Mob m) {
               m.setTarget(null);
               m.getNavigation().stop();
               m.setSpeed(0.0F);
            }

            Vec3 v = e.getDeltaMovement();
            e.setDeltaMovement(0.0, Math.min(0.0, v.y), 0.0);
            if (asleep(e) && State.has(e, "dreaming") && e.tickCount % 40 == 0) {
               e.heal(1.0F);
            }
         }

         if (State.has(e, "bleed")
            && e.tickCount % 10 == 0
            && n.hasUUID("bloodCaster")
            && w.getEntity(n.getUUID("bloodCaster")) instanceof ServerPlayer blood
            && blood.distanceToSqr(e) < 4096.0) {
            Network.personal(blood, "foot", e.position(), e.position(), 15354728, 0.21, 75);
         }

         if (e instanceof Mob m && n.hasUUID("owner") && !(e instanceof Familiar)) {
            if (!State.has(e, "thrall")) {
               State.end(m, "owner");
               m.setTarget(null);
            } else if (e.tickCount % 10 == 0 && w.getEntity(n.getUUID("owner")) instanceof ServerPlayer px) {
               LivingEntity victim = Cast.near(w, m.position(), 16.0, x -> x != m && Cast.hostile(px, x)).stream().findFirst().orElse(null);
               m.setTarget(victim);
               if (victim == null && m.distanceToSqr(px) > 12.0) {
                  m.getNavigation().moveTo(px, 1.12);
               }
            }
         }

         return;
      }
   }

   static void target(LivingChangeTargetEvent ev) {
      LivingEntity mob = ev.getEntity();
      LivingEntity victim = ev.getNewAboutToBeSetTarget();
      if (victim != null && !mob.level().isClientSide) {
         if (stopped(mob)
            || State.has(mob, "blind")
            || State.has(mob, "peace")
            || State.has(mob, "obscure")
            || State.has(victim, "disregard")
            || State.has(victim, "guise")
            || State.has(victim, "suppress") && mob.distanceToSqr(victim) > 16.0
            || State.has(mob, "thrall") && State.data(mob).hasUUID("owner") && victim.getUUID().equals(State.data(mob).getUUID("owner"))) {
            ev.setCanceled(true);
         }
      }
   }

   static void hurt(LivingIncomingDamageEvent ev) {
      LivingEntity victim = ev.getEntity();
      if (victim.level() instanceof ServerLevel w) {
         DamageSource source = ev.getSource();
         Entity actor = source.getEntity();
         if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            boolean melee = actor instanceof LivingEntity
               && source.getDirectEntity() == actor
               && (source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK) || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO));
            boolean magic = source.is(DamageTypes.MAGIC)
               || source.is(DamageTypes.INDIRECT_MAGIC)
               || source.typeHolder().unwrapKey().map(k -> k.location().getNamespace().startsWith("spell_")).orElse(false);
            if (actor instanceof LivingEntity e && e != victim) {
               if (melee && stopped(e)) {
                  ev.setCanceled(true);
                  return;
               }

               if (e instanceof ServerPlayer p) {
                  if (Cast.friend(p, victim) && victim instanceof Familiar) {
                     ev.setCanceled(true);
                     return;
                  }

                  if (State.has(p, "suppress") || State.has(p, "guise")) {
                     State.end(p, "suppress", "guise");
                     Network.fx(w, "unmask", p.position(), Cast.center(p), 15719077, 1.0, 8, p.getId());
                  }
               }

               if (Fields.screens(w, Cast.center(e), Cast.center(victim))) {
                  ev.setCanceled(true);
                  return;
               }
            }

            if (victim instanceof Familiar f && f.kind().equals("phantom")) {
               f.discard();
               ev.setCanceled(true);
               return;
            }

            if (!State.has(victim, "gold") && (!magic || !State.has(victim, "cloak"))) {
               if (melee && State.has(victim, "counter") && victim instanceof ServerPlayer p && actor instanceof LivingEntity attacker) {
                  State.end(p, "counter");
                  ev.setCanceled(true);
                  Cast.bind(attacker, "stun", 35);
                  Cast.hit(p, attacker, 6.0F);
                  Network.fx(w, "slash", p.getEyePosition(), Cast.center(attacker), 16305295, 2.0, 10, -1);
                  return;
               }

               if (victim instanceof ServerPlayer p && State.has(p, "foresight") && actor != null) {
                  Vec3 side = p.getLookAngle().cross(new Vec3(0.0, 1.0, 0.0)).normalize().scale(1.8);
                  Vec3 old = p.position();
                  if (Cast.move(p, old.add(side)) || Cast.move(p, old.subtract(side))) {
                     int left = State.data(p).getInt("dodges") - 1;
                     State.data(p).putInt("dodges", left);
                     if (left <= 0) {
                        State.end(p, "foresight");
                     }

                     Network.fx(w, "streak", old, p.position(), 11329535, 0.18, 12, -1);
                     ev.setCanceled(true);
                     return;
                  }
               }

               if (State.shield(victim) > 0 && !State.has(victim, "flanked")) {
                  Entity shot = source.getDirectEntity();
                  Vec3 origin = actor == null ? source.getSourcePosition() : Cast.center(actor);
                  Vec3 incoming = shot instanceof Projectile && shot.getDeltaMovement().lengthSqr() > 1.0E-6
                     ? shot.getDeltaMovement().normalize().scale(-1.0)
                     : (origin == null ? Vec3.ZERO : origin.subtract(Cast.center(victim)).normalize());
                  if (incoming.dot(victim.getLookAngle()) > 0.16) {
                     int left = State.shield(victim) - (ev.getAmount() > 10.0F ? 2 : 1);
                     State.data(victim).putInt("cells", left);
                     if (left <= 0) {
                        Foundations.shatter(victim);
                     } else {
                        Auras.change(victim, "barrier", (int)(State.data(victim).getLong("barrier") - State.now(victim)));
                        if (victim instanceof ServerPlayer px) {
                           Network.sync(px, false);
                        }
                     }

                     Vec3 normal = victim.getLookAngle();
                     Vec3 offset = incoming.subtract(normal.scale(normal.dot(incoming))).scale(0.84);
                     Vec3 plate = victim.getEyePosition().add(normal.scale(1.64)).add(0.0, -0.16, 0.0).add(offset);
                     if (left > 0) {
                        Network.fx(w, "fracture", plate, plate.add(normal), 11400191, 1.0, 12, -1);
                     }

                     w.playSound(
                        null,
                        plate.x,
                        plate.y,
                        plate.z,
                        Resonance.get(left <= 0 ? "break" : "parry"),
                        SoundSource.PLAYERS,
                        0.8F,
                        left <= 0 ? 1.0F : 1.05F - 0.12F * (float)(2 - left)
                     );
                     ev.setCanceled(true);
                     return;
                  }
               }

               if (State.has(victim, "vision")) {
                  int kind = State.data(victim).getInt("future");
                  if (kind == 0 && source.is(DamageTypeTags.IS_FIRE)
                     || kind == 1 && source.is(DamageTypeTags.IS_FALL)
                     || kind == 2 && (melee || source.is(DamageTypeTags.IS_PROJECTILE))) {
                     ev.setAmount(ev.getAmount() * 0.18F);
                     State.end(victim, "vision");
                  }
               }

               if (victim instanceof ServerPlayer px && State.has(px, "dense")) {
                  float covered = Math.min(ev.getAmount() * 0.5F, (float)State.mana(px) / 2.0F);
                  State.mana(px, State.mana(px) - (int)Math.ceil((double)(covered * 2.0F)));
                  ev.setAmount(ev.getAmount() - covered);
               }

               if (melee && actor instanceof ServerPlayer px) {
                  weapon(ev, px, victim, w);
               }

               if (melee && actor instanceof LivingEntity e && victim instanceof ServerPlayer px && State.has(px, "wings") && px.distanceToSqr(e) < 25.0) {
                  Cast.hit(px, e, 4.0F);
               }

               if (victim.getPersistentData().contains("frieren_magic")) {
                  if (State.has(victim, "seal") || State.has(victim, "sleep")) {
                     Network.fx(w, "release", victim.position(), Cast.center(victim), 14858997, 0.68, 12, victim.getId());
                  }

                  State.end(victim, "seal", "sleep", "dreaming", "peace", "resting", "rest");
                  updateRestraint(victim);
               }
            } else {
               ev.setCanceled(true);
            }
         }
      }
   }

   static void weapon(LivingIncomingDamageEvent ev, ServerPlayer p, LivingEntity e, ServerLevel w) {
      if (State.has(p, "sword") && p.getMainHandItem().getItem() instanceof Frieren.Staff) {
         ev.setAmount(ev.getAmount() + 9.0F);
         Cast.buff(e, MobEffects.MOVEMENT_SLOWDOWN, 36, 1);
         Network.fx(w, "slash", p.getEyePosition(), Cast.center(e), 16766301, 2.3, 10, -1);
         useCharge(p, "sword", "cuts");
      }

      if (State.has(p, "gust")) {
         Vec3 eye = p.getEyePosition();
         Vec3 end = eye.add(p.getLookAngle().scale(16.0));
         Network.fx(w, "stream", eye, end, 11010022, 0.7, 12, -1);
         useCharge(p, "gust", "gusts");
         ev.setAmount(ev.getAmount() + 3.0F);

         for (LivingEntity other : Cast.near(w, p.position(), 16.0, m -> m != e && Cast.hostile(p, m))) {
            if (Combat.inLine(eye, end, Cast.center(other), 1.7) && p.hasLineOfSight(other)) {
               Cast.hit(p, other, 7.0F);
            }
         }
      }
   }

   static void useCharge(ServerPlayer p, String power, String key) {
      int value = State.data(p).getInt(key) - 1;
      State.data(p).putInt(key, value);
      if (value <= 0) {
         State.end(p, power);
      }
   }

   private Systems() {
   }
}
