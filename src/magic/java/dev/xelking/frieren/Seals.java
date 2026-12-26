package dev.xelking.frieren;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedData.Factory;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import net.neoforged.neoforge.event.level.BlockEvent.BreakEvent;

final class Seals extends SavedData {
   private final Map<UUID, Seals.Door> locks = new HashMap<>();
   private static final Factory<Seals> FACTORY = new Factory<>(Seals::new, Seals::load);

   private static Seals get(ServerLevel w) {
      return (Seals)w.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY, "frieren_magic_seals");
   }

   private static Seals.Door key(ServerLevel w, BlockPos b) {
      BlockState state = w.getBlockState(b);
      if (state.hasProperty(DoorBlock.HALF) && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER) {
         b = b.below();
      }

      return new Seals.Door(w.dimension().location().toString(), b.asLong());
   }

   static boolean create(Cast c) {
      if (c.solid() && c.state().is(BlockTags.WOODEN_DOORS) && c.edit(c.pos())) {
         Seals db = get(c.w);
         Seals.Door key = key(c.w, c.pos());
         if (db.locks.containsValue(key)) {
            return State.fail(c.p, "locked");
         } else {
            if ((Boolean)c.state().getValue(DoorBlock.OPEN)) {
               ((DoorBlock)c.state().getBlock()).setOpen(c.p, c.w, c.state(), c.pos(), false);
            }

            db.locks.put(c.p.getUUID(), key);
            db.setDirty();
            c.ring(c.end, 16764566, 1.2);
            State.tell(c.p, "lock_set");
            return true;
         }
      } else {
         return State.fail(c.p, "door");
      }
   }

   static boolean unseal(Cast c) {
      if (c.solid() && c.state().is(BlockTags.WOODEN_DOORS)) {
         Seals db = get(c.w);
         if (!db.locks.remove(c.p.getUUID(), key(c.w, c.pos()))) {
            return false;
         } else {
            db.setDirty();
            c.ring(c.end, 12313855, 1.0);
            State.tell(c.p, "lock_clear");
            return true;
         }
      } else {
         return false;
      }
   }

   static void use(RightClickBlock event) {
      if (!(event.getLevel() instanceof ServerLevel w)
         || !(event.getEntity() instanceof ServerPlayer p)
         || !w.getBlockState(event.getPos()).is(BlockTags.WOODEN_DOORS)) {
         return;
      }

      if (get(w).locks.containsValue(key(w, event.getPos()))) {
         event.setCanceled(true);
         State.tell(p, "locked");
         p.connection.send(new ClientboundBlockUpdatePacket(w, event.getPos()));
         BlockPos b = BlockPos.of(key(w, event.getPos()).pos);
         p.connection.send(new ClientboundBlockUpdatePacket(w, b));
         p.connection.send(new ClientboundBlockUpdatePacket(w, b.above()));
      }
   }

   static void destroy(BreakEvent event) {
      if (event.getLevel() instanceof ServerLevel w && event.getState().is(BlockTags.WOODEN_DOORS)) {
         Seals db = get(w);
         if (db.locks.values().remove(key(w, event.getPos()))) {
            db.setDirty();
         }

         return;
      }
   }

   static void death(ServerPlayer p) {
      Seals db = get(p.serverLevel());
      if (db.locks.remove(p.getUUID()) != null) {
         db.setDirty();
      }
   }

   public CompoundTag save(CompoundTag root, Provider provider) {
      ListTag list = new ListTag();
      this.locks.forEach((id, key) -> {
         CompoundTag n = new CompoundTag();
         n.putUUID("caster", id);
         n.putString("world", key.world);
         n.putLong("door", key.pos);
         list.add(n);
      });
      root.put("locks", list);
      return root;
   }

   private static Seals load(CompoundTag root, Provider provider) {
      Seals result = new Seals();
      ListTag list = root.getList("locks", 10);

      for (int i = 0; i < list.size(); i++) {
         CompoundTag n = list.getCompound(i);
         result.locks.put(n.getUUID("caster"), new Seals.Door(n.getString("world"), n.getLong("door")));
      }

      return result;
   }

   private static record Door(String world, long pos) {
   }
}
