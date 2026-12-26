package dev.xelking.frieren.client;

import net.minecraft.world.phys.Vec3;
import static dev.xelking.frieren.client.Brush.*;

/** B04: a smooth iridescent film, distinct from the individual shield cells. */
final class Vault {
   private static final int SIDES = 48, ROWS = 12;
   private static final Vec3[][] NORMALS = new Vec3[ROWS + 1][SIDES];
   static {
      for (int row = 0; row <= ROWS; row++) {
         double a = row * Math.PI / (2 * ROWS);
         for (int j = 0; j < SIDES; j++) {
            NORMALS[row][j] = radial(X, Z, TAU * j / SIDES, Math.cos(a)).add(0, Math.sin(a), 0);
         }
      }
   }

   private Vault() {}

   static void draw(Brush ink, Vec3 base, double r, double t, int c) {
      if (r <= 0 || ink.remaining <= 0 || ink.fade < .008) return;
      Vec3 o = base.add(0, .024, 0);
      Vec3 camera = ink.eye.subtract(o);
      boolean inside = camera.lengthSqr() < r * r;
      double growth = ease((t + 1) / 12);
      // Shared corner colors keep the shell continuous as the camera crosses the rim.
      int[] previous = new int[SIDES], current = new int[SIDES];
      for (int row = 0; row <= ROWS && ink.remaining > 0; row++) {
         double height = NORMALS[row][0].y;
         double rise = ease((growth - height + .15) / .15);
         if (rise <= 0 && row > 1 && NORMALS[row - 1][0].y > growth + .15) break;
         for (int i = 0; i < SIDES; i++) {
            Vec3 normal = NORMALS[row][i];
            double facing = normal.dot(camera.subtract(normal.scale(r)).normalize());
            double edge = Math.pow(1 - sat(Math.abs(facing)), 3);
            double phase = .5 + .5 * Math.cos(facing * 20 + height * 3 + t * .022);
            int tint = blend(blend(0x9BDFFF, 0xFCB8D8, phase), 0xFBE9FF, edge);
            double opacity = inside ? .043 : (.025 + .32 * edge) * (facing < 0 ? .63 : 1);
            current[i] = ((int)(255 * rise * opacity * ink.fade) << 24) | tint;
         }
         if (row > 0) {
            for (int i = 0; i < SIDES && ink.remaining > 0; i++) {
               int next = (i + 1) % SIDES;
               if (((previous[i] | previous[next] | current[i] | current[next]) >>> 24) == 0) continue;
               ink.remaining--;
               ink.vertex(o.add(NORMALS[row - 1][i].scale(r)), previous[i], .0625f, .0625f);
               ink.vertex(o.add(NORMALS[row - 1][next].scale(r)), previous[next], .0625f, .0625f);
               ink.vertex(o.add(NORMALS[row][next].scale(r)), current[next], .0625f, .0625f);
               ink.vertex(o.add(NORMALS[row][i].scale(r)), current[i], .0625f, .0625f);
            }
         }
         int[] swap = previous;
         previous = current;
         current = swap;
      }
      ink.circle(o, X, Z, r, SIDES, 0, .004 * r, 0xF8DFFF, .58, 0);
      for (int j = 0; j < 5 && ink.remaining > 0; j++) {
         Brush.Stroke s = ink.stroke;
         s.reset();
         for (int i = 0; i <= 20; i++) {
            double u = i / 20.0;
            double h = growth * u;
            Vec3 p = o.add(radial(X, Z, j * TAU / 5 + h * 1.32 + .006 * t, r * Math.sqrt(1 - h * h))).add(0, r * h, 0);
            s.append(p, r * .004 * Math.sin(Math.PI * u));
            if (i == 6 || i == 13) ink.dust(p, .017 * r, ICE, .65, t, i + j);
         }
         s.prepare();
         s.band(-.5, .5, blend(c, 0xFBE9FF, .74), inside ? .14 : .35);
      }
   }
}
