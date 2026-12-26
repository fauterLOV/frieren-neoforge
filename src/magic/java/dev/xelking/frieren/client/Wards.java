package dev.xelking.frieren.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import java.util.ArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

class Wards extends Brush {
   Wards(BufferBuilder b, Matrix4f pose, Vec3 eye) {
      super(b, pose, eye);
   }

   void shield(Entity e, float pt, double t, int hp) {
      Vec3 n = e.getViewVector(pt);
      Vec3 x = side(n);
      Vec3 y = x.cross(n);
      Vec3 origin = e.getEyePosition(pt).add(n.scale(1.65)).subtract(y.scale(0.16));
      boolean self = e == Minecraft.getInstance().getCameraEntity() && Minecraft.getInstance().options.getCameraType().isFirstPerson();
      double r = 0.286;

      for (int q = -2; q <= 2; q++) {
         for (int j = -2; j <= 2; j++) {
            int layer = Math.max(Math.abs(q), Math.max(Math.abs(j), Math.abs(q + j)));
            if (layer <= 2 && (hp != 2 || layer != 2 || (q + 2 * j) % 3 == 0) && (hp > 1 || layer <= 1)) {
               double enter = Math.clamp((t + 1.0 - (double)layer * 1.16) / 3.55, 0.0, 1.0);
               if (!(enter <= 0.0)) {
                  double u = ((double)q + 0.5 * (double)j) * Math.sqrt(3.0) * r;
                  double v = (double)j * 1.5 * r;
                  Vec3 at = origin.add(x.scale(u)).add(y.scale(v)).subtract(n.scale((u * u + v * v) * 0.09));
                  double w = r * enter;
                  Vec3 right = x.subtract(n.scale(0.18 * u)).scale(w * 0.866);
                  Vec3 up = y.subtract(n.scale(0.18 * v)).scale(w);
                  double wave = Math.max(0.0, 1.0 - Math.abs(t * 0.16 % 6.0 - 1.28 - (double)layer));
                  int tint = hp == 1 ? 16764562 : 9759487;
                  this.quad(7, at, right, up, tint, (self ? 0.38 : 0.85) + wave * 0.38);
                  this.quad(6, at, right.scale(1.044), up.scale(1.044), tint, 0.58);
                  this.quad(6, at, right, up, 15597567, self ? 0.73 : 0.96);
                  if (wave > 0.61 && (q - j) % 3 == 0) {
                     this.star(at.add(up), 0.085 * wave, 15203583);
                  }
               }
            }
         }
      }
   }

   void fracture(Vec3 origin, Vec3 n, double t, double q, int tint, boolean all) {
      Vec3 x = side(n);
      Vec3 y = x.cross(n);
      double launch = 1.0 - Math.pow(1.0 - q, 3.0);
      int cracks = all ? 12 : 6;

      for (int i = 0; i < cracks; i++) {
         double angle = (Math.PI * 2) * (double)i / (double)cracks + 0.2 * noise(i);
         double w = (all ? 0.94 : 0.47) * (0.6 + 0.7 * noise(41 + i)) * launch;
         Vec3 end = origin.add(radial(x, y, angle, w));
         Vec3 mid = origin.add(radial(x, y, angle + 0.29, w * 0.6));
         this.glow(origin, mid, 0.019 * (1.0 - q), tint, 0.92);
         this.glow(mid, end, 0.014 * (1.0 - q), 15203583, 0.94);
         if (i % 2 == 1) {
            this.glow(mid, mid.add(radial(x, y, angle + 0.87, w * 0.36)), 0.011 * (1.0 - q), 15203583, 0.85);
         }
      }

      for (int ix = 0; ix < (all ? 47 : 15); ix++) {
         double angle = (double)ix * 2.4;
         double travel = 0.3 + noise(21 - ix) * 0.84;
         Vec3 at = origin.add(radial(x, y, angle, (all ? 0.38 : 0.14) * noise(ix) + launch * travel * (all ? 1.2 : 0.52)))
            .add(n.scale(q * (0.18 + noise(ix) * 0.65)))
            .add(0.0, q * (0.53 - 1.59 * q), 0.0);
         double r = (0.037 + noise(ix + 64) * 0.083) * (1.0 - 0.47 * q);
         if (ix % 4 == 0) {
            Vec3 u = radial(x, y, t * 0.12 + (double)ix, r);
            Vec3 v = radial(x, y, t * 0.12 + (double)ix + (Math.PI / 2), r * 1.13).add(n.scale(0.32 * r));
            this.quad(7, at, u, v, tint, 0.89);
            this.quad(6, at, u, v, 15203583, 0.92);
         } else {
            this.sight(24, at, r * 0.79, r * 1.38, t * 0.27 + (double)ix, ix % 3 == 0 ? 16777215 : tint, 1.0);
         }
      }

      this.wheel(5, origin, x, y, 0.54 * launch, 0.0, tint, 0.9 * (1.0 - q));
      this.star(origin, 0.31 * (1.0 - q), 15203583);
   }

