package dev.xelking.frieren;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

final class Extras {
   static boolean cast(Cast c) {
      ServerPlayer p = c.p;
      ServerLevel w = c.w;
      LivingEntity t = c.target;
      Vec3 at = c.at;
      ItemStack off = c.off;
      String var6 = c.id;
      switch (var6) {
         case "fell":
            if (!c.solid() || !c.edit(c.pos()) || !c.state().is(BlockTags.LOGS) || !p.gameMode.destroyBlock(c.pos())) {
               return State.fail(p, "log");
            }

            Cast.unbind(p);
            c.ring(c.end, 16444852, 1.1);
            break;
         case "deflect":
            State.set(p, "deflect", 80);
            c.aura(p, "wind", 12838399, 1.8, 80);
            break;
         case "scatter":
            for (LivingEntity a : c.party(6.0)) {
               State.set(a, "scatter", 120);
            }

            c.motes(ParticleTypes.CHERRY_LEAVES, Cast.center(p), 24, 1.5);
            c.ring(p.position(), 16102608, 6.0);
            break;
         case "column":
            SpellsInMotion.launch(c, "column", c.eye, at, 17);
            break;
         case "whip":
            if (!c.enemy()) {
               return c.miss();
            }

            if (c.damage(t, 7.0)) {
               Cast.push(t, c.eye.subtract(at).normalize().scale(1.12).add(0.0, 0.25, 0.0));
            }

            c.fx("thread", c.eye, at, 14704472, 0.12, 13);
            break;
         case "black_flash":
            c.fx("blast", at, at, 3875927, 4.5, 21);

            for (LivingEntity ex : c.foes(at, 4.5)) {
               if (c.damage(ex, 17.0)) {
                  Cast.buff(ex, MobEffects.DARKNESS, 100, 0);
               }
            }
            break;
         case "shatter":
            int count = 0;

            for (LivingEntity m : Cast.near(w, at, 5.5, Familiars::is)) {
               if (Familiars.isCopy(m)) {
                  c.motes(ParticleTypes.CRIT, Cast.center(m), 22, 0.45);
                  m.discard();
                  count++;
               }
            }

            for (LivingEntity e : c.foes(at, 5.5)) {
               if (e instanceof Enemy) {
                  Cast.bind(e, "stun", 40);
                  count++;
               }
            }

            if (count == 0) {
               return State.fail(p, "not_found");
            }

            c.fx("break", at, at, 12898815, 3.5, 16);
            break;
         case "gold_sword":
            State.set(p, "sword", 300);
            State.data(p).putInt("cuts", 3);
            break;
         case "dense_shield":
            State.set(p, "dense", 240);
            break;
         case "rock_break": {
            int rocks = SpellsInMotion.shatter(c);

            for (FallingBlockEntity block : w.getEntitiesOfClass(FallingBlockEntity.class, p.getBoundingBox().inflate(12.0))) {
               BlockState state = block.getBlockState();
               if (!state.hasBlockEntity()
                  && state.getBlock().asItem() != Items.AIR
                  && c.edit(block.blockPosition())
                  && block.dropItem
                  && p.hasLineOfSight(block)) {
                  block.spawnAtLocation(state.getBlock());
                  c.motes(ParticleTypes.CRIT, block.position(), 12, 0.33);
                  block.discard();
                  if (++rocks >= 16) {
                     break;
                  }
               }
            }

            if (rocks == 0) {
               return State.fail(p, "falling");
            }

            c.ring(c.eye, 14860695, 5.0);
            break;
         }
         case "single_flower":
            return Folk.flowers(c);
         case "rescue_golem":
            return Familiars.create(c, "rescue", 400);
         case "war_arrows":
            SpellsInMotion.launch(c, "arrows", at, at, 20);
            break;
         case "ruin":
            SpellsInMotion.launch(c, "ruin", at, at, 42);
            break;
         default:
            throw new IllegalArgumentException(c.id);
      }

      return true;
   }

   private Extras() {
   }
}
