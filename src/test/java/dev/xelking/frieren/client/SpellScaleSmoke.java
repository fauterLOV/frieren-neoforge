package dev.xelking.frieren.client;

import dev.xelking.frieren.Catalog;
import dev.xelking.frieren.SpellScale;
import dev.xelking.frieren.State;
import java.util.ArrayList;
import net.minecraft.world.phys.Vec3;

/** Check real vertices at both limits, including a nonzero origin and a second world effect. */
final class SpellScaleSmoke extends Gathering {
   private static final Vec3 ORIGIN = new Vec3(12.5, 71, -18.25);
   private final ArrayList<Vec3> points = new ArrayList<>();

   private SpellScaleSmoke(double distance) {
      super(null, null, ORIGIN.subtract(Z.scale(distance)));
   }

   @Override void vertex(Vec3 p, int argb, float u, float v) {
      if (!Double.isFinite(p.lengthSqr())) throw new AssertionError("Nonfinite artwork");
      points.add(p);
   }

   private void reset() {
      points.clear();
      remaining = 12500;
   }

   private void draw(Catalog.Entry spell, boolean release, double size) {
      reset();
      sign(spell, ORIGIN, Z, release ? 1 : spell.cast() * 20, 1, release ? 1. / 14 : -1, size);
      if (points.isEmpty() || remaining == 0 || signOrigin != null || signScale != 1 || fade != 1) {
         throw new AssertionError("Invalid scale state " + spell.code() + " release=" + release);
      }
   }

   private void compare(Catalog.Entry spell, boolean release, double low, double high) {
      draw(spell, release, 1);
      var original = new ArrayList<>(points);
      for (double size : new double[]{low, high}) {
         draw(spell, release, size);
         if (points.size() != original.size()) throw new AssertionError("Changed detail " + spell.code());
         double k = SpellScale.atDistance(size, eye.distanceTo(ORIGIN));
         for (int j = 0; j < points.size(); j++) {
            Vec3 expected = ORIGIN.add(original.get(j).subtract(ORIGIN).scale(k));
            if (points.get(j).distanceToSqr(expected) > 1e-16) throw new AssertionError("Anchor moved " + spell.code());
         }
         face(X, UP, Z, Vec3.ZERO, WHITE, 1);
         if (!points.getLast().equals(Vec3.ZERO)) throw new AssertionError("Scaled next effect " + spell.code());
      }
   }

   private void checkWorld() {
      var water = new ArrayList<Vec3>();
      double height = 0;
      Vec3[] history = {ORIGIN, ORIGIN.subtract(Z), ORIGIN.subtract(Z.scale(2)).add(X)};
      for (double k : new double[]{.821, 1.0, 1.62}) {
         reset();
         Hoarfrost.draw(this, ORIGIN, Z, SpellScale.FROST_RADIUS * k, 4);
         if (water.isEmpty()) water.addAll(points);
         else if (!water.equals(points)) throw new AssertionError("Ice wave moved");
         reset();
         Hoarfrost.draw(this, ORIGIN, Z, SpellScale.FROST_RADIUS * k, 22);
         double top = points.stream().mapToDouble(p -> p.y - ORIGIN.y).max().orElseThrow();
         if (top <= height) throw new AssertionError("Frozen tower did not grow");
         height = top;
         reset();
         projectile("volley", ORIGIN, Z, history, null, 5, -1, k);
         if (stroke.count != history.length || Math.abs(stroke.width[0] - .093 * k) > 1e-10)
            throw new AssertionError("Projectile width");
         for (int i = 0; i < history.length; i++) {
            if (!history[i].equals(stroke.points[i])) throw new AssertionError("Projectile moved");
         }
      }
   }

   static void verify() {
      SpellScaleSmoke near = new SpellScaleSmoke(1.5), far = new SpellScaleSmoke(8);
      far.checkWorld();
      for (Catalog.Entry spell : Catalog.ALL) {
         double low = SpellScale.factor(spell, Integer.MIN_VALUE, Double.NaN, Integer.MIN_VALUE);
         double high = SpellScale.factor(spell, Integer.MAX_VALUE, Double.MAX_VALUE, Integer.MAX_VALUE);
         double ordinary = SpellScale.factor(spell, 1, 1, spell.mana());
         if (!(low >= .82 && low < ordinary && high <= 1.63 && high > ordinary
               && SpellScale.factor(spell, 1, 1, 15) == 1
               && SpellScale.factor(spell, 2, 1, spell.mana()) > ordinary
               && SpellScale.factor(spell, 1, 1.2, spell.mana()) > ordinary
               && SpellScale.factor(spell, 1, 1, spell.mana() - 1) < ordinary
               && SpellScale.atDistance(high, 1) < 1.16 && SpellScale.atDistance(low, 1) > .95
               && SpellScale.atDistance(Double.POSITIVE_INFINITY, 10) == 1
               && State.manaCost(spell, true) == (spell.id().equals("diction") ? spell.mana() : Math.max(1, spell.mana() - 3)))) {
            throw new AssertionError("Scale boundary " + spell.code());
         }
         for (boolean release : new boolean[]{false, true}) {
            near.compare(spell, release, low, high);
            far.compare(spell, release, low, high);
         }
      }
      System.out.println("MAGIC_SCALE_PASS spells=" + Catalog.ALL.size() + " samples=" + Catalog.ALL.size()*12);
   }
}
