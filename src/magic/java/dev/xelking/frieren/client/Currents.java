package dev.xelking.frieren.client;

import net.minecraft.world.phys.Vec3;
import static dev.xelking.frieren.client.Brush.*;

/** Transient silhouettes. Only their interior may bend: both ends are server samples. */
final class Currents {
   private Currents() {}

   /** The two ends stay fixed as the interior brightens and bows. */
   static void beam(Brush ink, Vec3 a, Vec3 b, double r, int color, double t, double f, boolean dark, boolean fibre) {
      double distance = a.distanceTo(b);
      if (distance < .001) return;
      Vec3 n = b.subtract(a).normalize();
      Vec3 x = side(n), y = x.cross(n);
      if (a.distanceToSqr(ink.eye) < .18 && distance > .95) {
         a = a.add(n.scale(.68)).add(x.scale(.19)).add(y.scale(-.17));
      }
      boolean close = ink.eye.distanceToSqr(a) < 2.4;
      double bend = Math.min(.54, distance * (fibre ? .008 : .023));
      double pulse = Math.exp(-.63 * t);
      double w = r * (1.0 + .42 * pulse - .5 * f * f);
      int rim = dark ? 0xBC8AF3 : INK;
      int fill = dark ? 0x442964 : color;
      int core = dark ? 0x1F162F : PEARL;
      int steps = Math.clamp((int)(distance * 1.5), 7, 32);
      Brush.Stroke s = ink.stroke;
      s.reset();
      for (int i = 0; i <= steps; i++) {
         double u = (double)i / steps;
         double arch = 4 * u * (1 - u);
         double wave = Math.sin(u * TAU - .14 * t);
         Vec3 point = a.lerp(b, u)
            .add(x.scale(bend * arch * (fibre ? .1 : wave * .58)))
            .add(y.scale(bend * arch * (fibre ? -.74 : dark ? .77 : -.86)));
         double shape = fibre ? .72 : 1.16 - .42 * u + .09 * wave;
         s.append(point, w * shape * (close ? .46 + .54 * ease(u * 4) : 1));
      }
      s.light(rim, fill, core, 1);
      if (!fibre) {
         s.band(-.5, -.42, dark ? blend(fill, PEARL, .47) : GOLD, .87);
         if (distance > 3 && ink.eye.distanceToSqr(a) > 1.8) {
            Vec3 p = s.points[Math.min(s.count-1, (int)(f * s.count))];
            ink.arc(p, x, y, w * 1.6, .32, 2.9, 10, .08 * r, PEARL, .68);
         }
      }
   }

   /** A separate short release from the staff, meeting the foot of the column exactly. */
   static void fireJet(Brush ink, Vec3 a, Vec3 b, double r, double t, double left) {
      double length = a.distanceTo(b);
      if (length < .06 || t < 0 || left <= 0 || r <= 0 || ink.remaining <= 0) return;
      Vec3 dir = b.subtract(a).normalize();
      Vec3 x = side(dir), y = x.cross(dir);
      boolean near = ink.eye.distanceToSqr(a) < 2.4;
      boolean far = Math.min(ink.eye.distanceToSqr(a), ink.eye.distanceToSqr(b)) > 1024;
      double swell = (.46 + .54 * ease((t + .3) / 2.6)) * (.19 + .81 * ease(left / 5));
      double span = Math.min(length * .19, r) * swell;
      int layers = far ? 4 : 7, steps = far ? 11 : 17;
      Brush.Stroke s = ink.stroke;
      for (int j = layers - 1; j >= 0 && ink.remaining > 0; --j) {
         s.reset();
         for (int i = 0; i <= steps; ++i) {
            double u = (double)i / steps;
            double envelope = Math.sin(Math.PI * u);
            double flicker = Math.sin(u * 17 - .81 * t + 4.7 * j);
            double turn = j * 2.4 + 1.05 * u - .12 * t + .23 * flicker;
            double spread = j == 0 ? 0 : span * envelope * (.24 + u * (.73 + .33 * noise(j)) + .10 * flicker);
            Vec3 point = i == 0 ? a : i == steps ? b : a.lerp(b, u).add(radial(x, y, turn, spread));
            double width = span * (.047 + (.79 + .12 * flicker) * u + .11 * envelope);
            if (near) width *= .38 + .62 * ease(3.1 * u);
            s.append(point, width * (j == 0 ? 1 : .68));
            if (j > 0 && (i + 2 * j) % 5 == 1 && i > 3 && i < steps - 1) {
               Vec3 ember = point.add(radial(x, y, turn, width * (.9 + .5 * noise(j + 5 * i))));
               ink.line(ember, ember.add(dir.scale(Math.min(.24, length * .04))), width * .032, 0xFFF3DB, .94);
            }
         }
         s.prepare();
         s.band(-.95, .95, 0x65216F, .18);
         s.band(-.73, .72, 0x30123F, .92);
         s.band(-.59, .63, j % 3 == 0 ? 0x841030 : 0xB60F35, .96);
         s.band(-.13, .55, 0xF3153B, .97);
         if (j % 3 == 1) s.band(-.47, -.33, 0x521652, .98);
         if (j == 0 || j % 3 == 2) s.band(.31, .39, 0xFFF2E9, .99);
      }
   }

