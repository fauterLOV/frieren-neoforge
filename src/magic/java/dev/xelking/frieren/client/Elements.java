package dev.xelking.frieren.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import org.joml.Matrix4f;

class Elements extends Wards {
   Elements(BufferBuilder b, Matrix4f pose, Vec3 eye) {
      super(b, pose, eye);
   }

   /** Flight follows the actual entity samples, including homing and delayed volleys.
    * A removed entity only leaves a dying trail. Contact comes in a separate packet. */
   void projectile(String id, Vec3 head, Vec3 velocity, Vec3[] history, Vec3 origin, double t, double decay, double scale) {
      boolean ice = id.equals("nephtear"), rock = id.equals("doragatte"), orb = id.equals("orb");
      boolean arrow = id.equals("catastravia"), spear = id.equals("spears");
      int color = ice ? 0x7CCEFF : rock ? 0x998C79 : orb ? 0xFF637E : arrow || spear ? 0xFFD244 : 0x91E7FF;
      boolean light = !ice && !rock && !orb;
      double size = (arrow ? .155 : spear ? .123 : .093) * scale;
      Vec3 last = head;
      stroke.reset();
      if (light) stroke.append(head, size);
      for (int i = 1; i < history.length && history[i] != null && remaining > 0; i++) {
         Vec3 at = history[i];
         boolean atSource = origin != null && at.distanceToSqr(eye) < 2.3;
         if (atSource) {
            if (last.distanceToSqr(eye) < 2.3) break;
            at = origin;
         }
         double k = 1 - (double)i / history.length;
         if (at.distanceToSqr(last) >= .001) {
            if (light) {
               stroke.append(at, size * k * (atSource ? .52 : 1));
               if (arrow && i % 2 == 0) dust(at, .16 * k * scale, IVORY, k, t, 0);
            } else if (orb) {
               sight(GLOW, at, .41*k*scale, .41*k*scale, 0, color, .68 * k);
               dust(at, .08*k*scale, 0xFFB3BA, .67*k, t, i);
            } else {
               double w = (rock ? .18 : .086) * k * scale;
               if (ice) line(last, at, .067 * k * scale, color, k * .62);
               else sight(SMOKE + frame(t, i), at, 1.9*w, w, .44*i, color, .42*k);
               Vec3 speck = at.add(.14 * Math.sin(i), .17 * Math.cos(i*3), .13 * Math.sin(i*4));
               sight(SHARD, speck, w * .5, w, i + t*.16, ice ? ICE : color, k);
            }
            last = at;
         }
         if (atSource) break;
      }
      if (light) stroke.light(arrow || spear ? 0xB47436 : 0x4876BC, color, PEARL, .92);
      if (decay >= 0) {
         if (orb) spray(head, SPARK, color, .72 * scale, 5 * decay, 5, 9);
         return;
      }
      Vec3 direction = velocity.normalize();
      if (direction.lengthSqr() < .1) direction = head.subtract(last).normalize();
      if (direction.lengthSqr() < .1) direction = Z;
      if (ice) {
         Prisms.crystal(this, head, direction, 2.05 * scale, .21 + t * Math.PI / 15, .95);
      } else if (rock) {
         boulder(head, .36 * scale, t * .12, 0xABAAA6, 1);
      } else if (orb) {
         sight(GLOW, head, 1.16 * scale, 1.16 * scale, 0, color, .95);
         sight(BALL, head, .36 * scale, .36 * scale, 0, 0xFF9C9B, .98);
         sight(SPARK, head.add(0, .13 * scale, 0), .08 * scale, .08 * scale, 0, PEARL, .97);
      } else if (spear) {
         Vec3 tail = head.subtract(direction.scale(1.56));
         stroke.reset();
         stroke.append(tail, .034 * scale);
         stroke.append(tail.lerp(head, .75), .18 * scale);
         stroke.append(head, 0);
         stroke.light(0xB17027, GOLD, PEARL, 1);
         star(head, .23 * scale, IVORY);
      } else {
         star(head, (arrow ? .51 : .19) * scale, arrow ? IVORY : ICE);
      }
   }

