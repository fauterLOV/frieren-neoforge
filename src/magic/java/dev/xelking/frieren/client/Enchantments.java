package dev.xelking.frieren.client;

import net.minecraft.world.phys.Vec3;
import static dev.xelking.frieren.client.Brush.*;

/** B05–B06. Target geometry is only emitted for a confirmed spell or ongoing aura. */
final class Enchantments {
   private Enchantments() {}

   static void dispel(Brush ink, Vec3 feet, double radius, double t, double f) {
      Vec3 o = feet.add(0, .15 + .68 * f, 0);
      double r = radius * (.24 + .76 * ease(f * 1.75));
      Brush.Stroke s = ink.stroke;
      s.reset();
      for (int i = 0; i <= 56; i++) {
         double u = i / 56.0;
         double angle = 2.4 * TAU * u - .24 * t;
         Vec3 p = o.add(radial(X, Z, angle, r * u * u)).add(0, .21 * u, 0);
         s.append(p, r * (.018 + .068 * u) * ease((1 - u) * 6));
         if (i % 5 == 0) ink.dust(p.add(0, .12 * noise(i), 0), .063, i % 2 == 0 ? IVORY : 0xCE88FF, .95, t, i / 5);
      }
      s.ribbon(0xFFCE62, 0xFFF7D4, .96);
      for (int j = 0; j < 2; j++) {
         s.reset();
         for (int i = 0; i <= 20; i++) {
            double u = i / 20.0;
            double angle = j * Math.PI + 3.6 * u - .18 * t + .13 * Math.sin(13 * u);
            Vec3 p = o.add(radial(X, Z, angle, r * (.21 + .7 * u))).add(0, .12 + u * u * .78, 0);
            s.append(p, .18 * r * Math.sin(Math.PI * u));
            if (i % 3 == 0) ink.sight(SMOKE + frame(t, i), p, .14, .17, angle, 0x894693, .26 * (1 - f));
         }
         s.ribbon(0x43124F, 0xA647AB, .64 * (1 - f));
      }
   }

   static void unbind(Brush ink, Vec3 center, double r, double t, double f) {
      Vec3 n = center.subtract(ink.eye).normalize();
      if (n.lengthSqr() < .1) return;
      Vec3 x = side(n), y = x.cross(n);
      double open = ease((f - .14) * 1.35);
      double size = r * (.45 + .43 * ease(f * 2.5));
      Brush.Stroke s = ink.stroke;
      s.reset();
      for (int i = 0; i <= 40; i++) {
         Vec3 p = center.add(radial(x, y, TAU * i / 40.0, size));
         s.append(p, .059 * r);
         if (i % 7 == 0) ink.dust(p, .08, IVORY, .9, t, i);
      }
      s.ribbon(0xFFAB22, 0xFFF1A9, .92);
      // Two intersecting loops snap at their centers. Keep the four ends separated afterwards.
      for (int j = -1; j <= 1; j += 2) {
         Vec3 longAxis = radial(x, y, .57 * j, r * 1.19);
         Vec3 shortAxis = radial(x, y, .57 * j + TAU / 4, r * .27).add(n.scale(r * .42));
         for (int sign = -1; sign <= 1; sign += 2) {
            s.reset();
            for (int i = 0; i <= 16; i++) {
               double u = i / 16.0;
               double a = (u - .5) * (Math.PI - 1.44 * open);
               Vec3 p = center.add(longAxis.scale(sign * Math.cos(a))).add(shortAxis.scale(Math.sin(a)));
               s.append(p, .081 * r * (.28 + .72 * Math.sin(Math.PI * u)));
               if (i % 16 == 0) ink.dust(p, .052, 0xD793FF, open, t, i + j);
            }
            s.ribbon(0x391447, 0x7D489B, .88 - .5 * open);
         }
      }
   }

