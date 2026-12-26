package dev.xelking.frieren.client;

import net.minecraft.world.phys.Vec3;
import static dev.xelking.frieren.client.Brush.*;

final class Prisms {
   private static final int CYAN = 0x78E5FD;
   private static final int LILAC = 0xCB9CFF;
   private static final int RIME = 0xBCEAFF;

   private Prisms() {}

   static void zoltraak(Brush ink, Vec3 center, Vec3 normal, double charge, double age) {
      double distance = ink.eye.distanceToSqr(center);
      boolean local = distance < 4;
      boolean detail = distance < 324;
      double radius = (.23 + .61 * Math.sqrt(charge)) * (local ? .59 : 1) * (1 + .06 * ease(age / 3));
      double turn = -.35 * (1 - charge);
      Vec3 right = side(normal);
      Vec3 up = right.cross(normal);
      double opacity = (.3 + .7 * charge) * (local ? .77 : 1);
      double width = radius * .013;
      ink.wheel(GLOW, center, right, up, radius * 1.32, 0, CYAN, opacity * .34);
      if (detail) {
         ink.circle(center, right, up, radius, 60, turn, width, RIME, opacity, 0);
         ink.circle(center, right, up, radius * .965, 60, turn, width * .7, CYAN, opacity, 0);
         ink.circle(center, right, up, radius * .84, 60, turn, width, PEARL, opacity, 0);
         for (int glyph = 0; glyph < 60 && ink.remaining > 0; glyph++) {
            Vec3 axis = radial(right, up, turn + glyph * TAU / 60, radius);
            Vec3 mark = center.add(axis.scale(.902));
            Vec3 across = axis.cross(normal);
            if (glyph % 5 == 0) {
               ink.line(mark.subtract(axis.scale(.04)), mark.add(axis.scale(.04)), width, PEARL, opacity);
               ink.line(mark.subtract(across.scale(.025)), mark.add(across.scale(.025)), width, RIME, opacity);
            } else {
               ink.quad(RING, mark, axis.scale(.041), across.scale(.029), RIME, opacity);
            }
         }
      } else {
         ink.wheel(DIAL, center, right, up, radius, turn, RIME, opacity);
      }
      ink.wheel(RING, center, right, up, radius * .12, turn, PEARL, opacity);
      for (int index = 0; index < 6; index++) {
         double angle = turn + index * TAU / 6;
         Vec3 axis = radial(right, up, angle, radius);
         Vec3 across = axis.cross(normal);
         Vec3 node = center.add(axis.scale(.53));
         ink.wheel(RING, node, right, up, radius * .19, angle, RIME, opacity);
         ink.wheel(RING, node, right, up, radius * .12, angle, PEARL, opacity);
         if (index % 2 == 0) ink.wheel(BALL, node, right, up, radius * .095, angle, RIME, opacity);
         if (detail) {
            Vec3 root = center.add(axis.scale(.12));
            Vec3 tip = center.add(axis.scale(.795));
            for (int sign = -1; sign <= 1; sign += 2) {
               Vec3 shoulder = node.add(across.scale(sign * .20));
               Vec3 joint = center.add(axis.scale(.32)).add(across.scale(sign * .135));
               ink.line(root, joint, width, RIME, opacity);
               ink.line(joint, shoulder, width, RIME, opacity);
               ink.line(shoulder, tip, width, PEARL, opacity);
            }
         }
         Vec3 spoke = radial(right, up, angle + TAU / 12, radius);
         ink.line(center.add(spoke.scale(.12)), center.add(spoke.scale(.45)), width, RIME, opacity);
         if (detail) {
            Vec3 fork = center.add(spoke.scale(.45));
            ink.line(fork, node.add(across.scale(.19)), width, PEARL, opacity);
            ink.line(fork, center.add(radial(right, up, angle + TAU / 6 - .345, radius * .56)), width, PEARL, opacity);
         }
      }
      ink.sight(GLOW, center, radius * .30, radius * .30, 0, CYAN, opacity);
      ink.sight(BALL, center, radius * .064, radius * .064, 0, PEARL, opacity);
   }

   static void ray(Brush ink, Vec3 source, Vec3 target, double width, double time) {
      double length = target.distanceTo(source);
      if (length < .001 || width < .001) return;
      Vec3 direction = target.subtract(source).normalize();
      Vec3 right = side(direction);
      Vec3 up = right.cross(direction);
      double nearWidth = ink.eye.distanceToSqr(source) < 4 ? .42 : 1;
      Brush.Stroke beam = ink.stroke;
      beam.reset();
      beam.append(source, width * nearWidth);
      beam.append(target, width);
      beam.light(LILAC, CYAN, PEARL, 1);
      int count = Math.clamp((int)(length * 2.5), 3, 26);
      for (int index = 0; index < count; index++) {
         double phase = (noise(index) + time * .073) % 1;
         Vec3 offset = radial(right, up, index * 2.4, width * (.78 + noise(index + 12)));
         Vec3 point = source.lerp(target, phase).add(offset);
         double light = Math.sin(phase * Math.PI);
         if (index % 3 == 0) {
            ink.line(point, point.add(direction.scale(Math.min(.27, length * (1 - phase)))), width * .09, ICE, light);
         } else {
            ink.sight(SPARK, point, width * .097, width * .097, 0, LILAC, light);
         }
      }
   }

