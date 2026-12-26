package dev.xelking.frieren;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.spell_power.api.SpellPower;
import net.spell_power.api.SpellSchools;

public final class State {
   static CompoundTag child(CompoundTag root, String name) {
      if (!root.contains(name, 10)) {
         root.put(name, new CompoundTag());
      }

      return root.getCompound(name);
   }

   public static CompoundTag data(Entity e) {
      return child(e.getPersistentData(), "frieren_magic");
   }

   static CompoundTag book(ServerPlayer p) {
      return child(child(p.getPersistentData(), "PlayerPersisted"), "frieren_magic");
   }

   static CompoundTag known(ServerPlayer p) {
      return child(book(p), "learned");
   }

   public static boolean knows(ServerPlayer p, Catalog.Entry e) {
      return e != null && (e.price() == 0 || p.isCreative() || known(p).getBoolean(e.id()));
   }

   public static boolean hasBook(Player player) {
      Inventory bag = player.getInventory();

      for (int i = 0; i < bag.getContainerSize(); i++) {
         if (bag.getItem(i).is((Item)Frieren.BOOK.get())) {
            return true;
         }
      }

      return false;
   }

   /** Import previously earned spells without charging levels or playing one sound per entry. */
   public static void importLearned(ServerPlayer p, Collection<String> ids) {
      CompoundTag unlocked = known(p);
      for (String id : ids) {
         Catalog.Entry entry = Catalog.BY_ID.get(id);
         if (entry != null && entry.price() > 0) unlocked.putBoolean(id, true);
      }
      Network.sync(p, false);
   }

   public static void learn(ServerPlayer p, Catalog.Entry e) {
      learn(p, e, true);
   }

   static void learn(ServerPlayer p, Catalog.Entry e, boolean playSound) {
      known(p).putBoolean(e.id(), true);
      tell(p, "learned", e.name());
      if (playSound) {
         p.serverLevel().playSound(null, p.blockPosition(), Resonance.get("page"), SoundSource.PLAYERS, 0.6F, 1.0F);
      }

      Network.sync(p, false);
   }

   public static boolean select(ServerPlayer p, int index, int slot) {
      if (p.isAlive() && !p.isSpectator() && index >= 0 && index < Catalog.ALL.size() && slot >= -1 && slot < 6) {
         Catalog.Entry e = Catalog.ALL.get(index);
         ItemStack staff = p.getMainHandItem();
         boolean held = staff.getItem() instanceof Frieren.Staff;
         if (slot == -1) {
            if (knows(p, e)) {
               return false;
            }

            if (!hasBook(p)) {
               return fail(p, "need_book");
            }

            if (p.experienceLevel < e.price()) {
               return fail(p, "need_levels", e.price());
            }

            p.giveExperienceLevels(-e.price());
            learn(p, e);
         } else {
            if (!held || !knows(p, e)) {
               return fail(p, "need_staff");
            }

            ArrayList<String> ids = new ArrayList<>(Catalog.read(staff));
            int old = ids.indexOf(e.id());
            if (old == slot) {
               return true;
            }

            if (old >= 0) {
               Collections.swap(ids, old, slot);
            } else {
               ids.set(slot, e.id());
            }

            bindSlots(p, ids);
         }

         return true;
      } else {
         return false;
      }
   }

   public static boolean equipLoadout(ServerPlayer player, List<String> ids) {
      if (!player.isAlive() || player.isSpectator() || !(player.getMainHandItem().getItem() instanceof Frieren.Staff)
         || ids.size() != Catalog.START.size() || new HashSet<>(ids).size() != ids.size()
         || ids.stream().anyMatch(id -> !knows(player, Catalog.BY_ID.get(id)))) return false;
      bindSlots(player, ids);
      return true;
   }

