package dev.xelking.frieren.client;

import dev.xelking.frieren.Catalog;
import net.minecraft.world.phys.Vec3;

import static dev.xelking.frieren.client.Brush.*;
import static java.lang.Math.PI;
import static java.lang.Math.abs;
import static java.lang.Math.cos;
import static java.lang.Math.floor;
import static java.lang.Math.max;
import static java.lang.Math.min;
import static java.lang.Math.sin;
import static java.lang.Math.sqrt;

/** Combat preparations and the short discharge at the staff. Server events and
 * Spell Engine projectiles own all flight, contact and persistent world effects. */
final class BattleArts {
   private static final int SKY = 0x76DDFF, LILAC = 0xC695FF, SILVER = 0xBBD6F0,
         AMBER = 0xFFB957, CORAL = 0xFF778F, ASH = 0xC4B6A5, CHARCOAL = 0x181327;
   private static final double RELEASE_TICKS = 14; // Casting sends the same lifespan for each cast:<id>.

   private final Gathering b;
   private final Vec3 o, x, y, n;
   private final double t, f, r, age, kick;
   private final boolean detail;

   private BattleArts(Gathering ink, Vec3 origin, Vec3 normal, double time, double progress, double release) {
      b = ink;
      o = origin;
      n = normal.lengthSqr() < 1e-8 ? Z : normal.normalize();
      x = side(n);
      y = x.cross(n);
      t = time;
      f = ease(progress);
      age = sat(release) * RELEASE_TICKS;
      kick = ease(age / 5);
      Vec3 offset = origin.subtract(ink.eye);
      double d2 = offset.lengthSqr();
      detail = d2 < 400;
      // Scale around the gem, leaving a margin around the aim ray for either hand.
      double depth = offset.dot(n);
      double clearance = sqrt(max(0, d2 - depth * depth));
      double near = min(.22, max(.074, (clearance - .027) * .665));
      r = (.32 + .68 * sqrt(f)) * (near + (.68 - near) * ease((d2 - 2.4) / 6));
   }

   static boolean draw(Gathering b, String id, Vec3 at, Vec3 n, double t, double q, double release) {
      if (id == null) return false;
      Catalog.Entry spell = Catalog.BY_ID.get(id);
      if (spell == null || spell.chapter() != 'C' || id.equals("zoltraak") || id.equals("nephtear")) return false;
      if (b.remaining <= 0 || b.fade < .008) return true;
      BattleArts art = new BattleArts(b, at, n, t, q, release);
      double saved = b.fade;
      try {
         b.fade *= (.48 + .52 * ease(q * 1.75)) * (b.eye.distanceToSqr(at) < 4 ? .8 : 1);
         switch (id) {
            case "zoltraak_demon" -> art.radiance();
            case "zoltraak_ancient" -> art.eclipse();
            case "volley" -> art.volley();
            case "wire" -> art.wire();
            case "balterie" -> art.blood();
            case "erfassen" -> art.echo();
            case "reelseiden" -> art.seam();
            case "balgrant" -> art.ridge();
            case "reamstroha" -> art.breaker();
            case "freeze" -> art.iceFront();
            case "doragatte" -> art.boulder();
            case "jubelade" -> art.steelBloom();
            case "waldgose" -> art.funnel(false);
            case "daosdorg" -> art.funnel(true);
            case "catastravia" -> art.arrows();
            case "stone_puppet" -> art.assembly();
            case "vollzanbel" -> art.pillar();
            case "judradjim" -> art.chain();
            case "apex" -> art.pressure();
            case "piercer" -> art.lance();
            case "digadnacht" -> art.wings();
            case "blades" -> art.slashes();
            case "nebeladora" -> art.fog(false);
            case "medrojubalt" -> art.crescents();
            case "erilfraate" -> art.fog(true);
            case "orb" -> art.orb();
            case "distortion" -> art.refraction();
            case "mana_wave" -> art.shockwave();
            case "thaw" -> art.thaw();
            default -> { return false; }
         }
         return true;
      } finally {
         b.fade = saved;
      }
   }

   // Positions are in units of one sign radius. Positive depth points down the cast.
   private Vec3 p(double u, double v, double depth) {
      return o.add(r * (u*x.x + v*y.x + depth*n.x), r * (u*x.y + v*y.y + depth*n.y),
                   r * (u*x.z + v*y.z + depth*n.z));
   }

   private double phase(int i, double rate) {
      double u = noise(i) + t * rate;
      return u - floor(u);
   }

   private void glints(Vec3 origin, double start, double spread, int count, int color) {
      if (!detail) return;
      for (int i = 0; i < count; i++) {
         double u = phase(i, .068);
         Vec3 mote = origin.add(radial(x, y, start + spread * noise(10 + i), r * (.04 + u * .47)));
         b.dust(mote, r * (.05 + .052 * noise(40 + i)), color, sin(PI * u), t, i);
      }
   }

