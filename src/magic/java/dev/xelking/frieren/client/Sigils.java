package dev.xelking.frieren.client;

import dev.xelking.frieren.Catalog;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import static dev.xelking.frieren.client.Brush.*;

/** A sign belongs to a spell, not to a particle colour. Geometry settles before release. */
final class Sigils {
   private Sigils() {}

   static Vec3 anchor(Entity person, float pt, Vec3 n, Vec3 eye) {
      Vec3 head = person.getEyePosition(pt);
      boolean local = head.distanceToSqr(eye) < .49;
      int hand = person instanceof LivingEntity e && e.getMainArm() == HumanoidArm.LEFT ? -1 : 1;
      Vec3 x = side(n), y = x.cross(n);
      Vec3 gem = StaffAnchor.point(person.getId());
      if (gem != null && head.distanceToSqr(gem) < 8) {
         Vec3 offset = gem.subtract(head);
         double depth = offset.dot(n);
         if (depth > 0 && (!local || depth > .16)) {
            Vec3 tip = gem.add(n.scale(local ? Math.max(.18, 1.32 - depth) : .17));
            if (!local || tip.subtract(head).dot(y) < -.13) return tip;
            return tip.add(y.scale(-.16 - tip.subtract(head).dot(y)));
         }
      }
      return head.add(n.scale(1.28)).add(x.scale((local ? .15 : .29) * hand)).add(y.scale(-.22));
   }

   static int hue(Catalog.Entry e) {
      return switch (e.id()) {
         case "zoltraak", "volley", "piercer" -> PEARL;
         case "zoltraak_demon" -> 0xFFDF94;
         case "zoltraak_ancient", "black_flash" -> 0x936EBF;
         case "balterie", "orb" -> 0xE64164;
         case "barrier", "dense_shield", "sanctuary" -> ICE;
         case "reelseiden", "blades" -> 0x81F0CD;
         case "vollzanbel" -> 0xFA5258;
         case "judradjim" -> 0xBD87FF;
         case "catastravia", "spears", "diagoldze", "gold_sword" -> 0xFFDF94;
         case "meadow", "single_flower", "jubelade" -> 0xFFB5CC;
         default -> switch (e.school()) {
            case "healing" -> 0x97E2BD;
            case "frost" -> 0x95DDF9;
            case "lightning" -> 0xC29CFF;
            case "fire" -> 0xFF8D65;
            case "soul" -> 0xC094DB;
            default -> switch (e.chapter()) {
               case 'H', 'M' -> 0xFADEAF;
               case 'S' -> 0x9FDEDE;
               case 'P', 'K' -> 0xC2B2EB;
               case 'G' -> 0x9DDECA;
               default -> 0xC6DCFF;
            };
         };
      };
   }

   static void draw(Brush ink, Catalog.Entry spell, Vec3 o, Vec3 n,
                    double size, double progress, double after) {
      double d2 = o.distanceToSqr(ink.eye);
      if (d2 > 6400 || d2 < .08 || n.lengthSqr() < .01 || ink.remaining <= 0) return;
      switch (spell.id()) {
         case "antidote", "poison_test", "diagnose", "heal" -> {
            // The prayer has no magic circle. The corresponding server aura
            // will form at the recipient once the cast has succeeded.
            if (after > 0) return;
            int c = switch (spell.id()) {
               case "poison_test" -> 0x6ECDFF;
               case "diagnose" -> 0xBAF193;
               default -> 0x9EEABA;
            };
            Vec3 x = side(n), y = x.cross(n);
            for (int i = 1; i <= 5; i++) {
               ink.circle(o,x,y,(.032 + .029 * i) * (.36 + progress),20,0,0,c,0,.1 * progress);
            }
            return;
         }
      }
      boolean quiet = switch (spell.chapter()) {
         case 'S', 'H', 'M' -> true;
         default -> spell.id().equals("suppress") || spell.id().equals("cloak") || spell.id().equals("guise");
      };
      double lock = ease(progress / .78);
      double r = Math.min(d2 < 3.6 ? .34 : 1.06, size) * (quiet ? .59 : 1.0)
                 * (.51 + .49 * ease(progress * 2.5) + .09 * ease(after / 4));
      double angle = (1 - lock) * .46;
      Vec3 right = side(n), up = right.cross(n);
      Vec3 x = radial(right, up, angle, 1), y = x.cross(n);
      int color = hue(spell);
      boolean far = d2 > 900;
      double w = Math.max(r * .014, Math.sqrt(d2) * .00068);
      double old = ink.fade;
      ink.fade *= (.42 + .58 * ease(progress * 2.5)) * (d2 < 3.6 ? .86 : 1.0);
      if (!quiet && !far) {
         int count = 3;
         for (int i = 0; i < count; i++) {
            double a = TAU * (i + .5) / count;
            double sweep = 1.3 * ease(progress * 1.86);
            ink.arc(o, x, y, r * .91, a - sweep / 2, sweep, 9, w, color, .9);
            if (i % 3 == 0) ink.arc(o, x, y, r * .96, a - .12, .24, 4, w, GOLD, .88);
         }
      }
      if (progress > .16) {
         double extent = r * (quiet ? 1.0 : .77);
         drawGlyph(ink, spell, o, x.scale(extent), y.scale(extent), w * 1.55, color);
      }
      ink.fade = old;
   }

