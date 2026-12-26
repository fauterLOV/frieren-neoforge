package dev.xelking.frieren.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import dev.xelking.frieren.Auras;
import dev.xelking.frieren.Catalog;
import dev.xelking.frieren.Network;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.spell_engine.entity.SpellProjectile;
import org.joml.Matrix4f;

final class Runes extends Gathering {
   Runes(BufferBuilder b, Matrix4f pose, Vec3 eye) {
      super(b, pose, eye);
   }

   void missile(Trails.Trail tr, float pt) {
      SpellProjectile e = tr.entity;
      Vec3 head = tr.gone > 0 ? tr.nodes[0] : e.getPosition(pt);
      double d2 = head.distanceToSqr(eye);
      if (d2 > 12544 || remaining <= 0) return;
      Minecraft mc = Minecraft.getInstance();
      Entity camera = mc.getCameraEntity();
      boolean own = camera != null && e.getOwner() == camera && mc.options.getCameraType().isFirstPerson();
      if (own && d2 < 2.3) return;
      double saved = fade;
      double decay = tr.gone > 0 ? sat((tr.gone - 1 + pt) / 5.0) : 0;
      try {
         fade *= 1 - decay;
         if (tr.id.equals("zoltraak")) {
            if (tr.origin == null) {
               Effects.Live cast = Effects.release(e.getOwner(), tr.id);
               if (cast != null) tr.origin = cast.castOrigin(e.getOwner(), pt, eye);
            }
            Vec3 source = tr.origin;
            if (source == null || head.distanceToSqr(source) > 2500) {
               source = head;
               for (Vec3 point : tr.nodes) {
                  if (point == null) break;
                  source = point;
               }
            }
            Prisms.ray(this, source.lerp(head, decay), head, .22 * tr.size * (1 - decay), e.tickCount + pt);
            star(head, .18 * tr.size, ICE);
            return;
         }
         if (own && tr.origin == null) {
            tr.origin = Sigils.anchor(camera, pt, camera.getViewVector(pt), eye);
         }
         projectile(tr.id, head, e.getDeltaMovement(), tr.nodes, own ? tr.origin : null,
                    e.tickCount + pt, tr.gone > 0 ? decay : -1, tr.size);
      } finally {
         fade = saved;
      }
   }

   void cast(String id, Vec3 p, Vec3 n, double r, double t, double pct, int c) {
      sign(Catalog.BY_ID.get(id), p, n, t, 1, pct, r);
   }

   void wings(Vec3 a, Vec3 look, double r, double t) {
      if (!(this.eye.distanceToSqr(a.add(0.0, 1.54, 0.0)) < 0.39)) {
         Vec3 x = side(look);
         Vec3 back = UP.cross(x).reverse();
         Vec3 root = a.add(0.0, 1.21, 0.0).add(back.scale(0.2));
         double open = 0.27 + 0.73 * (1.0 - Math.pow(1.0 - Math.min(1.0, t * 0.123), 3.0));
         double beat = 0.19 * Math.sin(0.192 * t) + 0.34 * Math.exp(-t * 0.105);

         for (int s = -1; s <= 1; s += 2) {
            Vec3 across = x.scale((double)s);
            Vec3 bend = root.add(across.scale(0.58 * r * open)).add(back.scale(0.26 * r)).add(0.0, r * (0.43 + beat * 0.54), 0.0);
            Vec3 elbow = root.lerp(bend, 0.42).add(0.0, -0.12, 0.0);
            this.pinion(root, elbow, back, 0.104, 4735835);
            this.pinion(elbow, bend, back, 0.121, 3617869);

            for (int i = 0; i < 10; i++) {
               double f = (double)i / 9.0;
               double u = 0.32 + f * 0.68;
               Vec3 base = root.lerp(bend, u).add(back.scale(0.076 * f));
               Vec3 tip = root.add(across.scale(r * (0.18 + 1.43 * f) * open))
                  .add(back.scale(r * (0.51 + 0.18 * f + 0.092 * Math.sin(t * 0.19 - f * 2.0))))
                  .add(0.0, r * (-0.48 + 0.77 * f + 0.45 * f * f + beat * f - 0.19 * Math.sin(f * Math.PI)), 0.0);
               this.pinion(base, tip, back, 0.142 + 0.062 * Math.sin(f * Math.PI), i % 3 == 0 ? 3157321 : 2236727);
            }

            for (int i = 0; i < 9; i++) {
               double f = (double)i / 8.0;
               Vec3 start = root.lerp(bend, 0.14 + f * 0.86).add(back.scale(0.14)).add(0.0, 0.048, 0.0);
               Vec3 tip = start.add(across.scale(r * (0.084 + 0.4 * f) * open)).add(back.scale(0.16)).add(0.0, r * (-0.43 + 0.32 * f), 0.0);
               this.pinion(start, tip, back, 0.088, i % 2 == 0 ? 3683668 : 4603996);
            }

            for (int i = 0; i < 3; i++) {
               double v = (t * 0.022 + (double)i * 0.37) % 1.0;
               Vec3 fall = root.add(across.scale(r * (0.56 + (double)i * 0.31 + 0.12 * Math.sin(v * 7.0))))
                  .add(back.scale(0.72 + 0.57 * v))
                  .add(0.0, 0.42 - 1.63 * v, 0.0);
               this.sight(16, fall, 0.087, 0.17, t * 0.077 + (double)i, 2564926, Math.sin(v * Math.PI));
            }
         }
      }
   }