   /** H17. The same two-sided disc turns once through pi around a fixed
    * oblique axis. Its centre follows the server's endpoints under gravity. */
   void flip(Vec3 a, Vec3 b, double r, double pct) {
      Vec3 along = b.subtract(a).multiply(1, 0, 1).normalize();
      if (along.lengthSqr() < .01) along = Z;
      Vec3 hinge = side(along).scale(.6).add(along.scale(.8));
      double u = sat(pct);
      Vec3 normal = radial(UP, hinge.cross(UP), Math.PI * u, 1);
      Vec3 tangent = normal.cross(hinge);
      Vec3 center = a.lerp(b, u).add(0, 4 * 1.24 * u * (1 - u), 0);
      double facing = normal.dot(eye.subtract(center).normalize());
      quad(61, center, hinge.scale(r), tangent.scale(r), blend(0xFFD38D, WHITE, ease(.5 + 2 * facing)), 1);
      double start = Math.atan2(along.dot(tangent), along.dot(hinge));
      arc(center, hinge, tangent, .84 * r, start, Math.PI, 10, r * .055, IVORY, .97);
      arc(center, hinge, tangent, .84 * r, start + Math.PI, Math.PI, 10, r * .048, 0xE9A34B, .91);
      for (int i = 1; i <= 8; i++) {
         double v = u - .029 * i;
         if (v <= 0) break;
         Vec3 crumb = a.lerp(b, v).add(0, 4 * 1.24 * v * (1 - v) - i * i * .0021, 0)
               .add(hinge.scale(r * (.65 + .44 * noise(i))));
         dust(crumb, .028 + .028 * noise(14 - i), i % 3 == 0 ? IVORY : GOLD, 1 - .093 * i, u * 19, i);
      }
   }

   /** H18. A sample is sent every tick and lives for three. Only the newest
    * interval owns the paper, while the two older intervals carry its wake. */
   void plane(Vec3 a, Vec3 b, double r, double t, int c) {
      Vec3 forward = b.subtract(a).normalize();
      if (forward.lengthSqr() < .01) return;
      Vec3 x = side(forward), up = x.cross(forward);
      Vec3 p = a.lerp(b, sat(t));
      if (t < 1 && eye.distanceToSqr(p) > .78) {
         Vec3 nose = p.add(forward.scale(1.65 * r));
         Vec3 tail = p.subtract(forward.scale(.98 * r));
         Vec3 keel = tail.add(forward.scale(.27 * r)).subtract(up.scale(.34 * r));
         for (int s = -1; s <= 1; s += 2) {
            Vec3 wing = tail.add(x.scale(1.16 * s * r)).add(up.scale(.24 * r));
            Vec3 fold = tail.add(x.scale(.13 * s * r));
            face(nose, wing, fold, nose, s < 0 ? PEARL : c, 1);
            face(nose, fold, keel, nose, s < 0 ? 0xB3C4DA : 0xD0DBE9, 1);
            line(wing, nose, .034 * r, WHITE, .96);
            line(wing, fold, .026 * r, 0x8596AE, .77);
         }
         line(keel, nose, .047 * r, 0x657B98, .95);
         sight(SPARK, nose, r * .17, r * .17, 0, WHITE, .94);
      }
      double gap = .94 * r / Math.max(.01, b.distanceTo(a));
      for (int i = 0; i < 3; i++) {
         double f = (i + .5) / 3;
         double age = t - f;
         if (age <= gap) continue;
         double w = r * (.11 - .021 * age);
         sight(BALL, a.lerp(b, f), w, w, 0, PEARL, .96);
      }
   }

   void rock(Vec3 a, Vec3 b, double r, double t, double pct, int c, boolean column) {
      double f = column ? sat(t) : pct;
      Vec3 at = a.lerp(b, f);
      if (!column || t < 1) {
         boulder(at, r * .59, (at.x + at.z) * .35, c, .99);
         if (!column) band(FLARE + frame(t, 0), a.lerp(b, Math.max(0, f - .42)), at, .18, 0xDCCCB2, .64);
      }
      for (int i = 0; i < (column ? 12 : 4); i++) {
         double u = noise(i);
         if (u > f) continue;
         double age = column ? t - u : pct - u;
         Vec3 p = a.lerp(b, u).add(radial(X, Z, i * 2.4, r * (.29 + age * .21))).add(0, r * .17 - .078 * age * age, 0);
         double w = r * (.32 + .31 * u);
         if (i % 3 == 0) sight(SHARD, p, w * .13, w * .31, i + age * .21, c, .95);
         else sight(SMOKE + frame(t, i), p, w, .71 * w, i, 0xD6BC99, .58);
      }
   }

   void blade(Vec3 a, Vec3 look, double t, int c) {
      Vec3 x = side(look);
      Vec3 base = a.add(x.scale(.74)).add(0, 1.04 + .08 * Math.cos(t * .11), 0);
      Vec3 axis = look.scale(.47).add(x.scale(.26)).add(0, .87, 0).normalize();
      for (int s = -1; s <= 1; s += 2) {
         stroke.reset();
         for (int i = 0; i <= 6; i++) {
            double u = i / 6.0;
            Vec3 p = base.add(axis.scale((u - .69) * .72)).add(x.scale(s * (.16 + .06 * Math.sin(i + t * .14)) * (1 - u)));
            stroke.append(p, .026 + .118 * Math.sin(Math.PI * u));
         }
         stroke.ribbon(0x342746, 0x57425F, .96);
      }
      Vec3 tip = base.add(axis.scale(1.27)).add(x.scale(.13));
      stroke.reset();
      stroke.append(base, .11);
      stroke.append(base.add(axis.scale(.24)), .31);
      stroke.append(base.add(axis.scale(.91)).add(x.scale(.05)), .244);
      stroke.append(tip, 0);
      stroke.prepare();
      stroke.band(-.69, .73, GOLD, .16);
      stroke.band(-.54, .61, 0xB66620, 1);
      stroke.band(-.43, .55, c, 1);
      stroke.band(.12, .55, IVORY, 1);
      stroke.band(.44, .61, WHITE, 1);
      star(tip, .12, IVORY);
   }

