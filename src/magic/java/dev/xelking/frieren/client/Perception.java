package dev.xelking.frieren.client;

import net.minecraft.world.phys.Vec3;
import static dev.xelking.frieren.client.Brush.*;

/** Mana perception. Suppression is a local charge. Trace and appraisal are private messages. */
final class Perception {
   private Perception() {}

   static void suppress(Brush ink, Vec3 at, Vec3 x, Vec3 y, double t, double f) {
      double width = .012 + .13 * (1 - f);
      double alpha = .7 - .59 * f;
      Brush.Stroke s = ink.stroke;
      for (int j = 0; j < 4; j++) {
         s.reset();
         for (int i = 0; i <= 16; i++) {
            double u = i / 16.0;
            double bend = Math.sin((u - .5) * (4.7 + j * .33)) * (j % 2 == 0 ? 1 : -1);
            double ripple = .16 * Math.sin(11 * u + t * .25 + j);
            Vec3 p = at.add(x.scale(width * (bend + ripple) * (1 - j * .14))).add(y.scale((u - .5) * (.56 - .25 * f)));
            s.append(p, .022 * (1 - .68 * f) * Math.sin(Math.PI * u));
            if (i == 3 || i == 12) ink.dust(p, .013, ICE, alpha, t, i + j);
         }
         s.ribbon(0x69C5DE, 0xB1EEFF, alpha * (1 - j * .19));
      }
   }

   static void trace(Brush ink, Vec3 at, double r, double t) {
      Vec3 dial = at.add(0, .94 + .035 * Math.sin(.12 * t), 0);
      ink.wheel(DIAL, dial, X, Z, r, .013 * t, ICE, .87);
      ink.wheel(COMPASS, dial, X, Z, r * .76, -.013 * t, ICE, .69);
      // Up to twenty independent memories per search. Share the transparent center with the HUD label.
      Brush.Stroke s = ink.stroke;
      for (int sign = -1; sign <= 1; sign += 2) {
         s.reset();
         for (int i = 0; i <= 14; i++) {
            double u = i / 14.0;
            Vec3 p = at.add(radial(X, Z, .065 * t + u * 6.4, sign * .74 * r * Math.sqrt(u))).add(0, .06 + .86 * u, 0);
            s.append(p, .068 * Math.sin(Math.PI * u));
            if (i % 5 == 0) ink.dust(p, .036, ICE, .75, t, i);
         }
         s.prepare();
         s.band(-.7, .7, 0x93C4FF, .34);
         s.band(-.48, -.24, ICE, .72);
      }
   }

   static void memory(Brush ink, Vec3 a, Vec3 b, double width, double t, int tint) {
      double len = a.distanceTo(b);
      if (len < .001) return;
      Vec3 n = b.subtract(a).normalize(), x = side(n), y = x.cross(n);
      Brush.Stroke s = ink.stroke;
      for (int j = 0; j < 3; j++) {
         s.reset();
         for (int i = 0; i <= 28; i++) {
            double u = i / 28.0;
            double bulge = Math.sin(Math.PI * u);
            double phase = u * 9.4 + j * 1.22 - .18 * t;
            double amp = Math.min(.51, .11 * len) * bulge;
            Vec3 p = a.lerp(b, u).add(y.scale(amp * Math.sin(phase))).add(x.scale(.5 * amp * Math.cos(phase)));
            s.append(p, width * (1 + bulge) * (1 - .19 * j));
            if (i % 7 == 2) ink.dust(p.add(y.scale(.13)), .055, IVORY, .87, t, j + i);
         }
         s.ribbon(tint, 0xFFFBE8, .84 - .23 * j);
      }
      ink.star(a, .095, IVORY);
      ink.star(b, .095, IVORY);
   }

   static void appraisal(Brush ink, Vec3 a, Vec3 b, double r, double t) {
      Vec3 n = b.subtract(a).normalize();
      if (n.lengthSqr() < .1) return;
      Vec3 right = side(n), up = right.cross(n);
      Vec3 dial = a.lerp(b, .24);
      double size = Math.min(r, a.distanceTo(b) * .34) * (.48 + .52 * ease(t / 5));
      ink.wheel(DIAL, dial, right, up, .64 * size, .03 * t, ICE, .81);
      ink.wheel(CORE, dial, right, up, .46 * size, -.03 * t, ICE, .63);
      for (int i = 0; i < 3; i++) {
         Vec3 axis = radial(right, up, TAU * i / 3 + t * .05, size * .43);
         ink.line(dial.add(axis), b.add(axis.scale(1.22)), .013, 0xADF6FF, .72);
      }
      Vec3 x = radial(X, Z, t * .027, size), z = radial(X, Z, t * .027 + TAU / 4, size);
      Vec3 y = UP.scale(size);
      frame(ink, b, x, y, t);
      frame(ink, b, z, y, t);
      frame(ink, b, x, z, t);
   }

   private static void frame(Brush ink, Vec3 o, Vec3 x, Vec3 y, double t) {
      for (int sign = -1; sign <= 1; sign += 2) {
         Vec3 a = o.add(x.scale(sign)), b = o.add(y.scale(sign));
         ink.line(a.subtract(y), a.add(y), .017, ICE, .78);
         ink.line(b.subtract(x), b.add(x), .017, ICE, .78);
         ink.line(a.lerp(o, .08).subtract(y.scale(.9)), a.lerp(o, .08).add(y.scale(.9)), .009, ICE, .47);
         ink.dust(a.add(y), .047, ICE, .88, t, sign + 1);
      }
   }
}
