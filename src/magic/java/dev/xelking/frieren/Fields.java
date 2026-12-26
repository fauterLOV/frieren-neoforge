package dev.xelking.frieren;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.spell_engine.entity.SpellProjectile;

final class Fields {
   static final List<Fields> ACTIVE = new ArrayList<>();
   final ServerLevel w;
   final UUID caster;
   final String kind;
   final Vec3 a;
   final double r;
   final long start;
   final long until;
   final boolean strong;
   int strength;
   boolean burning;

   private Fields(Cast c, String kind, Vec3 pos, double radius, int duration, int strength) {
      this.w = c.w;
      this.caster = c.p.getUUID();
      this.kind = kind;
      this.a = pos;
      this.r = radius;
      this.start = State.now(c.p);
      this.until = this.start + (long)duration;
      this.strength = strength;
      this.strong = strength > 1;
   }

   static void create(Cast c, String kind, Vec3 pos, double radius, int duration, int strength) {
      ACTIVE.removeIf(fx -> fx.w == c.w && fx.caster.equals(c.p.getUUID()) && fx.kind.equals(kind) && fx.strong == strength > 1 && fx.finish());
      Fields f = new Fields(c, kind, pos, radius, duration, strength);
      ACTIVE.add(f);
      f.visual();
   }

   static boolean clear(Cast c, String kind, Vec3 pos, double r) {
      return ACTIVE.removeIf(f -> f.w == c.w && f.kind.equals(kind) && f.a.distanceTo(pos) <= r && f.finish());
   }

   boolean finish() {
      Network.fx(this.w, this.kind, this.a, this.a, 0, this.r, 0, -1);
      return true;
   }

   static boolean analyse(Cast c) {
      Fields hit = null;
      double nearest = c.eye.distanceTo(c.end) + 1.0E-5;

      for (Fields f : ACTIVE) {
         if (f.w == c.w && f.kind.equals("dome") && f.until > State.now(c.p)) {
            Vec3 offset = f.a.subtract(c.eye);
            double projection = offset.dot(c.dir);
            double disc = f.r * f.r - offset.lengthSqr() + projection * projection;
            if (!(disc < 0.0)) {
               double half = Math.sqrt(disc);
               double dist = projection - half;
               if (dist < 0.0) {
                  dist = projection + half;
               }

               if (dist >= 0.0 && dist < nearest) {
                  hit = f;
                  nearest = dist;
               }
            }
         }
      }

      if (hit == null) {
         return false;
      } else {
         Vec3 point = c.eye.add(c.dir.scale(nearest));
         Foundations.effect(c, "breach_dome", point, c.eye, 5111724, 1.24, 16);
         if (--hit.strength <= 0) {
            c.fx("dissolve", hit.a, hit.a, 6946756, hit.r, 24);
            hit.finish();
            ACTIVE.remove(hit);
            State.tell(c.p, "broken");
         } else {
            State.tell(c.p, "layers", hit.strength);
         }

         return true;
      }
   }

   static void ignite(ServerLevel level, Vec3 at) {
      for (Fields f : ACTIVE) {
         if (f.w == level && f.kind.equals("vortex") && !f.burning && f.a.distanceTo(at) <= f.r + 1.5) {
            f.burning = true;
            f.visual();
         }
      }
   }

   static boolean screens(ServerLevel level, Vec3 attacker, Vec3 victim) {
      for (Fields f : ACTIVE) {
         if (f.w == level && f.kind.equals("dome") && victim.distanceTo(f.a) < f.r && attacker.distanceTo(f.a) > f.r) {
            return true;
         }
      }

      return false;
   }

   static void tick(ServerLevel level) {
      long now = level.getGameTime();
      Iterator<Fields> it = ACTIVE.iterator();

      while (it.hasNext()) {
         Fields f = it.next();
         if (f.w == level) {
            if (now < f.until && level.hasChunkAt(BlockPos.containing(f.a))) {
               Player p = level.getPlayerByUUID(f.caster);
               if (p instanceof ServerPlayer) {
                  ServerPlayer owner = (ServerPlayer)p;
                  if (owner.isAlive()) {
                     if ((now - f.start) % 18L == 0L) {
                        f.visual();
                     }

                     f.apply(owner, (int)(now - f.start));
                     continue;
                  }
               }

               f.finish();
               it.remove();
            } else {
               f.finish();
               it.remove();
            }
         }
      }
   }

   void visual() {
      String var2 = this.kind;

      int color = switch (var2) {
         case "vortex" -> this.burning ? 16750677 : 12316391;
         case "gold" -> 16435796;
         case "dome" -> this.strong ? 15180520 : 8706555;
         case "chaos" -> 15503805;
         case "tod" -> 12411320;
         default -> 14409197;
      };
      Network.fx(this.w, this.kind, this.a, this.a, color, this.r, (int)Math.min(32L, this.until - this.w.getGameTime()), -1);
   }