   void disperse(Vec3 base, double r, double q, int c) {
      for (int i = 0; i < 224; i++) {
         double v = ((double)i + 0.5) / 224.0;
         double fall = Math.max(0.0, q - 0.21 * noise(i));
         Vec3 n = radial(X, Z, (double)i * 2.39996, Math.sqrt(1.0 - v * v)).add(0.0, v, 0.0);
         Vec3 p = base.add(n.scale(r * (1.0 + (0.27 * noise(i) - 0.13) * fall))).add(0.0, fall * (0.51 - 3.8 * fall), 0.0);
         double half = (0.049 + 0.26 * noise(i + 67)) * (1.0 - q * 0.74);
         this.sight(24, p, half, half * 1.23, q * 7.0 + (double)i, i % 4 == 0 ? 15203583 : c, 0.91);
         if (i % 9 == 0) {
            this.star(p, 0.135 * (1.0 - q), 15203583);
         }
      }
   }

   void burst(Vec3 at, double edge, double radius, double t, double q, int col) {
      boolean near = eye.distanceToSqr(at) < 900;
      if (col == 3875927) { // A short, black-centred flash, with a narrow corona.
         double r = radius * (.09 + .29 * Math.sin(Math.PI * Math.pow(q, .64))) * (1 - q * .62);
         Vec3 view = eye.subtract(at).normalize();
         Vec3 x = side(view), y = x.cross(view);
         sight(GLOW, at, 2.9*r, 2.9*r, 0, 0xC083FF, .92);
         for (int i = 0; i < (near ? 27 : 14); i++) {
            double angle = i * 2.4 + t * .011;
            Vec3 axis = radial(x, y, angle, r);
            Vec3 arm = axis.cross(view).scale(.08 + .074 * noise(i));
            Vec3 p = at.add(axis.scale(.77));
            Vec3 tip = at.add(axis.scale(1.1 + .84 * noise(i + 22)));
            face(p.add(arm), tip, p.subtract(arm), p, i % 3 == 0 ? PEARL : 0xC777FF, .93);
            line(p, tip, r * .022, ICE, 1);
         }
         sight(BALL, at, r * 1.27, r * 1.27, 0, 0xB54BFF, 1);
         sight(BALL, at, r * 1.13, r * 1.13, 0, WHITE, 1);
         sight(BALL, at, r, r, 0, 0, 1);
         return;
      }
      if (col == 16753777) {
         double heat = (1 - ease(q * 1.78));
         if (heat > 0) {
            Vec3 top = at.add(0, radius * (1.1 + q), 0);
            double w = radius * (.13 + .27 * heat);
            stroke.reset();
            stroke.append(at, w);
            stroke.append(at.lerp(top, .21), w * .82);
            stroke.append(at.lerp(top, .86), w * .63);
            stroke.append(top, w * .46);
            stroke.append(top.add(0, 1.32 * w, 0), 0);
            stroke.light(0xFF9C50, GOLD, WHITE, Math.sqrt(heat));
            stroke.band(-.27, .29, WHITE, Math.sqrt(heat));
            for (int i = 0; i < 10; i++) {
               double u = (noise(i) + t * .069) % 1;
               Vec3 p = at.lerp(top, u).add(radial(X, Z, i * 2.4, w * (.44 + .21 * noise(i - 8))));
               Vec3 end = p.add(0, (.62 + 1.72 * noise(i + 7)) * heat, 0);
               band(FLARE + frame(t, i), p, end, .19, IVORY, heat);
            }
            sight(GLOW, at, w * 2, w, 0, IVORY, heat);
         }
         for (int i = 0; i < (near ? 64 : 32) && remaining > 0; i++) {
            double angle = i * 2.4;
            Vec3 dir = radial(X, Z, angle, 1);
            Vec3 p = at.add(dir.scale(edge)).add(0, .21 + .91 * noise(i) * Math.sin(q * Math.PI), 0);
            sight(SMOKE + frame(t, i), p, .84, .41, .14 * Math.sin(i), 0xFFD06A, .59);
            band(FLARE + frame(t, i), p, p.add(dir.scale(.87)), .17, IVORY, .89);
            dust(p.add(0, .27, 0), .16, GOLD, .98, t, i);
         }
         return;
      }
      int light = col == 11291559 ? 0xEA91EA : 0xFFCF67;
      double core = radius * (.21 + .41 * Math.sin(q * Math.PI)) * (1 - q);
      sight(GLOW, at, core * 2, core * 2, 0, light, .94);
      sight(BALL, at, core, core, 0, IVORY, .93);
      for (int i = 0; i < (near ? 69 : 36) && remaining > 0; i++) {
         double angle = i * 2.39996;
         double w = .34 + .66 * noise(71 - i);
         Vec3 dir = radial(X, Z, angle, 1);
         Vec3 p = at.add(dir.scale(edge * w)).add(0, radius * q * (1.47 * noise(i) + .27 - q), 0);
         double r = radius * (.016 + .037 * noise(i + 11)) * (1 - q * .65);
         if (i % 4 == 0) {
            sight(SHARD, p, .56*r, r, t * .21 + i, 0xA166BA, .96);
         } else {
            band(FLARE + frame(t, i), p.subtract(dir.scale(r * 4)), p, r, light, .89);
            sight(SPARK, p, r * .74, r * .94, angle, IVORY, .97);
         }
         if (i % 2 == 0) {
            Vec3 dust = at.add(dir.scale(edge)).add(0, radius * q * (.16 + .26 * noise(i)), 0);
            sight(SMOKE + frame(t, i), dust, radius * .14, radius * .095, .18 * Math.cos(i), 0xDA975D, .74 * (1 - q));
         }
      }
   }