   /** The white bore and lilac stripe meet the server's radiance ray at the gem. */
   private void radiance() {
      double width = r * (.10 + .08 * f) * (1 - .45 * kick);
      Vec3 end = p(0, 0, .24 + .68 * f + .67 * kick);
      b.wheel(DIAL, o, x, y, r * (.902 + .17 * kick), -.28 * (1 - f), INK, .53);
      b.wheel(DIAL, o, x, y, r * (.88 + .17 * kick), -.28 * (1 - f), SKY, .76);
      b.wheel(CORE, o, x, y, r * .58, .16 * (1 - f), PEARL, .86);
      b.stroke.reset();
      b.stroke.append(o, width * .68);
      b.stroke.append(o.lerp(end, .24), width);
      b.stroke.append(end, width * .92);
      b.stroke.light(SKY, 0xC4B3FF, WHITE, .98);
      b.stroke.band(-.49, -.39, PEARL, .96);
      b.stroke.band(.42, .54, PEARL, .96);
      b.star(end, r * (.16 + .10 * sin(PI * kick)), ICE);
      if (!detail) return;
      for (int i = 0; i < 12; i++) {
         double u = phase(i, .085);
         Vec3 ray = radial(x, y, i * 2.4, r * (.24 + .48 * noise(i + 6)));
         Vec3 at = o.add(ray.scale(1 - u)).add(n.scale(r * (.15 + .74 * u) * kick));
         b.line(at, at.subtract(ray.scale(.17)), r * .022, i % 2 == 0 ? SKY : LILAC, sin(PI * u));
         b.dust(at, r * .08, PEARL, sin(PI * u), t, i);
      }
   }

   private void eclipse() {
      double w = r * (.26 + .16 * f) * (1 - .38 * kick);
      Vec3 lip = p(0, 0, .66 + .68 * kick);
      b.wheel(ECLIPSE, o, x, y, r * (.82 + .12 * kick), -t * .049, LILAC, .7);
      b.sight(GLOW, o, r, r, 0, 0x934CEF, .68);
      b.stroke.reset();
      b.stroke.append(o, w * .52);
      b.stroke.append(o.lerp(lip, .53), w);
      b.stroke.append(lip, w * .86);
      b.stroke.light(0xB865FC, 0x501E7D, 0x090614, .95);
      b.wheel(RING, lip, x, y, w * .62, 0, 0xBD78EE, .81);
      b.wheel(BALL, lip, x, y, w * .67, 0, 0x0B0718, 1);
      for (int i = 0; i < (detail ? 17 : 6); i++) {
         double u = phase(i, .061);
         Vec3 side = radial(x, y, i * 2.4 + .52 * u, w * (.61 + noise(i + 12) * .54));
         Vec3 root = o.add(side).add(n.scale(r * (u - .25 + kick * .73)));
         Vec3 tip = root.add(n.scale(r * (.18 + .24 * noise(i)))).subtract(side.scale(.22));
         b.line(root, tip, r * (i % 3 == 0 ? .054 : .024), i % 3 == 0 ? CHARCOAL : LILAC, sin(PI * u));
         b.dust(tip, .08 * r, i % 5 == 0 ? WHITE : LILAC, sin(PI * u), t, i);
      }
   }

   /** Match Spell Engine's centre shot, then the two alternating pairs every two ticks. */
   private void volley() {
      for (int i = 0; i < 5; i++) {
         int row = ((i + 1) / 2) * (i % 2 == 0 ? -1 : 1);
         double charge = .21 + .79 * ease(f * 1.42 - i * .1);
         double shot = ease((age - i * 2) / 2);
         Vec3 disk = p(row == 0 ? 0 : abs(row) == 1 ? .46 : -.22, row * .43, (i % 3) * .16);
         double size = r * (i == 0 ? .32 : .24) * charge * (1 - .41 * shot);
         b.wheel(RING, disk, x, y, size * 1.04, 0, INK, .58 - .4 * shot);
         b.wheel(DIAL, disk, x, y, size, .4 * (1 - charge), SKY, .93 - .64 * shot);
         b.wheel(CORE, disk, x, y, size * .69, 0, PEARL, .94 - .67 * shot);
         Vec3 head = disk.add(n.scale(r * (.08 + .2 * charge + .9 * shot))).subtract(y.scale(row * r * .084 * shot));
         b.glow(disk, head, r * .058 * charge, SKY, 1 - shot);
         b.dust(head, .1 * r, PEARL, 1 - shot, t, 4 * i);
      }
   }

   private void wire() {
      Vec3 tail = p(-1.07, -.42, 0);
      Vec3 bend = p(.6, .15, .22 + .86 * kick);
      b.line(tail, bend, .036 * r, INK, .40);
      b.line(tail, bend, .022 * r, LILAC, .73);
      for (int i = 0; i < 2; i++) {
         double u = .14 + i * .44 + .24 * (f + kick * .38);
         b.line(tail.lerp(bend, u), tail.lerp(bend, u + .08), r * .032, WHITE, .96);
         double radius = r * (.10 + .047 * i) * (1 - .5 * kick);
         b.arc(bend.add(y.scale(radius * 1.82)), x, y.scale(1.82), radius, -PI/2, TAU,
               detail ? 16 : 9, .018 * r, 0xD3B2FA, .9);
      }
      b.line(bend, bend.add(y.scale(r * (.52 + .36 * kick))), .013 * r, PEARL, .7);
   }

