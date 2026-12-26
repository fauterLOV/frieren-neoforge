package dev.xelking.frieren.client;

import dev.xelking.frieren.Catalog;
import net.minecraft.world.phys.Vec3;

import static dev.xelking.frieren.client.Brush.*;
import static java.lang.Math.PI;
import static java.lang.Math.abs;
import static java.lang.Math.cos;
import static java.lang.Math.max;
import static java.lang.Math.sin;
import static java.lang.Math.sqrt;

/** Small signs at the staff for folk and miniature magic. Their local coordinates
 * are in sign radii. The server owns actual transformations, movement and impacts. */
final class Hearth {
   private static final int HONEY = 0xFFCB69, COPPER = 0xF38B51, PEACH = 0xFFB68C,
         MINT = 0x88F5C9, TEAL = 0x42D6BC, SKY = 0x96DEFF, LILAC = 0xCEA1FF,
         LIME = 0xACE64E, BERRY = 0xEE4762, ROSE = 0xFF90B8;
   private final Gathering b;
   private final Vec3 o, x, y, z;
   private final double r, t, f, out;

   private Hearth(Gathering ink, Vec3 at, Vec3 normal, double time, double charge, double release) {
      b = ink;
      // A spectator beside the caster should still see the individual petals or syllables.
      // Give the sprite plane a slight tilt towards the cast for parallax, while the sign
      // itself remains anchored in the world and always moves along the server direction.
      z = at.subtract(ink.eye).normalize().add(normal.scale(.29)).normalize();
      x = side(z);
      y = x.cross(z);
      t = time;
      f = ease(charge);
      out = sat(release);
      // Keep the upper edge of the sign clear of the reticle when looking over the staff.
      double near = 1 - ease((at.distanceToSqr(ink.eye) - 2) / 6);
      r = (.395 - .21 * near) * (.58 + .42 * sqrt(f));
      o = at.add(side(normal).cross(normal).scale(-.055 * near)).add(normal.scale(.14 * out));
   }

   /** t continues across release. The two phases have identical geometry at q=1, release=0. */
   static boolean draw(Gathering b, String id, Vec3 at, Vec3 n, double t, double q, double release) {
      var spell = Catalog.BY_ID.get(id);
      if (spell == null || (spell.chapter() != 'H' && spell.chapter() != 'M')) return false;
      double d2 = at.distanceToSqr(b.eye);
      if (b.remaining <= 0 || d2 < .08 || d2 > 6400 || n.lengthSqr() < .01) return true;
      Hearth h = new Hearth(b, at, n, t, q, release);
      double saved = b.fade;
      try {
         b.fade *= (.44 + .56 * ease(2 * q)) * (1 - ease((d2 - 3600) / 2800));
         switch (id) {
            case "meadow" -> h.meadow();
            case "polish" -> h.polish();
            case "sour" -> h.grapes();
            case "tea" -> h.tea();
            case "kindle" -> h.kindle();
            case "shaved_ice" -> h.ice();
            case "rescue" -> h.rescue();
            case "mildew" -> h.mildew();
            case "degrease" -> h.degrease();
            case "still" -> h.snare();
            case "mend" -> h.mend();
            case "laundry" -> h.laundry();
            case "scratch" -> h.comb();
            case "green_apple" -> h.apple();
            case "crack_egg" -> h.egg();
            case "diction" -> h.diction();
            case "crepe" -> h.crepe();
            case "plane" -> h.plane();
            case "warmth" -> h.warmth();
            case "sleep" -> h.sleep();
            case "voice" -> h.voice();
            case "thoughts" -> h.thoughts();
            case "sober" -> h.sober();
            case "alarm" -> h.alarm();
            case "scent" -> h.scent();
            case "luck" -> h.clover();
            case "quick_speech" -> h.haste();
            case "fish" -> h.bubbles();
            case "endings" -> h.endings();
            case "tall" -> h.growth();
            case "full" -> h.feast();
            case "cool" -> h.breeze();
            case "seal_art" -> h.clampArt();
            case "playful" -> h.bounce();
            case "swap" -> h.swap();
            default -> { return false; }
         }
      } finally {
         b.fade = saved;
      }
      return true;
   }

   private Vec3 p(double u, double v) {
      return p(u, v, 0);
   }

   private Vec3 p(double u, double v, double w) {
      return o.add(r * (x.x * u + y.x * v + z.x * w),
                   r * (x.y * u + y.y * v + z.y * w),
                   r * (x.z * u + y.z * v + z.z * w));
   }

   private void dot(Vec3 at, double s, int c, double a, int seed) {
      b.dust(at, s * r, c, a, t, seed);
   }

   private void twinkle(Vec3 at, double s, int c, double a) {
      b.sight(SPARK, at, 1.22 * r * s, 1.22 * r * s, 0, INK, .44 * a);
      b.sight(GLOW, at, 1.8 * r * s, 1.8 * r * s, 0, c, .65 * a);
      b.sight(SPARK, at, r * s, r * s, 0, c, a);
      b.sight(STAR, at, .43 * r * s, .53 * r * s, 0, WHITE, a);
   }

   private void ellipse(Vec3 at, double rx, double ry, double angle, int tile, int c, double a) {
      b.quad(tile, at, radial(x, y, angle, rx * r), radial(x, y, angle + PI / 2, ry * r), c, a);
   }

