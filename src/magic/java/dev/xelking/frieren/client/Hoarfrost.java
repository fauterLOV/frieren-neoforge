package dev.xelking.frieren.client;

import java.util.ArrayList;
import java.util.Comparator;
import dev.xelking.frieren.SpellScale;
import net.minecraft.world.phys.Vec3;

import static dev.xelking.frieren.client.Brush.*;
import static java.lang.Math.PI;
import static java.lang.Math.atan2;
import static java.lang.Math.min;
import static java.lang.Math.pow;
import static java.lang.Math.sin;

/** C08. The server sends frost only after it has frozen at least one water source. */
final class Hoarfrost {
   private Hoarfrost() {}

   private static final int BLUE = 0x49769F, SKY = 0x90CFF9, SNOW = 0xCBF4FF;

   static void draw(Brush b, Vec3 surface, Vec3 look, double radius, double t) {
      if (!Double.isFinite(radius) || radius <= 0 || b.remaining <= 0 || b.fade < .008) return;
      Vec3 root = surface.add(0, .023, 0);
      boolean near = b.eye.distanceToSqr(root) < 576;
      double turn = atan2(look.z, look.x);
      // The first frame is the wave crossing the water. Its rim fades into the frozen blocks.
      double spread = 1 - pow(1 - sat((t + .35) / 7), 2);
      double rim = 1 - ease((t - 8) / 13);
      if (rim > 0) wave(b, root, turn, SpellScale.FROST_RADIUS * spread, rim, near);
      double base = ease((t - 6) / 5);
      if (base > 0) plates(b, root, turn, radius * base, near);
      double head = sat((t - 6) / 14);
      if (head > 0) tower(b, root, turn, radius, head, near);
      flurry(b, root, SpellScale.FROST_RADIUS, radius, t, spread, head, near);
   }

   private static void wave(Brush b, Vec3 root, double turn, double r, double opacity, boolean near) {
      int count = near ? 12 : 8;
      for (int i = 0; i < count && b.remaining > 0; i++) {
         double a = turn + TAU * i / count;
         Vec3 dir = radial(X, Z, a, r * (.83 + .081 * noise(13 + i)));
         Vec3 side = dir.cross(UP).scale(3.03 / count);
         Vec3 edge = root.add(dir), left = edge.subtract(side), right = edge.add(side);
         b.tex(FROST, root.subtract(side), root.add(side), right, left, SKY, .54 * opacity);
         b.tex(PULSE + i % 4, left.add(dir.scale(.16)), right.add(dir.scale(.16)), right, left, SNOW, .92 * opacity);
         b.line(left, right, r * .012, PEARL, opacity);
         if (!near) continue;
         Vec3 lip = UP.scale(.09 * r);
         b.tex(PULSE + (i + 2) % 4, left.add(lip), right.add(lip), right, left, ICE, .8 * opacity);
         Vec3 last = root;
         for (int j = 1; j <= 6; j++) {
            Vec3 point = root.add(dir.scale(j / 6.)).add(side.scale(.89 * noise(i * 6 + j) - .445));
            b.line(last, point, r * .009, PEARL, opacity);
            if (j == 4) b.line(point, point.add(dir.scale(.16)).subtract(side.scale(.48)), r * .007, SNOW, opacity);
            last = point;
         }
      }
      b.wheel(GLOW, root, X, Z, r * .59, turn, PEARL, .92 * opacity);
   }

   private static void plates(Brush b, Vec3 root, double turn, double r, boolean near) {
      int count = near ? 14 : 9;
      for (int i = 0; i < count && b.remaining > 0; i++) {
         double a = turn + TAU * (i + .35 * noise(i)) / count;
         Vec3 dir = radial(X, Z, a, r * (.42 + .18 * noise(77 + i)));
         Vec3 side = dir.cross(UP).scale(.138 + .053 * noise(39 + i));
         Vec3 end = root.add(dir).add(0, r * (.012 + .052 * noise(35 + i)), 0);
         Vec3 l = end.subtract(side), h = end.add(side);
         b.tex(FROST, root.subtract(side), root.add(side), h, l, i % 2 == 0 ? SNOW : SKY, .93, 6, 16);
         b.line(l, h, r * .008, PEARL, .91);
         if (near) {
            Vec3 lip = dir.scale(.17);
            b.tex(INGOT, l.lerp(h, .27), h, h.add(lip), l.lerp(h, .27).add(lip), SKY, .89);
         }
      }
   }

