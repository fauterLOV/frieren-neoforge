package dev.xelking.frieren;

import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class Foundations {
   static boolean cast(Cast c) {
      ServerPlayer p = c.p;
      ServerLevel w = c.w;
      LivingEntity t = c.target;
      Vec3 at = c.at;
      ItemStack off = c.off;
      String var6 = c.id;
      switch (var6) {
         case "lift":
            int hits = 0;

            for (ItemEntity item : w.getEntitiesOfClass(ItemEntity.class, new AABB(c.eye, c.end).inflate(2.0))) {
               double along = item.position().subtract(c.eye).dot(c.dir);
               if (!(along < -0.5)
                  && !(along > c.end.distanceTo(c.eye) + 1.0)
                  && !(item.distanceToSqr(c.eye.add(c.dir.scale(along))) > 4.0)
                  && p.hasLineOfSight(item)) {
                  effect(c, "lift_item", item.position(), c.eye, 16766610, 0.03, 10);
                  item.setNoPickUpDelay();
                  item.teleportTo(p.getX(), p.getY() + 0.4, p.getZ());
                  if (++hits == 32) {
                     break;
                  }
               }
            }

            if (hits == 0) {
               return State.fail(p, "items");
            }
            break;
         case "flight":
            State.flight(p, !State.has(p, "flight"));
            State.tell(p, State.has(p, "flight") ? "fly_on" : "fly_off");
            if (!Casting.hidden(p)) c.aura(p, "lift", 11855101, 0.8, 26);
            break;
         case "barrier":
            State.data(p).putInt("cells", 3);
            State.set(p, "barrier", 100);
            break;
         case "sanctuary":
            Fields.create(c, "dome", p.position(), 7.0, 300, 1);
            break;
         case "dispel":
            LivingEntity e = (LivingEntity)(t == null ? p : t);
            boolean cleanse = e == p || Cast.friend(p, e) || e instanceof Player && !c.enemy() || !(e instanceof Enemy) && !(e instanceof Player);

            for (MobEffectInstance effect : List.copyOf(e.getActiveEffects())) {
               if (((MobEffect)effect.getEffect().value()).getCategory() == (cleanse ? MobEffectCategory.HARMFUL : MobEffectCategory.BENEFICIAL)) {
                  e.removeEffect(effect.getEffect());
               }
            }

            if (cleanse) {
               State.end(e, "obscure", "blind", "mute", "art", "stun");
            } else {
               State.end(e, "suppress", "quiet", "guise", "counter", "hair", "dense", "wings", "cloak");
               if (!Casting.hidden(p)) c.beam(e, 15521279, 0.05);
            }

            effect(c, "dispel", e.position(), Cast.center(e), 0xFFE69E, 1.6, 17);
            break;
         case "unbind":
            LivingEntity a = c.ally();
            Cast.unbind(a);
            if (w.getBlockState(a.blockPosition()).is(Blocks.COBWEB)) {
               int i = 1;

               while (i <= 3 && !Cast.move(a, a.position().add(0.0, (double)i, 0.0))) {
                  i++;
               }
            }

            effect(c, "unbind", a.position(), Cast.center(a), 0xFFBD41, 1, 17);
            break;
         case "breach":
            if (!Fields.analyse(c) && !Seals.unseal(c)) {
               if (t == null || !c.enemy() || State.shield(t) == 0 && !State.has(t, "dense") && !State.has(t, "cloak")) {
                  return State.fail(p, "no_barrier");
               }

               Vec3 point = State.has(t, "barrier") ? shieldCenter(t) : Cast.center(t);
               shatter(t);
               State.end(t, "cloak");
               effect(c, "breach", point, c.eye, 0x61FFA0, .9, 14);
            }
            break;
         case "seal":
            if (!(t instanceof Mob) || !c.enemy() || !Cast.minor(t) || !(t instanceof Enemy)) {
               return State.fail(p, "monster");
            }

            Cast.bind(t, "seal", 700);
            break;
         case "sense": {
            List<LivingEntity> found = Cast.near(w, p.position(), 28.0, sensed -> sensed != p && !Casting.hidden(sensed));

            for (LivingEntity sensed : found) {
               c.mark(sensed, 160, sensed instanceof Enemy ? 16753579 : 10149117);
            }

            State.tell(p, "count", found.size());
            effect(c, "sense", p.position(), p.getEyePosition(), 12113151, 12.0, 36);
            break;
         }
         case "suppress":
            State.set(p, "suppress", 900);
            Echoes.hide(p, 16);
            State.tell(p, "hidden");
            break;
         case "traces":
            return Echoes.show(c, false);
         case "memory":
            Catalog.Entry last = Catalog.BY_ID.get(State.data(p).getString("lastSpell"));
            if (!(t instanceof ServerPlayer other) || last == null || !State.here(p, State.data(p), "last")) {
               return State.fail(p, "memory_target");
            }

            Vec3 pos = State.point(State.data(p), "last");
            State.tell(other, "memory", p.getDisplayName(), last.name(), State.xyz(pos));
            Network.mark(other, pos, p.getName().getString(), 200, 16105182, -1);
            effect(c, "memory", c.eye.add(c.dir.scale(.8)).add(0, -.18, 0), Cast.center(other), 0xFFE297, .035, 9);
            break;
         case "appraisal":
            if (t != null) {
               State.tell(
                  p,
                  "appraise",
                  t.getName(),
                  Math.round(t.getHealth()),
                  Math.round(t.getMaxHealth()),
                  t.getArmorValue(),
                  State.shield(t),
                  t.getActiveEffects().size()
               );
            } else {
               if (!c.solid()) {
                  return c.miss();
               }

               State.tell(p, "block", c.state().getBlock().getName(), c.state().getDestroySpeed(w, c.pos()), c.state().getLightEmission(w, c.pos()));
            }
            Network.personal(p, "appraisal", c.eye.add(c.dir.scale(.85)).add(0, -.16, 0), at, 0xB9F5FF, .64, 17);
            break;
         default:
            throw new IllegalArgumentException(c.id);
      }

      return true;
   }

   static void effect(Cast c, String kind, Vec3 from, Vec3 to, int tint, double size, int duration) {
      if (Casting.hidden(c.p)) Network.personal(c.p, kind, from, to, tint, size, duration);
      else c.fx(kind, from, to, tint, size, duration);
   }

   private static Vec3 shieldCenter(LivingEntity e) {
      return e.getEyePosition().add(e.getLookAngle().scale(1.65)).add(0, -.16, 0);
   }

   static void shatter(LivingEntity e) {
      boolean cells = State.has(e, "barrier");
      boolean wrap = State.has(e, "dense") || State.has(e, "cloak");
      State.end(e, "barrier", "dense");
      ServerLevel w = (ServerLevel)e.level();
      if (cells) {
         Vec3 n = e.getLookAngle();
         Vec3 origin = shieldCenter(e);
         Network.fx(w, "collapse", origin, origin.add(n), 11138047, 1.0, 16, -1);
      } else if (wrap) {
         Network.fx(w, "break", Cast.center(e), Cast.center(e), 10017535, 1.0, 14, e.getId());
      }

      if (e instanceof ServerPlayer mage) {
         Network.sync(mage, false);
      }
   }

   private Foundations() {
   }
}