   void pinion(Vec3 a, Vec3 b, Vec3 back, double width, int col) {
      Vec3 edge = back.cross(b.subtract(a)).normalize().scale(width);
      Vec3 joint = a.lerp(b, .36);
      Vec3 vane = joint.add(edge);
      Vec3 inner = joint.subtract(edge.scale(.71));
      Vec3 shaft = a.lerp(b, .76).add(edge.scale(.18));
      face(a, vane, b, shaft, shade(col, 1.21), .98);
      face(a, shaft, b, inner, col, .99);
      line(vane, b, .012, 0x7582AB, .81);
      if (eye.distanceToSqr(a) < 400) {
         line(a, shaft, .013, 0x798A9A, .67);
         line(shaft, b, .008, 0x8999BE, .52);
      }
   }

   void scales(Vec3 at, Vec3 x, double angle, int c) {
      Vec3 bar = x.scale(Math.cos(angle)).add(0, Math.sin(angle), 0);
      Vec3 z = x.cross(UP);
      glow(at.add(0, -.64, 0), at.add(0, .36, 0), .051, c, .98);
      glow(at.subtract(bar), at.add(bar), .059, c, .98);
      star(at, .16, IVORY);
      sight(GEM, at.add(0, .37, 0), .062, .125, 0, IVORY, 1);
      for (int s = -1; s <= 1; s += 2) {
         Vec3 hook = at.add(bar.scale(s));
         Vec3 bowl = hook.add(0, -.63, 0);
         for (int j = 0; j < 3; j++) {
            Vec3 point = bowl.add(radial(x, z, j * TAU / 3, .29));
            line(hook, point, .012, c, .91);
            for (int i = 0; i < 5; i++) {
               sight(CHAIN, hook.lerp(point, (i + .5) / 5), .035, .078, .32 * Math.cos(j * TAU / 3), GOLD, .95);
            }
         }
         circle(bowl, x, z, .3, 12, 0, .025, GOLD, 1, .18);
         arc(bowl, x, UP.scale(.37), .3, Math.PI, Math.PI, 10, .024, c, .95);
         Vec3 weight = bowl.add(0, .18, 0);
         sight(GLOW, weight, .44, .44, 0, s < 0 ? 0x63358A : 0x71D7F9, .91);
         if (s < 0) {
            sight(EMBER, weight, .158, .216, 0, 0x201833, 1);
            sight(EMBER, weight, .078, .115, 0, 0x8545C0, .91);
         } else {
            for (int j = -1; j <= 1; j += 2) {
               sight(PETAL, weight.add(x.scale(.049 * j)), .086, .13, -.55 * j, 0xFFB9D8, .99);
            }
            star(weight.add(0, .06, 0), .084, PEARL);
         }
      }
   }

