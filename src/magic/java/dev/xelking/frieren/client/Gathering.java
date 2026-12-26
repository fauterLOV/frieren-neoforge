package dev.xelking.frieren.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import dev.xelking.frieren.Catalog;
import dev.xelking.frieren.SpellScale;
import dev.xelking.frieren.State;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

class Gathering extends Elements {
   Gathering(BufferBuilder b, Matrix4f pose, Vec3 eye) {
      super(b, pose, eye);
   }

   void gather(Catalog.Entry spell, int tier, Player mage, float pt, double t, double q) {
      Vec3 n = mage.getViewVector(pt);
      int modes = Client.profile.mode();
      boolean free = mage.isCreative() || spell.id().equals("flight") && (modes & 1) != 0
            || spell.id().equals("mistilziela") && (modes & 2) != 0;
      int mana = free ? 0 : State.manaCost(spell, (modes & (1 << 9)) != 0);
      double size = SpellScale.factor(spell, tier, State.strength(mage, spell), mana);
      sign(spell, Sigils.anchor(mage, pt, n, eye), n, t, q, -1, size);
   }

   void gather(String id, Vec3 at, Vec3 n, double t, double q) {
      Catalog.Entry spell = Catalog.BY_ID.get(id);
      if (spell != null) sign(spell, at, n, t, q, -1, SpellScale.factor(spell, 1, 1, spell.mana()));
   }

   /** Charge and release use the same pose at the join. World hits and auras are separate packets. */
   void sign(Catalog.Entry spell, Vec3 at, Vec3 n, double t, double q, double release, double size) {
      if (spell == null || remaining <= 0) return;
      signScale = SpellScale.atDistance(size, eye.distanceTo(at));
      if (signScale != 1) signOrigin = at;
      try {
         artwork(spell, at, n, t, q, release);
      } finally {
         signOrigin = null;
         signScale = 1;
      }
   }

   private void artwork(Catalog.Entry spell, Vec3 at, Vec3 n, double t, double q, double release) {
      String id = spell.id();
      if (n.lengthSqr() < .001) n = Z;
      double age = release < 0 ? 0 : t;
      if (release >= 0) t += spell.cast() * 20;
      switch (spell.chapter()) {
         case 'C' -> {
            if (id.equals("zoltraak")) Prisms.zoltraak(this, at, n, ease(q), age);
            else if (id.equals("nephtear")) Prisms.nephtear(this, at, n, ease(q), age);
            else BattleArts.draw(this, id, at, n, t, q, release);
         }
         case 'H', 'M' -> Hearth.draw(this, id, at, n, t, q, release);
         case 'S', 'X' -> Waymarks.draw(this, id, at, n, t, q, release);
         case 'K', 'P', 'G' -> ArcaneWeaves.draw(this, id, at.add(n.scale(.21 * Math.max(0, release))), n, t, q);
         case 'B' -> foundation(id, at, n, t, ease(q), Math.max(0, release));
      }
   }

