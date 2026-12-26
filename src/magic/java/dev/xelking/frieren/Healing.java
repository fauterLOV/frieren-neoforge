package dev.xelking.frieren;

import java.util.List;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

final class Healing {
   static boolean cast(Cast c) {
      ServerPlayer p = c.p;
      ServerLevel w = c.w;
      LivingEntity t = c.target;
      Vec3 at = c.at;
      ItemStack off = c.off;
      String var6 = c.id;
      switch (var6) {
         case "heal": {
            LivingEntity a = c.ally();
            if (a.getType().is(EntityTypeTags.UNDEAD) || a.getHealth() >= a.getMaxHealth()) {
               return State.fail(p, "healthy");
            }

            a.heal((float)(8.0 * c.scale));
            c.aura(a, c.id, 9958501, 0.75, 27);
            break;
         }
         case "poison_test":
         case "diagnose": {
            LivingEntity e = (LivingEntity)(t == null ? p : t);
            boolean narrow = c.id.equals("poison_test");
            c.aura(e, c.id, narrow ? 9034495 : 12189564, 0.63, 20);
            MutableComponent line = Component.empty();

            for (MobEffectInstance effect : e.getActiveEffects()) {
               if ((!narrow || Set.of(MobEffects.POISON, MobEffects.WITHER, MobEffects.HUNGER).contains(effect.getEffect()))
                  && !((MobEffect)effect.getEffect().value()).isBeneficial()) {
                  line.append(((MobEffect)effect.getEffect().value()).getDisplayName())
                     .append(" " + (effect.getAmplifier() + 1) + " (" + (effect.getDuration() + 19) / 20 + ") ");
               }
            }

            if (!narrow) {
               for (String k : List.of("gold", "sleep", "mute", "root", "seal", "art", "obscure", "wire")) {
                  if (State.has(e, k)) {
                     line.append(Frieren.tr("state." + k)).append(" ");
                  }
               }

               Object[] var10002;
               Object var10005;
               label123: {
                  var10002 = new Object[]{e.getName(), Math.round(e.getHealth()), Math.round(e.getMaxHealth()), null};
                  if (e instanceof ServerPlayer mage && !Casting.hidden(e)) {
                     var10005 = State.mana(mage);
                     break label123;
                  }

                  var10005 = "—";
               }

               var10002[3] = var10005;
               p.sendSystemMessage(Frieren.tr("health", var10002));
            }

            p.sendSystemMessage(Frieren.tr(narrow ? "poisons" : "diagnosis", line.getString().isBlank() ? Frieren.tr("none") : line));
            break;
         }
         case "antidote": {
            LivingEntity e = c.ally();
            e.removeEffect(MobEffects.POISON);
            e.removeEffect(MobEffects.HUNGER);
            State.set(e, "antidote", 400);
            c.aura(e, c.id, 11532660, 0.79, 22);
            break;
         }
         case "awaken":
            Vec3 aim = t == null && !c.solid() ? p.position() : at;

            for (LivingEntity a : c.party(14.0)) {
               State.set(a, "awake", 100);
               a.removeEffect(MobEffects.DARKNESS);
               boolean sleeping = State.has(a, "sleep");
               State.end(a, "sleep", "dreaming", "rest", "resting");
               if (sleeping) {
                  Systems.updateRestraint(a);
               }

               if (sleeping && a instanceof ServerPlayer other) {
                  Network.sync(other, false);
               }
            }

            if (Fields.clear(c, "tod", aim, 2.0) || Fields.clear(c, "tod", p.position(), 2.0)) {
               State.tell(p, "interrupted");
            }

            c.ring(aim, 10289051, 5.0);
            break;
         case "sustain": {
            for (LivingEntity e : c.party(8.0)) {
               Cast.buff(e, MobEffects.WATER_BREATHING, 2400, 0);
               State.set(e, "sustain", 2400);
               e.removeEffect(MobEffects.HUNGER);
            }

            c.ring(p.position(), 10149884, 8.0);
            break;
         }
         case "quiet_prayer": {
            for (LivingEntity e : c.party(9.0)) {
               State.set(e, "quiet", 600);
            }

            c.ring(p.position(), 11726298, 9.0);
            break;
         }
         case "holy_bind":
            if (!c.enemy()) {
               return c.miss();
            }

            State.set(t, "mute", 100);
            Cast.buff(t, MobEffects.WEAKNESS, 100, 1);
            if (t instanceof ServerPlayer other) {
               Network.sync(other, false);
            }
            break;
         default:
            throw new IllegalArgumentException(c.id);
      }

      return true;
   }

   private Healing() {
   }
}
