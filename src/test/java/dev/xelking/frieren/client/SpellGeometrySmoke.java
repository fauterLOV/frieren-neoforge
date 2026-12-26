package dev.xelking.frieren.client;

import dev.xelking.frieren.Catalog;
import java.util.HashSet;
import net.minecraft.world.phys.Vec3;

/** Execute the real charge geometry without a GPU or a world. */
public final class SpellGeometrySmoke extends Gathering {
   private int vertices;
   private final HashSet<Vec3> nodes = new HashSet<>();
   private int crystals;
   private final HashSet<Long> scanRadii = new HashSet<>();
   private int scanPeaks;
   private boolean scanning;
   private int glints;
   private int ribbons;
   private boolean checkingWind;

   private SpellGeometrySmoke(Vec3 eye) {
      super(null, null, eye);
   }

   @Override void vertex(Vec3 p, int argb, float u, float v) {
      if (!Double.isFinite(p.lengthSqr()) || !(u >= 0 && u <= 1 && v >= 0 && v <= 1) || (argb >>> 24) == 0) {
         throw new AssertionError("Invalid vertex " + p + " UV " + u + ", " + v);
      }
      vertices++;
   }

   @Override void wheel(int tile, Vec3 center, Vec3 right, Vec3 up, double radius, double angle, int tint, double alpha) {
      if (tile == RING && center.lengthSqr() > 0) nodes.add(center);
      super.wheel(tile, center, right, up, radius, angle, tint, alpha);
   }

   @Override void band(int tile, Vec3 start, Vec3 end, double width, int color, double alpha) {
      if (tile == GLOW && start.distanceToSqr(end) > .0001) crystals++;
      super.band(tile, start, end, width, color, alpha);
   }

   @Override void sight(int tile, Vec3 at, double w, double h, double turn, int color, double alpha) {
      if (scanning && tile == BALL) {
         scanRadii.add(Math.round(Math.hypot(at.x, at.z) * 1000));
         if (h > .5) scanPeaks++;
      }
      super.sight(tile, at, w, h, turn, color, alpha);
   }

   @Override void tex(int tile, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int tint, double opacity) {
      if (checkingWind) {
         if (tile == SPARK || tile >= MOTE && tile < MOTE + 4) glints++;
         // Only the first quad of each tapered strand starts at a point.
         if (tile == 0 && a.distanceToSqr(d) < 1e-16 && (tint == 0xE0FFFF || tint == PEARL)) ribbons++;
      }
      super.tex(tile, a, b, c, d, tint, opacity);
   }

   private void checkWind(Vec3 view) {
      checkingWind = true;
      reset();
      gather("lift", Vec3.ZERO, view, 6, 1);
      checkWindShape("Lift charge", 3, 250);
      reset();
      Updraft.pull(this, eye, eye, 2, .2);
      if (vertices != 0) throw new AssertionError("Zero-length pickup");
      for (int i = 0; i < 32; i++) Updraft.pull(this, view.scale(i + 1), Vec3.ZERO, 2, .2);
      checkWindShape("Full pickup", 32, 1100);
      reset();
      gather("flight", Vec3.ZERO, view, 10, 1);
      checkWindShape("Flight charge", 2, 180);
      reset();
      Updraft.hover(this, Vec3.ZERO, 33, 56);
      checkWindShape("Flight wake", 2, 180);
      checkingWind = false;
   }

   private void checkWindShape(String name, int expected, int maxQuads) {
      check(name);
      if (glints == 0 || ribbons != expected || vertices > maxQuads * 4) {
         throw new AssertionError(name + ": glints=" + glints + ", strands=" + ribbons + ", quads=" + vertices / 4);
      }
   }

   private void checkSense() {
      reset();
      scanning = true;
      scanRadii.clear();
      scanPeaks = 0;
      scan(Vec3.ZERO, 12, 18, .5, 12113151);
      scanning = false;
      check("Mana detection");
      if (scanRadii.size() != 3 || scanPeaks != 2 || vertices > 450 * 4) {
         throw new AssertionError("Scan rings=" + scanRadii + ", peaks=" + scanPeaks + ", quads=" + vertices / 4);
      }
      reset();
      scan(Vec3.ZERO, 12, 0, 0, 12113151);
      scan(Vec3.ZERO, 12, 36, 1, 12113151);
      if (vertices != 0) throw new AssertionError("Visible scan outside pulse");
   }

   private void reset() {
      vertices = 0;
      ribbons = glints = 0;
      nodes.clear();
      crystals = 0;
      remaining = 12500;
      fade = 1;
   }