   void thread(Vec3 a, Vec3 b, double r, int c, double t, double pct) {
      double length = a.distanceTo(b);
      if (length < .001) return;
      Vec3 dir = b.subtract(a).normalize(), x = side(dir), y = x.cross(dir);
      double span = Math.min(1, length * .35);
      if (c == 16028324) { // Drat's wire is taut except for the two loops at its end.
         line(a, b, r * .47, 0x865D9E, .71);
         line(a, b, r * .22, 0xEEBDFF, .96);
         for (int i = 0; i < 2; i++) {
            double u = .24 + i * .42 + .09 * pct;
            line(a.lerp(b, u), a.lerp(b, u + Math.min(.065, .36 / length)), .021, WHITE, .99);
            double height = (.23 - i * .054) * span * (.82 + .18 * ease(t * .27));
            Vec3 tilt = y.add(x.scale(.37 - .62 * i));
            arc(b.add(tilt.scale(height)), x.scale(.51), tilt, height, -.5 * Math.PI, TAU, 14, .014, 0xEBBDFF, .98);
         }
      } else if (c == 14704472) { // The whip's first quarter stays straight.
         stroke.reset();
         for (int i = 0; i <= 26; i++) {
            double u = i / 26.0;
            double wave = Math.sin(2 * TAU * u - t * .37) * ease((u - .21) * 6) * Math.sin(Math.PI * u);
            Vec3 p = a.lerp(b, u).add(y.scale(.82 * span * wave)).add(x.scale(.41 * span * wave));
            stroke.append(p, r * (.26 + .21 * (1 - u)));
         }
         stroke.ribbon(0x71C7FF, WHITE, 1);
         Vec3 rise = x.scale(.42).add(y.scale(.93));
         double size = (.24 - .09 * pct) * span;
         arc(b.add(rise.scale(size)), x.scale(.48), rise, size, -.5 * Math.PI, TAU, 14, .023, 0x87DBFF, .94);
         sight(BALL, b, .048, .081, .3, ICE, 1);
         for (int i = 0; i < 2; i++) {
            Vec3 end = b.add(x.scale(.12 + i * .085));
            line(end.subtract(y.scale(.13 + i * .07)), end.add(y.scale(.06)), .018, PEARL, .88);
         }
      } else if (c == 14331749) { // Two twisted fibres and a hooked loop.
         int steps = Math.clamp((int)(length * 5.4), 12, 45);
         for (int s = -1; s <= 1; s += 2) {
            stroke.reset();
            for (int i = 0; i <= steps; i++) {
               double u = (double)i / steps;
               double turn = i * 1.13 + .12 * t;
               stroke.append(a.lerp(b, u).add(radial(x, y, turn, r * .27 * s)), .66 * r);
            }
            stroke.prepare();
            stroke.band(-.68, .68, s < 0 ? 0x9D653A : c, 1);
            stroke.band(-.38, .08, s < 0 ? GOLD : IVORY, .84);
         }
         Vec3 corner = b.add(y.scale(.25 * span)), bend = corner.add(x.scale(.25 * span));
         line(b, corner, r, c, 1);
         line(corner, bend, r, c, 1);
         arc(bend.subtract(y.scale(.12*span)), x, y, .12 * span, Math.PI * .5, -Math.PI, 8, r, GOLD, .95);
         line(bend.subtract(y.scale(.24 * span)), b, r, GOLD, .97);
         for (int i = 0; i < 6; i++) dust(a.lerp(b, (i + .32 * t) % 6 / 6), .093, GOLD, .98, t, 0);
      } else if (c == 15649698) {
         glow(a, b, r * .95, c, .91);
         for (int i = 0; i < 3; i++) arc(a, X, Z, .19 + .081 * i + .56 * pct, i * 2.4, 2.4, 9, .022, ICE, .86);
         for (int i = 0; i < 10; i++) {
            double f = noise(i) * .67;
            Vec3 at = a.lerp(b, f).add(x.scale(.34 * Math.sin(i * 2.4))).add(0, -.38 * pct * pct, 0);
            sight(EMBER, at, .038, .079, .21 * i, 0x8CD6F1, .9);
         }
      } else {
         Currents.beam(this, a, b, r, c, t, pct, false, true);
         for (int i = 0; i < 4; i++) dust(a.lerp(b, (i + t * .18) % 4 / 4), 1.69 * r, IVORY, .92, t, 0);
      }
   }

