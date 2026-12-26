package dev.xelking.frieren.client;

import dev.xelking.frieren.Catalog;
import net.minecraft.world.phys.Vec3;

import static dev.xelking.frieren.client.Brush.*;
import static java.lang.Math.PI;
import static java.lang.Math.abs;
import static java.lang.Math.cos;
import static java.lang.Math.floor;
import static java.lang.Math.max;
import static java.lang.Math.sin;
import static java.lang.Math.sqrt;

/** Caster-only preparations for control, curses and goddess magic. All dimensions
 * are fractions of the sign radius. No target, aura or projectile is spawned here. */
final class ArcaneWeaves {
    private static final int AMBER = 0xffc764, MINT = 0x85ffcc, OPAL = 0xc7daff,
            LILAC = 0xb995ff, AQUA = 0x65e5ed, HONEY = 0xffe7ad, ROSE = 0xff86b3;
    private final Gathering b;
    private final Vec3 o, x, y, z;
    private final double t, f, r;

    private ArcaneWeaves(Gathering ink, Vec3 at, Vec3 n, double time, double q) {
        b = ink;
        o = at;
        x = side(n);
        y = x.cross(n);
        z = n;
        t = time;
        f = ease(q);
        r = (.42 + .58 * sqrt(f)) * (.25 + .25 * ease((at.distanceToSqr(b.eye) - 2) / 6));
    }

    static boolean draw(Gathering ink, String id, Vec3 at, Vec3 n, double t, double q) {
        var spell = Catalog.BY_ID.get(id);
        if (spell == null || (spell.chapter() != 'K' && spell.chapter() != 'P' && spell.chapter() != 'G')) return false;
        if (ink.remaining <= 0) return true;
        ArcaneWeaves w = new ArcaneWeaves(ink, at, n, t, q);
        double saved = ink.fade;
        try {
            ink.fade *= (.45 + .55 * ease(q * 2)) * (at.distanceToSqr(ink.eye) < 4 ? .78 : 1);
            switch (id) {
                case "auserlese" -> w.scales();
                case "sorganeil" -> w.snares();
                case "empathy" -> w.twins(false);
                case "double" -> w.twins(true);
                case "hair" -> w.tresses();
                case "jilwer" -> w.dash();
                case "counter" -> w.counter();
                case "mind" -> w.hypnosis();
                case "examen" -> w.examination();
                case "bind" -> w.binding();
                case "guise" -> w.veil();
                case "read_memory" -> w.memories();
                case "erase_memory" -> w.erasure();
                case "disregard" -> w.refraction();
                case "zart" -> w.transfer();
                case "ansehelsiela" -> w.reverie();
                case "phantom" -> w.lure();
                case "chaos_flower" -> w.roots();
                case "spiegel" -> w.mirror();
                case "door_seal" -> w.chains(false);
                case "cloak" -> w.cloak();
                case "diagoldze" -> w.gild(false);
                case "gold_reversal" -> w.gild(true);
                case "mistilziela" -> w.reflection();
                case "fehweria" -> w.knowledge();
                case "bose" -> w.shells();
                case "foresight" -> w.crossing();
                case "strategy" -> w.strategy();
                case "tod" -> w.ritual();
                case "fiarator" -> w.returnLight();
                case "monument" -> w.anchor();
                case "dreams" -> w.blackFlame();
                case "heal" -> w.stitch();
                case "poison_test" -> w.sample();
                case "antidote" -> w.purify();
                case "diagnose" -> w.diagnosis();
                case "spears" -> w.spears();
                case "awaken" -> w.waking();
                case "sustain" -> w.breath();
                case "quiet_prayer" -> w.prayer();
                case "holy_bind" -> w.chains(true);
                default -> { return false; }
            }
            return true;
        } finally {
            ink.fade = saved;
        }
    }

