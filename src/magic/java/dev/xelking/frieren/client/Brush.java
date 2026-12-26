package dev.xelking.frieren.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import dev.xelking.frieren.Frieren;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

class Brush {
   static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Frieren.ID, "textures/effect/spellcraft.png");
   static final double TAU = Math.PI * 2;
   static final Vec3 X = new Vec3(1.0, 0.0, 0.0);
   static final Vec3 UP = new Vec3(0.0, 1.0, 0.0);
   static final Vec3 Z = new Vec3(0.0, 0.0, 1.0);
   static final int IVORY = 16774875;
   static final int GOLD = 16437376;
   static final int ICE = 15203583;
   static final int PINK = 16748987;
   static final int WHITE = 16777215;
   static final int GLOW = 1;
   static final int RING = 2;
   static final int STAR = 3;
   static final int BALL = 4;
   static final int RIPPLE = 5;
   static final int EDGE = 6;
   static final int GLASS = 7;
   static final int DIAL = 8;
   static final int CORE = 9;
   static final int RUNE = 10;
   static final int HEAL = 11;
   static final int COMPASS = 12;
   static final int ECLIPSE = 13;
   static final int CHIP = 14;
   static final int PETAL = 15;
   static final int FEATHER = 16;
   static final int SPARK = 17;
   static final int FLOWER = 18;
   static final int PLUS = 19;
   static final int LEAF = 20;
   static final int EMBER = 21;
   static final int FLAKE = 22;
   static final int GEM = 23;
   static final int SHARD = 24;
   static final int CHAIN = 25;
   static final int STONE = 26;
   static final int DUST = 27;
   static final int INGOT = 28;
   static final int FROST = 29;
   static final int WOOD = 30;
   static final int TIDE = 31;
   static final int SMOKE = 32;
   static final int FIRE = 36;
   static final int SWIRL = 40;
   static final int FLARE = 44;
   static final int MOTE = 48;
   static final int ARC = 52;
   static final int PULSE = 56;
   final BufferBuilder buf;
   final Matrix4f pose;
   final Vec3 eye;
   int remaining = 12500;
   double fade = 1.0;
   Vec3 signOrigin;
   double signScale = 1;

   Brush(BufferBuilder buf, Matrix4f pose, Vec3 eye) {
      this.buf = buf;
      this.pose = pose;
      this.eye = eye;
   }

   static int shade(int color, double s) {
      int r = (int)Math.min(255.0, (double)(color >> 16 & 0xFF) * s);
      int g = (int)Math.min(255.0, (double)(color >> 8 & 0xFF) * s);
      int b = (int)Math.min(255.0, (double)(color & 0xFF) * s);
      return r << 16 | g << 8 | b;
   }

   static int frame(double t, int seed) {
      return (int)Math.floor(t * 0.55) + seed & 3;
   }

   static double noise(int i) {
      double a = Math.sin((double)i * 151.197 + 9.7) * 4577.223;
      return a - Math.floor(a);
   }

   static Vec3 side(Vec3 n) {
      return n.lengthSqr() < 1.0E-10 ? X : n.cross(Math.abs(n.y) > 0.98 ? Z : UP).normalize();
   }

   static Vec3 radial(Vec3 x, Vec3 y, double angle, double radius) {
      return x.scale(Math.cos(angle) * radius).add(y.scale(Math.sin(angle) * radius));
   }

   void vertex(Vec3 p, int packed, float u, float v) {
      this.buf.addVertex(this.pose, (float)(p.x - this.eye.x), (float)(p.y - this.eye.y), (float)(p.z - this.eye.z)).setUv(u, v).setColor(packed);
   }

   private Vec3 position(Vec3 point) {
      return signOrigin == null ? point : signOrigin.lerp(point, signScale);
   }

   void tex(int tile, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int tint, double opacity) {
      tex(tile, a, b, c, d, tint, opacity, 16, 16);
   }

   /** Crop a 16x16 tile for short faces so the atlas pixels remain square. */
   void tex(int tile, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int tint, double opacity, int pixelsX, int pixelsY) {
      double alpha = opacity * this.fade;
      if (this.remaining > 0 && !(alpha < 0.008)) {
         this.remaining--;
         int argb = (int)(Math.min(1.0, alpha) * 255.0) << 24 | tint & 16777215;
         float u0 = ((float)((tile & 7) * 64) + 0.28F) / 512.0F;
         float v0 = ((float)((tile >> 3) * 64) + 0.28F) / 512.0F;
         float u1 = u0 + (pixelsX * 4 - .56F) / 512;
         float v1 = v0 + (pixelsY * 4 - .56F) / 512;
         this.vertex(position(a), argb, u0, v0);
         this.vertex(position(b), argb, u1, v0);
         this.vertex(position(c), argb, u1, v1);
         this.vertex(position(d), argb, u0, v1);
      }
   }

   void face(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int tint, double opacity) {
      this.tex(0, a, b, c, d, tint, opacity);
   }

   void quad(int tile, Vec3 o, Vec3 x, Vec3 y, int tint, double a) {
      Vec3 l = o.subtract(x);
      Vec3 r = o.add(x);
      this.tex(tile, l.add(y), r.add(y), r.subtract(y), l.subtract(y), tint, a);
   }

   void sight(int tile, Vec3 o, double w, double h, double turn, int tint, double opacity) {
      if (remaining <= 0 || opacity * fade < .008 || Math.abs(w) <= 1e-7 || Math.abs(h) <= 1e-7) return;
      double d2 = this.eye.distanceToSqr(o);
      double close = Math.max(0.21, Math.max(Math.abs(w), Math.abs(h)) * 0.88);
      if (d2 < close * close * 2.0) {
         opacity *= Math.clamp((d2 / (close * close) - 0.14) / 1.86, 0.0, 1.0);
         if (opacity < 0.008) {
            return;
         }
      }

      Vec3 n = this.eye.subtract(o).normalize();
      Vec3 x = side(n);
      Vec3 y = x.cross(n);
      // The original smoke frames touch all four edges. A softer halo and
      // the inset flecks keep drifting wisps round even at close range.
      if (tile >= SMOKE && tile < SMOKE + 4) {
         if (Math.max(w, h) > .28 && d2 < 784) {
            quad(GLOW, o, radial(x, y, turn, 1.5*w), radial(x, y, turn + Math.PI / 2, 1.5*h), tint, opacity);
         }
         tile += MOTE - SMOKE;
         opacity *= .74;
      }
      this.quad(tile, o, radial(x, y, turn, w), radial(x, y, turn + (Math.PI / 2), h), tint, opacity);
   }

   void star(Vec3 p, double r, int c) {
      this.sight(1, p, r * 1.84, r * 1.84, 0.0, c, 0.89);
      this.sight(3, p, r * 0.87, r, 0.0, c, 0.95);
      this.sight(17, p, r * 0.35, r * 0.35, 0.0, 16777215, 0.98);
   }

   /** 16px spark and mote frames from the shared 4x nearest-neighbour atlas. */
   void dust(Vec3 at, double size, int color, double opacity, double t, int seed) {
      boolean spark = seed % 4 == 0;
      if (spark) sight(GLOW, at, 3 * size, 3 * size, 0, color, .46 * opacity);
      double r = spark ? size : size * .44;
      sight(spark ? SPARK : MOTE + frame(t, seed), at, r, r, 0, color, opacity);
   }

   void band(int tile, Vec3 a, Vec3 b, double w, int color, double alpha) {
      Vec3 dir = b.subtract(a);
      if (dir.lengthSqr() < 1.0E-12 || w <= 1.0E-6) return;
      Vec3 normal = dir.cross(this.eye.subtract(a));
      if (normal.lengthSqr() < 1.0E-9) {
         normal = side(dir.normalize());
      }

      Vec3 v = normal.normalize().scale(w * 0.5);
      this.tex(tile, a.add(v), b.add(v), b.subtract(v), a.subtract(v), color, alpha);
   }

   void line(Vec3 a, Vec3 b, double w, int c, double alpha) {
      this.band(0, a, b, w, c, alpha);
   }

   void glow(Vec3 a, Vec3 b, double w, int c, double alpha) {
      this.line(a, b, w * 3.3, c, alpha * 0.12);
      this.line(a, b, w * 1.47, c, alpha * 0.63);
      this.line(a, b, w, c, alpha);
      this.line(a, b, w * 0.45, 16777215, alpha);
   }

   void wheel(int tile, Vec3 center, Vec3 x, Vec3 y, double r, double turn, int c, double alpha) {
      this.quad(tile, center, radial(x, y, turn, r), radial(x, y, turn + (Math.PI / 2), r), c, alpha);
   }

   void seal(Vec3 at, Vec3 n, double r, double t, int c, int glyph, double alpha) {
      Vec3 x = side(n);
      Vec3 y = x.cross(n);
      double turn = Math.floor(t * 0.5) * Math.PI / 40.0;
      this.wheel(1, at, x, y, r * 1.34, 0.0, c, 0.33 * alpha);
      this.wheel(8, at, x, y, r, turn, c, alpha);
      this.wheel(glyph, at, x, y, r * 0.725, -turn, c, alpha);

      for (int i = 0; i < 4; i++) {
         this.star(at.add(radial(x, y, turn + (double)i * (Math.PI * 2) / 4.0, r * 0.91)), r * 0.096, 15203583);
      }
   }

   /** Uneven fan of coplanar triangles. The upper silhouette is independent
    * of the base so rising strata can lean forward without a cuboid wall. */
   void slate(Vec3 base, Vec3 side, Vec3 rise, int seed, int color, double alpha) {
      if (remaining <= 0 || rise.lengthSqr() < 1e-8 || alpha * fade < .008) return;
      Vec3 left = base.subtract(side.scale(.83 + .17 * noise(seed)));
      Vec3 right = base.add(side.scale(.73 + .18 * noise(seed + 1)));
      Vec3 ridge = base.add(rise).add(side.scale(.54 * noise(seed + 3) - .25));
      Vec3 shoulder = left.add(rise.scale(.55 + .33 * noise(seed + 4))).add(side.scale(.21));
      Vec3 spur = right.add(rise.scale(.37 + .4 * noise(seed + 5))).subtract(side.scale(.05));
      Vec3 seam = base.add(rise.scale(.14)).add(side.scale(.17));
      tex(STONE, left, shoulder, ridge, seam, shade(color, .86), alpha);
      tex(STONE, seam, ridge, spur, right, shade(color, .63), alpha);
      tex(STONE, left, seam, right, left, shade(color, .72), alpha);
      line(shoulder, ridge, .021, blend(color, IVORY, .44), alpha);
      line(ridge, spur, .014, color, .73 * alpha);
   }

   /** A single flat, irregular disc. Changing facet brightness gives it weight. */
   void boulder(Vec3 center, double radius, double angle, int color, double alpha) {
      if (remaining <= 0 || radius < .001 || alpha * fade < .008) return;
      Vec3 normal = eye.subtract(center);
      if (normal.lengthSqr() < radius * radius) return;
      normal = normal.normalize();
      Vec3 right = side(normal), up = right.cross(normal);
      Vec3 pivot = center.add(right.scale(-.17 * radius)).add(up.scale(.22 * radius));
      Vec3 previous = null;
      int count = center.distanceToSqr(eye) > 576 ? 6 : 8;
      for (int i = 0; i <= count && remaining > 0; ++i) {
         double a = angle + TAU * i / count;
         Vec3 point = center.add(radial(right, up, a, radius * (.82 + .21 * noise(i % count))));
         if (previous != null) {
            double brightness = .83 + .28 * Math.sin(a - Math.PI / count) + .13 * noise(i);
            tex(STONE, pivot, previous, point, pivot, shade(color, brightness), alpha);
            if (brightness > 1.03) line(previous, point, radius * .036, blend(color, IVORY, .55), alpha);
         }
         previous = point;
      }
   }

   void spray(Vec3 p, int tile, int c, double r, double t, double life, int count) {
      double k = Math.min(1.0, t / life);
      double f = 1.0 - Math.pow(1.0 - k, 2.5);

      for (int i = 0; i < count; i++) {
         Vec3 dir = radial(X, Z, 2.4 * (double)i, r * (0.5 + 0.5 * noise(i)) * f);
         Vec3 at = p.add(dir).add(0.0, r * k * (noise(i + 35) * 2.5 + 0.78 - 2.0 * k), 0.0);
         double w = 0.043 + r * 0.057 * noise(i + 14);
         this.sight(tile, at, w, w * (0.6 + 0.35 * Math.cos((double)i + t * 0.41)), (double)i + t * 0.14, i % 4 == 0 ? 16774875 : c, (1.0 - k) * 1.6);
      }
   }

   static final int INK = 0x414456;
   static final int SHADOW = 0xBDB7CD;
   static final int PEARL = 0xF6FBFF;
   static final int SKIRT = 0xF4EFEF;
   static double sat(double f) {
      return Math.max(0, Math.min(1, f));
   }

   static double ease(double f) {
      f = sat(f);
      return f * f * (3 - 2 * f);
   }

   static int blend(int a, int b, double k) {
      double j = 1 - k;
      return ((int)((a >> 16 & 255) * j + (b >> 16 & 255) * k) << 16)
           | ((int)((a >> 8 & 255) * j + (b >> 8 & 255) * k) << 8)
           | (int)((a & 255) * j + (b & 255) * k);
   }

   void circle(Vec3 o, Vec3 x, Vec3 y, double radius, int count, double turn, double width, int tint, double alpha, double fill) {
      Vec3 a = o.add(radial(x, y, turn, radius));

      for (int i = 1; i <= count; i++) {
         Vec3 b = o.add(radial(x, y, turn + (Math.PI * 2) * (double)i / (double)count, radius));
         if (fill > 0.0) {
            this.face(o, a, b, o, tint, fill);
         }

         if (alpha > 0.0) {
            this.line(a, b, width, tint, alpha);
         }

         a = b;
      }
   }

   void petal(Vec3 o, Vec3 x, Vec3 y, double r, int color, double opacity) {
      Vec3 across = x.scale(r * 0.42);
      Vec3 up = y.scale(r);
      this.face(o.subtract(up), o.add(across), o.add(up), o.subtract(across), color, opacity);
      this.face(o.subtract(up), o.add(across), o.add(up), o, PEARL, opacity * 0.48);
   }

   void star(Vec3 o, Vec3 x, Vec3 y, double r, int color) {
      this.petal(o, x, y, r, color, 0.95);
      this.petal(o, y, x, r * 0.82, color, 0.85);
      this.petal(o, x, y, r * 0.56, 0xFFFFFF, 0.95);
   }

   void arc(Vec3 o, Vec3 x, Vec3 y, double r, double start, double sweep,
            int steps, double w, int color, double alpha) {
      if (Math.abs(sweep) < .001 || remaining <= 0) return;
      Vec3 a = o.add(radial(x, y, start, r));
      for (int i = 1; i <= steps; ++i) {
         Vec3 b = o.add(radial(x, y, start + sweep * i / steps, r));
         line(a, b, w, color, alpha);
         a = b;
      }
   }

   /** A small strip, drawn back to front (edge, local colour, then highlight).
    * Central differences keep adjoining quads welded even when a shot turns. */
   final class Stroke {
      final Vec3[] points = new Vec3[65];
      final Vec3[] sides = new Vec3[65];
      final double[] width = new double[65];
      int count;

      void reset() { count = 0; }
      void append(Vec3 p, double w) {
         if (count == points.length) return;
         if (count > 0 && p.distanceToSqr(points[count - 1]) < 1e-10) return;
         points[count] = p;
         width[count++] = w;
      }

      void prepare() {
         for (int i = 0; i < count; i++) {
            Vec3 axis = points[Math.min(i + 1, count - 1)].subtract(points[Math.max(0, i - 1)]);
            Vec3 v = axis.cross(eye.subtract(points[i]));
            if (v.lengthSqr() < 1e-8) v = i > 0 ? sides[i - 1] : side(axis.normalize());
            if (i > 0 && v.dot(sides[i - 1]) < 0) v = v.scale(-1);
            sides[i] = v.normalize();
         }
      }

      void band(double lo, double hi, int color, double opacity) {
         if (count < 2 || remaining <= 0 || opacity * fade < .004) return;
         Vec3 a = points[0].add(sides[0].scale(width[0] * lo));
         Vec3 b = points[0].add(sides[0].scale(width[0] * hi));
         for (int i = 1; i < count && remaining > 0; ++i) {
            Vec3 c = points[i].add(sides[i].scale(width[i] * lo));
            Vec3 d = points[i].add(sides[i].scale(width[i] * hi));
            face(a, c, d, b, color, opacity);
            a = c;
            b = d;
         }
      }

      void light(int edge, int shell, int core, double alpha) {
         prepare();
         band(-.94, .94, shell, .12 * alpha);
         band(-.65, .65, edge, .86 * alpha);
         band(-.55, .55, shell, alpha);
         band(-.31, .37, core, alpha);
      }

      /** A translucent strand with a wider halo and narrow reflected highlight. */
      void ribbon(int tint, int highlight, double alpha) {
         prepare();
         band(-1.65, 1.65, tint, .12 * alpha);
         band(-.58, .58, tint, .77 * alpha);
         band(-.33, .22, highlight, .96 * alpha);
      }
   }

   final Stroke stroke = new Stroke();
}
