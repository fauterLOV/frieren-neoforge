package dev.xelking.frieren;

import java.util.BitSet;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class Network {
   public static Consumer<Network.Profile> receiveProfile = p -> {
   };
   public static Consumer<Network.Visual> receiveVisual = fx -> {
   };
   public static Consumer<Network.Mark> receiveMark = m -> {
   };
   private static final String[] MODES = new String[]{
      "flight", "reflect", "suppress", "mute", "gold", "sleep", "cloak", "vision", "quiet", "diction", "foresight", "disregard", "hair", "ward"
   };
   private static final Map<ServerPlayer, Network.Snapshot> last = new WeakHashMap<>();

   public static void register(RegisterPayloadHandlersEvent event) {
      PayloadRegistrar api = event.registrar("1");
      api.playToServer(Network.Action.TYPE, Network.Action.CODEC, (msg, ctx) -> {
         if (ctx.player() instanceof ServerPlayer p) {
            State.select(p, msg.index, msg.slot);
         }
      });
      api.playToClient(Network.Profile.TYPE, Network.Profile.CODEC, (msg, ctx) -> receiveProfile.accept(msg));
      api.playToClient(Network.Visual.TYPE, Network.Visual.CODEC, (msg, ctx) -> receiveVisual.accept(msg));
      api.playToClient(Network.Mark.TYPE, Network.Mark.CODEC, (msg, ctx) -> receiveMark.accept(msg));
   }

   static void forget(ServerPlayer p) {
      last.remove(p);
   }

   static void tick(ServerPlayer p) {
      update(p, false, false);
   }

   public static void sync(ServerPlayer p, boolean open) {
      update(p, open, true);
   }

   private static void update(ServerPlayer p, boolean open, boolean force) {
      if (p.connection != null) {
         CompoundTag state = State.data(p);
         CompoundTag book = State.known(p);
         long now = State.now(p);
         Network.Snapshot previous = last.get(p);
         int mode = 0;

         for (int i = 0; i < MODES.length; i++) {
            if (state.getLong(MODES[i]) > now) {
               mode |= 1 << i;
            }
         }

         int sealed = -1;
         if (state.getLong("art") > now) {
            Catalog.Entry art = Catalog.BY_ID.get(state.getString("artId"));
            if (art != null) {
               sealed = art.index();
            }
         }

         int mana = State.mana(p);
         int max = State.max(p);
         int charges = State.shield(p);
         boolean sameBook = previous != null && previous.creative == p.isCreative() && previous.count == book.size();
         if (force
            || !sameBook
            || previous.mana != mana
            || previous.max != max
            || previous.mode != mode
            || previous.charges != charges
            || previous.sealed != sealed) {
            long[] flags;
            if (!force && sameBook) {
               flags = previous.flags;
            } else {
               BitSet known = new BitSet(Catalog.ALL.size());
               if (p.isCreative()) {
                  known.set(0, Catalog.ALL.size());
               } else {
                  for (String name : Catalog.START) {
                     known.set(Catalog.BY_ID.get(name).index());
                  }

                  for (String name : book.getAllKeys()) {
                     Catalog.Entry entry = Catalog.BY_ID.get(name);
                     if (entry != null && book.getBoolean(name)) {
                        known.set(entry.index());
                     }
                  }
               }

               flags = known.toLongArray();
            }

            last.put(p, new Network.Snapshot(mana, max, mode, charges, sealed, book.size(), p.isCreative(), flags));
            PacketDistributor.sendToPlayer(p, new Network.Profile(mana, max, mode, charges, sealed, flags, open), new CustomPacketPayload[0]);
         }
      }
   }

   public static void fx(ServerLevel level, String kind, Vec3 from, Vec3 to, int color, double width, int ticks, int entity) {
      Vec3 center = from.lerp(to, 0.5);
      PacketDistributor.sendToPlayersNear(
         level,
         null,
         center.x,
         center.y,
         center.z,
         64.0 + from.distanceTo(to) * 0.5,
         new Network.Visual(kind, from, to, color, (float)width, ticks, entity),
         new CustomPacketPayload[0]
      );
   }

   public static void personal(ServerPlayer p, String kind, Vec3 from, Vec3 to, int color, double width, int ticks) {
      PacketDistributor.sendToPlayer(p, new Network.Visual(kind, from, to, color, (float)width, ticks, -1), new CustomPacketPayload[0]);
   }

   public static void mark(ServerPlayer p, Vec3 site, String label, int ticks, int color, int entity) {
      if (label.length() > 128) {
         label = label.substring(0, Character.isHighSurrogate(label.charAt(126)) ? 126 : 127) + "…";
      }

      PacketDistributor.sendToPlayer(p, new Network.Mark(site, label, ticks, color, entity), new CustomPacketPayload[0]);
   }

   private Network() {
   }

   public static record Action(int index, int slot) implements CustomPacketPayload {
      static final Type<Network.Action> TYPE = new Type(Frieren.id("page"));
      static final StreamCodec<FriendlyByteBuf, Network.Action> CODEC = StreamCodec.of((buf, a) -> {
         buf.writeVarInt(a.index);
         buf.writeByte(a.slot);
      }, buf -> new Network.Action(buf.readVarInt(), buf.readByte()));

      public Type<Network.Action> type() {
         return TYPE;
      }
   }

   public static record Mark(Vec3 at, String label, int ticks, int color, int entity) implements CustomPacketPayload {
      static final Type<Network.Mark> TYPE = new Type(Frieren.id("mark"));
      static final StreamCodec<FriendlyByteBuf, Network.Mark> CODEC = StreamCodec.of((b, m) -> {
         b.writeVec3(m.at);
         b.writeUtf(m.label, 128);
         b.writeVarInt(m.ticks);
         b.writeInt(m.color);
         b.writeVarInt(m.entity);
      }, b -> new Network.Mark(b.readVec3(), b.readUtf(128), b.readVarInt(), b.readInt(), b.readVarInt()));

      public Type<Network.Mark> type() {
         return TYPE;
      }
   }

   public static record Profile(int mana, int max, int mode, int charges, int sealed, long[] learned, boolean open) implements CustomPacketPayload {
      static final Type<Network.Profile> TYPE = new Type(Frieren.id("profile"));
      static final StreamCodec<FriendlyByteBuf, Network.Profile> CODEC = StreamCodec.of((b, p) -> {
         b.writeVarInt(p.mana);
         b.writeVarInt(p.max);
         b.writeVarInt(p.mode);
         b.writeByte(p.charges);
         b.writeVarInt(p.sealed);
         b.writeLongArray(p.learned);
         b.writeBoolean(p.open);
      }, b -> new Network.Profile(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readByte(), b.readVarInt(), b.readLongArray(null, 8), b.readBoolean()));

      public boolean knows(int index) {
         return index >= 0 && index / 64 < this.learned.length && (this.learned[index / 64] & 1L << index % 64) != 0L;
      }

      public Type<Network.Profile> type() {
         return TYPE;
      }
   }

   private static record Snapshot(int mana, int max, int mode, int charges, int sealed, int count, boolean creative, long[] flags) {
   }

   public static record Visual(String kind, Vec3 from, Vec3 to, int color, float width, int ticks, int entity) implements CustomPacketPayload {
      // The visual codec can be loaded without initializing the item registry.
      static final Type<Network.Visual> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Frieren.ID, "sigil"));
      static final StreamCodec<FriendlyByteBuf, Network.Visual> CODEC = StreamCodec.of((b, v) -> {
         b.writeUtf(v.kind, 40);
         b.writeVec3(v.from);
         b.writeVec3(v.to);
         b.writeInt(v.color);
         b.writeFloat(v.width);
         b.writeVarInt(v.ticks);
         b.writeVarInt(v.entity);
      }, b -> new Network.Visual(b.readUtf(40), b.readVec3(), b.readVec3(), b.readInt(), b.readFloat(), b.readVarInt(), b.readVarInt()));

      public Type<Network.Visual> type() {
         return TYPE;
      }
   }
}
