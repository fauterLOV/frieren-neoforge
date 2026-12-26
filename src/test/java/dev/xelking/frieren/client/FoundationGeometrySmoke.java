package dev.xelking.frieren.client;

import net.minecraft.world.phys.Vec3;

/** Validate confirmed effects without a world. A dome may fade to zero at its growing edge. */
final class FoundationGeometrySmoke extends Gathering {
   private double extent;
   private int vertices, visible;

   private FoundationGeometrySmoke(Vec3 eye) { super(null, null, eye); }

   @Override void vertex(Vec3 p, int color, float u, float v) {
      if (!Double.isFinite(p.lengthSqr()) || !(u >= 0 && u <= 1 && v >= 0 && v <= 1)) {
         throw new AssertionError("Invalid effect vertex: " + p);
      }
      vertices++;
      if ((color >>> 24) > 0) visible++;
      extent = Math.max(extent, Math.abs(p.x));
   }

   private double check(String spell, int maxQuads) {
      if (visible == 0 || remaining == 0 || vertices != (12500 - remaining) * 4 || fade != 1 || vertices > maxQuads * 4) {
         throw new AssertionError(spell + " visible=" + visible + " vertices=" + vertices + " remaining=" + remaining);
      }
      double x = extent;
      vertices = visible = 0;
      extent = 0;
      remaining = 12500;
      return x;
   }

   static void verify() {
      dev.xelking.frieren.FoundationPackets.verify();
      for (Vec3 eye : new Vec3[]{new Vec3(0, 1.6, 0), new Vec3(-4, 2, 3), new Vec3(35, 8, 22)}) {
         FoundationGeometrySmoke probe = new FoundationGeometrySmoke(eye);
         Vec3 o = Vec3.ZERO, end = Z.scale(9);
         for (double t : new double[]{.25, 8, 27}) {
            Vault.draw(probe, o, 7, t, ICE);
            double radius = probe.check("sanctuary", 800);
            if (Math.abs(radius - 7) > .08) throw new AssertionError("Dome radius=" + radius);
            probe.bind(o, 1, 1.8, t, ICE, "prison");
            if (eye.distanceToSqr(o.add(0, 1.44, 0)) < .58) {
               if (probe.vertices != 0) throw new AssertionError("Seal occluded the camera");
            } else probe.check("seal", 480);
         }
         Enchantments.dispel(probe, o, 1.6, 8, .47);
         probe.check("dispel", 350);
         Enchantments.unbind(probe, UP, 1, 8, .47);
         probe.check("unbind", 350);
         Enchantments.breach(probe, end, o, 1.24, 8, .5, true);
         probe.check("breach_dome", 120);
         Enchantments.breach(probe, end, o, .9, 8, .5, false);
         probe.check("breach", 40);
         Perception.suppress(probe, o, X, UP, 0, 0);
         double before = probe.check("suppress start", 230);
         Perception.suppress(probe, o, X, UP, 12, 1);
         if (probe.check("suppress end", 230) >= before * .5) throw new AssertionError("Mana did not contract");
         for (int i = 0; i < 20; i++) Perception.trace(probe, X.scale(i), .7, 30);
         probe.check("20 traces", 1400);
         Perception.memory(probe, o, end, .035, 4, IVORY);
         probe.check("memory", 300);
         if (!probe.stroke.points[0].equals(o) || probe.stroke.points[probe.stroke.count - 1].distanceToSqr(end) > 1e-10) {
            throw new AssertionError("Memory lost an endpoint");
         }
         Perception.appraisal(probe, o, end, .64, 8);
         probe.check("appraisal", 60);
      }
   }
}