   private static void bindSlots(ServerPlayer player, List<String> ids) {
      player.setItemInHand(InteractionHand.MAIN_HAND, Catalog.bind(player.getMainHandItem(), ids));
      Catalog.refresh(player);
      player.inventoryMenu.broadcastChanges();
      player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.5F, 1.25F);
      Network.sync(player, false);
   }

   public static void give(ServerPlayer p, ItemStack stack) {
      if (!p.addItem(stack)) {
         p.drop(stack, false);
      }
   }

   public static void tell(ServerPlayer p, String key, Object... args) {
      p.displayClientMessage(Frieren.tr(key, args), true);
   }

   public static boolean fail(ServerPlayer p, String key, Object... args) {
      tell(p, key, args);
      return false;
   }

   static long now(Entity e) {
      return e.level().getGameTime();
   }

   public static void set(Entity e, String key, int ticks) {
      CompoundTag n = data(e);
      long until = now(e) + (long)ticks;
      long prior = n.getLong(key);
      if (prior != until) {
         n.putLong(key, until);
         if (Auras.timed(key)) {
            Auras.change(e, key, ticks);
         }
      }
   }

   public static boolean has(Entity e, String key) {
      return !e.getPersistentData().contains("frieren_magic") ? false : data(e).getLong(key) > now(e);
   }

   public static void end(Entity e, String... keys) {
      CompoundTag tag = data(e);

      for (String key : keys) {
         if (Auras.timed(key) && tag.getLong(key) > now(e)) {
            Auras.change(e, key, 0);
         }

         tag.remove(key);
      }
   }

   static void savePoint(CompoundTag tag, String key, Entity e) {
      tag.putString(key + "Dim", e.level().dimension().location().toString());
      tag.putLong(key + "Pos", e.blockPosition().asLong());
      tag.putLong(key + "Time", now(e));
   }

   static boolean here(Entity e, CompoundTag tag, String key) {
      return tag.getString(key + "Dim").equals(e.level().dimension().location().toString());
   }

   static Vec3 point(CompoundTag tag, String key) {
      return BlockPos.of(tag.getLong(key + "Pos")).getCenter();
   }

   static Component xyz(Vec3 v) {
      BlockPos b = BlockPos.containing(v);
      return Component.literal(b.getX() + ", " + b.getY() + ", " + b.getZ());
   }

   public static int rank(LivingEntity p) {
      return p.getMainHandItem().getItem() instanceof Frieren.Staff s ? s.rank : 0;
   }

   public static double strength(LivingEntity p, Catalog.Entry s) {
      SpellPower.Result power = SpellPower.getSpellPower(SpellSchools.getSchool("spell_power:" + s.school()), p);
      return (1.0 + (double)rank(p) * 0.1) * (1.0 + Math.clamp(power.nonCriticalValue() - 1.0, 0.0, 40.0) * 0.08);
   }

   public static int max(ServerPlayer p) {
      return 120 + 30 * rank(p) + Math.min(60, known(p).size() / 2);
   }

   public static int mana(ServerPlayer p) {
      CompoundTag n = data(p);
      return n.contains("mana") ? Math.min(max(p), n.getInt("mana")) : max(p);
   }

   public static void mana(ServerPlayer p, int value) {
      data(p).putInt("mana", Math.clamp((long)value, 0, max(p)));
   }

   public static int shield(Entity e) {
      return has(e, "barrier") ? data(e).getInt("cells") : 0;
   }

   static int cost(ServerPlayer p, Catalog.Entry e) {
      return !p.isCreative() && (!e.id().equals("flight") || !has(p, "flight")) && (!e.id().equals("mistilziela") || !has(p, "reflect"))
         ? manaCost(e, has(p, "diction"))
         : 0;
   }

   public static int manaCost(Catalog.Entry e, boolean diction) {
      return Math.max(1, e.mana() - (diction && !e.id().equals("diction") ? 3 : 0));
   }

   static void flight(ServerPlayer p, boolean active) {
      Abilities a = p.getAbilities();
      if (active) {
         if (!has(p, "flight")) {
            data(p).putBoolean("ownFlight", !a.mayfly);
            data(p).putBoolean("oldFlying", a.flying);
         }

         set(p, "flight", Integer.MAX_VALUE);
         a.mayfly = true;
         a.flying = true;
      } else {
         if (!has(p, "flight")) {
            return;
         }

         if (!p.isCreative() && !p.isSpectator()) {
            if (data(p).getBoolean("ownFlight")) {
               a.mayfly = false;
            }

            a.flying = a.mayfly && data(p).getBoolean("oldFlying");
            if (!p.onGround()) {
               p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 120, 0, false, false));
            }
         }

         end(p, "flight", "ownFlight", "oldFlying");
      }

      p.fallDistance = 0.0F;
      p.onUpdateAbilities();
   }

   private State() {
   }
}