   private void stroke(Vec3 a, Vec3 end, double w, int c, double opacity) {
      b.line(a, end, w * r * 1.62, INK, opacity * .46);
      b.line(a, end, w * r * 2.75, c, opacity * .16);
      b.line(a, end, w * r, c, opacity);
   }

   // H01. The leading buds open after the flowers behind them, in two uneven ranks.
   private void meadow() {
      double wave = .17 + .73 * f + .42 * out;
      for (int i = 0; i < 11; ++i) {
         boolean back = i < 5;
         double u = (i - (back ? 2 : 7.5)) * .34;
         double open = ease((wave - .39 * abs(u) - (back ? 0 : .38)) * 2);
         double v = (back ? .06 : -.19) + .08 * sin(i * 8.3) + .16 * open + .15 * out;
         Vec3 head = p(u * (.89 + .25 * out), v, back ? .19 : -.15);
         int color = switch (i % 4) {
            case 0 -> 0xFF595A;
            case 1 -> 0x7394FF;
            case 2 -> PEARL;
            default -> HONEY;
         };
         double s = r * (.065 + .12 * open);
         b.sight(FLOWER, head, s * (.39 + .61 * open), s, .31 * i + .12 * sin(.28 * t), color, .98);
         b.sight(BALL, head, s * .24, s * .24, 0, IVORY, open);
         double k = (noise(i) + t * .036) % 1;
         Vec3 petal = p(u + .12 * sin(k * TAU), .2 + .68 * k, .12 * cos(i + k * TAU));
         b.sight(PETAL, petal, .077 * r, .038 * r, i + k * TAU, i % 2 == 0 ? ROSE : HONEY, open * sin(PI * k));
      }
   }

   private void polish() {
      double v = .56 - .84 * f - .4 * ease(out);
      b.stroke.reset();
      for (int i = -4; i <= 4; ++i) {
         double y = v + max(0, abs(i) - 2) * .11;
         b.stroke.append(p(i * .218, y, max(0, abs(i) - 2) * .19), r * (.093 - .014 * abs(i)));
      }
      b.stroke.ribbon(TEAL, PEARL, 1);
      twinkle(p(.72 * sin(.35 * t), v + .04), .17, IVORY, .97);
      for (int i = 0; i < 22; ++i) {
         double u = 1.6 * noise(i + 23) - .8;
         double k = (noise(i) + t * .065) % 1;
         if (i % 2 == 0) {
            dot(p(u, v + k * .54), .1, COPPER, sin(PI * k), i);
         } else {
            b.sight(SHARD, p(u, v - .45 * k), r * .072, r * .046, i + 5 * k, TEAL, .93 * sin(PI * k));
         }
      }
   }

   private void grapes() {
      double split = .35 - 1.1 * (.79 * f + .4 * ease(2 * out));
      for (int row = 3; row >= 0; --row) {
         for (int j = 0; j <= row; ++j) {
            double u = (j - row * .5) * .32;
            double v = -.56 + row * .31 + .055 * cos(t * .19 + row);
            double k = ease(.5 + 4 * (v - split + .23 * u));
            Vec3 at = p(u, v, .1 * (j % 2));
            int color = blend(BERRY, 0xBA88FF, k);
            ellipse(at, .205, .205, 0, BALL, color, .92);
            ellipse(at, .2, .2, 0, RING, color, .82);
            dot(p(u - .07, v + .075), .088, PEARL, .93, 3 * row + j);
            dot(p(u + .16 + .16 * out, v - .1 + .25 * out), .08, LILAC, .34 + 1.8 * k * (1 - k), 5 + j);
         }
      }
   }

   private void tea() {
      Vec3 at = p(0, -.29);
      ellipse(at, .86, .32, 0, GLOW, COPPER, .75);
      ellipse(at, .72, .177, 0, BALL, HONEY, .48);
      ellipse(at, .75, .194, 0, RING, IVORY, .97);
      for (int s = -1; s <= 1; s += 2) {
         b.stroke.reset();
         for (int i = 0; i <= 15; ++i) {
            double k = i / 15.;
            double u = .21 * s + .099 * sin(k * 8 - t * .23 + s) + .14 * k;
            b.stroke.append(p(u, -.24 + (.71 + .29 * f + .19 * out) * k, .09 * sin(k * 5)), r * .073 * (1 - k));
         }
         b.stroke.light(0xA87361, PEACH, IVORY, .77);
      }
   }

   private void kindle() {
      double jump = ease(1.58 * f), lit = ease((f - .48) * 2);
      b.stroke.reset();
      for (int i = 0; i <= 10; ++i) {
         double k = i * (.12 + .88 * jump) / 10;
         b.stroke.append(p(-.78 + k, -.22 + .34 * sin(PI * k)), r * .06 * i / 10);
      }
      b.stroke.ribbon(COPPER, IVORY, 1 - ease(3 * out));
      twinkle(b.stroke.points[b.stroke.count - 1], .17, HONEY, .92);
      double size = r * lit * (1 - .53 * out);
      b.sight(GLOW, p(.22, -.02), size * .74, size * .74, 0, COPPER, .65 * lit);
      b.sight(FIRE + frame(t, 0), p(.22, .07), size * .34, size * .48, -.13, WHITE, .98 * lit);
      b.sight(SPARK, p(.22, -.18), size * .19, size * .2, 0, IVORY, lit);
   }