   private void blood() {
      Vec3 fork = p(-.51, -.09, .06);
      b.stroke.reset();
      b.stroke.append(p(-1.08, -.27, -.04), .045 * r);
      b.stroke.append(p(-.82, -.11, 0), .18 * r);
      b.stroke.append(fork, .21 * r);
      b.stroke.light(0x53112F, 0x85112C, 0xBB1F40, 1);
      for (int sign = -1; sign <= 1; sign += 2) {
         b.stroke.reset();
         int steps = detail ? 15 : 8;
         for (int i = 0; i <= steps; i++) {
            double u = (double)i / steps;
            double bend = sin(PI * u) * (.43 + .073 * sin(8*u - .29*t));
            Vec3 tip = p(-.51 + 1.20 * u, -.09 + sign * (bend + .18 * u), .06 + u * (.44 + .9 * kick));
            double w = (sign < 0 ? .058 : .009) + .17 * (1 - u) + .055 * (1 + cos(11*u - .33*t)) * sin(PI*u);
            b.stroke.append(tip, r * w);
         }
         b.stroke.prepare();
         b.stroke.band(-.67, .67, 0x521632, 1);
         b.stroke.band(-.47, .47, 0x9F1235, .95);
         b.stroke.band(.18, .34, 0xFF4960, .98);
      }
      Vec3 mark = p(.78 + .21 * f, -.27 - .23 * kick, .50 + .90 * kick);
      b.sight(BALL, mark, .117 * r, .134 * r, -.52, 0xC6274B, 1);
      b.sight(SPARK, mark.add(y.scale(.044 * r)), .041 * r, .041 * r, 0, 0xFFB3AE, 1);
   }

   private void echo() {
      // The second swing catches the first at one point, then they separate again.
      for (int j = 0; j < 2; j++) {
         b.stroke.reset();
         int steps = detail ? 14 : 7;
         for (int i = 0; i <= steps; i++) {
            double u = (double)i / steps;
            double d = (u - .5) * 2;
            Vec3 at = p(d, .42 - (.78 + j * (.52 - .34 * f + .48 * kick)) * d*d, .29 * u + .12 * j * d*d);
            b.stroke.append(at, r * (.014 + (.038 + .042 * j) * sin(PI*u)));
         }
         b.stroke.ribbon(LILAC, j == 0 ? LILAC : PEARL, j == 0 ? .52 : .97);
      }
      b.star(p(0, .42, .145), .15 * r, 0xFF497E);
   }

   private void seam() {
      double width = r * (.015 + .014 * sin(PI*kick));
      Vec3 a = p(-1.05, -.47, 0), z = p(1.05, .47, .4 * kick);
      b.face(a, z, p(.08, -.11 - .17*kick, .25), a, ICE, .075);
      b.line(a, a.lerp(z, .44), width * 1.72, INK, .39);
      b.line(a.lerp(z, .54), z, width * 1.72, INK, .41);
      b.line(a, a.lerp(z, .44), width, SILVER, .51);
      b.line(a.lerp(z, .54), z, width, PEARL, .69);
      b.line(a.lerp(z, .81), a.lerp(z, .93), width * 1.38, WHITE, .99);
      glints(a.lerp(z, .54), -.53, 1.52, 6, GOLD);
   }

   /** Thin shale fins. Only the server's ridge effect touches terrain. */
   private void ridge() {
      for (int i = 0; i < 5; i++) {
         double u = i / 4.0;
         double rise = .14 + .86 * ease(f * 1.7 - u * .67);
         double h = (.29 + .93 * u + .19 * (noise(57 + i) - .5)) * rise;
         double shift = (1 - ease((age - i * .76) / 3)) * h;
         double x0 = -.98 + .38 * i;
         double z = u * (.58 + .51 * kick);
         Vec3 a = p(x0, -.52 + .15 * noise(i), z), c = p(x0 + .39, -.58 + .12 * noise(i + 1), z);
         Vec3 tip = p(x0 + .68 - .33 * u, -.39 + shift, z + .12);
         Vec3 ridge = tip.subtract(x.scale(r * (.23 + .08 * noise(i)))).subtract(y.scale(r * (.052 + .22 * noise(i + 9))));
         b.tex(STONE, a, ridge, tip, c, blend(0x6D6058, ASH, u), .95);
         b.face(a, ridge, tip, a, 0x5D4D4B, .34);
         b.line(ridge, tip, .044 * r, 0xF5DDB2, .9);
         if (detail) {
            double lift = phase(i, .06);
            Vec3 dust = tip.subtract(x.scale(.25 * r * lift)).add(y.scale(.35 * r * lift));
            b.sight(SHARD, dust, r * .06, r * .09, t * .1 + i, ASH, sin(PI * lift));
            b.sight(SMOKE + frame(t, i), ridge, r * .24, r * .17, 0, ASH, .4);
         }
      }
   }

