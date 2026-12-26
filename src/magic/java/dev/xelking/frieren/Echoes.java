package dev.xelking.frieren;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

final class Echoes {
   private static final Map<ServerLevel, ArrayDeque<Echoes.Trace>> records = new IdentityHashMap<>();
   private static final Map<ServerLevel, ArrayDeque<Echoes.Trace>> tracks = new IdentityHashMap<>();
   private static final Map<UUID, Map<UUID, Integer>> meetings = new HashMap<>();

   static void reset() {
      records.clear();
      tracks.clear();
      meetings.clear();
   }

   static void leave(ServerPlayer p) {
      meetings.remove(p.getUUID());
      meetings.values().forEach(m -> m.remove(p.getUUID()));
   }

   static void trace(ServerPlayer p, Catalog.Entry spell) {
      ArrayDeque<Echoes.Trace> queue = records.computeIfAbsent(p.serverLevel(), k -> new ArrayDeque<>());
      queue.addFirst(new Echoes.Trace(p.getUUID(), p.position(), State.now(p), spell.id(), Vec3.ZERO));

      while (queue.size() > 512) {
         queue.removeLast();
      }
   }

   static void erase(ServerPlayer p) {
      for (Map<ServerLevel, ArrayDeque<Echoes.Trace>> map : List.of(records, tracks)) {
         ArrayDeque<Echoes.Trace> q = map.get(p.serverLevel());
         if (q != null) {
            q.removeIf(t -> t.who.equals(p.getUUID()));
         }
      }
   }

   static void hide(LivingEntity e, int range) {
      for (Mob m : e.level().getEntitiesOfClass(Mob.class, e.getBoundingBox().inflate((double)range), mx -> mx.getTarget() == e)) {
         m.setTarget(null);
         m.getNavigation().stop();
      }
   }

   static void tick(ServerLevel level) {
      long time = level.getGameTime();
      if (time % 10L == 0L) {
         ArrayDeque<Echoes.Trace> queue = tracks.computeIfAbsent(level, k -> new ArrayDeque<>());
         HashSet<UUID> unique = new HashSet<>();

         for (ServerPlayer p : level.players()) {
            if (!p.isSpectator()) {
               Map<UUID, Integer> close = meetings.computeIfAbsent(p.getUUID(), k -> new HashMap<>());
               close.keySet().removeIf(id -> {
                  if (level.getEntity(id) instanceof ServerPlayer other && !(p.distanceToSqr(other) > 144.0)) {
                     return false;
                  }

                  return true;
               });

               for (ServerPlayer other : level.players()) {
                  if (other != p && !other.isSpectator() && p.distanceToSqr(other) < 144.0) {
                     close.merge(other.getUUID(), 10, (a, b) -> Math.min(200, a + b));
                  }
               }

               for (LivingEntity e : level.getEntitiesOfClass(
                  LivingEntity.class, p.getBoundingBox().inflate(30.0), ex -> ex.onGround() && !ex.isSpectator() && ex.isAlive()
               )) {
                  if (unique.add(e.getUUID())
                     && !Casting.hidden(e)
                     && (!(e.getDeltaMovement().horizontalDistanceSqr() < 4.0E-4) || !(Math.abs(e.xo - e.getX()) + Math.abs(e.zo - e.getZ()) < 0.03))) {
                     Vec3 heading = e.position().subtract(e.xo, e.yo, e.zo).multiply(1.0, 0.0, 1.0).normalize();
                     if (heading.lengthSqr() < 0.5) {
                        heading = e.getDeltaMovement().multiply(1.0, 0.0, 1.0).normalize();
                     }

                     queue.addFirst(new Echoes.Trace(e.getUUID(), e.position(), time, "", heading));
                  }
               }
            }
         }

         while (!queue.isEmpty() && (queue.size() > 1800 || queue.getLast().time < time - 500L)) {
            queue.removeLast();
         }

         ArrayDeque<Echoes.Trace> traces = records.get(level);
         if (traces != null) {
            while (!traces.isEmpty() && traces.getLast().time < time - 1800L) {
               traces.removeLast();
            }
         }
      }
   }

   static boolean familiar(ServerPlayer a, ServerPlayer b) {
      return meetings.getOrDefault(a.getUUID(), Map.of()).getOrDefault(b.getUUID(), 0) >= 200;
   }

   static boolean show(Cast c, boolean foot) {
      ArrayDeque<Echoes.Trace> queue = (foot ? tracks : records).get(c.w);
      int n = 0;
      if (queue != null) {
         for (Echoes.Trace memo : queue) {
            if (!(memo.pos.distanceToSqr(c.p.position()) > (double)(c.s.reach() * c.s.reach())) && (!foot || !memo.who.equals(c.p.getUUID()))) {
               Entity e = c.w.getEntity(memo.who);
               if (e == null || !Casting.hidden(e)) {
                  if (foot) {
                     Network.personal(c.p, "foot", memo.pos, memo.pos.add(memo.heading), State.now(c.p) - memo.time < 180L ? 16768404 : 11770843, 0.18, 140);
                  } else {
                     int age = (int)((State.now(c.p) - memo.time) / 20L);
                     Network.mark(c.p, memo.pos.add(0.0, 0.6, 0.0), "@" + memo.spell + "/" + age, 170, 13218047, -1);
                     Network.personal(c.p, "trace", memo.pos, memo.pos, 0xBAE9FF, 0.7, 160);
                  }

                  if (++n >= (foot ? 65 : 20)) {
                     break;
                  }
               }
            }
         }
      }

      if (n == 0) {
         return State.fail(c.p, "not_found");
      } else {
         State.tell(c.p, "count", n);
         return true;
      }
   }

   private Echoes() {
   }

   private static record Trace(UUID who, Vec3 pos, long time, String spell, Vec3 heading) {
   }
}
