package dev.xelking.frieren;

import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

final class Myths {
   static boolean cast(Cast c) {
      ServerPlayer p = c.p;
      ServerLevel w = c.w;
      LivingEntity t = c.target;
      Vec3 at = c.at;
      ItemStack off = c.off;
      String var6 = c.id;
      switch (var6) {
         case "phantom":
            return Familiars.create(c, "phantom", 240);
         case "chaos_flower":
            Fields.create(c, "chaos", t != null ? t.position() : c.ground(), 4.5, 160, 1);
            break;
         case "spiegel":
            if (!c.enemy()) {
               return c.miss();
            }

            return Familiars.create(c, "mirror", 400);
         case "door_seal":
            return Seals.create(c);
         case "cloak":
            State.set(p, "cloak", 300);
            break;
         case "diagoldze":
            Vec3 center = c.ground();
            Fields.create(c, "gold", center, 5.6, 600, 1);

            for (LivingEntity ex : c.foes(center, 5.6)) {
               if (!State.has(ex, "ward")) {
                  LivingEntity victim = curse(p, ex);
                  if (!State.has(victim, "ward")) {
                     int life = Cast.minor(victim) ? 600 : 80;
                     State.set(victim, "gold", life);
                     Systems.updateRestraint(victim);
                     if (victim instanceof Mob m) {
                        m.setTarget(null);
                        m.getNavigation().stop();
                     }

                     if (victim instanceof ServerPlayer mage) {
                        Network.sync(mage, false);
                     }
                  }
               }
            }
            break;
         case "gold_reversal":
            Vec3 aim = c.target == null && !c.solid() ? p.position() : at;
            Fields.clear(c, "gold", aim, 6.0);
            Fields.clear(c, "gold", p.position(), 3.0);

            for (LivingEntity e : Cast.near(w, p.position(), 23.0, ex -> ex.distanceToSqr(aim) < 49.0 || ex.distanceToSqr(p) < 36.0)) {
               if (State.has(e, "gold")) {
                  State.end(e, "gold");
                  Systems.updateRestraint(e);
                  c.aura(e, "ungild", 16774325, 1.0, 15);
                  if (e instanceof ServerPlayer mage) {
                     Network.sync(mage, false);
                  }
               }
            }

            for (LivingEntity ex : c.party(8.0)) {
               State.set(ex, "ward", 900);
            }

            c.ring(aim, 16774826, 6.0);
            break;
         case "mistilziela":
            if (State.has(p, "reflect")) {
               State.end(p, "reflect");
            } else {
               State.set(p, "reflect", Integer.MAX_VALUE);
            }

            State.tell(p, State.has(p, "reflect") ? "reflect_on" : "reflect_off");
            break;
         case "fehweria":
            if (!(t instanceof ServerPlayer other)) {
               return State.fail(p, "player");
            }

            ArrayList var21 = new ArrayList<>(Catalog.read(p.getMainHandItem()));
            Catalog.Entry entry = Catalog.BY_ID.get(var21.get(5));
            if (entry.price() == 0 || !State.knows(p, entry) || State.knows(other, entry)) {
               return State.fail(p, "gift");
            }

            State.known(p).remove(entry.id());
            State.learn(other, entry, false);
            var21.set(5, Catalog.START.stream().filter(key -> !var21.contains(key)).findFirst().orElseThrow());
            p.setItemInHand(InteractionHand.MAIN_HAND, Catalog.bind(p.getMainHandItem(), var21));
            Catalog.refresh(p);
            c.beam(t, 16764800, 0.08);
            State.tell(p, "gave", entry.name(), other.getName());
            break;
         case "bose":
            Fields.create(c, "dome", p.position(), 8.0, 600, 3);
            break;
         case "foresight":
            State.set(p, "foresight", 400);
            State.data(p).putInt("dodges", 2);
            break;
         case "strategy":
            State.set(p, "strategy", 300);

            for (LivingEntity e : Cast.near(w, p.position(), 32.0, ex -> {
               if (ex instanceof Mob mob && mob.getTarget() != null) {
                  return true;
               }

               return false;
            })) {
               LivingEntity enemy = ((Mob)e).getTarget();
               if (enemy != null) {
                  Network.personal(p, "intent", Cast.center(e), Cast.center(enemy), 16425395, 0.08, 120);
               }

               c.mark(e, 120, 16429508);
            }

            Echoes.erase(p);
            break;
         case "tod":
            Fields.create(c, "tod", c.ground(), 6.0, 240, 1);
            break;
         case "monument":
            if (!c.solid() || !c.state().is(Blocks.LODESTONE)) {
               return State.fail(p, "lodestone");
            }

            CompoundTag book = State.book(p);
            State.savePoint(book, "monument", p);
            book.putLong("stone", c.pos().asLong());
            book.putFloat("pastHealth", p.getHealth());
            State.tell(p, "anchor", State.xyz(p.position()));
            c.ring(c.pos().getCenter(), 12182527, 2.0);
            break;
         case "fiarator":
            if (!c.solid() || !c.state().is(Blocks.LODESTONE)) {
               return State.fail(p, "lodestone");
            }

            CompoundTag n = State.book(p);
            if (!State.here(p, n, "monument")) {
               return State.fail(p, "no_anchor");
            }

            BlockPos b = BlockPos.of(n.getLong("stone"));
            if (!w.hasChunkAt(b)) {
               return State.fail(p, "asleep_chunk");
            }

            if (!w.getBlockState(b).is(Blocks.LODESTONE)) {
               return State.fail(p, "no_anchor");
            }

            Vec3 origin = p.position();
            Vec3 back = State.point(n, "monument").add(0.0, -0.5, 0.0);
            if (!Cast.move(p, back)) {
               return State.fail(p, "room");
            }

            p.heal(Math.clamp(n.getFloat("pastHealth") - p.getHealth(), 0.0F, 10.0F));
            State.tell(p, "returned", (State.now(p) - n.getLong("monumentTime")) / 20L);
            c.ring(origin, 16769445, 2.0);
            c.ring(p.position(), 16769445, 2.0);
            break;
         case "dreams":
            if (!w.isNight()) {
               return State.fail(p, "night");
            }

            int kind = w.random.nextInt(3);
            State.set(p, "vision", 1800);
            State.data(p).putInt("future", kind);
            State.tell(p, "vision_" + kind);
            c.aura(p, "sleep", 14667519, 1.1, 45);
            break;
         default:
            throw new IllegalArgumentException(c.id);
      }

      return true;
   }

   static LivingEntity curse(ServerPlayer p, LivingEntity e) {
      if (!State.has(e, "reflect")) {
         return e;
      } else {
         Network.fx(p.serverLevel(), "beam", Cast.center(e), Cast.center(p), 16370687, 0.12, 11, -1);
         State.tell(p, "reflected");
         return p;
      }
   }

   private Myths() {
   }
}