   private void foundation(String id, Vec3 o, Vec3 n, double t, double f, double release) {
      Vec3 x = side(n), y = x.cross(n);
      double r = (eye.distanceToSqr(o) < 4 ? .225 : .39) * (.52 + .48 * f) * (1 + .24 * release);
      Vec3 at = o.add(n.scale(.17 * release));
      switch (id) {
         case "lift" -> Updraft.lift(this, o, x, y, t, f, release);
         case "flight" -> Updraft.flight(this, at, x, y, n, .25 + .22 * f, t, .18 + .78 * f);
         case "barrier" -> {
            for (int i = 0; i < 7; i++) {
               double a = TAU * i / 6;
               double k = i == 6 ? 1 : ease(f * 1.65 - .11 * i);
               if (k <= 0) continue;
               Vec3 p = i == 6 ? at : at.add(radial(x, y, a, r * (.71 + .38 * (1-k)))).subtract(n.scale(r*.14));
               quad(GLASS, p, x.scale(.35*r*k), y.scale(.405*r*k), 0x79DBFF, .24);
               quad(EDGE, p, x.scale(.36*r*k), y.scale(.416*r*k), 0xA6E7FF, .88);
               dust(p.add(y.scale(.4*r*k)), r*.074, ICE, k, t, i);
            }
         }
         case "sanctuary" -> {
            Vec3 base = at.subtract(y.scale(.37*r));
            for (int j = -2; j <= 2; j++) {
               Vec3 axis = radial(x,n,j*.58,r);
               arc(base,axis,y.scale(r),1,0,Math.PI,24,.036*r,j==0?ICE:0xCBC6FF,.82-.24*Math.abs(j));
            }
            circle(base,x,n.add(y.scale(.26)),r,28,.02*t,.033*r,0xDECFFF,.72,.014);
            for(int i=0;i<7;i++) dust(base.add(radial(x,y,Math.PI*((noise(i)+t*.037)%1),r)),r*.09,ICE,.84,t,i);
         }
         case "dispel" -> {
            stroke.reset();
            for (int i=0; i<=48; i++) {
               double u=i/48.;
               Vec3 p=at.add(radial(x,y,TAU*2*u-.15*t,r*u)).add(n.scale(r*(1-u)*.48));
               stroke.append(p,r*(.07-.044*u));
               if (i%5==1) sight(SMOKE+frame(t,i),p,r*.22,r*.13,u*5,0xAF6AD4,.41);
               if (i%7==2) dust(p,r*.1,IVORY,.91,t,i);
            }
            stroke.ribbon(GOLD,IVORY,.91);
         }
         case "unbind" -> Enchantments.unbind(this, at, r, t, .14*f+.86*release);
         case "breach" -> Enchantments.align(this, at, x, y, n, r, t, f);
         case "seal" -> {
            for(int i=0;i<6;i++) {
               double shift=(i/2)*.11, sign=i%2==0?1:-1;
               stroke.reset();
               for(int j=0;j<=14;j++) {
                  double u=j/14., bend=Math.sin(Math.PI*u)*(.69-shift)+u*.34;
                  Vec3 p=at.add(x.scale(r*bend*sign)).add(y.scale(r*(2*u-1-shift))).add(n.scale(r*shift));
                  stroke.append(p,r*.108*Math.sin(Math.PI*u));
                  if (j%5==1) dust(p,.092*r,ICE,.75,t,i+j);
               }
               stroke.ribbon(0x637791,0xD9E5FA,.97-shift*2);
            }
         }
         case "sense" -> {
            for(int j=1;j<=3;j++) {
               int steps=18*j;
               for(int i=0;i<steps;i++) {
                  double a=TAU*i/steps + t*.018;
                  Vec3 p=at.add(radial(x,y.scale(.55),a,r*j/3.));
                  boolean peak=j==3 && (i==4 || i==28);
                  double h=r*(peak?.63:.05+.14*noise(i+j));
                  line(p,p.add(y.scale(h)),r*(peak?.049:.024),peak?ICE:0x79DFFF,.89);
                  if(peak) star(p.add(y.scale(h)),r*.085,ICE);
               }
            }
         }
         case "suppress" -> Perception.suppress(this, at, x, y, t, f);
         case "traces" -> {
            Vec3 dial=at.add(y.scale(.28*r));
            for (int i=0;i<5;i++) circle(dial,x,y.scale(.4).add(n.scale(.7)),r*(i==4?1:.22+i*.23),32,0,r*.025,ICE,.86,0);
            for (int i=0;i<3;i++) {
               Vec3 prev=null;
               for(int j=0;j<=24;j++) {
                  double k=j/24.,a=TAU*k+i*2.1+.089*t;
                  Vec3 p=dial.add(radial(x,n,a,r*k*.74)).subtract(y.scale(r*(1-k)));
                  if(prev!=null && j%6!=2) line(prev,p,r*.026,0x9AC9FF,k);
                  prev=p;
               }
            }
         }
         case "memory" -> Perception.memory(this,at.subtract(x.scale(r)),at.add(x.scale(r)),r*.038,t,GOLD);
         case "appraisal" -> Perception.appraisal(this,at.subtract(x.scale(r)),at.add(x.scale(r*.58)).add(n.scale(.65*r)),r*.54,t);
      }
   }
}
