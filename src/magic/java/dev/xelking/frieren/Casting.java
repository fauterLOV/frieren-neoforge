package dev.xelking.frieren;

import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.spell_engine.api.spell.Spell;
import net.spell_engine.api.spell.event.SpellEvents;
import net.spell_engine.api.spell.event.SpellHandlers;
import net.spell_engine.api.spell.event.SpellEvents.CastingAttemptEvent;
import net.spell_engine.api.spell.event.SpellEvents.SpellCastEvent;
import net.spell_engine.api.spell.event.SpellHandlers.ImpactResult;
import net.spell_engine.internals.casting.SpellCast.Attempt;

public final class Casting {
   static Catalog.Entry entry(Holder<Spell> spell) {
      return spell.unwrapKey().map(key -> Catalog.get(key.location())).orElse(null);
   }

   static void register() {
      SpellHandlers.registerCustomImpact(Frieren.id("contact"), (ref, power, caster, target, context) -> {
         Catalog.Entry s = entry(ref);
         if (s != null && caster.level() instanceof ServerLevel level && context.position() != null) {
            Vec3 pos = context.position();
            Vec3 start = caster.getEyePosition().add(0.0, -0.075, 0.0);
            Vec3 dir = pos.subtract(start).normalize();
            double length = pos.distanceTo(start);
            boolean straight = s.id().equals("zoltraak") || s.id().equals("volley");
            if (straight && !(length > (double)(s.reach() + 1)) && Cast.visible(level, caster, start, pos)) {
               start = start.add(dir.scale(Math.min(length, 1.56)));
            } else {
               start = pos;
            }

            Network.fx(level, "contact:" + s.id(), start, pos, 13366527, s.id().equals("zoltraak") ? 0.17 : 0.11, 9, -1);
         }

         return new ImpactResult(false, false);
      });
      SpellEvents.CASTING_ATTEMPT.PRE.register((CastingAttemptEvent)args -> {
         if (args.caster() instanceof ServerPlayer p) {
            Catalog.Entry s = entry(args.spell());
            if (s == null) {
               return null;
            } else {
               String error = blocked(p, s);
               if (error == null) {
                  return null;
               } else {
                  if (!State.has(p, "notice")) {
                     State.tell(p, error, State.cost(p, s));
                     State.set(p, "notice", 15);
                  }

                  return Attempt.none();
               }
            }
         } else {
            return null;
         }
      });
      SpellHandlers.registerCustomDelivery(Frieren.id("weave"), (level, spell, caster, targets, ctx, targetLocation) -> {
         if (!(caster instanceof ServerPlayer p)) {
            return false;
         } else {
            Catalog.Entry s = entry(spell);
            return s != null && blocked(p, s) == null && deliver(new Cast(p, s, spell.value().tier));
         }
      });
      SpellEvents.SPELL_CAST.register((SpellCastEvent)args -> {
         if (args.caster() instanceof ServerPlayer p) {
            Catalog.Entry s = entry(args.spell());
            if (s != null) {
               complete(p, s, args.spell().value().tier);
            }
         }
      });
   }

   static String blocked(ServerPlayer p, Catalog.Entry s) {
      if (!(p.getMainHandItem().getItem() instanceof Frieren.Staff)) {
         return "need_staff";
      } else if (!State.knows(p, s)) {
         return "unknown";
      } else if (State.has(p, "gold") && !s.id().equals("gold_reversal")) {
         return "gold";
      } else if (State.has(p, "sleep") && !State.has(p, "awake") && !s.id().equals("awaken")) {
         return "asleep";
      } else if (!State.has(p, "mute") && (!State.has(p, "art") || !s.id().equals(State.data(p).getString("artId")))) {
         if (!State.has(p, "obscure") || s.chapter() != 'S' && !s.id().equals("sense") && !s.id().equals("traces")) {
            return State.mana(p) < State.cost(p, s) ? "need_mana" : null;
         } else {
            return "obscured";
         }
      } else {
         return "sealed";
      }
   }

   static boolean deliver(Cast c) {
      return switch (c.s.chapter()) {
         case 'B' -> Foundations.cast(c);
         case 'C' -> Combat.cast(c);
         default -> false;
         case 'G' -> Healing.cast(c);
         case 'H' -> Folk.cast(c);
         case 'K' -> Control.cast(c);
         case 'M' -> Mini.cast(c);
         case 'P' -> Myths.cast(c);
         case 'S' -> Search.cast(c);
         case 'X' -> Extras.cast(c);
      };
   }

   static void complete(ServerPlayer p, Catalog.Entry s, int tier) {
      CompoundTag n = State.data(p);
      int cost = State.cost(p, s);
      if (s.id().equals("flight") || s.id().equals("mistilziela")) {
         boolean on = State.has(p, s.id().equals("flight") ? "flight" : "reflect");
         cost = on && !p.isCreative() ? State.manaCost(s, State.has(p, "diction")) : 0;
      }

      State.mana(p, State.mana(p) - cost);
      State.set(p, "restMana", 30);
      if (State.has(p, "diction") && !s.id().equals("diction")) {
         int left = n.getInt("syllables") - 1;
         if (left <= 0) {
            State.end(p, "diction");
         } else {
            n.putInt("syllables", left);
         }
      }

      if (!s.id().equals("erase_memory") && !s.id().equals("memory") && !s.id().equals("read_memory")) {
         n.putString("lastSpell", s.id());
         State.savePoint(n, "last", p);
         if (!hidden(p)) {
            Echoes.trace(p, s);
         }
      }

      if (State.has(p, "endings")) {
         Mini.speak(p, true);
      }

      if (s.chapter() == 'C') {
         State.end(p, "suppress", "guise");
      }

      int tint = switch (s.school()) {
         case "fire" -> 16750940;
         case "healing" -> 8450759;
         case "frost" -> 9754623;
         case "lightning" -> 12166143;
         case "soul" -> 13410279;
         default -> s.chapter() != 'H' && s.chapter() != 'M' ? 16767633 : 16756677;
      };
      Vec3 anchor = p.getEyePosition().add(p.getLookAngle().scale(1.56)).add(0.0, -0.075, 0.0);
      if (!hidden(p) && !s.id().equals("suppress") && !s.id().equals("quiet_prayer")) {
         // Cast packets carry the release multiplier in width so every observer sees the paid cost.
         double size = SpellScale.factor(s, tier, State.strength(p, s), cost);
         Network.fx(p.serverLevel(), "cast:" + s.id(), anchor, anchor.add(p.getLookAngle()), tint, size, 14, p.getId());
      }

      Network.sync(p, false);
   }

   static boolean hidden(Entity e) {
      return State.has(e, "suppress") || State.has(e, "quiet") || State.has(e, "strategy");
   }

   private Casting() {
   }
}