    private Vec3 p(double u, double v) { return o.add(x.scale(r * u)).add(y.scale(r * v)); }
    private Vec3 p(double u, double v, double d) { return p(u, v).add(z.scale(r * d)); }
    private double phase(int i) { double u = noise(i) + t * .057; return u - floor(u); }
    private void line(Vec3 a, Vec3 c, double width, int tint, double alpha) {
        b.line(a, c, r * width, tint, alpha);
    }
    private void halo(Vec3 c, double size, int tint, double alpha) {
        b.sight(GLOW, c, r * size, r * size, 0, tint, alpha);
    }
    private void mote(Vec3 c, int i, int tint, double alpha) {
        b.dust(c, r * (.055 + .034 * noise(i + 13)), tint, alpha, t, i);
    }
    private void oval(Vec3 c, double rx, double ry, double angle, int tint, double alpha) {
        b.quad(RING, c, radial(x, y, angle, r * rx), radial(x, y, angle + PI / 2, r * ry), tint, alpha);
    }
    private void bow(Vec3 c, double rx, double ry, double a, double sweep, int tint, double alpha) {
        b.arc(c, x.scale(rx), y.scale(ry), r, a, sweep, 10, .027 * r, tint, alpha);
    }
    private void chain(Vec3 a, Vec3 c, int count, int color) {
        Vec3 step = c.subtract(a).scale(1.0 / count);
        Vec3 u = step.scale(.82), v = step.cross(z);
        for (int i = 0; i < count; i++) {
            b.quad(RING, a.add(step.scale(i + .5)), u, v.scale(i % 2 == 0 ? .52 : .30), color, .95);
        }
    }

    // K01–K16. The scales settle into an incline without predicting a winner.
    private void scales() {
        double tilt = .23 * f + .13 * sin(t * .26) * (1 - f);
        Vec3 pivot = p(0, .26), arm = radial(x, y, tilt, .66 * r);
        b.glow(pivot.subtract(arm), pivot.add(arm), r * .027, GOLD, .9);
        oval(pivot, .12, .12, 0, IVORY, 1);
        for (int s = -1; s <= 1; s += 2) {
            Vec3 tip = pivot.add(arm.scale(s)), pan = tip.subtract(y.scale(.58 * r));
            chain(tip, pan.add(x.scale(.21 * r)), 5, HONEY);
            chain(tip, pan.subtract(x.scale(.21 * r)), 5, HONEY);
            bow(pan, .21, .11, PI, PI, GOLD, .98);
            line(pan.subtract(x.scale(.21 * r)), pan.add(x.scale(.21 * r)), .034, IVORY, .9);
            Vec3 flame = pan.add(y.scale(.15 * r));
            halo(flame, .31, s < 0 ? LILAC : AQUA, .72);
            for (int i=-1; i<=1; ++i) {
                Vec3 flameTip = flame.add(x.scale(r * (.116 * i + .043 * sin(t*.41 + i))))
                        .add(y.scale(r * (.31 - .12 * abs(i) + .04 * sin(t*.28 + i))));
                Vec3 mid = flame.add(x.scale(.083 * i * r)).add(y.scale(.06*r));
                b.petal(mid, x, flameTip.subtract(mid).normalize(), .19*r, s < 0 ? 0x9962ee : AQUA, .87);
                line(mid, flameTip, .018, s < 0 ? LILAC : ICE, .86);
            }
            b.sight(BALL, flame, r * .067, r * .083, 0, s < 0 ? 0x1a1227 : ROSE, .98);
        }
    }

    private void snares() {
        for (int s = -1; s <= 1; s += 2) {
            double tilt = s * (1.1 - .46 * f);
            Vec3 u = radial(x, y, tilt, .95), v = radial(x, y, tilt + PI / 2, .37).add(z.scale(.35));
            b.arc(o, u, v, r, 0, PI, 12, .025 * r, GOLD, .52);
            b.arc(o, u, v, r, PI, PI * (.45 + .55 * f), 12, .043 * r, 0xfff5bc, .97);
        }
    }