   private void ice() {
      double top = .44 + .13 * f;
      for (int i = 0; i < 3; ++i) {
         double w = .29 - .025 * i - .11 * out;
         ellipse(p(0, top - i * .086), w, .113, .03 * sin(t * .7 + i), BALL, i == 0 ? WHITE : ICE, .86);
      }
      for (int i = 0; i < 11; ++i) {
         double k = (noise(i + 10) + t * .081) % 1;
         Vec3 at = p((noise(i) - .5) * (.35 + .56 * k), top - .2 - .8 * k * k, .1 * sin(i));
         b.sight(FLAKE, at, .09 * r, .08 * r, i + k * 5, ICE, sin(k * PI));
      }
      for (int row = 0; row < 5; ++row) {
         for (int i = row - 4; i <= 4 - row; ++i) {
            int seed = 9 * row + i;
            double v = -.59 + row * (.043 + .06 * f + .026 * out) + .061 * noise(seed);
            Vec3 at = p(.13 * i + .054 * noise(seed + 8), v);
            b.sight(SHARD, at, .137 * r, .11 * r, seed, seed % 3 == 0 ? SKY : PEARL, .9);
            if (seed % 8 == 0) twinkle(at, .11, PEARL, .9);
         }
      }
   }

   private void rescue() {
      Vec3 base = p(-.39, -.51);
      double pull = .27 + .61 * f + .19 * ease(3 * out);
      Vec3 end = p(-.39 + .99 * pull, -.51 + 1.28 * pull);
      b.line(base, end, r * .103, INK, .47);
      b.glow(base, end, r * .058, IVORY, .99);
      for (int i = 0; i < 3; ++i) {
         double k = (.3 * i + .049 * t) % 1;
         b.arc(base, x, y.scale(.32), r * (.28 + k * .53), PI * (.1 + i), PI * .79, 9, .04 * r, SKY, sin(PI * k));
         Vec3 at = base.lerp(end, (.19 + .2 * i)).add(x.scale(r * (i == 1 ? -.12 : .15))).subtract(y.scale(.42 * r * out));
         b.sight(BALL, at, .05 * r, .091 * r, 0, SKY, .97);
      }
      twinkle(end, .16, IVORY, .92);
   }

   private void mildew() {
      Vec3 seam = p(-.34, -.39);
      stroke(seam, p(.82, -.39), .046, 0xB1C6CE, .89);
      stroke(seam, p(-.34, .72), .046, 0xB1C6CE, .89);
      for (int i = 0; i < 18; ++i) {
         double k = ease(1.55 * f + .67 * out - (i / 2) * .11);
         double along = .123 * (i / 2);
         double spread = k * (.21 + noise(i) * .46);
         double u = -.34 + (i % 2 == 0 ? along : spread);
         double v = -.39 + (i % 2 == 0 ? spread : along);
         double s = r * (.106 - k * .07);
         b.sight(LEAF, p(u, v), s, s, .89 * i + k * 5, i % 3 == 0 ? LIME : 0x63B46C, 1 - .73 * k);
         dot(p(u + k * .09, v + k * .16), .084, MINT, k * .85, i);
      }
   }

   private void degrease() {
      double peel = .31 + .55 * f + .14 * ease(2 * out);
      Vec3 a = null, d = null;
      b.stroke.reset();
      for (int i = 0; i <= 16; ++i) {
         double k = i / 16.;
         double u = -.82 + 1.7 * k - .46 * peel * k * k * k;
         double v = -.34 + 1.04 * peel * k * k;
         Vec3 c = p(u, v, -.14 * sin(k * PI));
         Vec3 e = p(u + .17 * k, v - .25 * sin(PI * k) - .09, .13 * sin(k * PI));
         if (a != null) b.face(a, c, e, d, HONEY, .47 * (1 - out));
         b.stroke.append(c, .074 * r * (1 - k * .8));
         a = c;
         d = e;
      }
      b.stroke.ribbon(HONEY, IVORY, .96);
      for (int i = 0; i < 6; ++i) {
         double k = (t * .037 + i / 6.) % 1;
         double u = .88 - .46 * peel + (.22 + .34 * noise(i)) * k;
         double v = -.34 + 1.04 * peel + .34 * sin(k * PI) - .5 * k * k;
         double s = .036 + .075 * noise(i + 3);
         ellipse(p(u, v), s, s, 0, BALL, HONEY, sin(PI * k));
         dot(p(u - .32 * s, v + .32 * s), .051, WHITE, sin(PI * k), i);
      }
   }

   private void snare() {
      double loop = .39 + .56 * f + .05 * ease(5 * out);
      double size = 1 - .41 * ease(3 * out);
      b.stroke.reset();
      for (int i = 0; i <= 32; ++i) {
         double angle = -.46 + TAU * loop * i / 32;
         b.stroke.append(snarePoint(angle, size), r * (.048 - .02 * sin(angle)));
      }
      b.stroke.ribbon(HONEY, IVORY, .95);
      for (int i = 0; i < 4; ++i) {
         double k = (i * .25 + t * .055) % 1;
         dot(snarePoint(-.46 + TAU * loop * (.56 + .44 * k), size), .115, HONEY, sin(PI * k), 4 * i);
      }
      twinkle(snarePoint(-.46, size), .24, IVORY, .15 + .82 * ease((loop - .86) * 8));
   }