   private record Crystal(int group, double lateral, double height, double depth, double length) {}

   private static final Crystal[] FORMATION = {
      new Crystal(0,  .02,  .86,  .03, 1.57),
      new Crystal(1, -.76, -.04,  .22, 1.83),
      new Crystal(2,  .68, -.61, -.08, 1.42),
      new Crystal(0, -.68,  .64,  .65, .71),
      new Crystal(0,  .64,  .73,  .59, .54),
      new Crystal(1, -.98,  .38, -.12, .48),
      new Crystal(1, -.38, -.57,  .54, .69),
      new Crystal(1, -.93, -.68,  .08, .42),
      new Crystal(2,  .96,  .12,  .42, .78),
      new Crystal(2,  .08, -.85,  .94, .53)
   };

   static void nephtear(Brush ink, Vec3 center, Vec3 direction, double charge, double age) {
      double distance = ink.eye.distanceToSqr(center);
      double scale = distance < 4 ? .55 : 1;
      Vec3 right = side(direction);
      Vec3 up = right.cross(direction);
      for (int index = 0; index < FORMATION.length && ink.remaining > 0; index++) {
         Crystal shard = FORMATION[index];
         double launch = ease((age - 2 * shard.group) / 3);
         if (launch >= 1 || (index >= 3 && distance > 576)) continue;
         Crystal primary = FORMATION[shard.group];
         double merge = ease(launch * 2);
         double growth = .12 + .88 * ease((charge - .035 * index) * 1.5);
         double length = shard.length * growth * scale * (1 - (index >= 3 ? merge : launch));
         if (length < .01) continue;
         Vec3 offset = right.scale(shard.lateral).add(up.scale(shard.height)).add(direction.scale(shard.depth));
         Vec3 focus = right.scale(primary.lateral).add(up.scale(primary.height)).add(direction.scale(primary.depth));
         Vec3 point = center.add(offset.lerp(focus, merge).scale(scale * (1 - launch)))
            .add(direction.scale(launch * 1.64));
         crystal(ink, point, direction, length, .21 + index * .34, growth);
         if (distance < 144) {
            int count = index < 3 ? 5 : 1;
            for (int piece = 0; piece < count; piece++) {
               int seed = index + piece * FORMATION.length;
               Vec3 flake = point.add(radial(right, up, .9 + seed * 2.4, length * (.16 + .10 * noise(seed))))
                  .add(direction.scale(length * (.43 - charge * noise(seed + 17))));
               double width = length * (piece == 0 ? .024 : .011);
               ink.sight(SHARD, flake, width, width * 1.86, seed + charge, RIME, .84 * growth);
            }
         }
      }
   }

   static void crystal(Brush ink, Vec3 center, Vec3 direction, double length, double angle, double opacity) {
      if (length < .001 || direction.lengthSqr() < .001) return;
      Vec3 right = side(direction);
      Vec3 up = right.cross(direction);
      Vec3 forward = direction.scale(length * .5);
      Vec3 tip = center.add(forward);
      Vec3 tail = center.subtract(forward);
      double radius = length * .115;
      Vec3 edge = radial(right, up, angle, radius);
      Vec3 view = ink.eye.subtract(center);
      boolean detail = view.lengthSqr() < 324;
      ink.band(GLOW, tail, tip, length * .49, 0x70D7FF, .48 * opacity);
      for (int facet = 0; facet < 4; facet++) {
         Vec3 next = edge.cross(direction);
         Vec3 mid = edge.add(next).scale(.5);
         Vec3 start = center.add(edge);
         Vec3 end = center.add(next);
         int tint = blend(0x4071A8, 0xD5F9FF, .5 + .5 * mid.normalize().y);
         double facing = mid.dot(view) - mid.lengthSqr();
         double depth = forward.dot(view) * mid.lengthSqr() / forward.lengthSqr();
         if (facing + depth > 0) ink.tex(FROST, start, end, tip, tip, tint, .89 * opacity);
         if (facing - depth > 0) ink.tex(FROST, end, start, tail, tail, tint, .84 * opacity);
         if (detail && facing + Math.abs(depth) > 0) {
            ink.line(start, end, length * .009, PEARL, .79 * opacity);
            ink.line(start, tip, length * .009, RIME, .94 * opacity);
            ink.line(start, tail, length * .009, RIME, .88 * opacity);
         }
         edge = next;
      }
   }
}
