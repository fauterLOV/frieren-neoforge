package dev.xelking.frieren;

import java.util.Map;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.PacketDistributor;

public final class Auras {
   private static final Map<String, Auras.Style> STYLES = Map.ofEntries(
      Map.entry("barrier", new Auras.Style("shield", 10742015, 1.05F)),
      Map.entry("seal", new Auras.Style("prison", 14136831, 1.0F)),
      Map.entry("sorganeil", new Auras.Style("sight", 16771732, 0.86F)),
      Map.entry("thrall", new Auras.Style("crown", 16373627, 0.6F)),
      Map.entry("hair", new Auras.Style("strands", 5390943, 2.25F)),
      Map.entry("root", new Auras.Style("cage", 8641279, 0.7F)),
      Map.entry("guise", new Auras.Style("guise", 15914411, 1.0F)),
      Map.entry("sleep", new Auras.Style("sleep", 16758479, 0.95F)),
      Map.entry("bird", new Auras.Style("lasso", 16771221, 0.47F)),
      Map.entry("rest", new Auras.Style("sleep", 11982847, 1.0F)),
      Map.entry("sword", new Auras.Style("sword", 16765021, 0.74F)),
      Map.entry("dense", new Auras.Style("cloak", 10349037, 0.97F)),
      Map.entry("wings", new Auras.Style("wings", 4535125, 1.7F)),
      Map.entry("cloak", new Auras.Style("cloak", 14402815, 0.88F)),
      Map.entry("gold", new Auras.Style("gild", 16170818, 1.0F)),
      Map.entry("foresight", new Auras.Style("crown", 12051711, 0.65F)),
      Map.entry("mute", new Auras.Style("cage", 16112264, 0.8F))
   );

   public static String shape(String key) {
      Auras.Style s = STYLES.get(key);
      return s == null ? key : s.name();
   }

   static boolean timed(String key) {
      return STYLES.containsKey(key);
   }

   static void change(Entity e, String key, int ticks) {
      if (e.level() instanceof ServerLevel && timed(key)) {
         PacketDistributor.sendToPlayersTrackingEntityAndSelf(e, packet(e, key, ticks), new CustomPacketPayload[0]);
      }
   }

   private static Network.Visual packet(Entity e, String key, int ticks) {
      Auras.Style s = STYLES.get(key);
      float width = key.equals("barrier") ? (float)Math.clamp((long)State.data(e).getInt("cells"), 1, 3) : s.width;
      return new Network.Visual("aura:" + key, e.position(), e.getBoundingBox().getCenter(), s.color, width, ticks, e.getId());
   }

   static void replay(ServerPlayer p, Entity e) {
      if (e.getPersistentData().contains("frieren_magic")) {
         for (String key : STYLES.keySet()) {
            if (State.has(e, key)) {
               int remaining = (int)Math.min(State.data(e).getLong(key) - State.now(e), 1200L);
               PacketDistributor.sendToPlayer(p, packet(e, key, remaining), new CustomPacketPayload[0]);
            }
         }
      }
   }

   private Auras() {
   }

   private static record Style(String name, int color, float width) {
   }
}