   private Vec3 snarePoint(double a, double s) {
      return p(.85 * cos(a) * s, (.32 * sin(a) + .19 * cos(a)) * s, .57 * sin(a) * s);
   }

   private void mend() {
      // The jaws zip in from both ends. A final glint travels across the closed seam.
      Vec3 left = null, right = null;
      for (int i = 0; i <= 8; ++i) {
         double v = -.78 + i * .19;
         double u = .16 * v + (noise(i) - .5) * .26;
         double k = ease(1.71 * f + .58 * out - 1.17 * (1 - abs(i - 4) * .25));
         double gap = .19 * (1 - k) + .012;
         Vec3 a = p(u - gap, v), d = p(u + gap, v);
         if (left != null) {
            b.face(left, a, d, right, TEAL, .36);
            stroke(left, a, .035, MINT, .92);
            stroke(right, d, .035, MINT, .83);
         }
         double reach = .24 + noise(i + 13) * .33;
         double slope = i % 2 == 0 ? .088 : -.079;
         stroke(p(u - reach, v - slope), a, .036, MINT, .63);
         stroke(p(u + reach, v + slope), d, .036, MINT, .63);
         if (i % 2 == 0) twinkle(p(u, v), .14, MINT, .24 + .74 * k);
         left = a;
         right = d;
      }
      b.sight(GLOW, o, .41 * r, .85 * r, -.1, TEAL, .37);
      twinkle(p(.2 * out - .1, 1.54 * out - .78), .2, PEARL, sin(PI * out));
   }

   private void laundry() {
      for (int i = 0; i < 10; ++i) {
         double k = (i * .27 + .035 * t + .11 * out) % 1;
         double u = (i - 4.5) * .149 + .079 * sin(7 * k);
         Vec3 at = p(u, k * 1.56 - .78, .21 * cos(i));
         if (i % 2 == 0) {
            twinkle(at, .14 + .09 * noise(i + 5), PEARL, sin(PI * k));
         } else {
            stroke(at, at.add(y.scale(.15 * r)), .039, HONEY, sin(PI * k));
            Vec3 stain = p(-u, .37 - 1.25 * k * k, .17);
            b.sight(BALL, stain, .056 * r, .12 * r, 0, i % 3 == 0 ? ROSE : 0x8385ED, sin(PI * k) * .87);
         }
      }
   }

   private void comb() {
      double k = .1 + .59 * f + .29 * ease(2.5 * out);
      for (int i = -2; i <= 2; ++i) {
         double v = i * .178;
         Vec3 at = p(1.5 * k - .82, v + .19 * sin(k * PI));
         stroke(at, at.add(x.scale(.29 * r)).subtract(y.scale(r * .073)), .057, IVORY, .91);
         for (int j = 0; j < 3; ++j) {
            double u = k - .09 - j * .17;
            stroke(p(1.5 * u - .82, v + .19 * sin(u * PI)), p(1.5 * u - .97, v + .19 * sin((u - .1) * PI)), .035, HONEY, .71 - j * .17);
         }
         if (i % 2 == 0) {
            Vec3 tip = p(.34 * i - .18, .56 + .39 * out);
            stroke(tip, tip.add(x.scale(.07 * i * r)).add(y.scale(.21 * r)), .044, INK, .89);
            dot(tip, .105, HONEY, .91, 4 * i);
         }
      }
   }

   private void apple() {
      double converted = .09 + .68 * f + .23 * ease(2.5 * out);
      Vec3 prev = null;
      b.stroke.reset();
      for (int i = 0; i <= 20; ++i) {
         double u = i * .1 - 1;
         Vec3 top = appleAt(u, 1), bottom = appleAt(u, -1);
         Vec3 split = top.lerp(bottom, sat(converted + (i % 2 == 0 ? .03 : -.03) * (1 - out)));
         if (prev != null) {
            double last = u - .1;
            b.face(appleAt(last, 1), top, split, prev, LIME, .76);
            b.face(prev, split, bottom, appleAt(last, -1), BERRY, .78);
         }
         b.stroke.append(split, .043 * r);
         prev = split;
      }
      b.stroke.ribbon(HONEY, IVORY, .98);
      stroke(p(-.035, .36), p(.1, .72), .077, COPPER, 1);
      b.quad(0, p(-.24, .21), x.scale(.071 * r), y.scale(.071 * r), IVORY, .96);
      dot(p(-.46, .48), .149, LIME, .91, 0);
      dot(p(.58, .13 - .53 * out), .132, IVORY, .88, 4);
   }

   private Vec3 appleAt(double u, int half) {
      double v = sqrt(max(0, 1 - u * u)) * (.39 + .31 * abs(u));
      return p((half > 0 ? .58 : .48) * u, v * half - .042);
   }

