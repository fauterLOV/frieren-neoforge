package dev.xelking.frieren;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.phys.Vec3;
import net.spell_power.api.SpellPowerMechanics;

final class Mini {
   static boolean cast(Cast c) {
      ServerPlayer p = c.p;
      ServerLevel w = c.w;
      LivingEntity t = c.target;
      Vec3 at = c.at;
      ItemStack off = c.off;
      String var6 = c.id;
      switch (var6) {
         case "thoughts":
            speak(p, false);
            State.tell(
               p,
               (double)p.getHealth() < (double)p.getMaxHealth() * 0.55
                  ? "think_hurt"
                  : (p.getFoodData().needsFood() ? "think_food" : ((double)State.mana(p) < (double)State.max(p) * 0.3 ? "think_mana" : "think_book"))
            );
            break;
         case "sober":
            if (!off.is(Items.POTION)) {
               return State.fail(p, "offhand", Items.POTION.getDescription());
            }

            off.set(DataComponents.POTION_CONTENTS, new PotionContents(Potions.WATER));
            p.removeEffect(MobEffects.CONFUSION);
            c.motes(ParticleTypes.BUBBLE_POP, c.eye, 14, 0.3);
            break;
         case "alarm":
            long time = w.getDayTime();
            State.data(p).putLong("alarmAt", time + 24000L - (long)Math.floorMod(time, 24000));
            State.tell(p, "alarm");
            break;
         case "scent":
            State.set(p, "scent", 500);
            c.motes(ParticleTypes.CHERRY_LEAVES, Cast.center(p), 23, 0.75);
            break;
         case "luck":
            Cast.buff(p, MobEffects.LUCK, 1200, 1);
            c.aura(p, "crown", 9892529, 0.65, 28);
            break;
         case "quick_speech":
            if (!attribute(p, SpellPowerMechanics.HASTE.attributeEntry, "quick", 35.0, 400, Operation.ADD_VALUE)) {
               return State.fail(p, "no_haste");
            }

            speak(p, false);
            break;
         case "fish":
            if (!(t instanceof AbstractFish)) {
               return State.fail(p, "fish");
            }

            State.tell(
               p,
               !t.isInWater()
                  ? "fish_water"
                  : (
                     t.getHealth() < t.getMaxHealth()
                        ? "fish_hurt"
                        : (t.isInWater() && w.getMaxLocalRawBrightness(t.blockPosition()) < 5 ? "fish_dark" : "fish_happy")
                  ),
               t.getName()
            );
            c.motes(ParticleTypes.BUBBLE, at, 10, 0.28);
            break;
         case "endings":
            State.set(p, "endings", 600);
            break;
         case "tall":
            if (!w.noCollision(p, p.getBoundingBox().inflate(0.11, 0.0, 0.11).expandTowards(0.0, 0.68, 0.0))) {
               return State.fail(p, "room");
            }

            attribute(p, Attributes.SCALE, "tall", 0.32, 600, Operation.ADD_MULTIPLIED_BASE);
            attribute(p, Attributes.BLOCK_INTERACTION_RANGE, "reach", 1.0, 600, Operation.ADD_VALUE);
            c.aura(p, "wind", 11992799, 1.3, 23);
            break;
         case "full":
            p.removeEffect(MobEffects.HUNGER);
            State.set(p, "full", 600);
            c.motes(ParticleTypes.HAPPY_VILLAGER, Cast.center(p), 10, 0.4);
            break;
         case "cool":
            p.clearFire();
            Cast.buff(p, MobEffects.FIRE_RESISTANCE, 200, 0);
            c.motes(ParticleTypes.SNOWFLAKE, Cast.center(p), 25, 0.8);
            break;
         case "seal_art":
            if (!c.enemy()) {
               return c.miss();
            }

            if (t instanceof ServerPlayer mage) {
               String spell = State.data(t).getString("lastSpell");
               if (spell.isEmpty()) {
                  return State.fail(p, "nothing_new");
               }

               State.set(mage, "art", 240);
               State.data(mage).putString("artId", spell);
               Network.sync(mage, false);
            } else {
               Cast.buff(t, MobEffects.WEAKNESS, 240, 2);
               State.set(t, "art", 240);
            }

            c.aura(t, "cage", 14521829, 0.86, 33);
            break;
         case "playful":
            State.set(p, "playful", 500);
            Cast.buff(p, MobEffects.JUMP, 500, 1);
            Cast.buff(p, MobEffects.SLOW_FALLING, 500, 0);
            c.ring(p.position(), 16177038, 1.6);
            break;
         case "swap":
            if (t instanceof Mob && t instanceof Enemy && c.enemy() && Cast.minor(t)) {
               return Control.exchange(p, t, true);
            }

            return State.fail(p, "monster");
         default:
            throw new IllegalArgumentException(c.id);
      }

      return true;
   }

   static void speak(ServerPlayer p, boolean ending) {
      int voice = State.data(p).getInt("voice");
      float pitch = new float[]{0.78F, 1.0F, 1.32F, 1.66F}[Math.floorMod(voice, 4)];
      p.serverLevel()
         .playSound(null, p.blockPosition(), ending ? SoundEvents.ALLAY_AMBIENT_WITH_ITEM : SoundEvents.VILLAGER_YES, SoundSource.PLAYERS, 0.5F, pitch);
      if (ending) {
         State.tell(p, "suffix_" + p.getRandom().nextInt(3));
      }
   }

   static boolean attribute(ServerPlayer p, Holder<Attribute> attribute, String id, double amount, int ticks, Operation operation) {
      if (attribute == null) {
         return false;
      } else {
         AttributeInstance a = p.getAttribute(attribute);
         if (a == null) {
            return false;
         } else {
            State.set(p, id, ticks);
            a.removeModifier(Frieren.id(id));
            a.addTransientModifier(new AttributeModifier(Frieren.id(id), amount, operation));
            return true;
         }
      }
   }

   static void expire(ServerPlayer p, Holder<Attribute> attribute, String id) {
      if (attribute != null && !State.has(p, id)) {
         AttributeInstance a = p.getAttribute(attribute);
         if (a != null) {
            a.removeModifier(Frieren.id(id));
         }
      }
   }

   private Mini() {
   }
}