   private static final int[] BLOSSOMS = {0xFC6C82, 0x96AEFF, 0xFFDC56, 0xFFF9EB, 0xFFABBE};

   void garden(Vec3 a, double r, double t, double pct) {
      if (r <= 1) {
         double grow = ease(.065 * t);
         Vec3 bloom = a.add(0, .17 + .61 * grow, 0);
         Vec3 face = eye.subtract(bloom).normalize();
         Vec3 x = side(face), y = x.cross(face);
         sight(GLOW, bloom, .56, .54, 0, GOLD, .57);
         for (int i = 0; i < 10; i++) {
            Vec3 d = radial(x, y, i * TAU / 10 + t * .014, .12 * grow);
            quad(63, bloom.add(d), d.cross(face).scale(.48), d, WHITE, .9);
         }
         sight(BALL, bloom, .069, .069, 0, 0xFFD14D, 1);
         for (int i = 0; i < 6; i++) {
            double v = (noise(i) + t * .023) % 1;
            Vec3 p = bloom.add(radial(X, Z, i * 2.4, .22)).add(0, .47 * v, 0);
            dust(p, .042, IVORY, Math.sin(v * Math.PI), t, i);
         }
         return;
      }
      int count = eye.distanceToSqr(a) > 784 ? 59 : 118;
      for (int i = 0; i < count && remaining > 0; i++) {
         double u = Math.sqrt(noise(i + 42));
         double drift = sat((pct - .48 * u) / .52);
         if (drift <= 0 || drift >= 1) continue;
         boolean open = i % 3 == 0;
         double w = (.067 + noise(i - 9) * .073) * (.41 + .59 * ease(drift * 5));
         Vec3 p = a.add(radial(X, Z, i * 2.4 + t * .01, r * u)).add(0, drift * (open ? .87 : 1.71), 0);
         double alpha = Math.sin(drift * Math.PI);
         sight(open ? FLOWER : PETAL, p, w, w * (open ? 1 : .37 + .63 * Math.abs(Math.sin(i + t * .15))),
               i + t * .09, BLOSSOMS[i % BLOSSOMS.length], alpha);
         if (open) sight(BALL, p, w*.28, w*.28, 0, GOLD, alpha);
      }
   }