   void flash(Vec3 a, Vec3 b, double r, int c, double t, double pct, boolean dark) {
      double length = b.distanceTo(a);
      if (length < .001) return;
      Vec3 dir = b.subtract(a).normalize();
      Vec3 x = side(dir), y = x.cross(dir);
      double w = r * (1 - pct * .74);
      Currents.beam(this, a, b, r, c, t, pct, dark, false);
      int count = Math.clamp((int)(length * 1.52), 4, 36);
      for (int i = 0; i < count && remaining > 0; i++) {
         double f = (i + .42 * t) % count / count;
         double u = i * 2.4 + .11 * t;
         Vec3 center = stroke.points[Math.min(stroke.count - 1, (int)(f * stroke.count))];
         Vec3 p = center.add(radial(x, y, u, w * (.7 + noise(i) * 1.1)));
         double span = Math.min(length * (1 - f), dark ? .7 : .37 + noise(-i));
         if (dark) {
            band(ARC + frame(t, i), p, p.add(dir.scale(span)), w * .64, 0xECC1FF, .89);
            sight(SHARD, p, w * .12, w * .21, u, 0x2B0F51, .93);
         } else {
            line(p, p.add(dir.scale(span)), .028, ICE, .93);
            if (i % 5 == 0) dust(p, .12, ICE, .94, t, 0);
         }
      }
      if (eye.distanceToSqr(a) > 1.15) star(a, r * 2.7, c);
      spray(b, dark ? CHIP : SHARD, c, 1.22, t, 13, 19);
   }

   void lightning(Vec3 a, Vec3 b, double r, int c, double t, boolean thunder) {
      double length = b.distanceTo(a);
      if (length < .06) return;
      Vec3 dir = b.subtract(a).normalize();
      Vec3 x = side(dir), y = x.cross(dir);
      if (eye.distanceToSqr(a) < .35) a = a.add(dir.scale(Math.min(.9, length * .44)));
      boolean near = Math.min(eye.distanceToSqr(a), eye.distanceToSqr(b)) < 784;
      int phase = (int)Math.floor(b.x * 7 + b.z * 41);
      int shimmer = (int)Math.floor(t / 2.15) * 47;
      int steps = Math.clamp((int)(length * 2.6), 6, near ? 60 : 34);
      double pulse = .64 + .22 * Math.abs(Math.cos(t * 1.63)) + .53 * Math.exp(-1.1 * (t - 4) * (t - 4));
      double amplitude = Math.min(.53, length * .078);
      stroke.reset();
      stroke.append(a, r * .41 * pulse);
      for (int i = 1; i <= steps && remaining > 0; i++) {
         double k = (double)i / steps;
         int seg = i / 4;
         Vec3 turn = radial(x, y, TAU * noise(phase + seg), .9)
               .lerp(radial(x, y, TAU * noise(phase + seg + 1), .9), i % 4 * .25);
         Vec3 offset = turn.add(radial(x, y, TAU * noise(phase + shimmer + 73 + i), .21 + noise(i + 92) * .24));
         Vec3 p = i == steps ? b : a.lerp(b, k).add(offset.scale(amplitude * Math.min(1, Math.sin(Math.PI * k) * 3.3)));
         double w = r * (.31 + .27 * noise(phase + 99 + i)) * pulse;
         stroke.append(p, w);
         if (i % (near ? 5 : 8) == 2 && i < steps - 1) {
            Vec3 branch = radial(x, y, TAU * noise(i + phase + 14), 1);
            Vec3 q = p;
            int n = (near ? 4 : 2) + (int)(noise(phase - i) * 3);
            for (int j = 1; j <= n; j++) {
               double f = (double)j / n;
               Vec3 next = q.add(branch.scale(.08 + noise(i - j) * .174)).add(dir.scale(.09 + noise(j) * .14))
                     .add(radial(x, y, noise(phase + i + j) * TAU, .16));
               double width = w * (.49 - .37 * f);
               line(q, next, width * 2.16, c, .58);
               line(q, next, width, ICE, 1 - f * .32);
               if (near && j == 3) {
                  Vec3 fork = next.add(branch.scale(.17)).add(dir.scale(-.21));
                  line(next, fork, width * .76, c, .89);
                  line(fork, fork.add(radial(x, y, j + phase, .28)), width * .53, PEARL, .72);
               }
               q = next;
            }
            dust(q, .062, c, .83, t, 0);
         }
      }
      stroke.prepare();
      stroke.band(-2.4, 2.4, thunder ? 0x7236CA : c, thunder ? .23 : .16);
      stroke.band(-1.23, 1.23, thunder ? 0xB462FA : c, thunder ? .57 : .37);
      stroke.band(-.61, .61, thunder ? 0xEAA7FF : c, .96);
      double core = thunder ? .43 : .29;
      stroke.band(-core, core, PEARL, 1);
      star(b, .42 * pulse, thunder ? 0xF6C3FF : ICE);
      spray(b, SHARD, c, .73, t, 15, 12);
   }

