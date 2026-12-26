package dev.xelking.frieren;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

final class SpellsInMotion {
   static final List<SpellsInMotion> ACTIVE = new ArrayList<>();
   final ServerLevel w;
   final UUID caster;
   final UUID target;
   final String kind;
   final Vec3 a;
   final Vec3 b;
   final int life;
   final double scale;
   final Set<UUID> victims = new HashSet<>();
   int age = 0;
   Vec3 prev;

   SpellsInMotion(Cast c, String kind, Vec3 a, Vec3 b, int life) {
      this.w = c.w;
      this.caster = c.p.getUUID();
      this.kind = kind;
      this.a = a;
      this.b = b;
      this.life = life;
      this.prev = a;
      this.scale = c.scale;
      this.target = c.target == null ? null : c.target.getUUID();
   }

   static void launch(Cast c, String kind, Vec3 a, Vec3 b, int life) {
      ACTIVE.add(new SpellsInMotion(c, kind, a, b, life));
   }

   static int shatter(Cast c) {
      int before = ACTIVE.size();
      ACTIVE.removeIf(s -> s.w == c.w && s.kind.equals("column") && s.prev.distanceTo(c.eye) < 12.0);
      return before - ACTIVE.size();
   }

   static void tick(ServerLevel w) {
      ACTIVE.removeIf(s -> s.w == w && !s.update());
   }

   void fx(String type, Vec3 a, Vec3 b, int color, double width, int ticks) {
      Network.fx(this.w, type, a, b, color, width, ticks, -1);
   }

   List<LivingEntity> victims(ServerPlayer p, Vec3 center, double range) {
      return Cast.near(this.w, center, range, e -> Cast.hostile(p, e) || e.getUUID().equals(this.target) && Cast.canHit(p, e));
   }

   boolean update() {
      if (this.w.getPlayerByUUID(this.caster) instanceof ServerPlayer p && p.isAlive()) {
         this.age++;
         double t = (double)this.age / (double)this.life;
         Vec3 now = this.a.lerp(this.b, t);
         String var5 = this.kind;
         switch (var5) {
            case "serpent":
               Vec3 tangent = this.b.subtract(this.a).normalize();
               Vec3 side = tangent.cross(new Vec3(0.0, 1.0, 0.0)).normalize();
               Vec3 normal = tangent.cross(side);
               now = now.add(side.scale(0.72 * Math.sin(17.0 * t))).add(normal.scale(0.72 * Math.cos(17.0 * t)));
               this.fx("flame", this.prev, now, 16748598, 0.25, 10);
               Fields.ignite(this.w, now);

               for (LivingEntity exxx : this.victims(p, now, 2.1)) {
                  if (this.victims.add(exxx.getUUID()) && p.hasLineOfSight(exxx) && Cast.hit(p, exxx, (float)(12.0 * this.scale))) {
                     exxx.igniteForSeconds(4.0F);
                  }
               }
               break;
            case "blades":
               if ((this.age - 1) % 4 == 0) {
                  int n = (this.age - 1) / 4;
                  double range = 3.0 + (double)n * 0.92;
                  Vec3 eye = p.getEyePosition();
                  Vec3 end = eye.add(p.getLookAngle().scale(range));
                  this.fx(n % 2 == 0 ? "slash" : "backslash", eye, end, 15451369, range, 7);

                  for (LivingEntity exx : this.victims(p, p.position(), range)) {
                     if (Combat.front(p, exx, 0.25)) {
                        quickHit(p, exx, (float)((3.6 + (double)n * 0.8) * this.scale));
                     }
                  }
               }
               break;
            case "debris":
               if (this.target == null
                  || !(this.w.getEntity(this.target) instanceof LivingEntity exxxx)
                  || !Cast.canHit(p, exxxx)
                  || p.distanceToSqr(exxxx) > 784.0) {
                  return false;
               }

               if (this.age == 1 || this.age == 7 || this.age == 13) {
                  double angle = (double)this.age * 1.3;
                  Vec3 pos = Cast.center(exxxx);
                  Vec3 from = pos.add(3.0 * Math.cos(angle), 1.4, 3.0 * Math.sin(angle));
                  this.fx("rock", from, pos, 13741177, 0.38, 6);
                  State.set(exxxx, "flanked", 1);
                  quickHit(p, exxxx, (float)(3.9 * this.scale));
                  State.end(exxxx, "flanked");
               }
               break;
            case "plane":
               now = now.add(0.0, Math.sin(t * Math.PI) * 0.85, 0.0);
               if (!this.w.hasChunkAt(BlockPos.containing(now)) || !Cast.visible(this.w, p, this.prev, now)) {
                  this.land(p, this.prev);
                  return false;
               }

               this.fx("plane", this.prev, now, 16774874, 0.26, 3);
               if (this.age == this.life) {
                  this.land(p, now);
               }
               break;
            case "column":
               now = now.add(0.0, 4.0 * Math.sin(Math.PI * t), 0.0);
               this.fx("rock", this.prev, now, 11377029, 0.92, 3);
               if (!Cast.visible(this.w, p, this.prev, now)) {
                  now = this.prev;
                  this.age = this.life;
               }

               if (this.age >= this.life) {
                  this.fx("ring", now, now, 13878954, 3.4, 13);

                  for (LivingEntity ex : this.victims(p, now, 3.4)) {
                     if (Cast.hit(p, ex, (float)(13.0 * this.scale))) {
                        Cast.buff(ex, MobEffects.MOVEMENT_SLOWDOWN, 75, 2);
                        Cast.push(ex, new Vec3(0.0, 0.55, 0.0));
                     }
                  }
               }
               break;
            case "arrows":
               if ((this.age & 1) == 0) {
                  double phase = (double)this.age * 2.4;
                  double radius = this.age % 6 == 0 ? 0.0 : 1.7;
                  Vec3 impact = this.a.add(Math.cos(phase) * radius, 0.0, Math.sin(phase) * radius);
                  this.fx("beam", impact.add(1.7, 12.0, 1.7), impact, 16774581, 0.078, 7);

                  for (LivingEntity ex : this.victims(p, impact, 2.1)) {
                     quickHit(p, ex, (float)(2.8 * this.scale));
                  }
               }
               break;
            case "ruin":
               if (this.age == 1 || this.age == 20) {
                  this.fx("ring", this.a, this.a, 16751482, 10.0, 21);
               }

               if (this.age == this.life) {
                  this.fx("blast", this.a, this.a, 16753777, 10.0, 30);
                  this.w.playSound(null, BlockPos.containing(this.a), (SoundEvent)SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.85F, 0.82F);

                  for (LivingEntity e : this.victims(p, this.a, 10.0)) {
                     if (Cast.hit(p, e, (float)((29.0 - e.distanceToSqr(this.a) * 0.14) * this.scale))) {
                        Cast.push(e, e.position().subtract(this.a).normalize().scale(1.7).add(0.0, 0.45, 0.0));
                     }
                  }
               }
         }

         this.prev = now;
         return this.age < this.life;
      }

      return false;
   }

   static void quickHit(ServerPlayer p, LivingEntity e, float amount) {
      int old = e.invulnerableTime;
      e.invulnerableTime = 0;
      Cast.hit(p, e, amount);
      e.invulnerableTime = old;
   }

   void land(ServerPlayer p, Vec3 pos) {
      if (!p.isCreative()) {
         this.w.addFreshEntity(new ItemEntity(this.w, pos.x, pos.y, pos.z, new ItemStack(Items.PAPER)));
      }

      Network.mark(p, pos, "@plane/0", 140, 16174811, -1);
   }
}
