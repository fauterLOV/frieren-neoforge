package dev.xelking.frieren;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class Combat {
   static final TagKey<EntityType<?>> DEMONS = TagKey.create(Registries.ENTITY_TYPE, Frieren.id("demons"));

   static boolean cast(Cast c) {
      ServerPlayer p = c.p;
      ServerLevel w = c.w;
      LivingEntity t = c.target;
      Vec3 at = c.at;
      ItemStack off = c.off;
      String var6 = c.id;
      switch (var6) {
         case "zoltraak_demon":
            int hits = 0;

            for (LivingEntity exxxxxx : w.getEntitiesOfClass(LivingEntity.class, new AABB(c.eye, c.end).inflate(1.5))) {
               if (Cast.canHit(p, exxxxxx) && !exxxxxx.getBoundingBox().inflate(0.24).clip(c.eye, c.end).isEmpty()) {
                  c.damage(exxxxxx, exxxxxx.getType().is(DEMONS) ? 16.0 : 8.0);
                  if (++hits >= 8) {
                     break;
                  }
               }
            }

            c.fx("radiance", c.eye.add(c.dir.scale(1.56)).add(0.0, -0.075, 0.0), c.end, 9101311, 0.19, 12);
            break;
         case "zoltraak_ancient":
            if (!c.enemy()) {
               return c.miss();
            }

            c.fx("ancient", c.eye.add(c.dir.scale(1.56)).add(0.0, -0.075, 0.0), at, 10846463, 0.27, 13);
            c.damage(t, 17.0);
            break;
         case "wire":
            if (!c.enemy()) {
               return c.miss();
            }

            if (c.damage(t, 3.0)) {
               Cast.bind(t, "wire", 60);
               State.data(t).putUUID("wireCaster", p.getUUID());
            }

            c.fx("thread", c.eye, at, 16028324, 0.06, 14);
            break;
         case "balterie":
            if (!c.enemy()) {
               return c.miss();
            }

            if (p.getHealth() <= 2.0F) {
               return State.fail(p, "heart");
            }

            if (!p.isCreative()) {
               p.setHealth(p.getHealth() - 2.0F);
            }

            c.fx("blood", c.eye.add(c.dir.scale(0.85)), at, 11019318, 0.11, 17);
            if (c.damage(t, 12.0)) {
               c.mark(t, 600, 15613793);
               State.set(t, "bleed", 600);
               State.data(t).putUUID("bloodCaster", p.getUUID());
            }
            break;
         case "erfassen":
            if (!c.enemy()) {
               return c.miss();
            }

            double power = t.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE) ? t.getAttributeValue(Attributes.ATTACK_DAMAGE) : 2.0;
            Cast.buff(p, MobEffects.DAMAGE_BOOST, 400, Math.clamp((long)((int)(power / 6.0)), 0, 2));
            Cast.buff(p, MobEffects.DIG_SPEED, 400, Math.clamp((long)((int)(power / 5.0)), 0, 2));
            c.beam(t, 16768133, 0.04);
            break;
         case "reelseiden":
            c.fx("cut", p.getEyePosition(), c.end, 15793919, 4.7, 8);

            for (LivingEntity exxxxx : c.foes(p.position(), 5.2)) {
               if (front(p, exxxxx, 0.42)) {
                  boolean vulnerable = State.has(exxxxx, "cloak") || State.has(exxxxx, "hair");
                  State.end(exxxxx, "hair", "cloak");
                  c.damage(exxxxx, vulnerable ? 26.0 : (exxxxx.getArmorValue() <= 6 ? 13.0 : 6.0));
               }
            }
            break;
         case "balgrant":
            Vec3 d = c.dir.multiply(1.0, 0.0, 1.0).normalize();
            if (d.lengthSqr() < 0.1) {
               return c.miss();
            }

            Vec3 start = p.position().add(0.0, 0.1, 0.0);
            Vec3 stop = start.add(d.scale(Math.min(18.0, c.eye.distanceTo(c.end))));
            c.fx("ridge", start, stop, 13741182, 1.4, 30);

            for (LivingEntity exxxx : c.foes(start, 18.0)) {
               if (inLine(start, stop, exxxx.position(), 2.2) && p.hasLineOfSight(exxxx)) {
                  Foundations.shatter(exxxx);
                  if (c.damage(exxxx, 13.0)) {
                     Cast.push(exxxx, new Vec3(0.0, 0.9, 0.0));
                  }
               }
            }
            break;
         case "reamstroha":
            boolean rain = w.isRainingAt(p.blockPosition());
            if (!rain && !nearBlock(c, b -> w.getFluidState(b).is(FluidTags.WATER), 4)) {
               return State.fail(p, "water");
            }

            c.fx("stream", c.eye, c.end, 7326967, rain ? 2.5 : 1.5, 17);

            for (LivingEntity exxx : c.foes(p.position(), 22.0)) {
               if (inLine(c.eye, c.end, Cast.center(exxx), rain ? 3.1 : 1.75) && p.hasLineOfSight(exxx)) {
                  if (State.has(exxx, "deflect")) {
                     Cast.push(p, c.dir.scale(-0.9));
                  } else if (c.damage(exxx, 8.0)) {
                     exxx.clearFire();
                     Cast.push(exxx, c.dir.scale(1.55).add(0.0, 0.32, 0.0));
                  }
               }
            }
            break;
         case "freeze":
            return ice(c, true);
         case "thaw":
            return ice(c, false);
         case "jubelade":
            boolean strong = off.is(ItemTags.FLOWERS);
            c.fx("petals", c.eye, c.end, 16752314, strong ? 1.4 : 1.0, 18);

            for (LivingEntity exx : c.foes(p.position(), 24.0)) {
               if (front(p, exx, 0.84) && !State.has(exx, "scatter")) {
                  c.damage(exx, strong ? 15.0 : 9.0);
                  c.motes(ParticleTypes.CHERRY_LEAVES, Cast.center(exx), 14, 0.7);
               }
            }
            break;
         case "waldgose":
            Fields.create(c, "vortex", t == null ? c.ground() : t.position(), 4.4, 80, 1);
            break;
         case "daosdorg":
            SpellsInMotion.launch(c, "serpent", c.eye, c.end, 18);
            break;
         case "stone_puppet":
            if (!nearBlock(c, b -> w.getBlockState(b).is(BlockTags.BASE_STONE_OVERWORLD) || w.getBlockState(b).is(Blocks.COBBLESTONE), 4)) {
               return State.fail(p, "stone");
            }

            return Familiars.create(c, "stone", 700);
         case "vollzanbel":
            Vec3 base = c.ground().add(0.0, -0.35, 0.0);
            c.fx("fire_jet", c.eye, base.add(0, .42, 0), 0xE72246, 1.05, 9);
            c.fx("pillar", base, base.add(0.0, 10.0, 0.0), 16740638, 3.4, 25);

            for (LivingEntity ex : c.foes(base, 6.0)) {
               if (Math.hypot(ex.getX() - base.x, ex.getZ() - base.z) < 3.5 && ex.getY() >= base.y - 2.0 && c.damage(ex, 16.0)) {
                  ex.igniteForSeconds(5.0F);
               }
            }
            break;
         case "judradjim":
            if (!c.enemy()) {
               return c.miss();
            }

            Set<Entity> chain = new HashSet<>();
            Vec3 source = c.eye.add(c.dir.scale(Math.min(1.23, c.eye.distanceTo(at) * 0.5))).add(0.0, -0.1, 0.0);
            LivingEntity next = t;

            for (int i = 0; i < 4 && next != null; i++) {
               LivingEntity victim = next;
               chain.add(victim);
               Network.fx(w, "thunder", source, Cast.center(victim), 11888639, c.visualWidth(i == 0 ? .32 : .19), 14, i == 0 ? p.getId() : -1);
               if (!c.damage(victim, (double)((victim.isInWaterOrRain() ? 15 : 11) - i))) {
                  return true;
               }

               source = Cast.center(victim);
               next = c.foes(source, 7.0).stream().filter(ex -> !chain.contains(ex) && victim.hasLineOfSight(ex)).findFirst().orElse(null);
            }
            break;
         case "apex":
            if (!c.enemy()) {
               return c.miss();
            }

            if (c.damage(t, 18.0)) {
               Cast.push(t, c.dir.scale(1.85).add(0.0, 0.25, 0.0));
               Cast.buff(t, MobEffects.MOVEMENT_SLOWDOWN, 65, 5);
            }

            c.ring(at, 15526911, 2.8);
            break;
         case "piercer":
            if (!c.enemy()) {
               return c.miss();
            }

            Foundations.shatter(t);
            c.beam(t, 13871855, 0.19);
            c.damage(t, 13.0);
            break;
         case "digadnacht":
            State.set(p, "wings", 200);
            Cast.buff(p, MobEffects.SLOW_FALLING, 200, 0);
            break;
         case "blades":
            SpellsInMotion.launch(c, "blades", c.eye, c.end, 16);
            break;
         case "nebeladora":
            Fields.create(c, "mist", c.ground(), 6.0, 200, 1);
            break;
         case "medrojubalt":
            State.set(p, "gust", 240);
            State.data(p).putInt("gusts", 3);
            c.aura(p, "wind", 12779508, 0.9, 35);
            break;
         case "erilfraate":
            Fields.clear(c, "mist", p.position(), 24.0);

            for (LivingEntity ex : c.party(24.0)) {
               State.end(ex, "blind", "obscure");
               ex.removeEffect(MobEffects.BLINDNESS);
               ex.removeEffect(MobEffects.DARKNESS);
            }

            c.ring(p.position(), 16775347, 13.0);
            break;
         case "distortion":
            if (!c.enemy()) {
               return c.miss();
            }

            Cast.buff(t, MobEffects.BLINDNESS, 120, 0);
            State.set(t, "blind", 120);
            if (t instanceof Mob m) {
               m.setTarget(null);
            }

            c.aura(t, "wind", 10192818, 0.84, 25);
            break;
         case "mana_wave":
            c.ring(p.position(), 16629721, 9.0);

            for (LivingEntity e : c.foes(p.position(), 9.0)) {
               if (p.hasLineOfSight(e) && c.damage(e, 5.0 + 10.0 * (double)State.mana(p) / (double)State.max(p))) {
                  Cast.push(e, e.position().subtract(p.position()).normalize().scale(1.3).add(0.0, 0.34, 0.0));
               }
            }
            break;
         default:
            throw new IllegalArgumentException(c.id);
      }

      return true;
   }

   static boolean front(LivingEntity p, LivingEntity e, double cos) {
      return p.getLookAngle().dot(Cast.center(e).subtract(p.getEyePosition()).normalize()) >= cos && p.hasLineOfSight(e);
   }

   static boolean inLine(Vec3 a, Vec3 b, Vec3 test, double radius) {
      Vec3 ray = b.subtract(a);
      double len = ray.length();
      if (len < 0.01) {
         return a.distanceTo(test) < radius;
      } else {
         double along = test.subtract(a).dot(ray) / len;
         return along >= 0.0 && along <= len + 0.35 && a.add(ray.scale(along / len)).distanceTo(test) <= radius;
      }
   }

   static boolean nearBlock(Cast c, Predicate<BlockPos> test, int r) {
      for (BlockPos b : BlockPos.withinManhattan(c.p.blockPosition(), r, Math.min(3, r), r)) {
         if (c.w.hasChunkAt(b) && test.test(b)) {
            return true;
         }
      }

      return false;
   }

   static boolean ice(Cast c, boolean freeze) {
      ServerLevel w = c.w;
      BlockPos pos = c.solid() ? c.pos() : BlockPos.containing(c.at);
      int edits = 0;

      for (BlockPos mutable : BlockPos.withinManhattan(pos, 3, 1, 3)) {
         BlockPos b = mutable.immutable();
         if (!(pos.distSqr(b) > 10.0) && c.edit(b)) {
            BlockState state = w.getBlockState(b);
            if (freeze && state.is(Blocks.WATER) && state.getFluidState().isSource() && w.isEmptyBlock(b.above()) && w.getEntities(null, new AABB(b)).isEmpty()
               )
             {
               w.setBlockAndUpdate(b, Blocks.FROSTED_ICE.defaultBlockState());
               w.scheduleTick(b, Blocks.FROSTED_ICE, 80 + w.random.nextInt(60));
               edits++;
            } else if (!freeze && (state.is(Blocks.FROSTED_ICE) || state.is(Blocks.ICE) || state.is(Blocks.SNOW))) {
               Block result = !state.is(Blocks.SNOW) && !w.dimensionType().ultraWarm() ? Blocks.WATER : Blocks.AIR;
               w.setBlockAndUpdate(b, result.defaultBlockState());
               edits++;
            }
         }
      }

      if (freeze && edits == 0) {
         return State.fail(c.p, "water_surface");
      } else {
         if (freeze) {
            for (LivingEntity e : c.foes(pos.getCenter(), 4.0)) {
               Cast.buff(e, MobEffects.MOVEMENT_SLOWDOWN, 80, 2);
               e.setTicksFrozen(120);
            }
         }

         if (!freeze) {
            for (LivingEntity e : c.party(14.0)) {
               if (e.distanceToSqr(c.at) < 25.0) {
                  e.setTicksFrozen(0);
                  State.set(e, "warm", 200);
                  edits++;
               }
            }
         }

         if (edits == 0) {
            return State.fail(c.p, "ice");
         } else {
            if (freeze) {
               c.fx("frost", pos.getCenter().add(0.0, 0.5, 0.0), c.end, 9428223, SpellScale.FROST_RADIUS, 36);
            } else {
               c.ring(pos.getCenter(), 16758383, 3.4);
            }

            c.motes(freeze ? ParticleTypes.SNOWFLAKE : ParticleTypes.CLOUD, c.at, 26, 1.6);
            return true;
         }
      }
   }

   private Combat() {
   }
}