   private void breaker() {
      // The low tail runs up the outer bow, rolls over, and curls back into the trough.
      b.stroke.reset();
      int steps = detail ? 22 : 12;
      for (int i = 0; i <= steps; i++) {
         double u = (double)i / steps;
         double angle = -PI/2 + u * (4.4 + .73 * f + .32 * kick);
         double radius = .79 - .47 * u*u;
         Vec3 at = p(-.96 + 1.46 * u + radius * cos(angle), .12 + radius * sin(angle), .28 * u + .65 * kick);
         b.stroke.append(at, r * (.018 + .41 * sin(PI * u)));
         if (detail && u > .57) {
            double lift = phase(i, .064);
            Vec3 foam = at.add(radial(x, y, angle, r * (.14 + lift * .25)));
            b.sight(CHIP, foam, r * .053, r * .082, angle - 1.4, ICE, sin(PI * lift));
         }
      }
      b.stroke.prepare();
      b.stroke.band(-.66, .66, 0x1D344F, .89);
      b.stroke.band(-.42, .46, 0x426483, .79);
      b.stroke.band(-.09, .16, 0x739DB9, .75);
      b.stroke.band(-.37, -.26, 0xA8CDDF, .94);
      b.stroke.band(.39, .63, PEARL, .94);
      for (int i = 0; i < 5; i++) {
         double u = phase(i, .059);
         b.sight(CHIP, p(.37 + u * .64, -.46 + .32 * sin(PI * u) + i * .042, .2 + .65 * kick),
               r * .047, r * .094, -.47, SKY, sin(PI * u));
      }
   }

   private void iceFront() {
      Vec3 root = p(0, -.44, 0);
      Vec3 last = null;
      for (int i = 0; i <= 7; i++) {
         double angle = .18 + (PI - .36) * i / 7;
         double reach = .27 + .77 * ease(1.58 * f - .17 * abs(i - 3.5));
         Vec3 rim = p(cos(angle) * reach, -.44 + .61 * reach * sin(angle), sin(angle) * (.58 + kick));
         if (last != null) {
            b.tex(FROST, root, last, rim, root, i % 2 == 0 ? 0x79B9E5 : 0xABEAFF, .68);
            b.line(last, rim, .058 * r, 0x467AAC, .61);
            b.line(last, rim, .034 * r, ICE, .93);
         }
         b.line(root, rim, .018 * r, ICE, .89);
         if (i > 0 && i < 7 && detail) {
            Vec3 tip = rim.add(y.scale(r * (.12 + .22 * noise(i))));
            Vec3 fork = rim.lerp(tip, .39);
            b.line(rim, tip, .018 * r, PEARL, .9);
            for (int s = -1; s <= 1; s += 2) {
               b.line(fork, fork.add(y.scale(.075 * r)).add(x.scale(s * r * .064)), r * .015, ICE, .88);
            }
            if (i % 2 == 1) b.sight(CHIP, tip.add(y.scale(.12 * r)), .044 * r, .068 * r, -.17 * i, SKY, .86);
         }
         last = rim;
      }
   }

   /** A cut-out with uneven facets, using one textured plane and no side walls. */
   private void stone(Vec3 center, double width, double height, double turn, int color, double alpha) {
      Vec3 pivot = center.add(x.scale(-.16 * width * r)).add(y.scale(.14 * height * r));
      Vec3 last = null;
      for (int i = 0; i <= 7; i++) {
         double angle = i * TAU / 7 + turn;
         double k = r * (.83 + .22 * noise(i % 7));
         Vec3 next = center.add(x.scale(k * width * cos(angle))).add(y.scale(k * height * sin(angle)));
         if (last != null) {
            double sun = .86 + .34 * sin(angle - PI / 7);
            b.tex(STONE, pivot, last, next, pivot, shade(color, sun), alpha);
            if (detail && i <= 3) b.line(last, next, r * .017, 0xF1E2D1, .63 * alpha);
         }
         last = next;
      }
   }

   private void boulder() {
      double launch = ease(age / 3);
      double size = .32 + .33 * f - .50 * launch;
      Vec3 body = p(0, -.03, .14 + launch * .94);
      stone(body, size, size * .94, t * .044, 0xACAAA8, 1 - launch);
      for (int i = 0; i < (detail ? 13 : 5); i++) {
         double u = phase(i, .066);
         Vec3 offset = radial(x, y, i * 2.4, r * (.94 - .56 * u) * (1 + .37 * kick));
         Vec3 fragment = o.add(offset).add(n.scale(r * (-.45 + .6 * u + .69 * kick)));
         double w = r * (.043 + .085 * noise(22 + i));
         if (i % 3 == 1) b.sight(SMOKE + frame(t, i), fragment, w*3, w*2, .38, ASH, .55 * sin(PI*u));
         else b.sight(SHARD, fragment, w, 1.35*w, i + t * .29, ASH, sin(PI*u));
      }
   }

   private void steelBloom() {
      Vec3 base = p(0, -.54, 0);
      for (int i = -3; i <= 3; i++) {
         double a = PI/2 + i * (.19 + .19 * f + .07 * kick);
         Vec3 axis = radial(x, y, a, r);
         Vec3 side = axis.cross(n);
         Vec3 root = base.add(axis.scale(.31));
         Vec3 tip = base.add(axis.scale(1.32 - .067 * abs(i))).add(n.scale(r * (.15 + .86 * kick)));
         b.quad(PETAL, root, side.scale(.17), axis.scale(.29), 0x4D9CEE, .89);
         Vec3 joint = root.add(axis.scale(.24));
         Vec3 edge = side.scale(.105 + .029 * f);
         b.face(root, joint.subtract(edge), tip, joint.add(edge), 0x334B74, .96);
         b.face(root, joint.subtract(edge), tip, root, SILVER, .76);
         b.line(joint.add(edge), tip, .023 * r, PEARL, .92);
         if (i == -3) glints(tip, -.32, 1.8, 6, AMBER);
      }
   }