    private void twins(boolean clone) {
        for (int s = -1; s <= 1; s += 2) {
            Vec3 c = p(s * (.27 + .26 * f), 0, clone ? s * .18 : 0);
            double a = clone || s < 0 ? .97 : .16 + .81 * f;
            if (clone) {
                halo(c, .51, OPAL, .68);
                b.sight(BALL, c, .24 * r, .27 * r, 0, ICE, .34);
                for (int i = 0; i < 3; i++) oval(c, .32, .22, i * 1.04 + t * .032, OPAL, .81);
            } else {
                oval(c, .39, .15, .73, HONEY, a);
                oval(c, .39, .15, -.73, PEARL, a);
            }
        }
        if (clone) for (int i = 0; i < 6; i++) {
            double u = phase(i);
            mote(p(.56 + .26 * f + .26 * u, .3 * sin(i), .19), i, ICE, sin(PI * u));
        } else mote(p(.27 + .26 * f, 0), 0, IVORY, f);
    }

    private void tresses() {
        for (int s = -1; s <= 1; s += 2) for (int j = 0; j < 3; j++) {
            b.stroke.reset();
            for (int i = 0; i <= 10; i++) {
                double u = i / 10.0, angle = -PI / 2 + u * (3.2 + 2 * f + j * .17);
                double d = .56 - .29 * u + j * .078;
                b.stroke.append(p(s * (.47 * ease(3 * u) + d * cos(angle)), d * sin(angle), .06 * j), r * .073 * (1 - u));
            }
            b.stroke.prepare();
            b.stroke.band(-1, 1, 0x13152e, .95);
            b.stroke.band(.35, .62, 0x89a2dc, .82);
        }
    }

    private void dash() {
        for (int i = -2; i <= 2; i++) {
            Vec3 tip = p(.66 + .22 * f - abs(i) * .09, i * .16);
            Vec3 tail = p(-.48 - .48 * noise(i), i * .16);
            b.band(GLOW, tail, tip, .19 * r, AQUA, .8);
            line(tail.lerp(tip, .42), tip, .025, ICE, .96);
            mote(p(i * .31 + .15 * f, -.4 - noise(i) * .12), i, HONEY, .69);
        }
        bow(p(.45 + .22 * f, 0), .25, .43, -1.18, 2.36, PEARL, 1);
    }

    private void counter() {
        // Two short guard strokes. Stun stars are reserved for a successful riposte.
        bow(p(-.16, .15), .45, .21, PI + .42, 2.46, IVORY, .88);
        bow(p(.16, -.15), .45, .21, .42, 2.46, AMBER, .88);
        mote(o, 0, WHITE, .45 + .55 * f);
    }

    private void hypnosis() {
        for (int s = -1; s <= 1; s += 2) {
            Vec3 c = p(s * .39, 0);
            halo(c, .34, AMBER, .39);
            for (int i = 0; i < 10; i++) {
                Vec3 dir = radial(x, y, i * TAU / 10 + .63 * f, r);
                line(c.add(dir.scale(.065)), c.add(dir.scale(.2 + .05 * (i % 2))), .03, i % 2 == 0 ? AMBER : 0xaa6d42, .89);
            }
            oval(c, .26, .26, 0, 0xffce96, .46);
        }
    }

    private void examination() {
        Vec3 mark = p(.65, -.5);
        for (int i = 0; i < 9; i++) {
            double a = TAU * i / 9, u = phase(i);
            bow(o, .72, .68, a, .55 - f * .29, ICE, .71);
            Vec3 top = o.add(radial(x, y, a, r * .67));
            Vec3 drop = top.lerp(mark, u * u).subtract(y.scale(.33 * r * sin(PI * u)));
            line(drop, drop.add(y.scale(.22 * r)), .034, 0x65ceff, sin(PI * u));
        }
        mote(mark, 0, ICE, f);
    }

    private void binding() {
        b.stroke.reset();
        for (int i = 0; i <= 32; i++) {
            double u = i / 32.0, a = u * TAU * 2.5 + f * 1.3;
            b.stroke.append(p(.6 * cos(a), 1.12 * (u - .5) + .22 * sin(a), .46 * sin(a)), r * .125);
        }
        b.stroke.prepare();
        b.stroke.band(-.6, .6, 0xffda75, .54);
        b.stroke.band(.34, .6, IVORY, .95);
    }