   private void egg() {
      double open = .36 * f + .59 * ease(2 * out);
      for (int side = -1; side <= 1; side += 2) {
         Vec3 lastEdge = null, lastShell = null;
         for (int i = 0; i <= 10; ++i) {
            double k = i * .1;
            double u = side * (.5 * open + .23 * open * k);
            double v = .58 - 1.01 * k + .14 * out;
            Vec3 edge = p(u + .052 * cos(i * PI), v);
            Vec3 shell = p(u + side * (.43 * sqrt(4 * k * (1 - k)) * (.72 + .5 * k)), v);
            if (lastEdge != null) {
               b.face(lastEdge, edge, shell, lastShell, IVORY, .37);
               b.line(lastEdge, edge, .079 * r, INK, .49);
               b.line(lastShell, shell, .059 * r, INK, .38);
               b.line(lastEdge, edge, .044 * r, PEARL, .93);
               b.line(lastShell, shell, .028 * r, IVORY, .71);
            }
            lastEdge = edge;
            lastShell = shell;
         }
      }
      Vec3 yolk = p(0, -.074 - .12 * f - .78 * ease(1.46 * out), -.039);
      stroke(p(0, .3), yolk, .029, IVORY, .61 * f);
      ellipse(yolk, .15, .18, 0, BALL, HONEY, .97 * f);
      twinkle(yolk.add(y.scale(.046 * r)), .073, WHITE, .81 * f);
   }

   private void diction() {
      for (int chain = 0; chain < 3; ++chain) {
         for (int j = 0; j < 4; ++j) {
            double u = -.95 + chain * .68 + j * .124 + .18 * out;
            double v = .23 - .32 * u * u;
            double pulse = pow2(cos(.45 * t - .79 * chain));
            stroke(p(u, v - .12), p(u, v + .12), .063, blend(HONEY, IVORY, pulse), .71 + .27 * pulse);
         }
      }
   }

   private static double pow2(double value) {
      return value * value;
   }

   // Flip and plane have separate server flight events. After launch only their wakes linger.
   private void crepe() {
      double flight = .14 + .37 * f + .39 * ease(2.3 * out);
      for (int i = 0; i < 12; ++i) {
         double k = .073 * i;
         double speed = .72 * k + flight * .38;
         dot(p(-1 + 2 * speed, -.44 + .87 * sin(speed * PI) - .24 * out * out), .087 + .021 * noise(i), HONEY, .93 * sin(speed * PI), i);
      }
      double a = (flight - .15) * PI;
      Vec3 at = p(-1 + flight * 2, -.44 + .87 * sin(flight * PI));
      double alpha = 1 - ease(8 * out);
      ellipse(at, .46, .091, a, BALL, HONEY, alpha);
      ellipse(at, .48, .104, a, RING, IVORY, alpha);
   }

   private void plane() {
      double folded = .29 + .71 * f;
      Vec3 nose = p(.49, .29, .51), crease = p(-.41, -.21, -.28);
      double alpha = 1 - ease(7 * out);
      for (int s = -1; s <= 1; s += 2) {
         Vec3 corner = p(-.4 + .38 * s, -.18 - .52 * s * folded, -.47);
         Vec3 hull = p(-.29 + .074 * s, -.17 - .098 * s, -.58);
         b.face(nose, corner, hull, nose, s > 0 ? ICE : WHITE, .86 * alpha);
         b.face(nose, hull, crease, nose, s > 0 ? SHADOW : SKY, .96 * alpha);
         b.line(nose, corner, r * .054, INK, .55 * alpha);
         b.line(corner, hull, r * .025, INK, .54 * alpha);
         b.line(nose, corner, r * .033, PEARL, .96 * alpha);
      }
      stroke(nose, crease, .047, IVORY, alpha);
      for (int i = 0; i < 8; ++i) {
         double k = (i + (.54 * t % 1)) / 8;
         dot(p(-.45 - k * .56 + .53 * out, -.25 - .29 * k + .29 * out, -.31 - k * .46 + out), .088, PEARL, .94 * (1 - k), i);
      }
   }

   private void warmth() {
      Vec3 base = p(0, -.23);
      b.sight(GLOW, base, .74 * r, .52 * r, 0, PEACH, .6);
      for (int i = 0; i < 3; ++i) {
         double k = (.031 * t + i / 3.) % 1;
         double size = .23 + .82 * k;
         b.arc(base, x, y.scale(.58), r * size, .18 * PI, .64 * PI, 14, r * .055, PEACH, .92 * sin(PI * k));
         for (int j = -1; j <= 1; ++j) {
            double u = j * size * .66;
            for (int d = 0; d < 3; ++d) {
               double v = -.17 + size * (.58 - .14 * abs(j)) + d * .136 + .19 * k;
               b.line(p(u, v), p(u, v + .079), r * .036, IVORY, (.9 - d * .23) * sin(PI * k));
            }
         }
      }
   }

   private void sleep() {
      double lift = .14 * sin(t * .12) + .27 * out;
      b.stroke.reset();
      for (int i = 0; i <= 24; ++i) {
         double k = i / 24.;
         b.stroke.append(p(-.97 + 1.94 * k, .21 * cos(7 * (k - .51)) + lift), .085 * r * sin(PI * k));
      }
      b.stroke.light(0x9A6B6A, PEACH, IVORY, .73);
      twinkle(p(-.16, .38 + lift), .095, LILAC, .71 - .55 * out);
      twinkle(p(.13, .52 + lift), .137, LILAC, .8 - .76 * out);
   }