   void cut(Vec3 a, Vec3 b, double r, int c, double t, double pct, String kind) {
      Vec3 forward = b.subtract(a).normalize();
      double length = Math.min(r, b.distanceTo(a));
      if (length < .02) return;
      Vec3 x = side(forward), y = forward.cross(x);
      Vec3 axis = radial(x, y, kind.equals("backslash") ? -.44 : .28, 1);
      if (kind.equals("cut")) {
         Vec3 at = a.add(forward.scale(length * .74)).add(0, -.25, 0);
         Vec3 u = at.subtract(axis.scale(length * .78));
         Vec3 v = at.add(axis.scale(length * .78));
         double reach = sat((t + .19) * .53);
         for (int j = 0; j < 2; j++) {
            double start = j == 0 ? 0 : .54;
            double end = j == 0 ? Math.min(reach, .49) : reach;
            if (end <= start) continue;
            Vec3 l = u.lerp(v, start), h = u.lerp(v, end);
            band(FLARE + frame(t, 1), l, h, .12 * (1 - pct), c, .92);
            line(l, h, .027 * (1 - pct), WHITE, .97);
         }
         if (reach >= .49) {
            Vec3 notch = u.lerp(v, .49);
            for (int j = 0; j < 8; j++) {
               Vec3 p = notch.add(radial(x, y, j * 2.4, pct * (.19 + .46 * noise(j))));
               dust(p, .093 * (1 - pct), GOLD, .96, t, j);
            }
         }
         star(u.lerp(v, reach), .23 * (1 - pct), PEARL);
      } else {
         stroke.reset();
         for (int i = 0; i <= 20; i++) {
            double u = i / 20.0;
            Vec3 p = a.add(radial(forward, axis, (u - .5) * 2.04 + (pct - .5) * .32, length * (.73 + .27 * pct)));
            stroke.append(p, .17 * Math.sin(u * Math.PI));
         }
         stroke.light(0x656879, c, PEARL, .98);
         if (r > 5 || c == 16766301) {
            Vec3 p = stroke.points[16];
            for (int i = 0; i < 9; i++) {
               Vec3 spark = p.add(radial(x, y, 2.4 * i, (.2 + noise(i) * .75) * pct));
               dust(spark, .096, GOLD, .92, t, i);
            }
         }
      }
   }

   void gust(Vec3 a, Vec3 b, Vec3 x, Vec3 y, double r, double t, double pct) {
      Vec3 dir = b.subtract(a).normalize();
      for (int j = 0; j < 3; j++) {
         double v = sat(.14 + .67 * pct + .15 * (j - 1));
         Vec3 center = a.lerp(b, v);
         Vec3 axis = radial(x, y, j * .56 + t * .038, 1);
         stroke.reset();
         for (int i = 0; i <= 17; i++) {
            double u = i / 17.0;
            Vec3 p = center.add(radial(dir, axis, (u - .5) * 2.61, r * (1.42 + .17 * j)));
            stroke.append(p, .22 * Math.sin(u * Math.PI));
         }
         stroke.prepare();
         stroke.band(-1.1, 1.1, 0x72EEDA, .21);
         stroke.band(-.43, .76, 0xB9EFFF, .6);
         stroke.band(.48, .84, PEARL, .97);
         if (j == 2) {
            for (int i = 0; i < 8; i++) dust(stroke.points[2*i+1], .072, ICE, .86, t, i);
         }
      }
   }

