package dev.xelking.frieren.client;

import java.util.Objects;
import java.util.function.IntFunction;
import net.minecraft.world.phys.Vec3;

/** The staff renderer supplies the crystal position from its last visible frame. */
public final class StaffAnchor {
   private static IntFunction<Vec3> source = id -> null;

   private StaffAnchor() {}

   public static void register(IntFunction<Vec3> provider) {
      source = Objects.requireNonNull(provider);
   }

   static Vec3 point(int id) {
      return source.apply(id);
   }
}
