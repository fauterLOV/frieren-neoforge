package dev.xelking.frieren;

import com.google.common.collect.BiMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Parrot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.HoneycombItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.CandleCakeBlock;
import net.minecraft.world.level.block.FlowerBlock;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

final class Folk {
   private static final Block[] MEADOW = new Block[]{
      Blocks.OXEYE_DAISY, Blocks.WHITE_TULIP, Blocks.PINK_TULIP, Blocks.AZURE_BLUET, Blocks.DANDELION, Blocks.POPPY, Blocks.CORNFLOWER, Blocks.ALLIUM
   };
   static final Map<Block, Block> CLEAN = Map.of(
      Blocks.MOSSY_COBBLESTONE,
      Blocks.COBBLESTONE,
      Blocks.MOSSY_COBBLESTONE_STAIRS,
      Blocks.COBBLESTONE_STAIRS,
      Blocks.MOSSY_COBBLESTONE_WALL,
      Blocks.COBBLESTONE_WALL,
      Blocks.MOSSY_COBBLESTONE_SLAB,
      Blocks.COBBLESTONE_SLAB,
      Blocks.MOSSY_STONE_BRICKS,
      Blocks.STONE_BRICKS,
      Blocks.MOSSY_STONE_BRICK_SLAB,
      Blocks.STONE_BRICK_SLAB,
      Blocks.MOSSY_STONE_BRICK_WALL,
      Blocks.STONE_BRICK_WALL,
      Blocks.MOSSY_STONE_BRICK_STAIRS,
      Blocks.STONE_BRICK_STAIRS
   );

   static boolean cast(Cast c) {
      ServerPlayer p = c.p;
      ServerLevel w = c.w;
      LivingEntity t = c.target;
      Vec3 at = c.at;
      ItemStack off = c.off;
      String var6 = c.id;
      switch (var6) {
         case "meadow":
         case "single_flower":
            return flowers(c);
         case "polish":
         case "mildew":
         case "degrease":
         case "kindle":
            return clean(c);
         case "sour":
            return c.convert(Items.SWEET_BERRIES, Frieren.GRAPES.toStack());
         case "tea":
            return c.convert(Items.BOWL, Frieren.TEA.toStack());
         case "shaved_ice":
            return c.convert(Items.SNOWBALL, Frieren.ICE.toStack());
         case "rescue":
            LivingEntity a = c.ally();
            BlockPos b = a.blockPosition();
            if (!a.isInWater()
               && !a.isInPowderSnow
               && !w.getBlockState(b).is(Blocks.COBWEB)
               && !w.getBlockState(b).is(Blocks.MUD)
               && !w.getBlockState(b.below()).is(Blocks.MUD)) {
               return State.fail(p, "mire");
            }

            Vec3 dest = a == p ? p.position().add(0.0, 2.0, 0.0) : p.position().add(p.getLookAngle().multiply(1.0, 0.0, 1.0).scale(1.5));
            Vec3 from = Cast.center(a);
            if (!Cast.move(a, dest) && !Cast.move(a, dest.add(0.0, 1.0, 0.0))) {
               return State.fail(p, "room");
            }

            c.fx("thread", from, dest, 15649698, 0.06, 14);
            Cast.buff(a, MobEffects.SLOW_FALLING, 50, 0);
            break;
         case "still":
            LivingEntity bird = Cast.near(w, p.position(), 2.3, ex -> ex instanceof Chicken || ex instanceof Parrot)
               .stream()
               .filter(ex -> ex.getBoundingBox().inflate(0.5).intersects(p.getBoundingBox()))
               .findFirst()
               .orElse(null);
            if (bird == null) {
               return State.fail(p, "bird");
            }

            Cast.bind(bird, "bird", 600);
            break;
         case "mend":
            ItemStack staff = p.getMainHandItem();
            if (!staff.isDamaged()) {
               return State.fail(p, "pristine");
            }

            if (!c.useOne(Items.AMETHYST_SHARD)) {
               return false;
            }

            staff.setDamageValue(Math.max(0, staff.getDamageValue() - 120));
            c.motes(ParticleTypes.ENCHANT, c.eye, 14, 0.4);
            break;
         case "laundry":
            if (off.is(ItemTags.DYEABLE)) {
               off.remove(DataComponents.DYED_COLOR);
            }

            State.set(p, "clean", 600);
            c.motes(ParticleTypes.CHERRY_LEAVES, Cast.center(p), 18, 0.6);
            break;
         case "scratch":
            p.setStingerCount(0);
            c.motes(ParticleTypes.HAPPY_VILLAGER, Cast.center(p).subtract(c.dir.scale(0.45)), 5, 0.18);
            break;
         case "green_apple":
            return c.convert(Items.APPLE, Frieren.APPLE.toStack());
         case "crack_egg":
            return c.convert(Items.EGG, Frieren.EGG.toStack());
         case "diction":
            State.set(p, "diction", 600);
            State.data(p).putInt("syllables", 3);
            Mini.speak(p, false);
            break;
         case "crepe":
            if (!Combat.nearBlock(c, pos -> CampfireBlock.isLitCampfire(w.getBlockState(pos)), 4)) {
               return State.fail(p, "fire");
            }

            if (!c.convert((ItemLike)Frieren.EGG.get(), Frieren.CREPE.toStack())) {
               return false;
            }

            Vec3 flat = c.dir.multiply(1.0, 0.0, 1.0).normalize();
            if (flat.lengthSqr() < 0.01) {
               flat = new Vec3(0.0, 0.0, 1.0);
            }

            Vec3 hand = p.position().add(0.0, 1.1, 0.0).add(flat.scale(0.94));
            c.fx("flip", hand, hand.add(flat.scale(0.62)), 16042357, 0.32, 19);
            break;
         case "plane":
            if (!c.useOne(Items.PAPER)) {
               return false;
            }

            SpellsInMotion.launch(c, "plane", c.eye, c.end, Math.max(2, (int)Math.ceil(c.eye.distanceTo(c.end) / 1.1)));
            break;
         case "warmth":
            for (LivingEntity e : c.party(6.0)) {
               State.set(e, "warm", 1200);
               e.setTicksFrozen(0);
               c.motes(ParticleTypes.SMALL_FLAME, Cast.center(e), 5, 0.38);
            }
            break;
         case "sleep":
            if (!p.onGround() || p.isInWater()) {
               return State.fail(p, "ground");
            }

            State.set(p, "rest", 100);
            State.savePoint(State.data(p), "camp", p);
            State.data(p).putBoolean("resting", true);
            State.tell(p, "resting");
            break;
         case "voice":
            int voice = (State.data(p).getInt("voice") + 1) % 4;
            State.data(p).putInt("voice", voice);
            Mini.speak(p, false);
            State.tell(p, "voice", voice + 1);
            break;
         default:
            throw new IllegalArgumentException(c.id);
      }

      return true;
   }