    private void veil() {
        for (int i = 0; i < 14; i++) {
            double u = phase(i), s = i % 2 == 0 ? -1 : 1;
            Vec3 c = p(s * (.29 - .18 * u + .06 * sin(i)), u * 1.16 - .52);
            b.sight(FEATHER, c, r * .11, r * .29, s * .25, 0xA488CC, .84 * sin(PI * u));
            if (i < 5) mote(p(s * .36 * u, -.47 + .3 * u), i, 0xFFE4AB, .77);
        }
    }

    private void memories() {
        Vec3 root = p(0, -.53);
        for (int i = 2; i >= -2; i--) {
            Vec3 dir = radial(x, y, PI / 2 + i * (.17 + .27 * f), r);
            Vec3 across = dir.cross(z).scale(.18);
            Vec3 end = root.add(dir.scale(1.08)).add(z.scale(i * .06 * r));
            b.quad(0, root.lerp(end, .5), across, end.subtract(root).scale(.5), AMBER, .15);
            line(end.subtract(across), end.add(across), .026, HONEY, .74);
            if (i == -2) {
                Vec3 kink = root.lerp(end, .63).add(across.scale(.46));
                line(root.lerp(end, .32), kink, .03, IVORY, .92);
                line(kink, end.subtract(across.scale(.64)), .03, IVORY, .92);
            }
        }
        mote(root, 0, HONEY, 1);
    }

    private void erasure() {
        for (int i = -3; i <= 3; i++) {
            double v = i * .19, u = (.14 + .4 * f) * sin(i * 2.4 + t * .11);
            line(p(u - .38, v), p(u + .38, v), .12, 0x343141, .65);
            line(p(u, v - .08), p(u + .07, v + .08), .046, WHITE, 1 - abs(u));
            mote(p(u + .36, v), i, OPAL, .41);
        }
    }

    private void refraction() {
        bow(o, .97, .54, .16, PI - .32, OPAL, .60);
        for (int i = -4; i <= 4; i++) for (int j = 0; j < 3; j++) {
            double u = i * .17, v = j * .15;
            mote(p(u + .032 * sin(t * .35 + i + j), v - .08), i * 3 + j, OPAL, .43);
        }
    }

    private void transfer() {
        for (int s = -1; s <= 1; s += 2) for (int i = 0; i < 10; i++) {
            double a = TAU * i / 10;
            Vec3 edge = p(.39 * cos(a), s * .68 + .14 * sin(a), .22 * sin(a));
            line(edge, edge.add(y.scale(-s * r * (.1 + .15 * noise(i)))), .031, PEARL, s > 0 ? .4 + .6 * f : 1 - .8 * f);
        }
    }

    private void reverie() {
        for (int i = 2; i >= 0; i--) {
            Vec3 c = p(i * .18 - .2, i * .1, i * .23);
            oval(c, .6, .67, .12 * t, OPAL, .87 - i * .19);
            halo(c, .76, i == 0 ? HONEY : LILAC, .27);
        }
        bow(p(-.18, .06), .42, .18, .3 + .48 * f, PI, WHITE, .76);
        bow(p(-.18, -.1), .36, .13, PI + .3 + .48 * f, PI, WHITE, .72);
        mote(p(-.34, .15), 0, AMBER, .9);
    }

    // P01–P16. A compact emblem at the gem, before any server-side result.
    private void lure() {
        Vec3 source = p(0, .48);
        for (int i = -3; i <= 3; i++) {
            b.stroke.reset();
            for (int j = 0; j <= 6; j++) {
                double u = j / 6.0;
                b.stroke.append(p(u * (.21 * i + .12 * sin(t * .16 + u * 5 + i)),
                        .48 - u * (1 + noise(i) * .29), .09 * cos(i)), .18 * r * (1 - u * u));
            }
            b.stroke.prepare();
            b.stroke.band(-.55, .55, 0x71bcee, .35);
            b.stroke.band(-.12, .07, ICE, .52);
        }
        halo(source, .51, ICE, .96);
        mote(source, 0, WHITE, .92);
    }