   private void voice() {
      // Passing a sample to the next segment maintains the same phase across the colour change.
      Vec3 prev = null;
      for (int i = 0; i <= 48; ++i) {
         double k = i / 48.;
         double a = TAU * (.96 * k + 2.4 * k * k) - .29 * t;
         Vec3 at = p(-.99 + 1.98 * k, .34 * sin(a) * sin(PI * k), .38 - .76 * k);
         if (prev != null) stroke(prev, at, .049, blend(COPPER, SKY, ease((k - .23) * 2)), .48 + .5 * sin(PI * k));
         prev = at;
      }
   }

   private void thoughts() {
      double h = .06 * sin(.21 * t);
      ellipse(p(-.54, h - .23), .39, .132, 0, RING, HONEY, .89);
      ellipse(p(-.54, h - .23), .35, .12, 0, BALL, HONEY, .31);
      b.stroke.reset();
      for (int i = 0; i <= 18; ++i) {
         double k = i / 18.;
         double u = -.53 + .51 * k * k + .046 * sin(k * TAU);
         double v = h - .16 + .19 * k + .46 * sin(PI * k);
         b.stroke.append(p(u, v), r * .055);
      }
      // Continue from the steam's tip to the first audible syllable.
      for (int i = 1; i <= 22; ++i) {
         double k = i / 22.;
         b.stroke.append(p(-.02 + k, h + .03 - .29 * sin(4 * PI * k) * (1 - k)), r * .068 * (1 - k));
      }
      b.stroke.ribbon(HONEY, IVORY, .88);
      for (int i = 0; i < 3; ++i) dot(p(.127 * i + .036, h + .21 + .085 * sin(.34 * t + i)), .109, PEACH, .91, i);
   }

   private void sober() {
      double split = .12 + .51 * f + .37 * ease(2.6 * out);
      Vec3 left = null, right = null;
      for (int i = 0; i <= 18; ++i) {
         double k = i / 18.;
         double w = .55 * sqrt(4 * k * (1 - k)) * (1 - k);
         double v = -.72 + k * 1.28;
         Vec3 a = p(-w, v), d = p(w, v);
         if (left != null) {
            int color = blend(HONEY, SKY, ease(.5 + 15 * (split - k)));
            b.face(left, right, d, a, color, .5);
            b.line(left, a, .035 * r, color, .99);
            b.line(right, d, .035 * r, color, .99);
         }
         left = a;
         right = d;
      }
      double width = .55 * sqrt(max(0, 4 * split * (1 - split))) * (1 - split);
      b.stroke.reset();
      for (int i = 0; i <= 10; ++i) {
         double k = i * .1;
         b.stroke.append(p((k * 2 - 1) * width, -.72 + 1.28 * split + .034 * sin(TAU * k + .3 * t)), r * .041);
      }
      b.stroke.ribbon(SKY, PEARL, .93 * (1 - out));
      twinkle(p(-.21, -.28), .115, PEARL, .85);
      for (int s = -1; s <= 1; s += 2) {
         Vec3 at = p(.16 * s, .66 + out * .29 + .05 * cos(.17 * t + s));
         b.arc(at, x, y, r * .13, .12 * t, s * PI * 1.43, 10, r * .035, 0xABC887, .74 * (1 - out));
      }
   }

   private void alarm() {
      double swing = .095 * sin(1.45 * t);
      Vec3 base = p(swing, -.18);
      for (int s = -1; s <= 1; s += 2) {
         Vec3 prev = base.add(x.scale(s * r * .4));
         for (int i = 1; i <= 9; ++i) {
            double k = i / 9.;
            double u = .29 * sqrt(1 - pow2(k * k)) + .11 * pow2(pow2(1 - k));
            Vec3 end = p(s * u + swing * (1 - k), -.18 + .69 * k);
            stroke(prev, end, .055, HONEY, .96);
            prev = end;
         }
         double start = s > 0 ? -.72 : PI - .72;
         b.arc(p(0, .11), x, y, (.67 + .08 * cos(.96 * t)) * r, start, 1.44, 8, .05 * r, IVORY, .9);
         double k = .34 + .31 * f + .55 * out;
         Vec3 p = p(swing + .41 * s * k, -.22 - .46 * k, .58 * k);
         stroke(base.lerp(p, .39), p, .034, HONEY, .82);
         twinkle(p, .117, HONEY, .98);
      }
      ellipse(base, .4, .082, 0, RING, HONEY, 1);
      ellipse(p(0, .56), .082, .094, 0, RING, HONEY, .98);
      twinkle(base, .162, IVORY, .97);
   }

   private void scent() {
      b.stroke.reset();
      for (int i = 0; i <= 32; ++i) {
         double k = i / 32.;
         double a = k * 3.7 * PI - .17 * t;
         double w = .41 - .17 * k;
         Vec3 at = p(w * sin(a) + .51 * k * k - .2, -.71 + k * 1.53, w * cos(a));
         b.stroke.append(at, r * .087 * sin(PI * k));
         if (i % 3 == 1) {
            double s = r * (.086 + .09 * sin(k * PI));
            Vec3 leaf = p((w + .07) * sin(a) + .51 * k * k - .2, -.71 + k * 1.53 + .036 * cos(a), w * cos(a));
            b.sight(PETAL, leaf, s, .72 * s, a + .21 * t, i % 2 == 0 ? PINK : ROSE, .98 * sin(PI * k));
         }
         if (i >= 28) b.sight(SMOKE + frame(t, i), at, .145 * r, .124 * r, a, PEACH, .14 * (32 - i) / 4);
      }
      b.stroke.ribbon(ROSE, 0xFFDADF, .45);
   }

