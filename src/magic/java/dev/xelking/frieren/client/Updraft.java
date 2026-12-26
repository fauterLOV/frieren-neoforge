package dev.xelking.frieren.client;

import net.minecraft.world.phys.Vec3;
import static dev.xelking.frieren.client.Brush.*;

/** Open arcs, wind trails and small flat glints for B01 and B02. */
final class Updraft {
   private static final int MINT = 0x75EFE2;
   private static final int SKY = 0x79D7FF;

   private Updraft() {}

   static void lift(Brush ink, Vec3 at, Vec3 x, Vec3 y, double t, double charge, double release) {
      double size = (ink.eye.distanceToSqr(at) < 4 ? .17 : .27) * (.65 + .35 * charge);
      double alpha = (.23 + .77 * charge) * (1 - release);
      Brush.Stroke s = ink.stroke;
      for (int arc = 0; arc < 3 && ink.remaining > 0; arc++) {
         double k = arc - 1;
         Vec3 center = at.add(x.scale(.81 * k * size)).add(y.scale((.86 * k + release * .65) * size));
         double tilt = -.05 - .12 * arc;
         Vec3 across = radial(x, y, tilt, size);
         Vec3 up = radial(x, y, tilt + Math.PI / 2, size);
         s.reset();
         for (int i = 0; i <= 20; i++) {
            double u = i / 20.0;
            double a = (u - .5) * 4.36;
            Vec3 p = center.add(across.scale(Math.sin(a))).add(up.scale(.62 * Math.cos(a)));
            s.append(p, .155 * size * Math.sin(Math.PI * u));
         }
         s.ribbon(MINT, 0xE0FFFF, alpha);
         for (int sign = -1; sign <= 1; sign += 2) {
            s.reset();
            for (int i = 0; i <= 7; i++) {
               double u = i / 7.0;
               double bend = .51 + .09 * Math.sin(5 * u + t * .18 + arc);
               s.append(center.add(across.scale(sign * bend)).add(up.scale(u * .89 - .65)),
                     .034 * size * Math.sin(Math.PI * u));
            }
            s.prepare();
            s.band(-.5, .5, MINT, .6 * alpha);
         }
         for (int j = 0; j < 5; j++) {
            int seed = arc * 5 + j;
            double u = (noise(seed) + t * .049) % 1;
            Vec3 p = center.add(across.scale(2.4 * noise(seed + 23) - 1.2)).add(up.scale(1.45 * u - .45));
            ink.dust(p, .079 * size, ICE, alpha * Math.sin(Math.PI * u), t, seed);
         }
      }
   }

   static void pull(Brush ink, Vec3 item, Vec3 caster, double t, double progress) {
      double length = item.distanceTo(caster);
      if (length < .001) return;
      // Up to 32 simultaneous items. One tapered wake per item, with the three arcs at the staff.
      double end = ink.eye.distanceToSqr(caster) < .25 ? Math.max(0, 1 - .48 / length) : 1;
      if (end <= 0) return;
      double f = ease(progress);
      Brush.Stroke s = ink.stroke;
      s.reset();
      for (int i = 0; i <= 10; i++) {
         double u = i * .1;
         double pos = end * (f + (1 - f) * u);
         Vec3 p = item.lerp(caster, pos).add(0, Math.sin(Math.PI * pos) * Math.min(.48, length * .18), 0);
         s.append(p, .028 * Math.sin(Math.PI * u));
         if (i % 4 == 0) ink.dust(p, .057, ICE, 1 - progress, t, i / 4);
      }
      s.ribbon(MINT, PEARL, .82 * (1 - progress));
   }

   static void hover(Brush ink, Vec3 feet, float yaw, double t) {
      Vec3 front = Vec3.directionFromRotation(0, yaw);
      flight(ink, feet.add(0, -.35, 0), side(front), UP, front.reverse(), 1.22, t, .89);
   }

   static void flight(Brush ink, Vec3 at, Vec3 x, Vec3 up, Vec3 back, double size, double t, double alpha) {
      Brush.Stroke s = ink.stroke;
      for (int side = -1; side <= 1 && ink.remaining > 0; side += 2) {
         Vec3 root = at.add(x.scale(side * .165 * size)).add(up.scale(-side * .058 * size));
         s.reset();
         for (int i = 0; i <= 24; i++) {
            double u = i / 24.0;
            double wave = Math.sin(8.5 * (u - .44) + .21 * Math.sin(t * .09 + side));
            double wind = .13 * wave + .32 * ease((u - .82) / .18);
            Vec3 p = root.add(x.scale(size * wind)).add(up.scale(size * (u - .5)))
                  .add(back.scale(.38 * size * (1 - u) * (1 - u)));
            s.append(p, size * .059 * Math.pow(Math.sin(u * Math.PI), 1.6));
         }
         s.ribbon(SKY, PEARL, alpha);
         for (int j = 0; j < 12; j++) {
            int seed = side < 0 ? j : j + 12;
            double u = (noise(seed) + .027 * t) % 1;
            double xOffset = (noise(seed + 35) - .5) * .57 + .13 * Math.cos(u * 7);
            Vec3 p = root.add(x.scale(size * xOffset)).add(up.scale(size * (.54 - 1.24 * u)))
                  .add(back.scale(size * u * u * .54));
            ink.dust(p, .023 * size, j % 3 == 0 ? PEARL : SKY, alpha * Math.sin(Math.PI * u), t, seed);
         }
      }
   }
}