    private void roots() {
        Vec3 heart = p(0, .22);
        for (int i = 0; i < 7; i++) {
            double a = TAU * i / 7 + .41 * f;
            Vec3 dir = radial(x, y, a, r);
            b.petal(heart.add(dir.scale(.33)), dir.cross(z), dir, .36, i % 2 == 0 ? ROSE : 0xed615a, .86);
            Vec3 tip = p((i - 3) * .27, -.68 + .17 * sin(i));
            Vec3 knee = tip.lerp(heart, .46).add(x.scale(.1 * sin(i + .11 * t) * r));
            line(heart, knee, .03, 0x47b5a6, .72);
            line(knee, tip, .017, AQUA, .63);
            double u = i == 0 ? 1 - phase(i) : phase(i);
            mote(u < .5 ? tip.lerp(knee, u * 2) : knee.lerp(heart, u * 2 - 1), i, AQUA, .95);
        }
        halo(heart, .3, HONEY, .94);
    }

    private void mirror() {
        Vec3 high = p(0, .8), low = p(0, -.8);
        oval(o, .8, .24, -.28, LILAC, .88);
        for (int i = 0; i < 6; i++) {
            double a = TAU * i / 6 + .8 * f;
            Vec3 left = p(.43 * cos(a), .13 * sin(a), .35 * sin(a));
            Vec3 right = p(.43 * cos(a + TAU / 6), .13 * sin(a + TAU / 6), .35 * sin(a + TAU / 6));
            b.face(high, left, low, right, i % 2 == 0 ? 0x633caa : LILAC, .43);
            line(high, left, .018, OPAL, .78);
            line(low, left, .018, LILAC, .68);
        }
        Vec3 imprint = p(.52 * f, 0, -.39);
        b.wheel(RUNE, imprint, x, y, .32 * r, -.2, SHADOW, .74 * f);
        oval(imprint, .33, .33, 0, LILAC, .77 * f);
    }

    private void chains(boolean holy) {
        if (holy) {
            chain(p(0, -.71), p(0, -.23), 3, HONEY);
            for (int s = -1; s <= 1; s += 2) {
                chain(p(0, -.23), p(.49 * s, .16), 4, IVORY);
                oval(p(.49 * s, .23), .31, .17, .45 * s, HONEY, 1);
                oval(p(.49 * s, .28), .31, .17, .45 * s, PEARL, .78);
                mote(p(.14 * s, .31 + .16 * f), s, IVORY, .69);
            }
        } else {
            double slack = .19 * (1 - f);
            for (int s = -1; s <= 1; s += 2) {
                chain(p(-.8, -.68 * s), p(0, -slack), 5, IVORY);
                chain(p(0, -slack), p(.8, .68 * s), 5, PEARL);
            }
            line(p(0, -slack), p(.96, .08), .022, IVORY, .87);
            mote(p(.96 * phase(1), .08 * phase(1)), 0, HONEY, .8);
        }
    }

    private void cloak() {
        b.quad(0, o, x.scale(.86 * r), y.scale(.13 * r), 0x1b192d, .83);
        for (int i = -3; i <= 3; i++) b.wheel(RUNE, p(i * .24, 0), x, y, .11 * r, 0, LILAC, .52);
        line(p(-.86, .13), p(.86, .13), .034, ICE, .97);
        for (int s = -1; s <= 1; s += 2) for (int i = 0; i < 4; i++) {
            double u = phase(i);
            mote(p(s * .86 * u, .14 + .23 * sin(u * PI) * noise(i + 3)), i, ICE, sin(u * PI));
        }
    }