   /** Waldgose pulls debris up an open cone. Daosdorg wraps a single hot ribbon around it. */
   private void funnel(boolean fire) {
      int steps = detail ? 27 : 14;
      double turn = t * .27;
      b.stroke.reset();
      for (int i = 0; i <= steps; i++) {
         double u = (double)i / steps;
         double a = u * TAU * 2.35 + turn;
         double w = .09 + .63 * u*u;
         Vec3 at = p(w * cos(a), -.73 + 1.4*u, w * sin(a) + kick * .65);
         b.stroke.append(at, r * (.079 + .18*u));
         if (i % 3 == 1) b.sight(SMOKE + frame(t, i), at, r * .23, r * .17, a, ASH, .37);
      }
      b.stroke.prepare();
      b.stroke.band(-.58, .58, 0xACA9A1, fire ? .42 : .73);
      b.stroke.band(.31, .47, 0xF4E6CB, .84);
      if (!fire) {
         for (int j = 0; j < 2; j++) {
            b.arc(p(0, -.69, kick * .65), x, y.scale(.23), r * (.44 + .24 * j), turn + PI*j,
                  2.6, detail ? 9 : 5, r * .029, ASH, .8);
         }
         for (int i = 0; i < (detail ? 11 : 4); i++) {
            double u = phase(i, .049);
            double a = u * TAU * 2.35 + turn;
            double w = .29 + .64 * u*u;
            Vec3 at = p(w * cos(a), -.73 + 1.55*u, w * sin(a) + .65 * kick);
            b.sight(SHARD, at, r * .067, r * .079, a, ASH, sin(PI * u));
         }
         return;
      }
      b.stroke.reset();
      for (int i = 0; i <= steps; i++) {
         double u = (double)i / steps;
         double a = u * TAU * 1.74 + turn;
         double w = .32 + .64 * u*u - .42 * ease((u - .87) / .13);
         Vec3 at = p(w * cos(a), -.76 + 1.66*u, w * sin(a) + .16 + kick * .76);
         b.stroke.append(at, r * (.044 + .21 * sin(PI * u)));
         if (detail && i % 4 == 2) b.sight(EMBER, at, .092 * r, .19 * r, -a, 0xFF592E, .88);
      }
      b.stroke.light(0xDF362D, 0xFF8635, 0xFFF8A7, .99);
   }

   /** Seven arrows detach one tick apart. These are short launch trails only. */
   private void arrows() {
      for (int i = 0; i < 7; i++) {
         int row = (i + 1) / 2 * (i % 2 == 1 ? -1 : 1);
         double a = PI/2 + row * .56;
         double launch = ease((age - i) / 2.3);
         double growth = .23 + .77 * ease(1.47 * f - .075 * i);
         Vec3 offset = radial(x, y, a, r * (.6 + .21 * (i % 2)));
         Vec3 tail = o.add(offset.scale(1.18));
         Vec3 tip = o.add(offset.scale(.89 - .37 * launch)).add(n.scale(r * (.43 + .27 * growth + .91 * launch)));
         b.stroke.reset();
         b.stroke.append(tail, 0);
         b.stroke.append(tail.lerp(tip, .55).add(offset.scale(.075)), r * .048 * growth);
         b.stroke.append(tip, r * .092 * growth);
         b.stroke.ribbon(AMBER, IVORY, 1 - launch);
         b.stroke.band(-.87, -.52, 0xB46B28, .81 * (1 - launch));
         b.sight(GLOW, tip, r * .33, r * .33, 0, GOLD, .93 * (1 - launch));
         b.sight(STAR, tip, r * .187 * growth, r * .22 * growth, 0, 0xBA7121, .89 * (1 - launch));
         b.sight(STAR, tip, r * .15 * growth, r * .18 * growth, 0, IVORY, 1 - launch);
         b.sight(SPARK, tip, r * .062, r * .062, 0, PEARL, 1 - launch);
         b.dust(tail, r * .09, AMBER, .28 + .55 * launch, t, i);
      }
   }

   private void assembly() {
      // The paired stones and empty joints are a summoning sign. The familiar renders its own body.
      double gather = 1 - f + .77 * kick;
      stone(p(0, .21, .2 * kick), .48, .39, .45, 0xC7B599, .92);
      for (int s = -1; s <= 1; s += 2) {
         Vec3 joint = p(s * (.64 + .24 * gather), .26, 0);
         Vec3 fist = p(s * (.82 + .22 * gather), -.16 - .14 * gather, s > 0 ? .45 : 0);
         Vec3 foot = p(s * .26, -.49 - .28 * gather, .016);
         b.line(joint, fist, r * .026, GOLD, .66);
         b.line(o, foot, r * .026, GOLD, .66);
         stone(joint, .15, .14, .3, ASH, .9);
         stone(fist, .23, .25, .61, ASH, .96);
         stone(foot, .16, .21, .44, ASH, .84);
         b.dust(joint.lerp(fist, .43), r * .11, GOLD, .95, t, 4);
      }
      b.sight(SHARD, p(-.9, -.48 - .45 * gather, 0), r * .093, r * .133, .33 + .22*t, ASH, .89);
   }