   void flower(Vec3 base, double r, double t) {
      double grow = 1.0 - Math.pow(1.0 - Math.min(1.0, t * 0.086), 3.0);
      double s = 1.53 * grow;
      double lean = 0.095 * Math.cos(t * 0.063);
      Vec3 crown = base.add(lean, s, 0.062 * Math.sin(0.061 * t));

      stroke.reset();
      for (int i = 0; i <= 8; i++) {
         double u = i / 8.0;
         Vec3 p = base.lerp(crown, u).add(.084 * Math.sin(u * TAU) * grow, 0, 0);
         stroke.append(p, (.24 - .097 * u) * grow);
      }
      stroke.prepare();
      stroke.band(-.58, .58, 0x365438, 1);
      stroke.band(-.33, .47, 0x67964D, .97);
      stroke.band(-.21, -.08, 0xACD751, .89);
      for (int i = 0; i < 6 && remaining > 0; i++) {
         Vec3 dir = radial(X, Z, i * 2.4, 1);
         Vec3 across = dir.cross(UP);
         stroke.reset();
         for (int j = 0; j <= 9; j++) {
            double u = j / 9.0;
            double reach = Math.min(3.9, r) * (.52 + .44 * noise(i)) * grow;
            Vec3 p = base.add(dir.scale(reach * u)).add(across.scale(.26 * u * Math.sin(9*u + i)))
                  .add(0, .055 + (1-u) * .34 * grow + (i == 0 ? u*u*u * .77 : 0), 0);
            stroke.append(p, .085 * (1.09 - u));
         }
         stroke.ribbon(0x4B8F6A, 0x5ACCAF, .85);
         double f = (t * .062 + noise(i)) % 1;
         double index = 9 * (i == 0 ? f : 1 - f);
         int j = Math.min(stroke.count - 2, (int)index);
         if (j >= 0) {
            Vec3 p = stroke.points[j].lerp(stroke.points[j + 1], index - j);
            dust(p, .099, 0x50E7CE, .92, t, 0);
         }
      }

      for (int i = 0; i < 9; i++) {
         double u = (double)i * (Math.PI * 2) / 9.0;
         Vec3 along = radial(X, Z, u, grow * (0.84 + 0.25 * Math.cos((double)(i * 3))))
            .add(0.0, 0.19 + 0.23 * grow + 0.094 * Math.sin(t * 0.14 + (double)i), 0.0);
         Vec3 side = radial(X, Z, u + (Math.PI / 2), grow * 0.49);
         Vec3 p = base.add(0.0, s * (0.21 + 0.094 * (double)(i % 3)), 0.0).add(along);
         this.quad(62, p, side, along, i % 2 == 0 ? 8696402 : 11189590, 1.0);
         if (i == 0) star(p.add(along), .133 * grow, PEARL);
      }

      double bloom = Math.clamp((t - 4.0) * 0.12, 0.0, 1.0);

      for (int layer = 0; layer < 2; layer++) {
         for (int i = 0; i < 8; i++) {
            double u = (double)i * (Math.PI * 2) / 8.0 + (double)layer * 0.38;
            double width = bloom * (layer == 0 ? 0.63 : 0.4);
            Vec3 axis = radial(X, Z, u, width).add(0.0, (0.35 - 0.26 * bloom + (double)layer * 0.19 + 0.049 * Math.cos(0.11 * t + (double)i)) * grow, 0.0);
            Vec3 tangent = radial(X, Z, u + (Math.PI / 2), (layer == 0 ? 0.45 : 0.34) * grow);
            this.quad(63, crown.add(axis), tangent, axis, layer == 0 ? 13849449 : 16759202, 1.0);
         }
      }

      Vec3 heart = crown.add(0, .12 * grow, 0);
      sight(GLOW, heart, .57 * grow, .41 * grow, 0, GOLD, .83);
      sight(BALL, heart, .27 * grow, .19 * grow, 0, 0xF5A848, .98);
      for (int i = 0; i < 10; i++) {
         Vec3 p = crown.add(radial(X, Z, i * TAU / 10, .24 * grow)).add(0, .32 * grow + .075 * Math.sin(t * .15 + i), 0);
         sight(i % 2 == 0 ? GEM : SPARK, p, .051 * grow, .086 * grow, i, i % 2 == 0 ? 0x64DDAB : GOLD, .97);
      }

      for (int i = 0; i < 43; i++) {
         double h = (noise(i) + t * 0.014) % 1.0;
         Vec3 p = base.add(radial(X, Z, (double)i * 2.4 + t * 0.012, r * Math.sqrt(noise(42 - i)))).add(0.0, h * 2.24, 0.0);
         this.sight(i % 4 == 0 ? 15 : 1, p, 0.19, 0.21, t * 0.04 + (double)i, i % 4 == 0 ? 15430282 : 16765533, 0.78 * Math.sin(h * Math.PI));
      }

      this.wheel(2, base.add(0.0, 0.055, 0.0), X, Z, r, 0.0, 14655139, 0.12);
   }