   private static void tower(Brush b, Vec3 root, double turn, double radius, double head, boolean near) {
      // Shared square sections keep both strands joined even as the tip grows through a bend.
      int steps = 18;
      var strips = new ArrayList<Strip>(steps * 2);
      for (int arm = 0; arm < 2; arm++) {
         Slice last = null;
         for (int i = 0; i <= steps; i++) {
            double u = min(head, (double)i / steps);
            double h = u * (1.24 - .24 * u);
            double angle = turn + arm * PI + 1.26 - TAU * 1.88 * u;
            Vec3 out = radial(X, Z, angle, 1);
            double span = (.348 - .231 * h) * ease((1 - u) * 6.0);
            double peak = ease((u - .94) / .06);
            Vec3 center = root.add(out.scale(radius * span)).add(0, radius * (.082 + 1.45 * h + .125 * peak), 0);
            double w = radius * (.086 - .051 * h) * ease((head - u) * steps);
            Vec3 edge = out.scale(w), top = UP.scale(w);
            Slice next = new Slice(center.add(top).add(edge), center.subtract(top).add(edge),
                  center.subtract(top).subtract(edge), center.add(top).subtract(edge));
            if (i == 0) b.tex(FROST, next.highInner, next.high, next.low, next.lowInner, SKY, .95, 8, 8);
            if (last != null) {
               double depth = b.eye.distanceToSqr(last.high.lerp(next.lowInner, .5));
               strips.add(new Strip(last, next, depth, arm * 47 + i));
            }
            if (u >= head) {
               if (head < 1) b.star(center, radius * .052 * ease((1 - head) * 9), SNOW);
               break;
            }
            last = next;
         }
      }
      // Effects use alpha blending without depth writes. The nearer ribbon owns each crossing.
      strips.sort(Comparator.comparingDouble(Strip::depth).reversed());
      for (Strip strip : strips) {
         if (b.remaining <= 0) break;
         strip.draw(b, near, root.y);
      }
   }

   private record Slice(Vec3 high, Vec3 low, Vec3 lowInner, Vec3 highInner) {}

   private record Strip(Slice a, Slice z, double depth, int seed) {
      void draw(Brush b, boolean near, double surfaceY) {
         double w = a.high.distanceTo(a.low);
         facet(b, a.highInner, a.high, z.high, z.highInner, SNOW, near);
         facet(b, a.high, a.low, z.low, z.high, blend(SKY, SNOW, noise(seed) * .77), near);
         facet(b, a.low, a.lowInner, z.lowInner, z.low, BLUE, near);
         facet(b, a.lowInner, a.highInner, z.highInner, z.lowInner, 0x80ABC6, near);
         if (!near || seed % 3 != 0 || a.low.y < surfaceY + w * 1.5) return;
         Vec3 branch = a.low.lerp(z.low, .53);
         Vec3 edge = z.low.subtract(a.low).scale(.20);
         Vec3 drop = UP.scale(-w * (.77 + .65 * noise(seed + 23)));
         b.tex(PULSE + seed % 4, branch.subtract(edge).add(drop), branch.add(edge).add(drop),
               branch.add(edge), branch.subtract(edge), SKY, .98, 7, 16);
      }
   }

   private static void facet(Brush b, Vec3 p, Vec3 q, Vec3 r, Vec3 s, int tint, boolean near) {
      Vec3 a = q.subtract(p), d = s.subtract(p);
      // At a bend one triangle may still be visible past the silhouette of the other.
      if (r.distanceToSqr(s) > 1e-9 && a.cross(d).dot(b.eye.subtract(p)) <= 0 &&
            s.subtract(r).cross(q.subtract(r)).dot(b.eye.subtract(r)) <= 0) return;
      int width = (int)Math.clamp(7 * d.length() / Math.max(.001, a.length()), 4, 16);
      b.tex(FROST, p, s, r, q, tint, .96, width, 7);
      if (!near) return;
      // Pixel-wide bevels catch light at each joint without leaving a gap in the strip.
      b.face(p, p.lerp(s, .07), q.lerp(r, .07), q, PEARL, .59);
      b.face(q.lerp(r, .93), r, s, p.lerp(s, .93), BLUE, .55);
      b.face(p, s, s.lerp(r, .125), p.lerp(q, .125), SNOW, .55);
   }

   private static void flurry(Brush b, Vec3 root, double r, double tower, double t, double spread, double head, boolean near) {
      for (int i = 0; i < (near ? 23 : 9) && b.remaining > 0; i++) {
         double u = (noise(i + 15) + t * .036) % 1;
         double angle = i * 2.4 + .68 * u;
         double opacity = sin(PI * u) * spread;
         if (i % 4 == 0) {
            Vec3 at = root.add(radial(X, Z, angle, r * (.19 + .58 * u) * spread)).add(0, r * (.044 + .14 * u), 0);
            b.sight(SMOKE + frame(t, i), at, r * .40, r * .16, 0, SNOW, opacity * .19);
         } else {
            double h = (1 - u) * (.36 * r + 1.35 * tower * noise(i) * head);
            Vec3 at = root.add(radial(X, Z, angle, r * (.28 + .44 * noise(i + 49)) * spread)).add(0, r * .08 + h, 0);
            double size = r * (.021 + .025 * noise(i + 21));
            if (i % 3 == 0) b.sight(FROST, at, size * .27, size * .27, 0, SKY, opacity);
            else {
               b.sight(PLUS, at, size, size, 0, SKY, opacity);
               b.sight(PLUS, at, size * .59, size * .59, 0, PEARL, opacity);
            }
         }
      }
   }
}
