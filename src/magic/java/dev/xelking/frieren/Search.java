package dev.xelking.frieren;

import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.phys.Vec3;

final class Search {
   static final TagKey<Item> JEWELS = TagKey.create(Registries.ITEM, Frieren.id("jewellery"));
   static final TagKey<Block> SILVER = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("c", "ores/silver"));

   static boolean cast(Cast c) {
      ServerPlayer p = c.p;
      ServerLevel w = c.w;
      LivingEntity t = c.target;
      Vec3 at = c.at;
      ItemStack off = c.off;
      String var6 = c.id;
      switch (var6) {
         case "inspect":
            if (t == null) {
               return c.miss();
            }

            MutableComponent line = Component.empty();

            for (EquipmentSlot slot : List.of(
               EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
            )) {
               ItemStack stack = t.getItemBySlot(slot);
               if (!stack.isEmpty()) {
                  if (!line.getString().isEmpty()) {
                     line.append(", ");
                  }

                  line.append(stack.getHoverName());
                  if (stack.isDamageableItem()) {
                     line.append(" (" + (stack.getMaxDamage() - stack.getDamageValue()) + "/" + stack.getMaxDamage() + ")");
                  }
               }
            }

            p.sendSystemMessage(Frieren.tr("gear", t.getDisplayName(), line.getString().isEmpty() ? Frieren.tr("none") : line));
            break;
         case "jewels":
            ItemEntity found = w.getEntitiesOfClass(
                  ItemEntity.class,
                  p.getBoundingBox().inflate(42.0),
                  e -> e.isAlive()
                        && e.distanceToSqr(p) < 1764.0
                        && (e.getItem().is(JEWELS) || BuiltInRegistries.ITEM.getKey(e.getItem().getItem()).getPath().startsWith("golden_"))
               )
               .stream()
               .min(Comparator.comparingDouble(p::distanceToSqr))
               .orElse(null);
            if (found == null) {
               return State.fail(p, "not_found");
            }

            c.path(found.position(), found.getItem().getHoverName().getString(), 220, 16764532);
            break;
         case "mikhait":
            boolean mimic = t instanceof Mimic || t != null && BuiltInRegistries.ENTITY_TYPE.getKey(t.getType()).getPath().contains("mimic");
            boolean chest = c.solid() && (c.state().getBlock() instanceof ChestBlock || c.state().is(Blocks.BARREL) || c.state().is(Blocks.ENDER_CHEST));
            if (!mimic && !chest) {
               return State.fail(p, "chest");
            }

            boolean trapped = mimic || c.state().is(Blocks.TRAPPED_CHEST);
            if (w.random.nextInt(100) == 0) {
               trapped = !trapped;
            }

            State.tell(p, trapped ? "trap" : "safe");
            Vec3 focus = mimic ? Cast.center(t) : c.pos().getCenter();
            c.fx(trapped ? "danger" : "safe", focus, c.eye, trapped ? 15759234 : 9629132, 0.77, 45);
            break;
         case "silver": {
            boolean silver = BuiltInRegistries.BLOCK.getTag(SILVER).map(list -> list.size() > 0).orElse(false);
            TagKey<Block> tag = silver ? SILVER : BlockTags.IRON_ORES;
            BlockPos ore = closestOre(w, p.position(), tag, c.s.reach());
            if (ore == null) {
               return State.fail(p, "not_found");
            }

            c.path(ore.getCenter(), w.getBlockState(ore).getBlock().getName().getString(), 170, 13427455);
            break;
         }
         case "footprints":
            return Echoes.show(c, true);
         case "remains":
            GlobalPos place = (GlobalPos)p.getLastDeathLocation().orElse(null);
            if (place == null || !place.dimension().equals(w.dimension())) {
               return State.fail(p, "not_found");
            }

            c.path(place.pos().getCenter(), c.s.name().getString(), 350, 12299511);
            break;
         case "kin":
            LivingEntity friend = Cast.near(
                  w, p.position(), 96.0, e -> e != p && (e instanceof Player && e.isAlliedTo(p) || e instanceof TamableAnimal a && a.isOwnedBy(p))
               )
               .stream()
               .findFirst()
               .orElse(null);
            if (friend == null) {
               return State.fail(p, "not_found");
            }

            c.mark(friend, 250, 16034229);
            State.tell(p, "location", friend.getName(), State.xyz(friend.position()), Math.round(p.distanceTo(friend)));
            break;
         case "coin":
            if (t != null) {
               if (!c.useOne(Items.IRON_NUGGET)) {
                  return false;
               }

               LivingEntity old = linked(c, "tracking", "marked", 128.0);
               if (old != null && paired(p, old)) {
                  State.end(old, "watched", "watcher");
               }

               ServerPlayer prior = linkedOwner(w, t);
               if (prior != null && paired(prior, t)) {
                  State.end(prior, "tracking", "marked");
               }

               State.set(p, "tracking", 2400);
               State.data(p).putUUID("marked", t.getUUID());
               State.set(t, "watched", 2400);
               State.data(t).putUUID("watcher", p.getUUID());
               State.tell(p, "marked", t.getName());
            } else {
               LivingEntity marked = linked(c, "tracking", "marked", 128.0);
               if (marked == null || !paired(p, marked) || Casting.hidden(marked)) {
                  return State.fail(p, "not_found");
               }

               c.path(marked.position(), marked.getName().getString(), 120, 13163775);
            }
            break;
         case "reverse_scan":
            if (!(linked(c, "watched", "watcher", 64.0) instanceof ServerPlayer mage) || !paired(mage, p)) {
               return State.fail(p, "not_found");
            }

            State.data(mage).putUUID("replier", p.getUUID());
            State.set(mage, "reply", 600);
            State.tell(mage, "reply");
            c.mark(mage, 160, 16235181);
            State.tell(p, "watcher", mage.getName());
            break;
         case "counter_scan":
            LivingEntity e = linked(c, "reply", "replier", 96.0);
            if (e == null) {
               return State.fail(p, "not_found");
            }

            State.end(e, "quiet", "suppress", "strategy");
            State.end(p, "reply");
            c.path(e.position(), e.getName().getString(), 160, 13170923);
            break;
         case "debris":
            if (!c.enemy()) {
               return c.miss();
            }

            SpellsInMotion.launch(c, "debris", c.eye, at, 14);
            break;
         case "obscure":
            if (!c.enemy()) {
               return c.miss();
            }

            State.set(t, "obscure", 160);
            Cast.buff(t, MobEffects.CONFUSION, 160, 0);
            if (t instanceof Mob m) {
               m.setTarget(null);
            }

            c.beam(t, 12560125, 0.05);
            break;
         case "rope":
            if (!off.is(Items.LEAD)) {
               return State.fail(p, "offhand", Items.LEAD.getDescription());
            }

            if (t instanceof Mob && c.enemy()) {
               Cast.push(t, c.eye.subtract(at).normalize().scale(1.6).add(0.0, 0.25, 0.0));
            } else {
               if (!c.solid()) {
                  return c.miss();
               }

               Cast.push(p, c.dir.scale(1.45).add(0.0, 0.32, 0.0));
               Cast.buff(p, MobEffects.SLOW_FALLING, 40, 0);
            }

            c.fx("thread", c.eye, at, 14331749, 0.065, 18);
            break;
         case "shadow":
            if (!c.solid()) {
               return c.miss();
            }

            BlockPos b = c.pos().relative(c.block.getDirection());
            if (w.getMaxLocalRawBrightness(b) > 7) {
               return State.fail(p, "darkness");
            }

            Vec3 old = p.position();
            if (!Cast.move(p, b.getBottomCenter())) {
               return State.fail(p, "room");
            }

            c.fx("gate", old, p.position(), 8414393, 1.0, 17);
            Cast.buff(p, MobEffects.INVISIBILITY, 40, 0);
            break;
         case "discharge":
            if (!c.enemy()) {
               return c.miss();
            }

            Familiar echo = Familiars.find(p, "double");
            boolean twice = echo != null && echo.distanceToSqr(t) < 676.0 && echo.hasLineOfSight(t);
            c.fx("bolt", c.eye, at, 12438271, 0.08, 12);
            if (twice) {
               c.fx("bolt", echo.getEyePosition(), at, 8235519, 0.08, 15);
            }

            if (c.damage(t, twice ? 14.0 : 7.0)) {
               Cast.bind(t, "stun", twice ? 55 : 28);
            }
            break;
         default:
            throw new IllegalArgumentException(c.id);
      }

      return true;
   }

   static LivingEntity linked(Cast c, String timer, String key, double range) {
      if (State.has(c.p, timer) && State.data(c.p).hasUUID(key)) {
         if (c.w.getEntity(State.data(c.p).getUUID(key)) instanceof LivingEntity e && e.isAlive() && e.distanceToSqr(c.p) <= range * range) {
            return e;
         }

         return null;
      } else {
         return null;
      }
   }

   private Search() {
   }

   static BlockPos closestOre(ServerLevel world, Vec3 origin, TagKey<Block> tag, int reach) {
      BlockPos home = BlockPos.containing(origin);
      MutableBlockPos pos = new MutableBlockPos();
      double best = (double)reach * (double)reach + 1.0E-6;
      BlockPos found = null;

      for (int dx = -reach; dx <= reach; dx++) {
         for (int dz = -reach; dz <= reach; dz++) {
            int x = home.getX() + dx;
            int z = home.getZ() + dz;
            double a = (double)x + 0.5 - origin.x;
            double b = (double)z + 0.5 - origin.z;
            double plane = a * a + b * b;
            if (!(plane >= best) && world.hasChunkAt(pos.set(x, home.getY(), z))) {
               int h = (int)Math.ceil(Math.sqrt(best - plane));

               for (int y = Math.max(world.getMinBuildHeight(), home.getY() - h); y <= Math.min(world.getMaxBuildHeight() - 1, home.getY() + h); y++) {
                  double dy = (double)y + 0.5 - origin.y;
                  double dist = plane + dy * dy;
                  if (dist < best && world.getBlockState(pos.set(x, y, z)).is(tag)) {
                     best = dist;
                     found = pos.immutable();
                  }
               }
            }
         }
      }

      return found;
   }

   static ServerPlayer linkedOwner(ServerLevel world, LivingEntity target) {
      if (State.has(target, "watched") && State.data(target).hasUUID("watcher")) {
         return world.getPlayerByUUID(State.data(target).getUUID("watcher")) instanceof ServerPlayer mage ? mage : null;
      } else {
         return null;
      }
   }

   static boolean paired(ServerPlayer mage, LivingEntity target) {
      return State.has(mage, "tracking")
         && State.has(target, "watched")
         && State.data(mage).hasUUID("marked")
         && State.data(target).hasUUID("watcher")
         && State.data(mage).getUUID("marked").equals(target.getUUID())
         && State.data(target).getUUID("watcher").equals(mage.getUUID());
   }
}