   // Several server actions share the ring packet. Its colour is the stable
   // discriminator, while its radius and location always come from the hit.
   boolean impulse(Vec3 at, double radius, double edge, double t, double q, int c) {
      boolean near = eye.distanceToSqr(at) < 784;
      switch (c) {
         case 15526911: { // Apex has no visible beam.
            Vec3 ahead = at.subtract(eye).multiply(1, 0, 1).normalize();
            if (ahead.lengthSqr() < .1) ahead = Z;
            Vec3 side = side(ahead);
            star(at, .16 * (1 - q), ICE);
            for (int i = 0; i < (near ? 35 : 18); i++) {
               Vec3 dir = radial(ahead, side, (noise(i) - .5) * 1.68, 1);
               Vec3 p = at.add(dir.scale(edge * (.31 + .69 * noise(i + 16)))).add(0, q * (1.43 * noise(i + 27) - q), 0);
               if (i % 5 == 0) sight(SMOKE + frame(t, i), p, .32, .21, i, 0xBCB39D, .63);
               else band(FLARE + frame(t, i), p.subtract(dir.scale(.27)), p, .041, ICE, .97);
            }
            break;
         }
         case 13878954: { // The arcing column ends in a shallow fan of cracks.
            Vec3 n = eye.subtract(at).normalize();
            Vec3 x = side(n), y = x.cross(n);
            for (int i = 0; i < 9; i++) {
               double turn = i * TAU / 9 + .31 * noise(i);
               Vec3 knee = at.add(radial(x, y, turn, edge * .32));
               Vec3 bend = at.add(radial(x, y, turn + .22, edge * .51));
               Vec3 end = at.add(radial(x, y, turn + .09, edge * (.7 + .3 * noise(i))));
               line(at, knee, .066, 0xDCBF97, .84);
               line(knee, bend, .041, IVORY, .91);
               line(bend, end, .026, IVORY, .78);
               line(knee, at.add(radial(x, y, turn - .25, edge * .49)), .021, c, .91);
               sight(SMOKE + frame(t, i), end, .34, .21, i, 0xDDCBA1, .57);
            }
            star(at, .43 * (1 - q), IVORY);
            break;
         }
         case 16775347: { // Dispel the mist into two banks, leaving an open lane.
            for (int s = -1; s <= 1; s += 2) {
               stroke.reset();
               for (int i = 0; i <= 22; i++) {
                  double u = i / 22.0;
                  Vec3 p = at.add(radial(X, Z, (u - .5) * 2.71, s * edge)).add(0, .25 + .52 * Math.sin(Math.PI * u), 0);
                  stroke.append(p, .095 * Math.sin(Math.PI * u));
                  double w = (.52 + .74 * noise(i)) * (1 - .53 * q);
                  if (eye.distanceToSqr(p) > 1.6) sight(SMOKE + frame(t, i), p.add(0, w * .31, 0), 1.72 * w, w, i * .14, PEARL, .6);
               }
               stroke.ribbon(0x8CD5EA, WHITE, .95);
            }
            break;
         }
         case 16629721: {
            circle(at, X, Z, edge, near ? 60 : 36, 0, .046, PEARL, .98, 0);
            for (int i = 0; i < (near ? 43 : 21); i++) {
               Vec3 dir = radial(X, Z, i * 2.4, 1);
               Vec3 p = at.add(dir.scale(edge)).add(0, .057 + .17 * noise(i + 76), 0);
               band(FLARE + frame(t, i), p, p.add(dir.scale(.24 + .83 * noise(i))), .089, IVORY, .9);
               if (i % 3 == 0) sight(SHARD, p, .063, .092, i, ICE, .94);
            }
            break;
         }
         case 16758383: {
            Vec3 p = at.add(0, .45, 0);
            double width = radius * (.15 + .85 * q);
            arc(p, X, Z, width, -.47 * Math.PI, Math.PI, 23, .031, 0xBCE9FF, .96);
            for (int i = 0; i < 17; i++) {
               double angle = -.47 * Math.PI + i * Math.PI / 16;
               Vec3 tip = p.add(radial(X, Z, angle, width));
               sight(BALL, tip, .039, .057, 0, ICE, .82);
               if (i % 3 == 0) {
                  Vec3 steam = tip.add(0, .29 + (t * .051 + noise(i)) % 1, 0);
                  sight(SMOKE + frame(t, i), steam, .28, .37, t * .023, PEARL, .58);
               }
            }
            Vec3 tip = p.add(width, 0, 0);
            band(FLARE + frame(t, 0), tip.add(-.79, .13, 0), tip, .29, c, .97);
            star(tip, .22, GOLD);
            break;
         }
         case 16774826: {
            circle(at, X, Z, edge, near ? 55 : 31, 0, .039, PEARL, .97, 0);
            for (int i = 0; i < (near ? 44 : 21); i++) {
               double age = (t * .11 + noise(i)) % 1;
               Vec3 p = at.add(radial(X, Z, i * 2.4, edge * (1 - age * .18))).add(0, .78 * (1 - age * age), 0);
               int col = blend(GOLD, i % 3 == 0 ? 0x455364 : 0x7AD9C6, ease(age * 1.44));
               sight(SHARD, p, .043, .11, age * Math.PI + i, col, .95);
            }
            break;
         }
         default: return false;
      }
      return true;
   }