   /** Reamstroha grows across the cast line. The curling lip shares vertices with the dark sheet. */
   static void breaker(Brush ink, Vec3 a, Vec3 b, double r, double t, double pct) {
      double length = a.distanceTo(b);
      if (length < .025 || r <= 0 || t < 0 || pct >= 1 || ink.remaining <= 0) return;
      Vec3 n = b.subtract(a).normalize();
      Vec3 x = side(n), y = x.cross(n);
      boolean far = Math.min(ink.eye.distanceToSqr(a), ink.eye.distanceToSqr(b)) > 784;
      int rows = far ? 12 : 22, cols = far ? 8 : 16;
      double size = Math.min(length * .28, r) * (.43 + .57 * ease((t + 1) / 4.7)) * (1 - .36 * ease((pct - .68) * 3));
      // Transverse slices form an unbroken concave surface, even when seen straight down the cast.
      Vec3[] seam = new Vec3[cols + 1];
      for (int i = 0; i <= rows && ink.remaining > 0; i++) {
         double u = (double)i / rows;
         double crest = ease((u - .32) * 1.75);
         double curl = ease((u - .78) / .22);
         double along = u + Math.min(.105, size / length * .44) * Math.sin(Math.PI * curl);
         double height = 1.27 * crest - .68 * curl - .29 * Math.sin(u * Math.PI);
         Vec3 center = a.lerp(b, along).add(y.scale(size * height));
         Vec3 last = null, prev = null;
         for (int j = 0; j <= cols; j++) {
            double v = 2.0 * j / cols - 1;
            double ripple = Math.sin(12 * v + 4.5 * u - .33 * t);
            double width = size * (.04 + 1.09 * ease(2.1 * u));
            double shoulder = .47 * v * v + .042 * ripple + .08 * v;
            Vec3 p = center.add(x.scale(width * v)).add(y.scale(width * shoulder))
                  .subtract(n.scale(width * (.24 * v * v + .055 * ripple)));
            Vec3 old = seam[j];
            if (i != 0 && j != 0) {
               double stain = sat(.31 + .18 * ripple + .24 * Math.abs(v) + .23 * curl);
               int tint = blend(0x1A2D48, 0x6489A3, stain);
               ink.face(prev, old, p, last, tint, .84);
               if (i == rows) ink.line(last, p, size * (.037 + .025 * noise(j)), 0xD6ECF4, .96);
               if (j == 1 || j == cols) {
                  ink.line(j == 1 ? prev : old, j == 1 ? last : p, size * (.023 + .021 * noise(i)), 0xE2F3FA, .94);
               }
               if ((j % 4 == 1 || j == cols) && u > .29) {
                  ink.line(old, p, size * (.006 + .021 * crest), 0x9CC4D8, .81);
               }
               if (i == rows && j % 2 == 0) {
                  ink.sight(SWIRL + frame(t, j), p, size * .127, size * .084, v * .67, 0xE7F4FF, .96);
                  double f = (noise(j) + t * .079) % 1;
                  Vec3 drop = p.add(x.scale(v * size * .19 * f)).add(y.scale(size * f * (1.03 - 1.26 * f)));
                  ink.sight(EMBER, drop, size * .022, size * .058, v, PEARL, .89);
               }
            }
            seam[j] = p;
            prev = old;
            last = p;
         }
      }
      // A fillet of water folds down from the centre of the lip to the actual server sample.
      Brush.Stroke s = ink.stroke;
      s.reset();
      for (int i = 0; i <= 7; ++i) {
         double u = i / 7.0;
         Vec3 point = i == 7 ? b : seam[cols / 2].lerp(b, u).add(n.scale(.12 * size * Math.sin(Math.PI * u)));
         s.append(point, size * (.23 - .18 * u));
      }
      s.light(0x263F5C, 0x6E97B7, 0xD0E9F8, .86);
   }