   private void checkPrisms(Vec3 view) {
      reset();
      gather("zoltraak", Vec3.ZERO, view, 7, 1);
      check("Zoltraak charge");
      if (nodes.size() != 6) throw new AssertionError("Expected six nodes, got " + nodes.size());
      var charged = new HashSet<>(nodes);
      reset();
      Prisms.zoltraak(this, Vec3.ZERO, view, 1, 0);
      check("Zoltraak cast");
      if (!nodes.equals(charged)) throw new AssertionError("Seal jumped at release");
      for (Vec3 node : nodes) {
         if (Math.abs(node.dot(view)) > 1e-8) throw new AssertionError("Off-plane node " + node);
      }
      reset();
      Vec3 target = view.scale(48);
      Prisms.ray(this, Vec3.ZERO, target, .22, 6);
      check("Zoltraak ray");
      if (stroke.count != 2 || !stroke.points[0].equals(Vec3.ZERO) || !stroke.points[1].equals(target)) {
         throw new AssertionError("Ray must connect disk and projectile directly");
      }
      reset();
      gather("nephtear", Vec3.ZERO, view, 11, 1);
      check("Nephtear charge");
      boolean distant = eye.lengthSqr() > 576;
      int[] formation = distant ? new int[] {3, 2, 1, 0} : new int[] {10, 7, 3, 0};
      if (crystals != formation[0]) throw new AssertionError("Incomplete crystal formation");
      for (int wave = 0; wave < formation.length; wave++) {
         reset();
         Prisms.nephtear(this, Vec3.ZERO, view, 1, wave == 0 ? 0 : 2 * wave + 1);
         if (crystals != formation[wave]) throw new AssertionError("Wave " + wave + ": " + crystals);
         if (formation[wave] > 0) check("Nephtear wave " + wave);
         else if (vertices != 0) throw new AssertionError("Residual shards after wave three");
      }
      reset();
      Prisms.crystal(this, Vec3.ZERO, view, 2.05, .2, .95);
      check("Nephtear projectile");
   }

   private void check(String name) {
      if (vertices == 0 || remaining == 0 || vertices != (12500 - remaining) * 4 || fade != 1) {
         throw new AssertionError(name + ", vertices=" + vertices + ", remaining=" + remaining + ", fade=" + fade);
      }
   }

   private void checkReleases(Vec3 view) {
      reset();
      Currents.fireJet(this, eye, eye, 1.05, 1, 8);
      Currents.breaker(this, eye, eye, 1.5, 3, .2);
      Currents.fireJet(this, Vec3.ZERO, view, 1.05, 9, 0);
      Currents.breaker(this, Vec3.ZERO, view, 1.5, 17, 1);
      if (vertices != 0) throw new AssertionError("Inactive release has vertices");
      for (double d : new double[] {.12, 3.0, 22.0}) {
         Vec3 end = view.scale(d);
         for (double t : new double[] {0, 1.5, 4, 8.75}) {
            reset();
            Currents.fireJet(this, Vec3.ZERO, end, 1.05, t, 9 - t);
            check("Vollzanbel release");
            if (vertices > 850 * 4 || !stroke.points[0].equals(Vec3.ZERO) || !stroke.points[stroke.count - 1].equals(end))
               throw new AssertionError("Fire jet moved outside the shot or exceeded the quad budget");
            for (double size : new double[] {1.5, 2.5}) {
               reset();
               flow(Vec3.ZERO, end, size, 7326967, t, t / 17, "stream");
               check("Reamstroha crest");
               if (vertices > 640 * 4 || !stroke.points[stroke.count - 1].equals(end))
                  throw new AssertionError("Water missed the hit or exceeded the quad budget");
            }
         }
      }
   }

   public static void main(String[] args) {
      FoundationGeometrySmoke.verify();
      SpellScaleSmoke.verify();
      var motifs = new HashSet<String>();
      int frames = 0;
      for (Vec3 view : new Vec3[] { Z, UP, UP.reverse(), new Vec3(.25,.9,.41).normalize() }) {
         for (Vec3 eye : new Vec3[] { view.scale(-1.4), new Vec3(-4,2,3), new Vec3(35,8,22) }) {
            var probe = new SpellGeometrySmoke(eye);
            probe.checkPrisms(view);
            probe.checkSense();
            probe.checkWind(view);
            probe.checkReleases(view);
            for (var entry : Catalog.ALL) {
               motifs.add(entry.motif());
               for (double progress : new double[] { .45, .81, 1.0 }) {
                  probe.reset();
                  probe.gather(entry.id(), Vec3.ZERO, view, progress * entry.cast() * 20, progress);
                  probe.check(entry.id() + " " + view + " " + eye + " progress=" + progress);
                  frames++;
               }
            }
            probe.reset();
            Vec3 b = view.scale(18);
            probe.flash(Vec3.ZERO,b,.18,ICE,4,.4,false);
            if (probe.stroke.points[probe.stroke.count-1].distanceToSqr(b) > 1e-9) throw new AssertionError("Beam missed server endpoint");
            probe.check("beam");
            probe.reset();
            probe.lightning(Vec3.ZERO,b,.19,0xD08BFF,4,true);
            probe.check("lightning");
            probe.reset();
            Currents.pillar(probe, Vec3.ZERO, UP.scale(10),3.4,6,19);
            probe.check("pillar");
         }
      }
      if (Catalog.ALL.size() != 149 || motifs.size() != 33) throw new AssertionError("Incomplete spell catalog");
      System.out.println("MAGIC_GEOMETRY_PASS spells=" + Catalog.ALL.size() + " motifs=" + motifs.size() + " samples=" + frames);
   }
}