   private void pillar() {
      // Narrow white cuts inside scarlet folds. The full column appears only at the server point.
      Vec3 origin = p(0, -.72, 0);
      b.wheel(GLOW, origin, x, y, r * .69, 0, 0xFD3A60, .79);
      for (int j = -1; j <= 1; j++) {
         int steps = detail ? 11 : 6;
         b.stroke.reset();
         for (int i = 0; i <= steps; i++) {
            double u = (double)i / steps;
            double bend = .10 * sin(8*u - .47*t + 2.6*j);
            double height = 1.62 - .38 * abs(j) + .15 * sin(.49*t + j) + .15 * kick;
            double fuel = ease(4.1 * u);
            Vec3 at = p(j * (.29 + .11 * u) * fuel + bend * u, -.74 + height*u, .25 * kick + j * .063);
            b.stroke.append(at, r * (.39 + bend) * (1 - u*u) * (.18 + .82 * fuel));
         }
         b.stroke.light(0x54224F, 0xED344A, j == 0 ? 0xFFF0ED : 0xFF9CA5, .98);
      }
      for (int i = 0; i < (detail ? 12 : 4); i++) {
         double u = phase(i, .073);
         double a = i * 2.4 + u * .56;
         Vec3 at = p(.63 * cos(a), -.55 + 1.62*u, .24 * sin(a));
         b.sight(EMBER, at, .061*r, .127*r, .17*cos(a), i % 2 == 0 ? CORAL : IVORY, sin(PI*u));
      }
   }

   private void chain() {
      // Four conductors charge in sequence. Their branches flicker while the main joints stay fixed.
      Vec3 last = null;
      int tick = (int)floor(t * .61);
      for (int i = 0; i < 4; i++) {
         double a = -.44 + i * 1.63;
         Vec3 node = p(.78 * cos(a), .62 * sin(a), .13 * i + .5 * kick);
         double power = .18 + .82 * ease(1.64 * f - .21 * i);
         if (last != null) {
            Vec3 prev = last;
            for (int j = 1; j <= 5; j++) {
               Vec3 v = last.lerp(node, j * .2);
               int seed = i * 7 + j;
               if (j < 5) v = v.add(radial(x, y, noise(seed + 19 * tick) * TAU, r * (.07 + .11 * noise(seed))));
               b.glow(prev, v, .049 * r, LILAC, power);
               if (detail && j == 2) {
                  Vec3 fork = v.add(radial(x, y, a - .71, r * .18));
                  b.line(v, fork, r * .029, ICE, power);
                  b.line(fork, fork.add(radial(x, y, a + .45, r * .15)), r * .017, LILAC, power);
               }
               prev = v;
            }
         }
         b.star(node, .15 * r * power, LILAC);
         last = node;
      }
   }

   private void pressure() {
      // Keep the path invisible. A faint, off-centre seal is the only tell before the pulse.
      Vec3 base = p(-.31, -.12, 0);
      b.wheel(DIAL, base, x, y, .535 * r, .42 * f, INK, .31 - .16 * kick);
      b.wheel(DIAL, base, x, y, .51 * r, .42 * f, SKY, .51 - .27 * kick);
      b.wheel(CORE, base, x, y, .31 * r, -.39 * f, ICE, .44 - .24 * kick);
      for (int i = 0; i < (detail ? 12 : 5); i++) {
         double a = (noise(i + 22) - .5) * 1.8;
         double distance = (.16 + .68 * noise(i)) * kick;
         Vec3 at = p(.32 + distance * cos(a), -.12 + distance * sin(a), .58 * kick);
         b.dust(at, .09*r, IVORY, .82 * kick, t, i);
      }
   }

   private void lance() {
      Vec3 tail = p(-.42 * (1 - kick), -.23 * (1 - kick), -.26);
      double reach = .69 + .62 * f + .9 * kick;
      Vec3 tip = p(.37 * (1 - kick), .23 * (1 - kick), reach);
      double w = (.21 + .12 * f) * r * (1 - .69 * kick);
      b.stroke.reset();
      b.stroke.append(tail, .34 * w);
      b.stroke.append(tail.lerp(tip, .27), 1.31 * w);
      b.stroke.append(tail.lerp(tip, .63), w);
      b.stroke.append(tip, 0);
      b.stroke.light(0x8781FF, 0x392E73, 0x050512, 1);
      b.sight(GLOW, tail, 1.56 * w, 1.56 * w, 0, 0x695BD9, .47);
      b.sight(BALL, tail, .36 * w, .36 * w, 0, 0x100820, .98);
      for (int i = 0; i < (detail ? 13 : 6); i++) {
         double u = phase(i, .083);
         Vec3 gap = radial(x, y, i * 2.4, r * (.28 + .59 * u));
         Vec3 at = tail.add(gap);
         b.line(at, at.add(gap.scale(.27)).subtract(n.scale(.21 * r)), .024*r, 0x928CFF, sin(PI*u));
         if (detail) b.dust(at, .063 * r, SILVER, sin(PI*u), t, i);
      }
   }