   /** During preparation the triangles converge without showing a successful fracture. */
   static void align(Brush ink, Vec3 point, Vec3 x, Vec3 y, Vec3 toward, double r, double t, double f) {
      for (int i = 0; i < 5; i++) {
         double angle = TAU * i / 5 + .045 * t;
         Vec3 axis = radial(x, y, angle, r);
         Vec3 base = point.add(toward.scale(-r * (1.2 + .35 * i))).add(axis.scale(.85));
         Vec3 edge = radial(x, y, angle + TAU / 4, r * .62);
         Vec3 a = base.add(edge), b = base.subtract(edge), tip = point.add(axis.scale(.65 * (1 - f)));
         ink.face(a, b, tip, tip, 0x47F684, .08 + .15 * f);
         ink.line(a, tip, .016 * r, 0x8EFFAA, .38 + .48 * f);
         ink.line(b, tip, .016 * r, 0x52EB8D, .38 + .38 * f);
         ink.line(a, b, .014 * r, 0xB4FFD3, .7);
         ink.dust(a, .065 * r, 0x9FFFC2, .9, t, i);
      }
   }

   static void breach(Brush ink, Vec3 point, Vec3 eye, double r, double t, double f, boolean dome) {
      Vec3 n = point.subtract(eye).normalize();
      if (n.lengthSqr() < .1) return;
      Vec3 x = side(n), y = x.cross(n);
      double size = Math.min(r, point.distanceTo(eye) * .3);
      align(ink, point, x, y, n, size, t, ease(f * 4));
      // A portable shield already sends its own collapse. Only fracture the dome surface here.
      if (!dome) return;
      double spread = ease(f * 2.5);
      for (int i = 0; i < 16; i++) {
         double a = TAU * i / 16;
         Vec3 axis = radial(x, y, a, size), lateral = radial(x, y, a + TAU / 4, size * .09);
         Vec3 p = point.add(axis.scale(.22 + spread * (.24 + .58 * noise(i))))
               .subtract(n.scale(size * spread * (.14 + .48 * noise(i + 9))));
         Vec3 outer = p.add(axis.scale(.23)), inner = p.subtract(axis.scale(.12));
         ink.face(inner, p.add(lateral), outer, p.subtract(lateral), i % 2 == 0 ? 0xB37BFF : 0x6DBEFF, .66);
         ink.line(inner, p.add(lateral), size * .016, ICE, .86);
         ink.dust(outer, size * .048, 0xCFD9FF, .9, t, i);
      }
   }

   static void seal(Brush ink, Vec3 feet, double radius, double h, double t) {
      double growth = .16 + .84 * ease((t + 1) / 7);
      double r = radius * Math.clamp(h * .38, .37, .88);
      int steps = ink.eye.distanceToSqr(feet) < 625 ? 24 : 12;
      Brush.Stroke s = ink.stroke;
      for (int strand = 0; strand < 6 && ink.remaining > 0; strand++) {
         boolean upper = strand == 0 || strand == 3;
         s.reset();
         for (int i = 0; i <= steps; i++) {
            double u = growth * i / steps;
            double a = strand * TAU / 6 + (strand % 2 == 0 ? 1 : -1) * (4.7 * u + .18 * Math.sin(11 * u + t * .035));
            double w = Math.sin(Math.PI * u);
            double extent = .18 + .87 * Math.sqrt(w) + (upper ? .45 * ease((u - .76) * 6) : 0);
            Vec3 p = feet.add(radial(X, Z, a, r * extent)).add(0, h * u * (upper ? 1.28 : 1.12), 0);
            s.append(p, r * (.14 + .12 * w) * Math.sin(Math.PI * i / steps));
            if (i == steps / 2 || i == steps - 2) ink.dust(p, .064, ICE, .65, t, strand);
         }
         s.prepare();
         s.band(-.63, .63, 0x485664, .71);
         s.band(-.28, .5, 0xAAB8C5, .67);
         s.band(.37, .49, 0xDAF8FF, .88);
      }
   }
}