   void flow(Vec3 a, Vec3 b, double r, int c, double t, double pct, String kind) {
      double length = b.distanceTo(a);
      if (length < .025) return;
      Vec3 dir = b.subtract(a).normalize();
      Vec3 x = side(dir), y = x.cross(dir);
      boolean near = Math.min(eye.distanceToSqr(a), eye.distanceToSqr(b)) < 576;
      int steps = near ? 25 : 15;
      double span = Math.min(1, length * .27);
      if (kind.equals("stream") && c == 11010022) {
         gust(a, b, x, y, r, t, pct);
         return;
      }
      if (kind.equals("stream") && c == 7326967) {
         Currents.breaker(this, a, b, r, t, pct);
         return;
      }
      if (kind.equals("petals")) {
         int count = near ? 37 : 21;
         for (int i = 0; i < count && remaining > 0; i++) {
            double f = (noise(i) + .83 * pct) % 1;
            double turn = i * 2.4 + f * 2.1 - t * .095;
            Vec3 outward = radial(x, y, turn, 1);
            Vec3 center = a.lerp(b, f).add(outward.scale(r * Math.sqrt(f) * (.33 + noise(i + 27))));
            double steel = ease((f - .06) * 2.4);
            double width = .071 + .067 * noise(i - 20);
            double alpha = Math.min(1, Math.min(f, 1 - f) * 13);
            int petal = blend(0x649DE4, 0x415376, steel);
            Vec3 edge = radial(x, y, turn + .72, width);
            double half = Math.min(length * Math.min(f, 1-f), width * (1.27 + steel * 2.85));
            Vec3 tip = center.add(dir.scale(half));
            Vec3 tail = center.subtract(dir.scale(half * .68));
            if (steel < .93) sight(PETAL, tail, width, width * 1.23, turn, 0x87BBEE, alpha);
            face(tail, center.add(edge), tip, center.subtract(edge), petal, alpha);
            face(tail, center.add(edge), tip, center, 0xB3D4EE, .82 * alpha);
            line(center.add(edge), tip, .02, PEARL, .96 * alpha);
            if (i == 0) {
               for (int j = 0; j < 6; j++) {
                  Vec3 spark = tip.add(radial(x, y, j * 2.4, .15 + .21 * noise(j))).subtract(dir.scale(.37 * noise(4-j)));
                  dust(spark, .093, GOLD, .94, t, j);
               }
            }
         }
      } else if (kind.equals("blood")) {
         for (int s = -1; s <= 1; s += 2) {
            stroke.reset();
            for (int i = 0; i <= steps; i++) {
               double u = (double)i / steps;
               double wave = Math.sin(u * Math.PI);
               double turn = .21 + u * 3.17 - .083 * t;
               double girth = r * (1 + .32 * Math.sin(3 * turn + s)) * (.83 + 1.42 * wave);
               if (s < 0) girth *= 1 - ease((u - .78) * 4.6);
               double drift = .71 * wave + .11 * Math.sin(u * 16 - .54 * t) * wave;
               Vec3 p = a.lerp(b, u).add(radial(x, y, turn, s * span * drift));
               stroke.append(p, girth);
            }
            stroke.prepare();
            stroke.band(-.79, .79, 0x310D1B, .98);
            stroke.band(-.55, .52, 0x6C1126, .99);
            stroke.band(-.07, .43, c, .97);
            stroke.band(.23, .31, 0xF25D69, .88);
         }
         Vec3 mark = b.add(0, -.071 - pct * pct * .42, 0);
         sight(BALL, mark, .138, .14, 0, 0xB92641, 1);
         sight(SPARK, mark.add(0, .073, 0), .046, .033, .7, 0xFFCDBA, 1);
      } else {
         // A single connected sheet from tail to crest. The lip curls down at the target.
         stroke.reset();
         for (int i = 0; i <= steps; i++) {
            double u = (double)i / steps;
            double wave = Math.sin(Math.PI * u);
            double swell = u * u * wave * 3.36;
            double w = r * (.07 + .54 * swell + .081 * wave) * span;
            Vec3 p = a.lerp(b, u).add(y.scale(r * span * (.86 * swell - .23 * wave)))
                 .add(x.scale(.24 * r * wave * Math.cos(6 * u - t * .25)));
            stroke.append(p, w);
            if (i > 0 && i < steps && wave > .24) {
               Vec3 crest = p.add(y.scale(.57 * w));
               sight(SWIRL + frame(t, i), crest, .43 * w, .21 * w, i * .11, ICE, .78);
               Vec3 drop = crest.add(x.scale((noise(i) - .5) * r)).add(y.scale(.57 * noise(34-i)));
               sight(EMBER, drop, .045, .13, i * .19, ICE, .83);
            }
         }
         stroke.prepare();
         stroke.band(-.72, .74, 0x477DA5, .61);
         stroke.band(-.59, .49, 0x295D99, .79);
         stroke.band(-.41, .62, c, .77);
         stroke.band(.39, .69, 0xB7EDFF, .89);
         stroke.band(.55, .64, PEARL, .91);
      }
   }

