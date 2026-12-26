package dev.xelking.frieren.client;

import dev.xelking.frieren.Catalog;
import dev.xelking.frieren.SpellScale;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.spell_engine.api.spell.Spell;
import net.spell_engine.entity.SpellProjectile;

final class Trails {
   static final List<Trails.Trail> shots = new ArrayList<>();

   static void add(EntityJoinLevelEvent event) {
      if (event.getLevel().isClientSide && event.getEntity() instanceof SpellProjectile shot && Effects.ready()) {
         if (shots.size() >= 96) {
            shots.removeFirst();
         }

         shots.add(new Trails.Trail(shot));
      }
   }

   private Trails() {
   }

   static final class Trail {
      final SpellProjectile entity;
      final Vec3[] nodes = new Vec3[7];
      String id;
      Vec3 origin;
      double size = 1;
      boolean receivedSize;
      int gone;

      Trail(SpellProjectile e) {
         this.entity = e;
         this.nodes[0] = e.position();
      }

      boolean update() {
         if (this.entity.level() != Minecraft.getInstance().level) {
            return true;
         } else {
            if (this.id == null) {
               Holder<Spell> entry = this.entity.getSpellEntry();
               if (entry == null) {
                  return this.entity.isRemoved() || this.entity.tickCount > 4;
               }

               Catalog.Entry spell = entry.unwrapKey().map(k -> Catalog.get(k.location())).orElse(null);
               if (spell == null) {
                  return true;
               }

               this.id = spell.id();
               // A distant observer can see a projectile without ever seeing its caster.
               this.size = SpellScale.factor(spell, entry.value().tier, 1, spell.mana());
            }

            // A spawn and its release packet can arrive on adjacent ticks. Once known, keep the
            // launch size for the entire flight, even if the owner casts again or changes gear.
            if (!receivedSize && entity.tickCount <= 4) {
               Effects.Live cast = Effects.release(entity.getOwner(), id);
               if (cast != null) {
                  size = SpellScale.atDistance(cast.fx.width(), 5);
                  receivedSize = true;
               }
            }

            if (this.entity.isRemoved()) {
               return ++this.gone >= 6;
            } else if (this.nodes[0].distanceToSqr(this.entity.position()) < 1.0E-5) {
               return false;
            } else {
               System.arraycopy(this.nodes, 0, this.nodes, 1, this.nodes.length - 1);
               this.nodes[0] = this.entity.position();
               return false;
            }
         }
      }
   }
}