   private void clover() {
      double size = .58 + .42 * f + .16 * sin(PI * out);
      for (int leaf = 0; leaf < 4; ++leaf) {
         double a = leaf * PI / 2 + .21 + .12 * sin(.14 * t);
         Vec3 along = radial(x, y, a, r * size), across = radial(x, y, a + PI / 2, r * size);
         Vec3 stem = o.add(along.scale(.045)), crease = o.add(along.scale(.68));
         for (int s = -1; s <= 1; s += 2) {
            Vec3 edge = o.add(along.scale(.46)).add(across.scale(.32 * s));
            Vec3 shoulder = o.add(along.scale(.71)).add(across.scale(.32 * s));
            Vec3 tip = o.add(along.scale(.84)).add(across.scale(.15 * s));
            b.face(stem, edge, shoulder, crease, s > 0 ? MINT : LIME, .78);
            b.face(shoulder, tip, crease, shoulder, s > 0 ? LIME : MINT, .87);
            b.face(stem, edge, crease, stem, TEAL, .46);
            b.line(tip, crease, .041 * r, ICE, .93);
            dot(tip, .086, PEARL, .88, leaf + s);
         }
         b.line(stem, crease, .024 * r, ICE, .77);
      }
      twinkle(o, .201 + .029 * sin(.42 * t), HONEY, .95);
   }

   private void haste() {
      for (int i = 0; i < 15; ++i) {
         double k = i / 14.;
         double u = -.98 + 1.8 * (1.64 * k - .64 * k * k);
         double v = .24 - .63 * k * k + .032 * cos(.43 * t - i);
         stroke(p(u - .046, v - .091), p(u + .046, v + .091), .043, blend(HONEY, IVORY, k), .74 + .24 * k);
      }
      Vec3 glint = p(.855, -.24 + .32 * f + .61 * out);
      stroke(p(.82, -.26), glint, .029, IVORY, .69);
      twinkle(glint, .19, HONEY, .32 + .67 * f);
   }

   private void bubbles() {
      for (int i = 0; i < 5; ++i) {
         double k = i * .25;
         double u = -.54 + 1.13 * k + .092 * sin(.19 * t + i);
         double v = -.71 + 1.38 * k + .16 * out;
         double s = i == 2 ? .34 : .085 + .067 * noise(i);
         Vec3 at = p(u, v);
         ellipse(at, s, s, 0, BALL, TEAL, .21);
         ellipse(at, s, s, 0, RING, SKY, .91);
         dot(p(u - .49 * s, v + .56 * s), .087, ICE, .98, i);
         if (i == 2) {
            b.stroke.reset();
            for (int j = 0; j <= 14; ++j) {
               double l = j / 14.;
               b.stroke.append(p(u - .2 + l * .4, v + .091 * sin(TAU * l + t * .29)), r * (.029 + .037 * l));
            }
            b.stroke.ribbon(MINT, IVORY, .9);
         }
      }
   }

   private void endings() {
      double flick = ease((f - .42) * 1.66 + out);
      for (int i = 0; i < 9; ++i) {
         double u = -.94 + .126 * i;
         dot(p(u, -.21 + .028 * sin(t * .51 - i)), .092, PEARL, .94, i);
      }
      b.stroke.reset();
      for (int i = 0; i <= 24; ++i) {
         double k = i / 24.;
         double a = -PI + 2.29 * PI * k;
         double v = -.22 + .16 * sin(a) + .81 * pow2(k) * k * flick;
         b.stroke.append(p(.33 + .22 * cos(a) + .53 * pow2(k), v), r * (.094 - .055 * k));
      }
      b.stroke.ribbon(0xFF4180, ROSE, .49 + .51 * flick);
      twinkle(b.stroke.points[b.stroke.count - 1], .128, ROSE, .9);
   }

   private void growth() {
      double height = .27 + .57 * f + .21 * ease(2 * out);
      for (int row = 0; row < 2; ++row) {
         Vec3 at = p(0, -.55 + row * height);
         double w = .5 + row * .21;
         double opacity = row == 0 ? .97 - .39 * f - .46 * out : .98;
         b.arc(at, x, y.scale(.45), r * w, .067 * PI, .866 * PI, 17, .09 * r, INK, .47 * opacity);
         b.arc(at, x, y.scale(.45), r * w, .067 * PI, .866 * PI, 17, .058 * r, row == 0 ? MINT : ICE, opacity);
      }
      for (int i = -2; i <= 2; ++i) {
         double k = (.066 * t + noise(i)) % 1;
         double u = i * .24, v = -.41 + height * k * .79;
         stroke(p(u, v), p(u, v + height * .27), .042, MINT, sin(PI * k));
      }
   }