   void draw(Effects.Live live, Entity entity, float pt, double t, double left) {
      if (remaining <= 0 || left <= 0 || live.fx.ticks() <= 0) return;
      double saved = fade;
      try {
         fade *= Math.min(1, left / Math.min(7, live.fx.ticks() * .58)) * Math.min(1, .55 + .37 * t);
         drawEvent(live, entity, pt, t, left);
      } finally {
         fade = saved;
      }
   }

   private void drawEvent(Effects.Live live, Entity entity, float pt, double t, double left) {
      Network.Visual v = live.fx;
      String k = v.kind().startsWith("aura:") ? Auras.shape(v.kind().substring(5)) : v.kind();
      int c = v.color();
      double r = (double)v.width();
      Vec3 a = entity == null ? v.from() : entity.getPosition(pt);
      Vec3 b = v.to();
      Vec3 look = entity == null ? b.subtract(a).normalize() : entity.getViewVector(pt);
      if (look.lengthSqr() < 0.1) {
         look = Z;
      }

      double h = entity == null ? 1.8 : (double)entity.getBbHeight();
      double pct = sat(t / Math.max(1, t + left));
      if (k.startsWith("cast:")) {
         // Freeze the release in the world. A late turn must never drag the shot.
         Vec3 dir = b.subtract(v.from()).normalize();
         this.cast(k.substring(5), live.castOrigin(entity, pt, eye), dir, r, t, pct, c);
      } else if (k.startsWith("contact:")) {
         String var20 = k.substring(8);
         switch (var20) {
            case "zoltraak":
               if (a.distanceToSqr(b) > .25) {
                  Prisms.ray(this, a.lerp(b, pct * pct * pct), b, r * (1 - .74 * pct), t);
               }
               this.star(b, .45 * (1 - pct), ICE);
               break;
            case "volley":
               if (a.distanceToSqr(b) > 0.25) {
                  this.flash(a.lerp(b, Math.pow(pct, 3.0)), b, r, c, t, pct, false);
               }

               this.star(b, 0.45 * (1.0 - pct), 15203583);
               break;
            case "doragatte":
               star(b, .43 * (1 - pct), IVORY);
               for (int i = 0; i < 14; i++) {
                  Vec3 p = b.add(radial(X, Z, i * 2.4, pct * (.46 + noise(i)))).add(0, (noise(i) - pct) * pct * 2, 0);
                  double w = .052 + .125 * noise(i - 12);
                  sight(SHARD, p, .61 * w, w, pct * Math.PI + i, 0xAB9F8A, 1);
                  if (i % 3 == 0) sight(SMOKE + frame(t, i), p, .41, .27, i, 0xCEB997, .56 * (1 - pct));
               }
               break;
            case "nephtear":
               this.spray(b, 24, 10803967, 1.14, t, 10.0, 20);
               this.star(b, 0.41, 15203583);
               break;
            case "spears":
            case "catastravia":
               this.star(b, 0.73 * (1.0 - pct), 16774807);
               this.spray(b, 17, 16772219, 0.78, t, 10.0, 7);
         }
      } else {
         if (entity != null && switch (k) {
            case "beam", "thread", "blood", "ancient", "radiance", "stream", "thunder", "bolt", "petals", "fire_jet" -> true;
            default -> false;
         }) {
            if (live.launch == null || k.equals("thread")) {
               Vec3 aim = b.subtract(v.from()).normalize();
               if (aim.lengthSqr() < .1) aim = entity.getViewVector(pt);
               Vec3 tip = Sigils.anchor(entity, pt, aim, eye);
               live.launch = tip.distanceToSqr(v.from()) > 12 ? v.from() : tip;
            }
            a = live.launch;
         }
         switch (k) {
            case "shield":
               if (entity != null) {
                  this.shield(entity, pt, t, (int)r);
               }
               break;
            case "dome":
               this.dome(a, r, t, c);
               break;
            case "dispel":
               Enchantments.dispel(this, a, r, t, pct);
               break;
            case "unbind":
               Enchantments.unbind(this, b, r, t, pct);
               break;
            case "breach":
            case "breach_dome":
               Enchantments.breach(this, a, b, r, t, pct, k.equals("breach_dome"));
               break;
            case "trace":
               Perception.trace(this, a, r, t);
               break;
            case "memory":
               Perception.memory(this, a, b, r, t, c);
               break;
            case "appraisal":
               Perception.appraisal(this, a, b, r, t);
               break;
            case "sense":
               this.scan(a, r, t, pct, c);
               break;
            case "danger":
            case "safe": {
               double rise = Math.min(1.0, t * 0.11);
               double y = -0.39 + 0.86 * rise;
               this.wheel(12, a.add(0.0, y, 0.0), X, Z, r, t * 0.048, c, 0.94 * (1.0 - pct));

               for (int i = 0; i < 4; i++) {
                  Vec3 corner = a.add(radial(X, Z, (Math.PI / 4) + (double)i * Math.PI / 2.0, r * 0.93));
                  this.line(corner.add(0.0, y - 0.26, 0.0), corner.add(0.0, y, 0.0), 0.024, c, 0.96 * (1.0 - pct));
                  this.star(corner.add(0.0, y, 0.0), 0.068, c);
               }

               if (t > 6.0) {
                  Vec3 p = a.add(0.0, 0.82 + 0.047 * Math.sin(t * 0.21), 0.0);
                  Vec3 xx = side(this.eye.subtract(p).normalize()).scale(-1.0);
                  this.sight(1, p, 0.59, 0.58, 0.0, c, 0.34);
                  if (k.equals("danger")) {
                     this.line(p.add(0.0, 0.19, 0.0), p.add(0.0, -0.045, 0.0), 0.069, c, 1.0);
                     sight(BALL, p.add(0, -.155, 0), .053, .053, 0, IVORY, 1);
                  } else {
                     Vec3 joint = p.add(xx.scale(-0.067)).add(0.0, -0.11, 0.0);
                     this.line(p.add(xx.scale(-0.195)).add(0.0, 0.02, 0.0), joint, 0.057, c, 1.0);
                     this.line(joint, p.add(xx.scale(0.19)).add(0.0, 0.16, 0.0), 0.057, c, 1.0);
                  }
               }
               break;
            }
            case "ancient":
            case "radiance":
               this.flash(a, b, r, c, t, pct, k.equals("ancient"));
               break;
            case "thunder":
            case "bolt":
               this.lightning(a, b, r, c, t, k.equals("thunder"));
               break;
            case "slash":
            case "backslash":
            case "cut":
               this.cut(a, b, r, c, t, pct, k);
               break;
            case "stream":
            case "blood":
            case "petals":
               this.flow(a, b, r, c, t, pct, k);
               break;
            case "flame":
               this.flame(a, b, t, pct);
               break;
            case "fire_jet":
               Currents.fireJet(this, a, b, r, t, left);
               break;
            case "pillar":
               Currents.pillar(this, a, b, r, t, left);
               break;
            case "vortex":
               this.tornado(a, r, t, c == 16750677);
               break;
            case "mist":
            case "wind":
            case "strands":
               this.twirl(a, r, t, c, k);
               break;
            case "prison":
            case "crown":
            case "cage":
            case "sleep":
            case "cloak":
            case "lasso":
               this.bind(a, r, h, t, c, k);
               break;
            case "sight":
               if (entity != null) Bindings.loops(this, entity, a, h, t, c);
               break;
            case "wings":
               this.wings(a, look, r, t);
               break;
            case "scales":
               scales(a.lerp(b, .55).add(0, .25, 0), side(look), .28 * Math.sin(t * .275) * Math.exp(-t * .043) + .18 * pct, c);
               break;
            case "gold":
               this.floor(live, a, r, t);
               break;
            case "gild":
               if (!(this.eye.distanceToSqr(a.add(0.0, h * 0.88, 0.0)) < 0.78)) {
                  double radius = entity == null ? 0.48 : (double)entity.getBbWidth() * 0.67;

                  for (int i = 0; i < 6; i++) {
                     double s = (t * 0.027 + noise(i)) % 1.0;
                     Vec3 px = a.add(radial(X, Z, (double)i * 2.4, radius)).add(0.0, h * s, 0.0);
                     this.star(px, 0.136 * Math.pow(Math.sin(Math.PI * s), 4.0), 16777119);
                  }
               }
               break;
            case "heal":
            case "antidote":
            case "diagnose":
            case "poison_test":
               Bindings.treatment(this, a, h, look, r * .61, t, pct, k, c);
               break;
            case "lift_item":
               Updraft.pull(this, a, b, t, pct);
               break;
            case "lift": // The existing B02 flight toggle uses this wire key.
               if (entity != null) Updraft.hover(this, a, entity.getViewYRot(pt), t);
               break;
            case "garden":
               garden(a, r, t, pct);
               break;
            case "frost":
               Hoarfrost.draw(this, a, look, r, t);
               break;
            case "thread":
               thread(a, b, r, c, t, pct);
               break;
            case "beam":
            case "streak":
               if (c == 13871855) {
                  Vec3 dir = b.subtract(a).normalize();
                  Vec3 side = side(dir), up = side.cross(dir);
                  double width = r * (1 - .53 * pct);
                  stroke.reset();
                  stroke.append(a, width * .31);
                  stroke.append(a.lerp(b, .24), width * 1.23);
                  stroke.append(a.lerp(b, .87), width * .89);
                  stroke.append(b, 0);
                  stroke.light(0xA385CE, 0x44306E, 0x100E21, .99);
                  for (int i = 0; i < 12; i++) {
                     double u = (noise(i) + t * .14) % 1;
                     Vec3 p = a.lerp(b, u).add(radial(side, up, i * 2.4, width * (.56 + .77 * noise(11-i))));
                     dust(p, .051, 0xB7A3FF, .9, t, i);
                  }
               } else {
                  glow(a, b, r * (1 - .53 * pct), c, 1);
               }
               star(b, r * 2.61, c);
               break;
            case "path":
               LocalPlayer user = Minecraft.getInstance().player;
               if (user != null) {
                  Vec3 start = user.position().add(0.0, 0.36, 0.0);
                  Vec3 end = start.lerp(b, Math.min(1.0, 26.0 / Math.max(0.01, start.distanceTo(b))));
                  Vec3 nx = end.subtract(start).normalize();
                  int count = Math.clamp((long)((int)start.distanceTo(end)), 1, 26);

                  for (int i = 1; i <= count; i++) {
                     Vec3 at = start.lerp(end, ((double)(i - 1) + t * 0.047 % 1.0) / (double)count);
                     this.sight(17, at, r, r, 0.0, c, 0.61 + 0.32 * Math.cos((double)i - t * 0.25));
                     this.line(at, at.add(nx.scale(0.27)), 0.024, c, 0.63);
                  }
               }
               break;
            case "gate":
               for (Vec3 pos : new Vec3[]{a, b}) {
                  this.seal(pos.add(0.0, 1.0, 0.0), side(look).cross(UP), r * (0.6 + 0.45 * Math.sin(Math.PI * pct)), t, c, 10, 0.97);
               }
               break;
            case "intent":
               for (int i = 0; i < 8; i++) {
                  Vec3 tip = a.lerp(b, ((double)i + t * 0.073 % 1.0) / 8.0);

                  for (int s : new int[]{-1, 1}) {
                     this.line(tip, tip.subtract(look.scale(0.18)).add(side(look).scale(0.08 * (double)s)), 0.033, c, 0.95);
                  }
               }
               break;
            case "foot": {
               Vec3 n = look.multiply(1, 0, 1).normalize();
               if (n.lengthSqr() < .1) n = Z;
               Vec3 o = a.add(0, .033, 0);
               if (c == 15354728) {
                  quad(CHIP, o, X.scale(r), Z.scale(r), c, .91);
               } else {
                  Vec3 x = side(n);
                  int tint = c == 16768404 ? 0x99EEFF : 0x728DAD;
                  quad(GLOW, o, x.scale(1.1*r), n.scale(1.9*r), tint, .61);
                  quad(BALL, o, x.scale(.59*r), n.scale(.96*r), tint, .93);
                  for (int i = -1; i <= 1; i++) {
                     Vec3 toe = o.add(n.scale((1 - .09 * Math.abs(i)) * r)).add(x.scale(.36 * r * i));
                     quad(BALL, toe, x.scale(.155*r), n.scale(.19*r), blend(tint, c, .22), .98);
                  }
               }
               break;
            }
            case "sword":
               blade(a, look, t, c);
               break;
            case "ridge":
               ridge(live, a, b, r, t, left, c);
               break;
            case "rock":
               rock(a, b, r, t, pct, c, v.ticks() == 3);
               break;
            case "plane":
               plane(a, b, r, t, c);
               break;
            case "flip":
               flip(a, b, r, pct);
               break;
            case "chaos":
               this.flower(a, r, t);
               break;
            case "leaf_guard":
               Vec3 tangent = side(look);
               Vec3 up = tangent.cross(look);
               this.wheel(62, a, tangent, up, r * (0.8 + 0.35 * Math.sin(Math.PI * pct)), 0.38, 10611054, 0.95);
               this.star(a, 0.47 * (1.0 - pct), 16774875);
               this.spray(a, 20, c, 0.67, t, (double)v.ticks(), 7);
               break;
            case "drain":
               for (int i = 0; i < 10; i++) {
                  double ux = (pct * 1.16 + (double)i * 0.033) % 1.0;
                  Vec3 tip = a.lerp(b, ux).add(0.0, 0.27 * Math.sin(ux * Math.PI), 0.0).add(side(look).scale(0.13 * Math.sin(7.0 * ux)));
                  this.sight(17, tip, 0.038, 0.061, t * 0.065 + (double)i, i == 0 ? 16777215 : c, 0.95);
               }
               break;
            case "tod":
               this.seal(a.add(0.0, 0.063, 0.0), UP, r, t * 0.5, c, 13, 0.68);

               for (int i = 0; i < 28; i++) {
                  Vec3 tip = a.add(radial(X, Z, (double)i * 2.4 + t * 0.02, r * (0.76 + 0.19 * Math.cos((double)i))))
                     .add(0.0, (t * 0.027 + (double)i * 0.35) % 2.6, 0.0);
                  this.sight(21, tip, 0.12, 0.14, t * 0.024 + (double)i, c, 0.91);
               }
               break;
            case "fracture":
            case "collapse":
               this.fracture(a, look, t, pct, c, k.equals("collapse"));
               break;
            case "dissolve":
               this.disperse(a, r, pct, c);
               break;
            case "ring":
            case "blast":
            case "release":
            case "ungild":
            case "break":
            case "unmask":
               boolean blast = k.equals("blast");
               boolean ring = k.equals("ring");
               Vec3 o = a.add(0.0, 0.064, 0.0);
               double size = r * (1.0 - Math.pow(1.0 - pct, 3.0));
               if (ring && impulse(o, r, size, t, pct, c)) break;
               if (blast && c == 16753777) {
                  circle(o, X, Z, size, 60, 0, .084, IVORY, .97, 0);
               } else if (ring || blast && c != 3875927) {
                  wheel(RIPPLE, o, X, Z, size, 0, c, .76);
               }

               if (blast) {
                  this.burst(o, size, r, t, pct, c);
               } else if (k.equals("ungild")) {
                  for (int i = 0; i < 26; i++) {
                     Vec3 p = a.add(radial(X, Z, (double)i * 2.4, 0.36 + 0.65 * pct)).add(0.0, Math.max(0.09, h * noise(i) - pct * pct), 0.0);
                     double s = 1 - .48 * pct;
                     sight(i % 3 == 0 ? GEM : SHARD, p, .049 * s, .092 * s, t * .12 + i, blend(GOLD, 0x7EE4D5, ease(pct)), .94);
                     if (i % 4 == 0) dust(p, .095, ICE, pct, t, i);
                  }
               } else {
                  this.spray(o, ring ? 17 : 24, c, r, t, (double)v.ticks(), ring ? 11 : 37);
               }
         }
      }
   }
}