    private void gild(boolean undo) {
        // Identical facets before and after the travelling front. Only the material changes.
        for (int i = 0; i < 12; i++) {
            double u = i / 12.0, v = (i + 1) / 12.0;
            Vec3 a = facet(i), c = facet(i + 1);
            double gold = ease((f - u) * 9);
            if (undo) gold = 1 - gold;
            Vec3 h = y.scale(.16 * r);
            b.face(a, c, c.add(h), a.add(h), blend(0x657e7b, i % 2 == 0 ? AMBER : 0xc88930, gold), .78);
            line(a.add(h), c.add(h), .031, blend(SHADOW, HONEY, gold), .82);
            if (u <= f && (f < v || i == 11)) {
                Vec3 edge = a.lerp(c, 12 * (f - u));
                b.glow(edge.subtract(h), edge.add(h.scale(2)), .034 * r, undo ? OPAL : IVORY, .95);
            }
            if (undo && u < f) mote(a.subtract(h.scale(phase(i) * 2)), i, i % 2 == 0 ? MINT : INK, .72);
        }
    }

    private Vec3 facet(int i) {
        return p(-.9 + .15 * i, -.38 + .11 * (i % 2) + .23 * max(0, i - 8), .09 * sin(i));
    }

    private void reflection() {
        line(p(-.88, -.26), p(.48, -.26), .058, AMBER, .94);
        bow(p(.48, 0), .3, .26, -PI / 2, PI, WHITE, 1);
        line(p(.48, .26), p(-.4, .26), .047, HONEY, .91);
        b.circle(p(-.4, .52), x, y, .26 * r, 8, PI / 2, .043 * r, GOLD, .98, .09);
        mote(p(-.88 + 1.36 * f, -.26), 0, IVORY, .91);
        mote(p(.48 - .88 * f, .26), 4, HONEY, .82);
    }

    private void knowledge() {
        Vec3 c = p(-.52, 0);
        b.wheel(CORE, c, x, y, .43 * r, .1 * f, HONEY, .33 + .66 * f);
        halo(c, .57, GOLD, .55 * f);
        for (int i = 0; i < 13; i++) {
            double u = phase(i), v = (1 - u) * (.8 - .55 * f);
            Vec3 at = p(.89 - 1.41 * u, v * sin(5 * u + i));
            line(at, at.add(x.scale(.21 * r * (1 - u))), .026, AMBER, sin(PI * u));
            mote(at, i, IVORY, sin(PI * u));
        }
    }

    private void shells() {
        for (int i = 0; i < 3; i++) {
            double d = .56 + .19 * i;
            oval(o, d, d, 0, i == 1 ? OPAL : ICE, .87);
        }
        // Opposed helical meridians meet at the poles and form a diamond net.
        for (int j = 0; j < 8; j++) {
            Vec3 last = p(0, -.89);
            for (int k = 1; k <= 10; k++) {
                double v = PI * k / 10, a = TAU * (j / 2) / 4 + (j % 2 == 0 ? v : -v) + .32 * f;
                double depth = sin(v) * sin(a);
                Vec3 c = p(.89 * sin(v) * cos(a), -.89 * cos(v), .89 * depth);
                line(last, c, .02, ICE, .42 - .29 * depth);
                last = c;
            }
        }
    }

    private void crossing() {
        for (int s = -1; s <= 1; s += 2) {
            b.stroke.reset();
            for (int i = 0; i <= 12; i++) {
                double u = i / 12.0, d = (u - .68) * 1.38;
                b.stroke.append(p(d * s, .2 + .5 * d - .66 * d * d, d * .37 * s), .073 * r * sin(PI * u));
            }
            b.stroke.ribbon(AMBER, HONEY, .79);
        }
    }

    private void strategy() {
        for (int i = 0; i < 3; i++) {
            Vec3 dir = radial(x, y, TAU * i / 3 + .32 * f, r);
            b.stroke.reset();
            b.stroke.append(o.add(dir), .1 * r);
            b.stroke.append(o, .006 * r);
            b.stroke.ribbon(0xb12648, 0xff7e84, .88);
            for (int j = 1; j <= 3; j++) {
                Vec3 c = o.subtract(dir.scale(j * .17));
                line(c, c.subtract(dir.scale(.1)), .035, 0xe23a51, 1 - .28 * j);
            }
        }
    }