   /** Vollzanbel: thin rose ignition, indigo outer folds, crimson blades and a white axis. */
   static void pillar(Brush ink, Vec3 a, Vec3 b, double r, double t, double left) {
      double heat = ease((t + .15) / 6.8) * ease(left / 7);
      double height = Math.max(.1, b.y - a.y) * heat;
      double size = r * (.18 + .82 * ease(t / 4));
      Vec3 base = a.add(0, .42, 0);
      double fade = ink.fade;
      // Keep the silhouette readable for a spectator standing inside the spell.
      double dx = ink.eye.x - a.x, dz = ink.eye.z - a.z;
      if (dx * dx + dz * dz < r * r && ink.eye.y < b.y) ink.fade *= .42;
      ink.circle(base, X, Z, size, 48, 0, .047, 0xF15969, .84, .044);
      if (t < 5) {
         Vec3 n = ink.eye.subtract(base).normalize();
         Vec3 x = side(n), y = x.cross(n);
         ink.circle(base.add(0, .3, 0), x, y, size * .41, 32, 0, .088, 0xFFA3A5, .95, .43);
         ink.star(base.add(0, .3, 0), x, y, size * .53, PEARL);
      }
      int folds = ink.eye.distanceToSqr(base) < 1024 ? 10 : 6;
      for (int j = 0; j < folds && ink.remaining > 0; j++) {
         double angle = j * TAU / folds + t * .047;
         double peak = .69 + .28 * Math.sin(3.63 * j + .21 * t);
         Brush.Stroke s = ink.stroke;
         s.reset();
         for (int i = 0; i <= 14; ++i) {
            double u = i / 14.0;
            double lick = Math.sin(11 * u - t * .57 + j * 2.6);
            double twist = angle + u * 1.8 + .41 * lick;
            double radius = size * (.61 - .23 * u + .108 * lick);
            Vec3 p = a.add(radial(X, Z, twist, radius)).add(0, height * u * peak, 0);
            s.append(p, size * (.53 + .19 * lick) * (1 - u * u));
         }
         s.prepare();
         s.band(-.72, .68, 0x321347, .91);
         s.band(-.54, .55, 0x971338, .95);
         s.band(-.26, .46, 0xF11939, .94);
         s.band(.21, .36, 0xFF4F56, .96);
         if (j % 2 == 0) s.band(.45, .50, 0xFFF2E5, .97);
      }
      Brush.Stroke s = ink.stroke;
      s.reset();
      for (int i = 0; i <= 14; i++) {
         double u = i / 14.0;
         double fold = Math.sin(u * 14 - t * .55);
         s.append(a.add(radial(X, Z, u * 9 - t * .3, u * size * .22)).add(0, height * u, 0),
                  size * (.68 + .19 * fold) * (1 - u * u));
      }
      s.prepare();
      s.band(-.81, .77, 0x371244, .92);
      s.band(-.49, .60, 0xD40E35, .96);
      s.band(-.31, .26, 0xFF243C, .98);
      s.band(.18, .26, 0xFFF5EF, .98);
      for (int i = 0; i < folds * 3; i++) {
         double f = (i * .618034 + t * .054) % 1;
         Vec3 d = radial(X, Z, i * 2.4 + f * .83, 1);
         Vec3 p = base.add(d.scale(size * (.67 + .25 * f))).add(0, height * f * .91, 0);
         double ember = .045 + .12 * (1 - f);
         if (i % 4 == 0 && f > .55) ink.sight(SMOKE + frame(t, i), p, .53, .64, f, 0x46254A, .55);
         else ink.sight(EMBER, p, ember, ember * 1.65, f, i % 3 == 0 ? 0xFFF0DA : 0xFE735E, .87);
         if (i % 3 == 0) ink.line(p, p.add(d.scale(.12)).add(0, .13 + .44 * f, 0), ember * .25, 0xFFEBE6, .94);
      }
      ink.fade = fade;
   }
}