   // Local coordinates in the plane of the staff, in units of the sign radius.
   private record Glyph(Brush ink, Vec3 o, Vec3 x, Vec3 y, double w, int c) {
      Vec3 p(double a, double b) { return o.add(x.scale(a)).add(y.scale(b)); }

      void path(double... pairs) {
         Vec3 a = p(pairs[0], pairs[1]);
         for (int i = 2; i < pairs.length; i += 2) {
            Vec3 b = p(pairs[i], pairs[i + 1]);
            ink.line(a, b, w * 1.7, INK, .65);
            ink.line(a, b, w, c, .99);
            a = b;
         }
      }

      void arc(double a, double b, double rx, double ry, double start, double turn) {
         int count = Math.max(5, (int)(19 * Math.abs(turn)));
         ink.arc(p(a,b), x.scale(rx), y.scale(ry), 1, TAU * start, TAU * turn, count, w * 1.7, INK, .55);
         ink.arc(p(a,b), x.scale(rx), y.scale(ry), 1, TAU * start, TAU * turn, count, w, c, .99);
      }

      void gem(double a, double b, double r) { ink.star(p(a,b), x, y, r, PEARL); }
   }

   static void drawGlyph(Brush ink, Catalog.Entry spell, Vec3 o, Vec3 x, Vec3 y, double width, int color) {
      Glyph g = new Glyph(ink, o, x, y, width, color);
      switch (spell.motif()) {
         case "bloom" -> {
            int petals = spell.id().equals("single_flower") ? 5 : 8;
            for (int i = 0; i < petals; ++i) {
               double a = TAU * i / petals;
               Vec3 axis = radial(x,y,a,1);
               ink.petal(o.add(axis.scale(.52)), radial(x,y,a + TAU/4,1), axis, .45, color, .95);
            }
            g.gem(0,0,.24);
         }
         case "bolt" -> { g.path(.28,1,-.56,.03,.05,.14,-.33,-1,.58,.08,-.02,-.06,.28,1); g.path(-.16,.52,-.55,.72,-.85,.59); }
         case "book" -> {
            for (int d : new int[]{-1,1}) {
               g.path(0,.43,d*.33,.62,d*.9,.64,d*.9,-.52,d*.31,-.56,0,-.78,0,.43);
               g.path(d*.24,.17,d*.62,.24);
            }
         }
         case "broken" -> { g.arc(0,0,.78,.78,.08,.36); g.arc(0,0,.78,.78,.58,.36); g.path(.27,1,-.18,.08,.18,-.09,-.23,-1); }
         case "chain" -> { g.arc(-.37,0,.57,.35,0,1); g.arc(.37,0,.57,.35,0,1); g.path(-.51,-.64,.54,.64); }
         case "cloud" -> { g.arc(-.53,.03,.38,.4,.18,.57); g.arc(0,.19,.44,.48,0,.49); g.arc(.54,.02,.39,.39,-.25,.62); g.path(-.53,-.37,.54,-.37); }
         case "comet" -> { g.arc(.34,.36,.47,.47,0,1); g.path(-.08,.56,-.87,-.91,.61,-.02); g.gem(.34,.36,.38); }
         case "cup" -> { g.path(-.68,.15,-.51,-.5,-.24,-.66,.24,-.66,.51,-.5,.68,.15,-.68,.15); g.arc(.62,-.13,.29,.27,-.28,.56); g.path(-.14,.39,.12,.61,-.1,.91); }
         case "drop" -> { g.arc(0,-.24,.57,.59,.5,.5); g.path(-.57,-.24,-.45,.17,0,.93,.45,.17,.57,-.24); g.gem(-.18,-.33,.25); }
         case "eye" -> { g.path(-1,0,-.45,.4,0,.51,.45,.4,1,0,.45,-.4,0,-.51,-.45,-.4,-1,0); g.arc(0,0,.34,.34,0,1); g.gem(0,0,.24); }
         case "flame" -> { g.path(0,-.93,-.52,-.66,-.71,-.1,-.44,.46,-.3,.08,.13,1,.64,.13,.71,-.4,.34,-.77,0,-.93); g.path(-.18,-.59,.08,.05,.34,-.53); }
         case "gate" -> { g.arc(0,.17,.71,.71,0,.5); g.path(-.71,.17,-.71,-.81,.71,-.81,.71,.17); g.path(0,.74,0,-.81); }
         case "hand" -> { g.path(-.34,-.85,-.89,-.12,-.85,.21,-.48,-.07,-.48,.62,-.18,.75,.14,.91,.5,.68,.7,.28,.59,-.45,.33,-.85); g.gem(.05,-.19,.33); }
         case "heart" -> { g.arc(-.4,.24,.4,.42,0,.5); g.arc(.4,.24,.4,.42,0,.5); g.path(-.8,.24,-.67,-.14,0,-.86,.67,-.14,.8,.24); g.gem(0,-.16,.25); }
         case "hex" -> { ink.circle(o,x,y,.9,6,0,width,color,1,.07); ink.circle(o,x,y,.64,6,0,width,PEARL,.88,0); }
         case "lock" -> { g.arc(0,.21,.42,.61,0,.5); g.path(-.63,.19,.63,.19,.63,-.7,-.63,-.7,-.63,.19); g.path(0,-.12,0,-.52); }
         case "moon" -> { g.arc(0,0,.86,.86,.2,.69); g.arc(.5,.41,.79,.79,.3,.49); g.gem(.52,.44,.32); }
         case "orb" -> { g.arc(0,0,.67,.67,0,1); g.arc(0,0,1,.26,.38,.75); g.gem(-.15,.21,.29); }
         case "rock" -> { g.path(-.9,-.61,-.69,.23,-.21,.82,.56,.64,.94,-.24,.44,-.7,-.9,-.61); g.path(-.69,.23,.12,.09,.56,.64); g.path(.12,.09,.44,-.7); }
         case "scales" -> { g.path(0,.83,0,-.85); g.path(-.82,.36,.82,.36); for (int d : new int[]{-1,1}) {g.path(d*.27,-.29,d*.61,.36,d*.95,-.29,d*.27,-.29); g.arc(d*.61,-.29,.34,.19,.5,.5);} }
         case "slash" -> { g.path(-.94,-.44,-.21,.32,.91,.59,.02,.12,-.94,-.44); g.path(-.45,.63,.45,-.63); }
         case "snow", "sun" -> {
            boolean snow = spell.motif().equals("snow");
            int count = snow ? 6 : 12;
            if (!snow) g.arc(0,0,.46,.46,0,1);
            for (int i = 0; i < count; ++i) {
               double a = TAU * i / count;
               Vec3 d = radial(x,y,a,1);
               ink.line(o.add(d.scale(snow ? 0 : .56)),o.add(d.scale(i%2==0 || snow ? .97 : .74)),width,color,1);
               if (snow) for (int s : new int[]{-1,1}) ink.line(o.add(d.scale(.45)), o.add(radial(x,y,a+s*.33,.77)), width, PEARL, .9);
            }
         }
         case "star" -> { g.gem(0,0,1); g.path(-.65,-.65,.65,.65); g.path(.65,-.65,-.65,.65); }
         case "storm" -> { for (int i=0;i<3;i++) {double a=i/3.; g.arc(.31*Math.cos(TAU*a),.31*Math.sin(TAU*a),.55,.55,a-.1,.46);} }
         case "sword" -> { g.path(0,-.98,0,.96,.17,.54,.14,-.35,-.14,-.35,-.17,.54,0,.96); g.path(-.56,-.24,0,-.42,.56,-.24); }
         case "thread" -> { g.path(-.94,.3,-.42,-.01,0,-.12,.42,-.01,.94,.3); g.path(-.86,-.45,.87,.58); g.gem(.28,.23,.2); }
         case "tower" -> { g.path(-.56,-.77,-.41,.44,0,.94,.41,.44,.56,-.77,-.56,-.77); g.path(-.41,.44,.41,.44); g.path(0,.24,0,-.38); }
         case "trail" -> { for(int i=0;i<5;i++) g.gem(.32*Math.sin(i*1.32),-.78+i*.39,.14+i*.03); }
         case "twin" -> { for(int d : new int[]{-1,1}) {g.path(d*.1,0,d*.5,.81,d*.9,0,d*.5,-.81,d*.1,0); g.gem(d*.5,0,.29);} }
         case "volley" -> {
            for(int i=-1;i<=1;i++) {
               if (spell.id().equals("catastravia")) g.gem(i*.64,.4-Math.abs(i)*.5,.51);
               else g.path(i*.2,-.87,i*.67,.72-Math.abs(i)*.28,i*.67-.16,.17-Math.abs(i)*.28,i*.67,.72-Math.abs(i)*.28,i*.67+.16,.17-Math.abs(i)*.28);
            }
         }
         case "wave" -> { for(int i=-1;i<=1;i++) {g.arc(-.43,i*.41,.43,.26,0,.5);g.arc(.43,i*.41,.43,.26,.5,.5);} }
         case "wing" -> { for(int d : new int[]{-1,1}) {g.path(0,-.67,d*.14,.24,d*.97,.74,d*.74,-.03,0,-.67);g.path(d*.11,-.19,d*.69,.32);} }
         default -> g.gem(0,0,.76);
      }
   }
}
