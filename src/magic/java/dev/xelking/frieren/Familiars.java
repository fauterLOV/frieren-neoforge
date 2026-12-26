package dev.xelking.frieren;

import java.util.Comparator;
import java.util.Set;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

final class Familiars {
   static boolean is(Entity e) {
      return e instanceof Familiar;
   }

   static boolean isCopy(Entity e) {
      if (e instanceof Familiar f && Set.of("double", "mirror", "phantom").contains(f.kind())) {
         return true;
      }

      return false;
   }

   static Familiar find(ServerPlayer p, String kind) {
      String key = "familiar_" + kind;
      if (!State.data(p).hasUUID(key)) {
         return null;
      } else {
         if (p.serverLevel().getEntity(State.data(p).getUUID(key)) instanceof Familiar f && f.isAlive()) {
            return f;
         }

         return null;
      }
   }

   static boolean create(Cast c, String kind, int duration) {
      ServerPlayer p = c.p;
      ServerLevel w = c.w;
      boolean mirror = kind.equals("mirror");
      LivingEntity original = (LivingEntity)(mirror ? c.target : p);
      if (original != null && !(original instanceof Familiar)) {
         Familiar f = new Familiar((EntityType<? extends Familiar>)Familiar.TYPE.get(), w);
         boolean lure = kind.equals("phantom");
         Vec3 aim = lure ? c.ground() : p.position().add(c.dir.multiply(1.0, 0.0, 1.0).normalize().scale(1.6));
         boolean placed = false;

         for (double offset : new double[]{0.0, 1.0, -1.0, 2.0}) {
            Vec3 pos = aim.add(0.0, offset, 0.0);
            if (Cast.free(f, pos)) {
               f.moveTo(pos.x, pos.y, pos.z, p.getYRot(), 0.0F);
               placed = true;
               break;
            }
         }

         if (!placed) {
            return State.fail(p, "room");
         } else {
            CompoundTag tag = State.data(f);
            tag.putUUID("owner", p.getUUID());
            tag.putUUID("origin", original.getUUID());
            f.appearance(kind, original.getId());
            State.set(f, "life", duration);
            double hp = lure ? 1.0 : (mirror ? Math.clamp((double)original.getMaxHealth() * 0.7, 6.0, 40.0) : (kind.equals("stone") ? 38.0 : 15.0));
            f.getAttribute(Attributes.MAX_HEALTH).setBaseValue(hp);
            f.setHealth((float)hp);
            f.setNoGravity(lure || kind.equals("rescue"));
            f.setCustomName(Frieren.tr("companion." + kind));
            Familiar old = find(p, kind);
            if (!w.addFreshEntity(f)) {
               return false;
            } else {
               if (old != null) {
                  old.discard();
               }

               State.data(p).putUUID("familiar_" + kind, f.getUUID());
               c.ring(f.position(), 11982079, 1.6);
               return true;
            }
         }
      } else {
         return c.miss();
      }
   }

   static void tick(Familiar f) {
      ServerLevel w = (ServerLevel)f.level();
      CompoundTag n = State.data(f);
      if (!State.has(f, "life")
         || !n.hasUUID("owner")
         || !(w.getPlayerByUUID(n.getUUID("owner")) instanceof ServerPlayer p)
         || !p.isAlive()
         || p.distanceToSqr(f) > 16384.0) {
         f.discard();
      } else if (f.tickCount % 5 == 0) {
         String kind = f.kind();
         if (kind.equals("phantom")) {
            Cast.near(w, f.position(), 12.0, e -> Cast.hostile(p, e)).forEach(e -> {
               if (e instanceof Mob m) {
                  m.setTarget(f);
                  m.getNavigation().moveTo(f, 1.15);
               }
            });
         } else if (kind.equals("rescue")) {
            rescue(p, f);
         } else {
            boolean melee = kind.equals("stone");
            boolean mirror = kind.equals("mirror");
            if ((
                  mirror
                     ? w.getEntity(n.getUUID("origin"))
                     : (Entity)Cast.near(w, f.position(), melee ? 14.0 : 21.0, m -> Cast.hostile(p, m) && f.hasLineOfSight(m))
                        .stream()
                        .findFirst()
                        .orElse(null)
               ) instanceof LivingEntity foe
               && Cast.canHit(p, foe)) {
               f.lookAt(Anchor.EYES, foe.getEyePosition());
               if (melee && f.distanceToSqr(foe) > 5.0) {
                  f.getNavigation().moveTo(foe, 1.22);
                  return;
               }

               if (!(f.distanceToSqr(foe) > 484.0) && f.hasLineOfSight(foe) && f.tickCount % 25 == 0) {
                  float amount = melee ? 7.0F : 4.5F;
                  if (mirror && foe.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE)) {
                     amount = (float)Math.clamp(foe.getAttributeValue(Attributes.ATTACK_DAMAGE), 3.0, 12.0);
                  }

                  Network.fx(w, melee ? "slash" : "beam", f.getEyePosition(), Cast.center(foe), mirror ? 14003197 : 11987455, melee ? 2.0 : 0.09, 9, -1);
                  Cast.hit(p, foe, amount);
                  if (melee) {
                     Cast.push(foe, new Vec3(0.0, 0.56, 0.0));
                  }

                  return;
               }

               return;
            }

            if (mirror) {
               f.discard();
            } else if (melee && f.distanceToSqr(p) > 16.0) {
               f.getNavigation().moveTo(p, 1.2);
            }
         }
      }
   }

   static void rescue(ServerPlayer p, Familiar f) {
      LivingEntity target = Cast.near(p.serverLevel(), p.position(), 15.0, e -> Cast.friend(p, e) && e != f && !is(e) && e.getHealth() < e.getMaxHealth())
         .stream()
         .min(Comparator.comparingDouble(e -> (double)(e.getHealth() / e.getMaxHealth())))
         .orElse(null);
      if (target != null) {
         Vec3 delta = Cast.center(target).subtract(Cast.center(f));
         if (delta.length() > 2.3) {
            Cast.push(f, delta.normalize().scale(0.48));
         } else {
            if (target != p) {
               Cast.move(target, p.position().add(1.0, 0.0, 0.0));
            }

            target.heal(10.0F);
            Cast.unbind(target);
            Network.fx(p.serverLevel(), "ring", target.position(), target.position(), 9564106, 1.7, 22, -1);
            f.discard();
         }
      }
   }

   private Familiars() {
   }
}