   void tornado(Vec3 base, double r, double t, boolean hot) {
      double rise = sat(t * .105 + .11);
      double height = 6.4 * rise;
      boolean near = eye.distanceToSqr(base) < 784;
      int steps = near ? 31 : 21;
      for (int j = 0; j < 3 && remaining > 0; j++) {
         boolean fire = hot && j == 2;
         stroke.reset();
         for (int i = 0; i <= steps; i++) {
            double y = (double)i / steps;
            double angle = j * TAU / 3 + t * .25 + y * 15;
            double rad = r * (.082 + .56 * Math.pow(y, 1.46)) * rise * (1 + .067 * Math.cos(17 * y + .21 * t));
            Vec3 axis = base.add(.44 * y * Math.sin(t * .12 + y * 4), y * height, .36 * y * Math.cos(t * .18 + y * 4));
            Vec3 p = axis.add(radial(X, Z, angle, rad * (fire ? 1.06 : 1)));
            double w = (.42 + .46 * y) * rise * (1 - ease((y - .87) * 7.7));
            stroke.append(p, w);
            if (i % 2 == 0 && !fire) {
               sight(SMOKE + frame(t, i + j), p, w * 1.62, w * .74, .24, 0xB4AFAC, .42);
            } else if (i % 2 != 0 && fire) {
               sight(FIRE + frame(t, i), p, .58 * w, 1.06 * w, -.34, WHITE, .93);
            }
         }
         if (fire) stroke.light(0xDC4026, 0xFF8432, 0xFFF3A3, .98);
         else stroke.ribbon(j == 0 ? 0x8D8388 : 0xAEB3B6, 0xE6E3D7, .62);
      }
      int motes = near ? 49 : 25;
      for (int i = 0; i < motes && remaining > 0; i++) {
         double k = (i * .618 + t * .023) % 1;
         double u = TAU * noise(i) + k * 6 + t * .21;
         double spread = r * (.11 + .61 * k * k + .22 * noise(24 - i)) * rise;
         Vec3 p = base.add(radial(X, Z, u, spread)).add(0, height * k, 0);
         if (i % 4 == 1) {
            double size = .09 + .15 * noise(i);
            sight(SHARD, p, .57 * size, size, u, 0x997C62, .93);
         } else if (hot && i % 2 == 0) {
            sight(EMBER, p, .076, .153, u, i % 6 == 0 ? IVORY : 0xFF7635, .92);
         } else {
            sight(SMOKE + frame(t, i), p, .39 + k * .41, .22 + .21 * k, .35, 0xCFBBA4, .65);
         }
      }
      for (int i = 0; i < (near ? 14 : 8); i++) {
         Vec3 p = base.add(radial(X, Z, i * 2.4 + t * .17, r * (.12 + .19 * noise(i)))).add(0, .31, 0);
         sight(SMOKE + frame(t, i), p, .74, .43, .04, 0xCCAD8F, .72);
      }
   }

   void flame(Vec3 a, Vec3 b, double t, double pct) {
      double w = .62 * (1 - pct) + .18;
      Vec3 d = b.subtract(a).normalize();
      if (d.lengthSqr() < .01) return;
      Vec3 x = side(d), y = x.cross(d);
      // Overlap tapered ends on the sampled helix. Neighbouring packets
      // can differ in direction, so a butt joint would expose a flat edge.
      stroke.reset();
      stroke.append(a.subtract(d.scale(.29 * w)), 0);
      stroke.append(a, .66 * w);
      stroke.append(a.lerp(b, .51).add(y.scale(.08 * w)), .87 * w);
      stroke.append(b, .76 * w);
      stroke.append(b.add(d.scale(.29 * w)), 0);
      stroke.light(0xDC3828, 0xFF8535, 0xFFF49D, .95);
      sight(GLOW, a, .91 * w, .79 * w, 0, 0xFFD573, .71);
      for (int j = 0; j < 6; j++) {
         Vec3 p = a.lerp(b, (j + .5) / 6).add(0, t * (.023 + noise(j) * .05), 0);
         Vec3 rise = radial(x, y, j * 2.4 + t * .12, w * (.31 + .59 * noise(j)));
         Vec3 ember = p.add(rise);
         Vec3 edge = rise.cross(d).scale(.34);
         face(p.add(edge), ember, p.subtract(edge), p, j % 3 == 0 ? 0xFFCD54 : 0xFF5736, .86);
         sight(EMBER, ember, .047, .113, j, 0xFFB436, 1);
      }
   }

   void twirl(Vec3 a, double r, double t, int c, String k) {
      boolean near = eye.distanceToSqr(a) < 784;
      if (k.equals("mist")) {
         double closing = 1 - ease(t * .093);
         for (int i = 0; i < (near ? 97 : 54) && remaining > 0; i++) {
            double u = noise(151 - i);
            Vec3 pos = a.add(radial(X, Z, i * 2.4 + .008 * t, r * Math.sqrt(noise(i))))
                        .add((i % 2 == 0 ? 1 : -1) * r * .48 * closing, u * 2.7, 0);
            if (eye.distanceToSqr(pos) <= 1.36) continue;
            sight(SMOKE + frame(t * .17, i), pos, 2.19, 1.18, i * .13, blend(c, 0x91B6CF, u * .47), .39);
            if (u < .24) sight(SWIRL + frame(t * .15, i), pos, 1.34, .43, .17, ICE, .27);
         }
      } else if (k.equals("wind") && c == 10192818) {
         Vec3 origin = a.add(0, 1.44, 0);
         if (eye.distanceToSqr(origin) < .54) return;
         Vec3 x = side(eye.subtract(origin).normalize());
         double span = 1.48 * r * ease((t + .5) / 7);
         for (int s = -1; s <= 1; s += 2) {
            stroke.reset();
            for (int i = 0; i <= 22; i++) {
               double u = i / 22.0;
               double wave = Math.sin(u * 11 - .24 * t) * .037;
               Vec3 p = origin.add(x.scale((2 * u - 1) * span)).add(0, wave + .079 * s * Math.sin(Math.PI * u), 0);
               stroke.append(p, .035 * Math.sin(Math.PI * u));
            }
            stroke.prepare();
            stroke.band(-4, 4, c, .17);
            stroke.band(-.68, .67, 0xCD8EFF, .95);
            stroke.band(-.18, .36, PEARL, .98);
         }
      } else {
         boolean hair = k.equals("strands");
         if (hair && eye.distanceToSqr(a.add(0, 1.54, 0)) < .58) return;
         int count = hair ? (near ? 13 : 8) : 3;
         int steps = near ? 15 : 10;
         for (int i = 0; i < count && remaining > 0; i++) {
            stroke.reset();
            for (int j = 0; j <= steps; j++) {
               double u = (double)j / steps;
               double turn = i * 2.4 + u * (hair ? 1.05 : 3.83) + t * (hair ? .022 : .18);
               double h = hair ? 1.58 - u * (.63 + .54 * noise(i)) + .34 * Math.sin(u * 6 + i + t * .14) : u * 1.86 + .1;
               Vec3 p = a.add(radial(X, Z, turn, r * (hair ? .081 + .92 * u : .88))).add(0, h, 0);
               stroke.append(p, hair ? .16 * (1 - u) : .17 * Math.sin(u * Math.PI));
            }
            stroke.prepare();
            stroke.band(-.56, .56, c, hair ? .97 : .38);
            stroke.band(.19, .42, hair ? 0x998491 : PEARL, .94);
         }
      }
   }