   private void feast() {
      b.sight(GLOW, o, 1.1 * r, .71 * r, 0, HONEY, .41);
      // Transparent apparitions, outlined in grains instead of filled food models.
      for (int i = 0; i < 2; ++i) {
         double u = -.56 + .39 * i, v = .074 - .25 * i + .05 * sin(.23 * t + i);
         for (int j = 0; j < 20; ++j) {
            double a = j * TAU / 20;
            double h = .29 * sin(a) - .1 * pow2(sin(a)) * pow2(sin(a));
            double fall = h < -.14 ? .25 * noise(j) * out : 0;
            dot(p(u + .29 * cos(a), v + h - fall), .084, IVORY, .91 - fall, j + i);
         }
         stroke(p(u, v + .19), p(u + .12, v + .39), .042, HONEY, .87);
      }
      for (int row = 0; row < 3; ++row) {
         for (int i = 0; i <= row; ++i) {
            double u = .52 + (i - .5 * row) * .24;
            double v = -.28 + .23 * row - .25 * noise(i + row) * out;
            ellipse(p(u, v), .137, .137, 0, RING, HONEY, .76);
            dot(p(u - .046, v + .054), .074, IVORY, .98, i);
         }
      }
      for (int i = 0; i < 7; ++i) {
         double k = (noise(i) + t * .044) % 1;
         dot(p(1.5 * (noise(i + 4) - .5), -.36 - .42 * k), .127, HONEY, sin(PI * k), i);
      }
      twinkle(p(.21, .43), .156, IVORY, .93);
   }

   private void breeze() {
      b.stroke.reset();
      for (int i = 0; i <= 18; ++i) {
         double k = i / 18.;
         double u = -.59 + .95 * ease(k) + .082 * sin(PI * k) * cos(.32 * t);
         double v = -.81 + 1.19 * k + .24 * out;
         Vec3 at = p(u, v, .24 * sin(PI * k));
         b.stroke.append(at, r * (.026 + .19 * sin(2.57 * k)));
         if (i % 6 == 2) {
            Vec3 wisp = p(u + .37 * k, v - .13, .18);
            b.sight(SMOKE + frame(t, i), wisp, .21 * r, .131 * r, t * .19 + i, PEARL, .41 * sin(PI * k));
         }
      }
      for (int i = 1; i <= 18; ++i) {
         double k = i / 18., a = k * 1.69 * PI, w = .31 - .21 * k;
         b.stroke.append(p(.05 + w * cos(a), .38 + .24 * out + w * sin(a)), r * .13 * (1 - k));
      }
      b.stroke.ribbon(0x7DEADA, ICE, .84);
      double heat = 1 - .51 * f - .48 * ease(2.6 * out);
      for (int i = 0; i < 3; ++i) {
         Vec3 at = p(-.74 + .19 * i, -.43 + .15 * i);
         b.sight(EMBER, at, r * .086, r * .22 * heat, .49 + .21 * sin(.52 * t + i), COPPER, heat);
      }
   }

   private void clampArt() {
      double pinch = .76 * f + .24 * ease(3 * out);
      double gap = .66 - .49 * pinch;
      b.sight(GLOW, o, .59 * r, .59 * r, 0, HONEY, .43);
      twinkle(o, .26 - .089 * pinch, IVORY, .97);
      for (int s = -1; s <= 1; s += 2) {
         double u = s * gap;
         Vec3 a = p(u, -.32), d = p(u, .32);
         stroke(a, d, .091, HONEY, .97);
         stroke(a, p(u - .14 * s, -.32), .078, HONEY, .96);
         stroke(d, p(u - .14 * s, .32), .078, HONEY, .96);
      }
      stroke(p(.06, -.11), p(.14, -.31), .043, IVORY, .83);
      for (int i = 0; i < 7; ++i) {
         double k = (noise(i) + t * .063) % 1;
         dot(p(.16 + k * (.29 + .24 * noise(i + 6)), -.34 - .6 * k * k), .092, HONEY, sin(PI * k) * pinch, i);
      }
   }

   private void bounce() {
      for (int i = 0; i < 12; ++i) {
         double k = i / 11.;
         double v = -.51 + 4.52 * k * (1 - k);
         double phase = .71 * f + .29 * out - k;
         int tint = i % 2 == 0 ? PEACH : SKY;
         twinkle(p(-.96 + 1.68 * k, v), .082 + .079 * ease(1 - abs(phase) * 4), tint, .39 + .59 * ease(phase * 4 + .65));
      }
      for (int i = 0; i < 8; ++i) {
         double k = (noise(i) + t * .056) % 1;
         double u = .71 + (noise(i + 2) - .44) * .61 * k;
         double v = -.51 + (.17 + .43 * noise(i + 3)) * sin(PI * k);
         dot(p(u, v), .121, i % 2 == 0 ? PEACH : SKY, sin(PI * k) * (.28 + .72 * f), 4 * i);
      }
   }

   private void swap() {
      // Both ribbons pass through the same midpoint. Their opposite tips light in unison.
      double advance = .18 + .68 * f + .14 * ease(3 * out);
      for (int s = -1; s <= 1; s += 2) {
         int color = s > 0 ? MINT : HONEY;
         Vec3 end = o;
         b.stroke.reset();
         for (int i = 0; i <= 22; ++i) {
            double k = i / 22.;
            if (i > 0 && (i - 1) * advance < 11 && i * advance > 11) {
               b.stroke.append(o, r * (.018 + .0515 / advance));
            }
            double u = (2 * k * advance - 1) * s;
            end = p(.91 * u, .39 * sin(PI * u * .67) * s, .32 * u * s);
            b.stroke.append(end, r * (.018 + .103 * k));
         }
         b.stroke.ribbon(color, IVORY, .94);
         twinkle(end, .13 + .11 * sin(PI * out), color, .94);
      }
   }
}