    private void ritual() {
        for (int i = 0; i < 12; i++) {
            Vec3 axis = radial(x, y, TAU * i / 12 + .15 * f, r);
            Vec3 shoulder = axis.cross(z).scale(.13);
            Vec3 root = o.add(axis.scale(.19)), mid = o.add(axis.scale(.61)), end = o.add(axis.scale(.92));
            line(o, root, .021, 0x840e35, .92);
            line(root, mid.subtract(shoulder), .036, 0x951b44, .93);
            line(root, mid.add(shoulder), .036, 0x951b44, .93);
            if (i != 11) {
                line(mid.subtract(shoulder), end, .026, 0xd44565, .9);
                line(mid.add(shoulder), end, .026, 0xd44565, .9);
            }
        }
    }

    private void returnLight() {
        Vec3 base = p(0, -.69);
        halo(base, .35, IVORY, .81);
        for (int i = -3; i <= 3; i++) {
            Vec3 a = p(.08 * i, -.69), top = p(.08 * i, .57 + .24 * noise(i));
            b.band(GLOW, a, top, .31 * r, IVORY, .34);
            line(a, a.lerp(top, .47), .039, WHITE, .56);
            mote(top.lerp(o, phase(i)), i, HONEY, .85);
        }
    }

    private void anchor() {
        Vec3 knot = p(0, -.47);
        for (int i = -1; i <= 1; i++) {
            Vec3 top = p(.48 * i, .72 - abs(i) * .11);
            line(top, knot, .022, GOLD, .56);
            mote(top.lerp(knot, f), i + 1, HONEY, .88);
        }
        oval(knot, .12, .12, 0, HONEY, 1);
        halo(knot, .27, IVORY, .91);
    }

    private void blackFlame() {
        halo(o, .91, 0x4954DF, .63);
        for (int i = -1; i <= 1; i++) {
            b.stroke.reset();
            for (int j = 0; j <= 16; j++) {
                double u = j/16., sway = .14 * sin(.21*t - 6*u + i) * u;
                Vec3 point = p(i * (.16 + .29*u) + sway, -.62 + u * (1.53 - .39*abs(i)));
                b.stroke.append(point, r * (.58 - .19*abs(i)) * sqrt(sin(PI * u)) * (1 - .68*u));
            }
            b.stroke.prepare();
            b.stroke.band(-.68,.68,0x617CFF,.47);
            b.stroke.band(-.54,.54,0xACDFFF,.85);
            b.stroke.band(-.48,.48,0x09081D,.99);
            mote(p(.39*i,.75+.18*sin(t*.25+i)),i,LILAC,.71);
        }
        line(p(-.27, -.24), p(.06, .31), .05, OPAL, .91);
        line(p(.06, .31), p(.2, -.11), .05, ICE, .91);
        line(p(-.36, .27), p(.35, -.28), .11, 0x171526, 1);
    }

    // G01–G09. No summoning circles for first aid, only a sample of the weave.
    private void stitch() {
        halo(o, .82, MINT, .64);
        double gap = .38 - .3 * f;
        for (int s = -1; s <= 1; s += 2) {
            Vec3 a = p(s * gap, 0), end = p(.63 * s, .15 * s);
            b.glow(a, end, .033 * r, MINT, .95);
            for (int i = 0; i < 6; i++) {
                Vec3 edge = p(s * .73 * cos(i), .72 * sin(i), .24 * sin(i * 2));
                mote(edge.lerp(a, phase(i + s)), i, MINT, .83);
            }
        }
    }

    private void sample() {
        double scan = 1.56 * f - .78;
        for (int i = -6; i <= 6; i++) {
            double u = i * abs(i) / 45.0;
            Vec3 c = p(u, .09 * sin(i));
            halo(c, .13, LILAC, .51);
            b.sight(BALL, c, .063 * r, .063 * r, 0, 0x623e88, .92 - .38 * abs(u));
        }
        b.glow(p(scan, -.37), p(scan, .37), .049 * r, 0x71caff, .97);
        halo(p(scan, 0), .29, ICE, .67);
    }

