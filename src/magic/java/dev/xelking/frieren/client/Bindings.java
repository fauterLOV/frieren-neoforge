package dev.xelking.frieren.client;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import static dev.xelking.frieren.client.Brush.*;

/** Effects that are attached to the recipient or to the soil, never the camera. */
final class Bindings {
   private Bindings() {}

   static void loops(Brush ink, Entity entity, Vec3 feet, double height, double ticks, int color) {
      double radius = Math.max(.36, entity.getBbWidth() * .78) * (1.2 - .2 * ease(ticks / 5));
      for (int i = 0; i < 3; i++) {
         Vec3 center = feet.add(0, height * (.33 + .135 * i), 0);
         double angle = ticks * .018 + TAU * i / 3;
         Vec3 x = radial(X, Z, angle, radius);
         Vec3 y = radial(X, Z, angle + TAU / 4, radius).add(0, height * (.16 + .066 * i), 0);
         int steps = ink.eye.distanceToSqr(center) < 625 ? 40 : 20;
         ink.circle(center, x, y, 1, steps, 0, .093, color, .24, 0);
         ink.circle(center, x, y, 1, steps, 0, .042, color, .98, 0);
         ink.circle(center, x, y, 1, steps, 0, .018, 0xFFFDF3, .96, 0);
         ink.arc(center, x, y, 1, ticks * .14 + i, .56, 7, .048, PEARL, .86);
      }
   }

   static void treatment(Brush ink, Vec3 feet, double h, Vec3 look,
                         double r, double t, double f, String kind, int color) {
      boolean identify = kind.equals("poison_test"), scan = kind.equals("diagnose");
      Vec3 center = feet.add(0, h * (identify ? .54 : .72) + .041 * Math.sin(t * .22), 0);
      if (identify) center = center.add(side(look).scale(.35));
      if (scan) center = center.add(0,.23,0).add(look.scale(.47));
      if (ink.eye.distanceToSqr(feet.add(0,h*.86,0)) < .48) {
         // For self casts, keep the centre of the screen clear.
         center = ink.eye.add(look.scale(1.03)).add(side(look).scale(.44)).add(side(look).cross(look).scale(-.38));
         r *= .48;
      }
      Vec3 n = ink.eye.subtract(center).normalize(), x = side(n), y = x.cross(n);
      double size = r * (.56 + .44 * ease(t / 5));
      double pulse = .74 + .23 * Math.sin(Math.PI * f);
      for (int layer = 0; layer < 7; ++layer) {
         double scale = size * (1.54 - .204 * layer);
         ink.circle(center, x, y, scale, 24, 0, 0, layer < 5 ? color : 0xFFFAD5,
                    0, pulse * (.055 + .017 * layer));
      }
      if (scan) {
         for (int i = 0; i < 3; i++) {
            ink.arc(center, x, y, size * (.45 + .22 * i), TAU*i/3 + .071*t, 1.9, 11, .013, color, .91);
         }
         ink.circle(center,x,y,size * (.25 + 1.51 * ease(f)),36,0,.013,color,.6*(1-f),0);
      } else if (identify || kind.equals("heal")) {
         for (int i = 0; i < 9; ++i) {
            double a = i * 2.4 + t*.058;
            Vec3 p = center.add(radial(x,y,a,size * (.26 + .71 * ((i*.66 + f) % 1))));
            ink.petal(p,x,y,size * .13,0xFEFFFF,.88);
         }
      }
   }
}
