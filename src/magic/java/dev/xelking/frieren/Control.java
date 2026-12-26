package dev.xelking.frieren;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class Control {
   static boolean cast(Cast c) {
      ServerPlayer p = c.p;
      ServerLevel w = c.w;
      LivingEntity t = c.target;
      Vec3 at = c.at;
      ItemStack off = c.off;
      String var6 = c.id;
      switch (var6) {
         case "auserlese":
            if (!c.enemy() || !(t instanceof ServerPlayer) && (!(t instanceof Enemy) || !Cast.minor(t))) {
               return State.fail(p, "monster");
            }

            int theirs = t instanceof ServerPlayer other ? State.mana(other) : Math.round(t.getMaxHealth() * 2.2F + (float)(t.getArmorValue() * 2));
            int ours = State.mana(p);
            c.fx("scales", Cast.center(p), at, 16373627, 1.0, 32);
            if (ours <= theirs) {
               Cast.bind(p, "root", 100);
               State.set(p, "mute", 60);
            } else if (t instanceof Mob monster) {
               State.data(t).putUUID("owner", p.getUUID());
               State.set(t, "thrall", 500);
               monster.setTarget(null);
            } else {
               Cast.bind(t, "root", 100);
               State.set(t, "mute", 60);
            }

            State.tell(p, ours > theirs ? "won" : "lost", ours, theirs);
            break;
         case "sorganeil":
            if (!c.enemy() || !sight(p, t)) {
               return State.fail(p, "whole");
            }

            Cast.bind(t, "sorganeil", 200);
            State.data(t).putUUID("binder", p.getUUID());
            break;
         case "empathy":
            if (!(t instanceof ServerPlayer other) || !Echoes.familiar(p, other)) {
               return State.fail(p, "spend_time");
            }

            Catalog.Entry spell = Catalog.BY_ID.get(State.data(other).getString("lastSpell"));
            if (spell == null || State.knows(p, spell) || Casting.hidden(other)) {
               return State.fail(p, "nothing_new");
            }

            State.learn(p, spell);
            c.beam(t, 16164802, 0.05);
            break;
         case "double":
            Familiar echo = Familiars.find(p, "double");
            if (echo != null) {
               return exchange(p, echo, false);
            }

            return Familiars.create(c, "double", 600);
         case "hair":
            State.set(p, "hair", 240);
            break;
         case "jilwer":
            Cast.push(p, c.dir.scale(1.85).add(0.0, 0.13, 0.0));
            p.fallDistance = 0.0F;
            Cast.buff(p, MobEffects.SLOW_FALLING, 18, 0);
            c.fx("streak", Cast.center(p), c.end, 16774855, 0.13, 9);
            break;
         case "counter":
            State.set(p, "counter", 30);
            c.aura(p, "wind", 16372618, 1.2, 30);
            break;
         case "mind":
            if (!(t instanceof Mob m) || !(t instanceof Enemy) || !Cast.minor(t) || !c.enemy() || Familiars.is(t) || !Combat.front(t, p, 0.48)) {
               return State.fail(p, "eye_contact");
            }

            State.set(m, "peace", 240);
            m.setTarget(null);
            m.getNavigation().stop();
            c.beam(m, 10994943, 0.05);
            break;
         case "examen":
            if (!c.enemy()) {
               return c.miss();
            }

            int will = Math.round(t.getHealth() + (float)t.getArmorValue()) + (t instanceof ServerPlayer mage ? State.mana(mage) / 3 : 0);
            boolean weak = will <= State.mana(p) / 4;
            if (weak) {
               Cast.bind(t, "root", 80);
            } else {
               Cast.buff(t, MobEffects.WEAKNESS, 150, 0);
               c.mark(t, 150, 16367518);
            }

            State.tell(p, weak ? "will_weak" : "will_strong", will);
            break;
         case "bind":
            if (!c.enemy()) {
               return c.miss();
            }

            Cast.bind(t, "root", 80);
            break;
         case "guise":
            State.set(p, "guise", 600);
            Echoes.hide(p, 32);
            break;
         case "read_memory":
            if (t == null || Casting.hidden(t)) {
               return c.miss();
            }

            Catalog.Entry last = Catalog.BY_ID.get(State.data(t).getString("lastSpell"));
            if (last != null && State.here(t, State.data(t), "last")) {
               Vec3 place = State.point(State.data(t), "last");
               State.tell(p, "memory", t.getName(), last.name(), State.xyz(place));
               Network.mark(p, place, t.getName().getString(), 140, 15913466, -1);
            } else {
               LivingEntity attacker = t.getLastHurtByMob();
               LivingEntity victim = t.getLastHurtMob();
               State.tell(
                  p, "combat_memory", attacker == null ? Frieren.tr("none") : attacker.getName(), victim == null ? Frieren.tr("none") : victim.getName()
               );
            }

            c.beam(t, 15124735, 0.043);
            break;
         case "erase_memory":
            Echoes.erase(p);
            Echoes.hide(p, 15);
            State.end(p, "lastSpell", "lastDim", "lastPos", "lastTime");
            c.ring(p.position(), 11309550, 6.0);
            break;
         case "disregard":
            for (LivingEntity a : c.party(10.0)) {
               State.set(a, "disregard", 200);
               Echoes.hide(a, 24);
            }
            break;
         case "zart":
            LivingEntity e = (LivingEntity)(t == null ? p : t);
            if (e != p && (!(e instanceof Mob) || !(e instanceof Enemy) || !Cast.minor(e) || !c.enemy())) {
               return State.fail(p, "monster");
            }

            Vec3 old = e.position();
            boolean moved = false;

            for (int y = 16; y > 2; y--) {
               if (Cast.move(e, old.add(0.0, (double)y, 0.0))) {
                  moved = true;
                  break;
               }
            }

            if (!moved) {
               return State.fail(p, "room");
            }

            c.fx("gate", old, e.position(), 15120383, 1.1, 20);
            if (e == p) {
               Cast.buff(p, MobEffects.SLOW_FALLING, 90, 0);
            }
            break;
         case "ansehelsiela": {
            if (!c.enemy()) {
               return c.miss();
            }

            LivingEntity sleeper = Myths.curse(p, t);
            Cast.bind(sleeper, "sleep", 300);
            State.set(sleeper, "dreaming", Cast.minor(sleeper) ? 300 : 60);
            break;
         }
         default:
            throw new IllegalArgumentException(c.id);
      }

      return true;
   }

   static boolean sight(ServerPlayer p, LivingEntity t) {
      if (!(p.distanceToSqr(t) > 400.0) && Combat.front(p, t, 0.962)) {
         AABB b = t.getBoundingBox().deflate(0.025);

         for (double x : new double[]{b.minX, b.maxX}) {
            for (double y : new double[]{b.minY, b.maxY}) {
               for (double z : new double[]{b.minZ, b.maxZ}) {
                  Vec3 corner = new Vec3(x, y, z);
                  if (p.getLookAngle().dot(corner.subtract(p.getEyePosition()).normalize()) < 0.74
                     || !Cast.visible(p.serverLevel(), p, p.getEyePosition(), corner)) {
                     return false;
                  }
               }
            }
         }

         return true;
      } else {
         return false;
      }
   }

   static boolean exchange(ServerPlayer p, LivingEntity other, boolean look) {
      if (other.level() == p.level() && Cast.free(p, other.position()) && Cast.free(other, p.position()) && !other.isPassenger() && !p.isPassenger()) {
         Vec3 a = p.position();
         Vec3 b = other.position();
         float yaw = p.getYRot();
         float pitch = p.getXRot();
         p.teleportTo(p.serverLevel(), b.x, b.y, b.z, look ? other.getYRot() : yaw, look ? other.getXRot() : pitch);
         other.teleportTo(a.x, a.y, a.z);
         p.fallDistance = 0.0F;
         other.fallDistance = 0.0F;
         if (look) {
            other.setYRot(yaw);
            other.setXRot(pitch);
         }

         Network.fx(p.serverLevel(), "gate", a, b, 14660085, 0.93, 20, -1);
         return true;
      } else {
         return State.fail(p, "room");
      }
   }

   private Control() {
   }
}