    private void purify() {
        for (int s = -1; s <= 1; s += 2) {
            Vec3 c = p(.24 * s, 0);
            halo(c, .74, 0xb5fc79, .53);
            oval(c, .55, .51, s * f, MINT, .86);
            for (int i = 0; i < 6; i++) {
                double u = phase(i);
                Vec3 axis = radial(x, y, i - .85, r * s);
                Vec3 speck = c.add(axis.scale(.32 + .42 * u));
                mote(speck, i, blend(0x513872, MINT, ease((u - .35) * 3)), 1 - u);
                if (u > .55) mote(speck.add(axis.cross(z).scale(.08)), i + 1, MINT, 1 - u);
            }
        }
    }

    private void diagnosis() {
        halo(o, .87, 0xd4f98d, .66);
        Vec3 last = p(-.59, .12);
        for (int i = 1; i <= 14; i++) {
            double a = PI * i / 14;
            Vec3 knot = p(-.59 * cos(a), .12 + .12 * sin(a), -.41 * sin(a));
            line(last, knot, .031, 0x81deff, .94);
            if (i % 3 != 0) line(last.subtract(y.scale(.34 * r)), knot.subtract(y.scale(.34 * r)), .035, AMBER, .72);
            last = knot;
        }
        mote(p(-.59 * cos(PI * f), .12 + .12 * sin(PI * f)), 0, PEARL, .97);
    }

    private void spears() {
        for (int i = -1; i <= 1; i++) {
            Vec3 c = p(i * .44, .19 * abs(i));
            Vec3 u = x.scale(.29 * r).subtract(y.scale(.45 * r)).subtract(z.scale(.34 * r));
            Vec3 tip = c.subtract(u), side = u.cross(z).scale(.16);
            Vec3 neck = c.subtract(u.scale(.46));
            b.face(tip, neck.add(side), c, neck.subtract(side), AMBER, .89);
            b.stroke.reset();
            b.stroke.append(tip, 0);
            b.stroke.append(neck, .07 * r);
            b.stroke.append(c.add(u.scale(.55 + .43 * f)), 0);
            b.stroke.ribbon(GOLD, WHITE, .98);
        }
    }

    private void waking() {
        b.wheel(HEAL, o, x, y, .29 * r, 0, WHITE, .93);
        halo(o, .58, MINT, .71);
        for (int i = 0; i < 3; i++) {
            double d = .21 + .21 * i + .32 * f;
            oval(o, d, d * .96, 0, MINT, .92 - .22 * i);
            Vec3 c = o.add(radial(x, y, TAU * i / 3 - .53 * f, r * d));
            b.sight(SMOKE + frame(t, i), c, .22 * r, .29 * r, -.22 * t, LILAC, .31);
            mote(c, 4 * i, PEARL, .9);
        }
    }

    private void breath() {
        Vec3 root = p(0, -.67);
        for (int i = 0; i < 4; i++) {
            double k = (i - 1.5) * .49;
            Vec3 top = p(k, .68 - .36 * abs(k));
            for (int j = 0; j < 5; j++) {
                double u = (j + phase(i)) / 5;
                Vec3 c = root.lerp(top, u).add(x.scale(.075 * r * sin(7 * u + i)));
                oval(c, .052, .052, 0, AQUA, .71);
            }
            oval(top, .185, .185, 0, AQUA, .91);
            halo(top, .18, MINT, .26);
            mote(top.add(y.scale(.1 * r)).subtract(x.scale(.08 * r)), 0, WHITE, .85);
        }
    }

    private void prayer() {
        for (int i = 0; i < 4; i++) {
            double k = (i - 1.5) * .37;
            for (int j = -1; j <= 1; j++) {
                double u = phase(i * 3 + j);
                Vec3 a = p(k + .048 * j, .45 - .76 * u);
                line(a, a.add(y.scale(.17 * r)), .022, ICE, .61 * sin(PI * u));
            }
            line(p(k, -.31), p(0, -.42), .019, MINT, .44);
        }
        bow(p(0, .44), .85, .11, -.15 + .17 * f, PI, ICE, .27);
    }
}