   void dome(Vec3 base, double radius, double t, int c) {
      Vault.draw(this, base, radius, t, c);
   }

   void bind(Vec3 a, double radius, double h, double t, int c, String kind) {
      boolean bird = kind.equals("lasso");
      boolean cloak = kind.equals("cloak");
      if (!(this.eye.distanceToSqr(a.add(0.0, h * 0.8, 0.0)) < 0.58)) {
         if (!kind.equals("crown") && !kind.equals("sleep")) {
            if (kind.equals("prison")) {
               Enchantments.seal(this, a, radius, h, t);
            } else {
               double r = radius * (bird ? 0.76 : 0.7);
               double growth = Math.clamp((t + 1.0) * 0.25, 0.0, 1.0);
               int loops = bird ? 1 : (cloak ? 5 : 3);

               for (int j = 0; j < loops; j++) {
                  double y = (bird ? 0.54 : (0.16 + (double)j * 0.72 / (double)(loops - 1))) * h;
                  double tilt = bird ? 0.0 : (double)(j % 2 == 0 ? 1 : -1) * h * (cloak ? 0.046 : 0.073);
                  Vec3 axis = Z.scale(r);
                  Vec3 other = X.scale(r).add(0.0, tilt, 0.0);

                  for (int i = 0; i < 16; i++) {
                     double u = (Math.PI * 2) * (double)i / 16.0 + 0.023 * t;
                     Vec3 o = a.add(0.0, y, 0.0);
                     Vec3 p = o.add(radial(axis, other, u, growth));
                     Vec3 q = o.add(radial(axis, other, u + (Math.PI / 8), growth));
                     double l = cloak ? 0.24 : (bird ? 0.026 : 0.071);
                     if (cloak) {
                        this.band(40 + frame(t, i), p, q, l, c, 0.34);
                     } else {
                        this.glow(p, q, l, c, 0.94);
                        if ((i + j * 3) % 8 == 0) {
                           this.star(p, bird ? 0.045 : 0.09, c);
                        }
                     }
                  }
               }
            }
         } else {
            boolean rest = kind.equals("sleep");
            Vec3 o = a.add(0.0, h + 0.23 + 0.055 * Math.sin(t * 0.12), 0.0);

            for (int ix = 0; ix < (rest ? 4 : 7); ix++) {
               Vec3 v = o.add(radial(X, Z, t * 0.061 + (double)ix * (Math.PI * 2) / (double)(rest ? 4 : 7), radius * 0.59))
                  .add(0.0, 0.068 * Math.sin((double)ix + t * 0.18), 0.0);
               if (rest) {
                  this.sight(15, v, 0.064, 0.082, t * 0.04 + (double)ix, c, 0.89);
               } else {
                  sight(GEM, v, .046, .091, .16 * Math.sin(ix + t * .08), c, .99);
                  this.star(v, 0.081, 16437376);
               }
            }
         }
      }
   }