   private void wings() {
      double open = .54 + .46 * f + .045 * kick;
      for (int s = -1; s <= 1; s += 2) {
         Vec3 base = p(.17 * s, -.07, 0);
         Vec3 joint = p(.72 * s * open, .43 + .13 * sin(.21*t), .17);
         b.line(base, joint, r * .105, CHARCOAL, 1);
         b.line(base.add(y.scale(.052*r)), joint.add(y.scale(.052*r)), r * .018, 0x869AD5, .79);
         for (int i = 0; i < 8; i++) {
            double u = i / 7.0;
            Vec3 pivot = base.lerp(joint, .2 + .8*u);
            Vec3 tip = p(s * (.36 + .91 * u) * open, -.61 + .51 * u + .72 * u*u + .07 * s,
                         .12 + .29 * u + .43 * kick);
            Vec3 shoulder = pivot.lerp(tip, .44).subtract(y.scale(.08 * r));
            Vec3 edge = tip.subtract(pivot).cross(n).normalize().scale(.151 * r * s);
            b.face(pivot, shoulder.add(edge), tip, shoulder.subtract(edge), i % 2 == 0 ? 0x192543 : 0x232747, 1);
            b.face(pivot, shoulder.add(edge), tip, shoulder, 0x465A92, .51);
            b.line(shoulder.add(edge), tip, r * .021, 0x86A4E4, .86);
            if (detail) {
               Vec3 covert = pivot.lerp(tip, .53).add(y.scale(.03 * r));
               b.face(pivot, pivot.add(edge.scale(.71)), covert, pivot.subtract(edge.scale(.71)), 0x354168, .96);
               b.line(pivot, covert, r * .012, 0x889AD7, .62);
            }
         }
         double fall = phase(s, .043);
         b.sight(FEATHER, p(s * (.88 + .33 * fall), -.28 - .64 * fall, .13), r * .085, r * .17,
                 s * (.36 + fall), 0x707CCB, sin(PI * fall));
      }
   }

   private void slashes() {
      int steps = detail ? 10 : 6;
      for (int i = 0; i < 4; i++) {
         double swing = ease((age - i * 4) / 2);
         double start = -.89 + .51*i - .47*swing;
         double radius = .54 + .132*i;
         b.stroke.reset();
         for (int j = 0; j <= steps; j++) {
            double u = (double)j / steps;
            double a = start + (u - .5) * 2.35;
            Vec3 at = p(radius * sin(a), .18 - .23*i + radius * (.84 - cos(a)) + .26 * u, .15 * i + .49 * swing);
            b.stroke.append(at, r * (.048 + .024*i) * sin(PI*u));
         }
         double alpha = (.34 + .217 * i) * (1 - .73 * swing);
         b.stroke.ribbon(SILVER, PEARL, alpha);
         b.stroke.band(-.84, -.47, INK, .76 * alpha);
         if (i == 3) glints(b.stroke.points[b.stroke.count-1], 2.35, 1.96, 6, AMBER);
      }
   }

   private void fog(boolean clear) {
      // Nebeladora closes two fronts. Erilfraate parts them and leaves a clean corridor.
      double motion = .77 * f + .23 * kick;
      double gap = clear ? .27 + motion * .65 : .87 - motion * .87;
      for (int s = -1; s <= 1; s += 2) {
         for (int i = 0; i < (detail ? 12 : 6); i++) {
            double u = phase(i + 23 * s, .044);
            double drift = noise(i * s) * (clear ? .33 : .78);
            double height = clear ? .84 : 1.27;
            double w = r * (clear ? .25 : .41) * (.73 + .48 * u);
            Vec3 at = p(s * (gap + drift + .11 * cos(7*u)), -.55 + height * u, .5 * u + .19 * sin(t * .08 + i));
            double opacity = sin(PI * u);
            int tint = clear ? ICE : 0x9BB6CD;
            b.sight(GLOW, at, w * 1.69, w * 1.38, s * u, tint, .66 * opacity);
            b.sight(SMOKE + frame(t, i), at, w * .91, w * .73, s * u, tint, .24 * opacity);
         }
         b.stroke.reset();
         int steps = detail ? 13 : 8;
         for (int j = 0; j <= steps; j++) {
            double u = (double)j / steps;
            double a = TAU * 1.36 * u - t * .16;
            double w = clear ? .12 : .21;
            double breadth = gap + w * (1 + cos(a)) + (clear ? .36 * (1-u) : 0);
            Vec3 at = p(s * breadth, -.63 + (clear ? .41 : 1.07) * u + w * sin(a), .86 * u);
            b.stroke.append(at, r * (.018 + .111 * sin(PI*u)));
         }
         b.stroke.ribbon(clear ? 0x73AFFF : SILVER, PEARL, clear ? .78 : .52);
         b.stroke.band(-.74, -.52, 0x427CA8, .54);
      }
   }