   static boolean flowers(Cast c) {
      if (!c.solid()) {
         return State.fail(c.p, "soil");
      } else {
         boolean one = c.id.equals("single_flower");
         Block flower = one ? Blocks.OXEYE_DAISY : null;
         if (c.off.is(ItemTags.SMALL_FLOWERS)
            && c.off.getItem() instanceof BlockItem item
            && item.getBlock() instanceof FlowerBlock
            && item.getBlock() != Blocks.WITHER_ROSE) {
            flower = item.getBlock();
         }

         ServerLevel w = c.w;
         BlockPos origin = c.pos().above();
         int count = 0;
         int range = one ? 0 : 4;

         for (int dx = -range; dx <= range; dx++) {
            for (int dz = -range; dz <= range; dz++) {
               if (dx * dx + dz * dz <= 17 && (dx == 0 && dz == 0 || !((double)w.random.nextFloat() > 0.71))) {
                  BlockState state = (flower == null ? MEADOW[w.random.nextInt(MEADOW.length)] : flower).defaultBlockState();

                  for (int dy : new int[]{0, -1, 1}) {
                     if (one && dy != 0) {
                        break;
                     }

                     BlockPos b = origin.offset(dx, dy, dz);
                     if (c.edit(b)
                        && (w.isEmptyBlock(b) || w.getBlockState(b).is(Blocks.SHORT_GRASS))
                        && state.canSurvive(w, b)
                        && (one || w.getBlockState(b.below()).is(Blocks.GRASS_BLOCK))) {
                        if (w.setBlockAndUpdate(b, state)) {
                           count++;
                        }
                        break;
                     }
                  }
               }
            }
         }

         if (count == 0) {
            return State.fail(c.p, "soil");
         } else {
            Vec3 center = origin.getCenter();
            c.fx("garden", center.add(0.0, -0.42, 0.0), center, 16761296, one ? 0.68 : 4.75, 42);
            c.motes(ParticleTypes.CHERRY_LEAVES, center, one ? 3 : 16, one ? 0.3 : 2.4);
            return true;
         }
      }
   }

   static boolean clean(Cast c) {
      if (c.solid() && c.w.mayInteract(c.p, c.pos()) && c.p.mayBuild()) {
         BlockState before = c.state();
         Block block = before.getBlock();
         BlockState after = before;
         if (c.id.equals("kindle")) {
            if (CampfireBlock.canLight(before) || CandleBlock.canLight(before) || CandleCakeBlock.canLight(before)) {
               after = (BlockState)before.setValue(BlockStateProperties.LIT, true);
            }
         } else if (c.edit(c.pos())) {
            if (c.id.equals("polish")) {
               after = WeatheringCopper.getFirst(before);
            }

            if (c.id.equals("mildew") && CLEAN.containsKey(block)) {
               after = CLEAN.get(block).withPropertiesOf(before);
            }

            if (c.id.equals("degrease")) {
               Block stripped = (Block)((BiMap)HoneycombItem.WAX_OFF_BY_BLOCK.get()).get(block);
               if (before.is(Blocks.STICKY_PISTON) && !(Boolean)before.getValue(BlockStateProperties.EXTENDED)) {
                  stripped = Blocks.PISTON;
               }

               if (stripped != null) {
                  after = stripped.withPropertiesOf(before);
               }
            }
         }

         if (after != before && c.w.setBlockAndUpdate(c.pos(), after)) {
            c.motes(c.id.equals("kindle") ? ParticleTypes.SMALL_FLAME : ParticleTypes.WAX_OFF, c.end, 13, 0.38);
            return true;
         } else {
            return State.fail(c.p, "requires." + c.id);
         }
      } else {
         return c.miss();
      }
   }

   private Folk() {
   }
}
