package dev.xelking.frieren;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;

/** Exercise the same payload codec that is registered for Spell Engine's custom delivery. */
public final class FoundationPackets {
   private FoundationPackets() {}

   public static void verify() {
      FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
      try {
         for (String kind : new String[]{"lift_item", "lift", "aura:barrier", "dome", "dispel", "unbind", "breach",
                                        "breach_dome", "aura:seal", "sense", "trace", "memory", "appraisal",
                                        "fire_jet", "pillar", "stream", "thunder", "blood"}) {
            var fx = new Network.Visual(kind, new Vec3(-.25, 72, 18.5), new Vec3(8, 70.1, 15), 0x9BC1F3, 1.24f, 170,
                  kind.startsWith("aura:") || kind.equals("lift") ? 123 : -1);
            Network.Visual.CODEC.encode(buf, fx);
            if (!fx.equals(Network.Visual.CODEC.decode(buf)) || buf.isReadable()) throw new AssertionError("Packet mismatch: " + kind);
         }
      } finally {
         buf.release();
      }
   }
}