   void ridge(Effects.Live live, Vec3 a, Vec3 b, double r, double t, double left, int c) {
      ClientLevel world = Minecraft.getInstance().level;
      double length = a.distanceTo(b);
      if (world != null && !(length < 0.55)) {
         Vec3 d = b.subtract(a).normalize();
         Vec3 x = side(d);
         double gap = Math.min(0.96, length * 0.52);
         a = a.add(d.scale(gap));
         length -= gap;
         int count = Math.clamp((long)((int)Math.ceil(length / 0.83)), 1, 24);
         if (live.terrain == null) {
            live.terrain = new Vec3[count];

            for (int i = 0; i < count; i++) {
               Vec3 p = a.lerp(b, ((double)i + 0.66) / (double)count).add(x.scale(0.29 * Math.sin((double)i * 1.13)));
               Vec3 top = p.add(0.0, 1.27, 0.0);
               BlockHitResult floor = world.clip(new ClipContext(top, p.add(0.0, -3.0, 0.0), Block.COLLIDER, Fluid.NONE, Minecraft.getInstance().player));
               if (floor.getType() == Type.BLOCK) {
                  live.terrain[i] = floor.getLocation().add(0.0, -0.06, 0.0);
               }
            }
         }

         ridgeProfile(live.terrain, d, x, length, r, t, left, c);
      }
   }

   void ridgeProfile(Vec3[] terrain, Vec3 d, Vec3 x, double length, double r, double t, double left, int c) {
      for (int i = 0; i < terrain.length && remaining > 0; i++) {
         Vec3 p = terrain[i];
         if (p == null) continue;
         double age = t - (double)i / terrain.length * Math.min(10, length * .64);
         if (age <= 0) continue;
         double peak = (1 - Math.pow(1 - sat(age / 4.6), 3)) * sat(left * .16);
         double h = r * peak * (1.09 + .57 * noise(i) + .19 * Math.sin(2.31 * i));
         double tilt = -.16 + .32 * noise(i + 17);
         Vec3 rise = radial(UP, x, tilt, h).add(d.scale(.31 * peak));
         Vec3 across = radial(x, UP, -tilt, .53 + .19 * noise(i + 12));
         int base = shade(c, .82 + .17 * noise(i - 4));
         slate(p, across, rise, i, base, .995);
         boolean near = eye.distanceToSqr(p) < 784;
         for (int side = -1; side <= 1; side += 2) {
            int seed = 9 * i + side;
            double spur = h * (.21 + .46 * noise(seed));
            Vec3 shelf = p.add(across.scale(side * 1.09)).add(d.scale(.28 * side));
            Vec3 shoulder = x.scale(.27).add(d.scale(side * .31));
            slate(shelf, shoulder, UP.scale(spur).add(x.scale(side * spur * .25)), seed, shade(c, .83 + .2 * noise(seed + 55)), .99);
            double f = sat(age / (10 + 5 * noise(seed)));
            if (f >= 1) continue;
            Vec3 shard = shelf.add(x.scale(side * f * .94)).add(0, spur * (1 - f) + (1.24 + noise(seed + 2)) * 4 * f * (1 - f), 0);
            double w = .13 + .17 * noise(seed + 67);
            sight(SHARD, shard, w * .51, w * .91, t * .19 + i, 0xE5C89F, 1 - f * .68);
            if (!near) continue;
            double size = .48 + f * .41;
            Vec3 dust = shelf.add(x.scale(side * f)).add(0, .26 + f * .46, 0);
            sight(SMOKE + frame(age, seed), dust, size, size * .72, i * .36, 0xCAB192, .75 * Math.sin(Math.PI * f));
         }
      }
   }
}