   void floor(Effects.Live live, Vec3 a, double radius, double t) {
      ClientLevel level = Minecraft.getInstance().level;
      if (level != null) {
         if (live.tiles == null || (long)t - live.rescan >= 20L) {
            live.rescan = (long)t;
            live.tiles = new ArrayList<>();
            BlockPos p = BlockPos.containing(a);
            int r = (int)Math.ceil(Math.min(8.0, radius));

            for (int x = -r; x <= r; x++) {
               for (int z = -r; z <= r; z++) {
                  if (x * x + z * z <= r * r) {
                     for (int y = 3; y >= -4; y--) {
                        BlockPos pos = p.offset(x, y, z);
                        BlockState state = level.getBlockState(pos);
                        if (state.isCollisionShapeFullBlock(level, pos)) {
                           for (Direction dir : Direction.values()) {
                              if (dir != Direction.DOWN) {
                                 BlockPos near = pos.relative(dir);
                                 if (!level.getBlockState(near).isCollisionShapeFullBlock(level, near)) {
                                    Vec3 n = Vec3.atLowerCornerOf(dir.getNormal());
                                    live.tiles
                                       .add(
                                          new Effects.Panel(pos.getCenter().add(n.scale(0.504)), n, Math.hypot((double)x, (double)z) + 0.15 * noise(x * 14 + z))
                                       );
                                 }
                              }
                           }

                           if (y < 0) {
                              break;
                           }
                        }
                     }
                  }
               }
            }
         }

         for (Effects.Panel panel : live.tiles) {
            double k = t * 0.45 - panel.distance();
            if (!(k < 0.0)) {
               Vec3 p = panel.at();
               Vec3 n = panel.normal();
               if (!(this.eye.subtract(p).dot(n) < 0.0)) {
                  double r = Math.min(0.501, 0.105 + k * 0.33);
                  double shine = Math.max(0.0, 1.0 - Math.abs(t % 63.0 * 0.24 - panel.distance() - 0.5));
                  int color = n.y > 0.0 ? 16766007 : (n.x != 0.0 ? 15109139 : 16755989);
                  this.quad(28, p, side(n).scale(r), n.cross(side(n)).scale(r), color, 0.988);
                  if (shine > 0.0) {
                     this.quad(28, p, side(n).scale(r), n.cross(side(n)).scale(r), 16776385, shine * 0.57);
                  }

                  if (k < 1.4 || shine > 0.81 && (int)(p.x + p.z * 6.0) % 3 == 0) {
                     this.star(p.add(0.0, 0.17, 0.0), 0.19, 16774875);
                  }
               }
            }
         }
      }
   }

   void scan(Vec3 at, double radius, double t, double pct, int c) {
      if (pct <= 0 || pct >= 1 || radius <= 0) return;
      double reach = radius * pct * (2 - pct);
      double alpha = Math.min(1, pct * 8) * Math.min(1, (1 - pct) * 6);
      boolean distant = eye.distanceToSqr(at) > 24 * 24;
      Vec3 center = at.add(0, .27, 0);
      // B07: keep the three waveforms in phase as the pulse expands.
      for (int ring = 0; ring < 3 && remaining > 0; ring++) {
         double fraction = ring == 0 ? .5 : ring == 1 ? 2.0 / 3 : 1;
         int count = (int)((distant ? 96 : 192) * fraction);
         double r = reach * fraction;
         double width = TAU * r / count * .21;
         for (int i = 0; i < count && remaining > 0; i++) {
            double angle = TAU * i / count;
            double seed = noise(i + 317 * ring);
            double pulse = Math.max(0, Math.cos(13 * angle - t * .29 + ring));
            double h = .06 + seed * (.085 + .125 * pulse * pulse);
            Vec3 p = center.add(radial(X, Z, angle, r));
            sight(BALL, p, width, h, 0, seed > .55 ? c : 0x63AAFF, alpha * (.64 + .36 * seed));
         }
      }

      // The bright peaks sweep continuously. Only private server marks identify creatures.
      for (int peak = 0; peak < 2 && remaining > 0; peak++) {
         double angle = 2.25 + .08 * t + peak * TAU / 3;
         double height = Math.min(1, reach / 5) * (1.15 + .16 * Math.sin(t * .42 + peak));
         for (int i = -2; i <= 2; i++) {
            double h = height / (1 + Math.abs(i));
            Vec3 p = center.add(radial(X, Z, angle + i * .022, reach * .5)).add(0, h * .45, 0);
            sight(GLOW, p, .24, h, 0, 0x62DDFF, .54 * alpha);
            sight(BALL, p, .045, h * .55, 0, i == 0 ? ICE : 0x89ECFF, alpha);
         }
      }
   }
}