   void apply(ServerPlayer p, int age) {
      if (this.kind.equals("dome") || this.kind.equals("chaos")) {
         projectiles(p, this.w, this.a, this.r, this.kind.equals("chaos"), this.kind.equals("chaos"));
      }

      if (!this.kind.equals("gold")) {
         if (!this.kind.equals("tod")) {
            if (age % 2 == 0) {
               for (LivingEntity e : Cast.near(this.w, this.a, this.r + 1.8, ex -> Cast.hostile(p, ex))) {
                  Vec3 delta = e.position().subtract(this.a);
                  String var7 = this.kind;
                  switch (var7) {
                     case "dome":
                        if (delta.length() >= this.r - 1.45 && delta.length() <= this.r + 0.8) {
                           Cast.push(e, delta.normalize().scale(0.58).add(0.0, 0.08, 0.0));
                        }
                        break;
                     case "vortex":
                        if (!(delta.length() > this.r + 1.0)) {
                           if (!this.burning && e.isOnFire()) {
                              this.burning = true;
                              this.visual();
                           }

                           Vec3 v = delta.normalize().scale(-0.43).add(-delta.z * 0.11, 0.33, delta.x * 0.11);
                           if (!State.has(e, "gold") && !screens(this.w, this.a, Cast.center(e))) {
                              Cast.push(e, v);
                           }

                           if (age % 20 == 0 && Cast.hit(p, e, this.burning ? 5.0F : 2.5F) && this.burning) {
                              e.igniteForSeconds(2.0F);
                           }
                        }
                        break;
                     case "mist":
                        if (age % 10 == 0) {
                           State.set(e, "blind", 15);
                           if (e instanceof Mob m) {
                              m.setTarget(null);
                           }

                           Cast.buff(e, MobEffects.MOVEMENT_SLOWDOWN, 18, 2);
                           Cast.buff(e, MobEffects.BLINDNESS, 28, 0);
                        }
                        break;
                     case "chaos":
                        if (age % 20 == 0 && !(delta.length() > this.r)) {
                           LivingEntity victim = Myths.curse(p, e);
                           if (!State.has(victim, "awake")) {
                              Cast.bind(victim, "sleep", 23);
                              if (victim instanceof ServerPlayer mage) {
                                 State.mana(mage, State.mana(mage) - 3);
                              }

                              if (victim != p) {
                                 State.mana(p, State.mana(p) + 2);
                              }

                              Network.fx(this.w, "drain", Cast.center(victim), this.a.add(0.0, 1.51, 0.0), 16492225, 0.045, 17, -1);
                           }
                        }
                  }
               }
            }
         } else {
            if (age == 239) {
               Network.fx(this.w, "blast", this.a, this.a, 11291559, this.r, 25, -1);

               for (LivingEntity e : Cast.near(this.w, this.a, this.r, ex -> Cast.hostile(p, ex))) {
                  LivingEntity victim = Myths.curse(p, e);
                  boolean landed = victim == p ? p.hurt(p.damageSources().magic(), 13.0F) : Cast.hit(p, e, 22.0F);
                  if (landed) {
                     Cast.buff(victim, MobEffects.WITHER, 120, 1);
                  }
               }
            }
         }
      }
   }

   static void projectiles(ServerPlayer p, ServerLevel w, Vec3 center, double r, boolean reflect) {
      projectiles(p, w, center, r, reflect, false);
   }

   static void projectiles(ServerPlayer p, ServerLevel w, Vec3 center, double r, boolean reflect, boolean flower) {
      for (Projectile shot : w.getEntitiesOfClass(Projectile.class, Cast.box(center, r + 1.5))) {
         Entity owner = shot.getOwner();
         if (owner != p) {
            if (owner instanceof LivingEntity) {
               LivingEntity e = (LivingEntity)owner;
               if (Cast.friend(p, e)) {
                  continue;
               }
            }

            if (!State.has(shot, "deflected")) {
               Vec3 d = shot.position().subtract(center);
               Vec3 speed = shot.getDeltaMovement();
               if (!(d.length() > r + 1.5) && !(d.dot(speed) >= 0.0) && !(speed.lengthSqr() < 0.002)) {
                  if (reflect) {
                     shot.setOwner(p);
                     shot.setDeltaMovement(speed.scale(-1.05));
                     shot.hurtMarked = true;
                     State.set(shot, "deflected", 40);
                     if (shot instanceof SpellProjectile) {
                        SpellProjectile spell;
                        LivingEntity var10001;
                        label43: {
                           spell = (SpellProjectile)shot;
                           if (owner instanceof LivingEntity living && Cast.canHit(p, living)) {
                              var10001 = living;
                              break label43;
                           }

                           var10001 = null;
                        }

                        spell.setFollowedTarget(var10001);
                     }

                     if (flower) {
                        Network.fx(w, "leaf_guard", shot.position(), center, 10475114, 0.72, 13, -1);
                     }
                  } else {
                     shot.discard();
                  }

                  w.sendParticles(ParticleTypes.END_ROD, shot.getX(), shot.getY(), shot.getZ(), 7, 0.12, 0.12, 0.12, 0.05);
               }
            }
         }
      }
   }
}