   private void crescents() {
      for (int j = 0; j < 3; j++) {
         double angle = .75 + j * TAU/3 + .24 * f + .7 * kick;
         double radius = .57 + .09 * j;
         int steps = detail ? 12 : 7;
         b.stroke.reset();
         for (int i = 0; i <= steps; i++) {
            double u = (double)i / steps;
            double a = angle + (u - .5) * 1.56;
            Vec3 at = p(radius * cos(a), radius * sin(a), .44 * j + .31 * u + .46 * kick);
            b.stroke.append(at, r * .32 * sin(PI*u));
         }
         b.stroke.prepare();
         b.stroke.band(-.63, -.48, 0x578C9D, .65);
         b.stroke.band(-.61, .48, 0x91DDD8, .33);
         b.stroke.band(.19, .46, PEARL, .98);
         if (j == 2) glints(b.stroke.points[0], angle + .87, 1.8, 5, ICE);
      }
   }

   private void orb() {
      // One slow projectile. The widening ring is recoil, never a fabricated hit.
      double launch = ease(age / 2.4);
      Vec3 core = p(0, .09, .21 + .71 * launch);
      double radius = r * (.26 + .22 * f) * (1 - .63 * launch);
      b.sight(GLOW, core, radius * 2.5, radius * 2.5, 0, CORAL, .81 * (1 - launch));
      b.sight(BALL, core, radius, radius, .6, 0xFF8792, .96 * (1 - launch));
      b.sight(SPARK, core.add(y.scale(.36 * radius)), radius * .24, radius * .24, 0, PEARL, 1 - launch);
      b.arc(o, x, y.scale(.64), r * (.44 + .59 * kick), PI, PI, detail ? 20 : 10, r * .051, CORAL, .84);
      for (int i = 0; i < 7; i++) {
         Vec3 ray = radial(x, y, PI + .21 + i * .45, r * (.51 + .61 * kick));
         b.line(o.add(ray), o.add(ray.scale(1.16)), r * .034, 0xFF5068, .61 + .25 * sin(t * .27 + i));
      }
   }

   private void refraction() {
      double span = .67 + .46 * f + .15 * kick;
      int steps = detail ? 17 : 9;
      for (int s = -1; s <= 1; s += 2) {
         b.stroke.reset();
         for (int i = 0; i <= steps; i++) {
            double u = (double)i / steps;
            double cross = 2*u - 1;
            double d = ease((.83 - abs(cross)) * 3);
            double height = d * (.155 * s + .063 * sin(12 * u - .35 * t));
            b.stroke.append(p(cross * span, height, d * .15 * s), r * (.017 + .031 * d));
         }
         b.stroke.ribbon(0xB07BFF, 0xF1E6FF, .87);
      }
      b.sight(GLOW, o, span * r, .31 * r, 0, 0xB16EFF, .42);
   }

   private void shockwave() {
      double radius = r * (.91 - .41 * f + .54 * kick);
      b.circle(o, x, y, radius, detail ? 38 : 20, 0, r * .077, INK, .57, 0);
      b.circle(o, x, y, radius, detail ? 38 : 20, 0, r * .043, PEARL, .91, 0);
      int count = detail ? 17 : 8;
      for (int i = 0; i < count; i++) {
         double u = phase(i, .084);
         Vec3 ray = radial(x, y, i * TAU / count, radius);
         Vec3 start = o.add(ray.scale(1.05 + .13 * u));
         Vec3 end = start.add(ray.scale(.09 + .14 * noise(i)));
         b.line(start, end, r * .023, ICE, sin(PI * u));
         if (i % 2 == 0) b.dust(end, r * .093, IVORY, sin(PI*u), t, i);
      }
   }

   private void thaw() {
      double gap = .15 + .46 * f + .22 * kick;
      int steps = detail ? 16 : 9;
      Vec3 prev = null;
      for (int i = 0; i <= steps; i++) {
         double a = i * PI / steps;
         Vec3 edge = p(cos(a) * gap, -.31 + .64 * gap * sin(a), .33 * sin(a));
         if (prev != null) {
            b.tex(FROST, prev, edge, edge.add(y.scale(.13 * r)), prev.add(y.scale(.13 * r)), SKY, .64);
            b.line(prev, edge, .025 * r, ICE, .93);
         }
         if (i % 3 == 1) b.sight(CHIP, edge.subtract(y.scale(.085 * r)), .045 * r, .073 * r, .15, SKY, .9);
         prev = edge;
      }
      Vec3 tip = p(0, -.28 + .64 * gap, .33);
      b.stroke.reset();
      b.stroke.append(p(-.62, -.57, 0), .12 * r);
      b.stroke.append(p(-.26, -.38 + .21 * gap, .18), .22 * r);
      b.stroke.append(tip, .044 * r);
      b.stroke.light(0xEF6629, AMBER, IVORY, .98);
      b.star(tip, .13 * r, GOLD);
      for (int i = 0; i < (detail ? 7 : 3); i++) {
         double u = phase(i, .063);
         double w = r * (.07 + .21 * u);
         Vec3 steam = tip.add(x.scale(.23 * r * sin(5*u + 2.4*i))).add(y.scale(.74 * r * u));
         b.sight(SMOKE + frame(t, i), steam, w, w, .17 * i, ICE, .51 * sin(PI * u));
      }
   }
}
