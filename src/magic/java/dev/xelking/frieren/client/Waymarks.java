package dev.xelking.frieren.client;

import dev.xelking.frieren.Catalog;
import net.minecraft.world.phys.Vec3;

import static dev.xelking.frieren.client.Brush.*;
import static java.lang.Math.PI;
import static java.lang.Math.cos;
import static java.lang.Math.exp;
import static java.lang.Math.floor;
import static java.lang.Math.max;
import static java.lang.Math.min;
import static java.lang.Math.pow;
import static java.lang.Math.sin;
import static java.lang.Math.sqrt;

/** Staff signs for Search and Extras. These are local illustrations of the cast.
 * Only server events can draw a path to an actual target, or indicate a hit. */
final class Waymarks {
    private static final int SKY = 0x83D8FF, SILVER = 0xCFEBFF, AQUA = 0x65F4DD,
            AMBER = 0xFFB047, HONEY = 0xFFE29B, MAUVE = 0xBA92FF, MINT = 0xACFF87,
            SLATE = 0x6C8199, SAND = 0xD9AC7A, NIGHT = 0x201A38;
    private final Gathering ink;
    private final Vec3 o, x, y, n;
    private final double r, time, charge, launch;
    private final boolean far;

    private Waymarks(Gathering ink, Vec3 at, Vec3 n, double t, double q, double release,
                     double distance2, boolean quiet) {
        this.ink = ink;
        this.n = n;
        x = side(n);
        y = x.cross(n);
        time = t;
        charge = ease(q);
        double phase = sat(release);
        launch = phase * (2 - phase);
        far = distance2 > 576;
        double size = .21 + .30 * ease((distance2 - 2) / 7);
        r = size * (quiet ? .83 : 1) * (.57 + .43 * charge) * (1 + .14 * launch);
        // Leave the reticle clear when the gem rises under it in first person.
        double height = at.subtract(ink.eye).dot(y);
        double near = 1 - ease((distance2 - 2) / 2);
        double down = min(0, -.04 - r - height) * near * ease(1 - height * 5);
        o = at.add(y.scale(down)).add(n.scale(r * .62 * launch));
    }

    /** q is the linear cast fraction. A negative release means still charging.
     * The last charged frame and the first released frame share the same geometry. */
    static boolean draw(Gathering ink, String id, Vec3 at, Vec3 n, double t, double q, double release) {
        Catalog.Entry spell = Catalog.BY_ID.get(id);
        if (spell == null || (spell.chapter() != 'S' && spell.chapter() != 'X')) return false;
        double d2 = ink.eye.distanceToSqr(at);
        if (d2 > 6400 || d2 < .08 || n.lengthSqr() < .01 || ink.remaining <= 0) return true;
        Waymarks w = new Waymarks(ink, at, n, t, q, release, d2, spell.chapter() == 'S');
        double saved = ink.fade;
        try {
            ink.fade *= (.54 + .46 * ease(q * 2.5)) * (.84 + .16 * ease((d2 - 2) / 2));
            switch (id) {
                case "inspect" -> w.inspect();
                case "jewels" -> w.jewels();
                case "mikhait" -> w.mikhait();
                case "silver" -> w.silver();
                case "footprints" -> w.footprints();
                case "remains" -> w.remains();
                case "kin" -> w.kin();
                case "coin" -> w.coin();
                case "reverse_scan" -> w.reverseScan();
                case "counter_scan" -> w.counterScan();
                case "debris" -> w.debris();
                case "obscure" -> w.obscure();
                case "rope" -> w.rope();
                case "shadow" -> w.shadow();
                case "discharge" -> w.discharge();
                case "fell" -> w.fell();
                case "deflect" -> w.deflect();
                case "scatter" -> w.scatter();
                case "column" -> w.column();
                case "whip" -> w.whip();
                case "black_flash" -> w.blackFlash();
                case "shatter" -> w.shatter();
                case "gold_sword" -> w.goldSword();
                case "dense_shield" -> w.denseShield();
                case "rock_break" -> w.rockBreak();
                case "single_flower" -> w.singleFlower();
                case "rescue_golem" -> w.rescueGolem();
                case "war_arrows" -> w.warArrows();
                case "ruin" -> w.ruin();
                default -> { return false; }
            }
            return true;
        } finally {
            ink.fade = saved;
        }
    }

    // Coordinates are fractions of the current sign radius, in the staff plane.
    private Vec3 p(double u, double v) { return offset(o, u, v); }
    private Vec3 offset(Vec3 origin, double u, double v) {
        return origin.add(r * (x.x * u + y.x * v), r * (x.y * u + y.y * v), r * (x.z * u + y.z * v));
    }
    private Vec3 polar(Vec3 point, double a, double length) {
        return offset(point, cos(a) * length, sin(a) * length);
    }
    private void line(Vec3 a, Vec3 b, double width, int color, double alpha) {
        // A narrow cool rim keeps near-white hairlines legible against snow and sky.
        if (width < .06 && (color == SILVER || color == PEARL || color == SKY || color == AQUA))
            ink.line(a, b, (width + .021) * r, INK, alpha * .45);
        ink.line(a, b, width * r, color, alpha);
    }
    private void glow(Vec3 point, double size, int color, double alpha) {
        ink.sight(GLOW, point, r * size, r * size, 0, color, alpha);
    }
    private void spark(Vec3 point, double size, int color, double alpha) {
        if (!far) glow(point, 1.8 * size, color, .54 * alpha);
        ink.sight(SPARK, point, r * size * 1.17, r * size * 1.17, 0, INK, .51 * alpha);
        ink.sight(SPARK, point, r * size, r * size, 0, color, alpha);
    }
    private void dust(Vec3 point, int color, double alpha, int i) {
        if (!far) ink.dust(point, r * (.052 + .051 * noise(i)), color, alpha, time, i);
    }
    private void start(Vec3 p, double width) {
        ink.stroke.reset();
        ink.stroke.append(p, r * width);
    }
    private void next(Vec3 p, double width) { ink.stroke.append(p, r * width); }

    // A flat, split-colour facet. No blocks, even for stone and metallic fragments.
    private void facet(Vec3 at, double a, double length, double width, int color, int edge, double alpha) {
        Vec3 tip = polar(at, a, length), tail = polar(at, a, -length * .74);
        Vec3 flank = polar(at, a + PI / 2, width), lip = polar(at, a - PI / 2, width * .75);
        ink.face(tail, flank, tip, lip, color, alpha);
        ink.face(tail, tip, lip, tail, edge, alpha * .81);
    }

    private void inspect() {
        double scan = -.76 + 1.18 * charge + .40 * launch;
        for (int s = -1; s <= 1; s += 2) {
            Vec3 a = p(-.83, s * .21), b = p(-.54, s * .55), c = p(.86, s * .28);
            line(a, b, .029, AQUA, .6);
            line(b, c, .025, AQUA, .68);
            Vec3 join = b.lerp(c, sat((scan + .54) / 1.40));
            Vec3 knee = offset(join, -.17, -.14 * s);
            line(join, knee, .04, AQUA, .88);
            line(knee, offset(knee, -.19, -.04 * s), .021, PEARL, .77);
            line(knee, offset(knee, -.04, -.14 * s), .016, AQUA, .9);
            spark(join, .14, PEARL, 1);
        }
        ink.sight(GLOW, p(scan, 0), .16 * r, .62 * r, 0, AQUA, .5);
        line(p(scan, -.48), p(scan, .48), .018, AQUA, .62);
    }

    private void jewels() {
        Vec3 last = p(-.64 - .12 * launch, .49 + .10 * launch);
        for (int i = 0; i < 5; i++) {
            double u = i / 5.0;
            Vec3 pt = p(.82, -.52).lerp(last, u);
            double a = .32 + .67 * exp(-13 * pow(u - charge - .4 * launch, 2));
            spark(offset(pt, 0, .12 * sin(i * 4 + .19 * time)), .10 + .09 * u, SKY, a);
        }
        ink.wheel(RING, last, x, y, r * (.19 + .05 * launch), 0, INK, .68);
        ink.wheel(RING, last, x, y, r * (.17 + .05 * launch), 0, SILVER, .47 + .5 * charge);
        spark(offset(last, -.133, .124), .12 + .09 * charge, PEARL, 1);
    }

    private void mikhait() {
        double u = -.66 + charge + .34 * launch;
        Vec3 mark = p(u, .14);
        line(p(-.98, .14), p(.98, .14), .024, AMBER, .65);
        ink.glow(offset(mark, -.25, 0), offset(mark, .25, 0), .041 * r, AMBER, 1);
        spark(mark, .15, IVORY, .91);
        // Neutral teeth indicate inspection only. Danger/safe comes from the server.
        for (int i = 0; i < 6; i++) {
            double h = -.65 + .26 * i;
            double a = .16 + .84 * exp(-3.7 * pow(h - u + .2, 2));
            Vec3 tooth = p(h, -.15 - .18 * a);
            line(p(h - .13, -.065), tooth, .04, AMBER, a);
            line(tooth, p(h + .13, -.065), .031, HONEY, a);
        }
    }

    private void silver() {
        Vec3 ring = p(-.72, -.30), tip = p(-.45 + .84 * charge + .11 * launch, .16);
        ink.wheel(RING, ring, x, y, .24 * r, 0, INK, .62);
        ink.wheel(RING, ring, x, y, .22 * r, 0, SKY, .97);
        ink.glow(ring, tip, r * .042, SKY, .95);
        for (int i = -1; i <= 1; i++) {
            Vec3 elbow = offset(tip, .12, i * .18);
            Vec3 end = offset(elbow, .17 + noise(i) * .11, .08 * i - .02);
            double a = .22 + .78 * ease(1.9 * charge - .9 + launch);
            line(tip, elbow, .027, SILVER, a);
            line(elbow, end, .021, SKY, a);
            facet(end, .62 + i * .28, .125, .065, SLATE, PEARL, a);
            spark(end, .106, SILVER, a);
        }
    }

    private void footprints() {
        for (int i = 0; i < 5; ++i) {
            double u = i / 4.0, a = .17 + .82 * ease(2.5 * (charge - u) + .95) * (.26 + .74 * u);
            double heading = PI * .27 + .52 * sin(u * PI);
            Vec3 foot = p(-.67 + 1.26 * u + .135 * cos(4.6 * u), -.71 + 1.32 * u + .24 * launch);
            foot = polar(foot, heading + PI / 2, (i % 2 == 0 ? -1 : 1) * .15);
            glow(foot, .24, SKY, a * .9);
            Vec3 along = radial(x, y, heading, r), across = radial(x, y, heading + PI / 2, r);
            ink.quad(BALL, foot, along.scale(.137), across.scale(.085), SKY, a);
            ink.quad(BALL, foot, along.scale(.074), across.scale(.049), PEARL, a);
            for (int toe = -1; toe <= 1; toe++) {
                Vec3 pad = polar(foot, heading + .52 * toe, .194);
                ink.sight(BALL, pad, .035 * r, .042 * r, 0, SILVER, a);
            }
        }
    }

    private void remains() {
        Vec3 pointer = p(-.53 + .15 * launch, -.35 + .08 * launch);
        Vec3 star = p(.61, .45).add(n.scale(r * (.77 + .6 * launch)));
        Vec3 end = offset(pointer, .33, .23);
        Vec3 left = offset(pointer, -.21, .02), right = offset(pointer, -.05, -.21);
        ink.face(left, end, right, pointer, SKY, .86);
        line(left, end, .025, PEARL, .91);
        line(right, end, .020, 0x488ACA, .83);
        spark(star, .117 + .10 * charge + .018 * sin(.36 * time), PEARL, 1);
    }

    private void kin() {
        Vec3 a = p(-.68, -.26), b = p(.59 + .10 * launch, .33).add(n.scale(.41 * r));
        for (int i = 0; i < 2; ++i) {
            Vec3 node = i == 0 ? a : b;
            double size = i == 0 ? .21 : .17;
            glow(node, .33, MINT, .58);
            for (int s = -1; s <= 1; s += 2) {
                double angle = PI / 2 + s * (.44 + .29 * charge + .12 * launch);
                Vec3 up = radial(x, y, angle, 1);
                Vec3 mid = node.add(up.scale(r * size));
                ink.petal(mid, up.cross(n), up, r * size * 1.16, 0x387B63, .87);
                ink.petal(mid, up.cross(n), up, r * size, MINT, .95);
            }
            spark(node, .11, IVORY, .9);
        }
        for (int i = 0; i < 7; i++) {
            double u = (i + .043 * time) / 7;
            u -= floor(u);
            Vec3 mote = offset(a.lerp(b, u), 0, .175 * sin(TAU * u));
            dust(mote, MINT, sin(PI * u), i);
        }
    }

    private void coin() {
        Vec3 source = p(-.63, -.24), other = p(.19 + .44 * charge + .21 * launch, .31);
        line(offset(source, .12, .05), other, .019, SILVER, .47);
        for (int i = 0; i < 2; ++i) {
            Vec3 where = i == 0 ? source : other;
            double size = i == 0 ? .31 : .10 + .048 * launch;
            glow(where, size * 1.7, SKY, .58);
            facet(where, 1.35, size, size * .68, SLATE, SILVER, 1);
            spark(offset(where, -.34 * size, .3 * size), .55 * size, PEARL, .9);
        }
        spark(source.lerp(other, .16 + .64 * charge + .20 * launch), .077, PEARL, .92);
    }

    private void reverseScan() {
        Vec3 source = p(.8, .13), end = p(-.83, -.1);
        facet(source, 1.35, .19, .11, SLATE, PEARL, 1);
        double u = .14 + .52 * charge + .34 * ease(1.7 * launch);
        Vec3 head = source.lerp(end, u);
        start(source.lerp(head, .19), 0);
        next(source.lerp(head, .78), .046);
        next(head, .082);
        ink.stroke.ribbon(SKY, PEARL, .87);
        facet(head, PI + .14, .16, .066, SKY, PEARL, 1);
        spark(head, .13, PEARL, 1);
        spark(offset(end, -.04, .15), .21, SILVER, ease(launch * 3 - 1.3));
    }

    private void counterScan() {
        if (!far) for (int s = -1; s <= 1; s += 2) {
            Vec3 pos = p(s * (.35 + .34 * charge + .25 * launch), .12 * s);
            ink.sight(SMOKE + frame(time, s), pos, r * .36, r * .51, s * .23, SLATE, .30);
        }
        double sweep = TAU * (.19 + .81 * charge), radius = .51 + .1 * launch;
        Vec3 tip = polar(o, sweep, radius);
        ink.arc(o, x, y, r * radius, 0, sweep, far ? 14 : 24, .063 * r, INK, .46);
        ink.arc(o, x, y, r * radius, 0, sweep, far ? 14 : 24, .033 * r, SILVER, .96);
        spark(tip, .18, SKY, 1);
        glow(o, .41, SKY, .51);
        for (int s = -1; s <= 1; s += 2)
            line(p(-.19, -.19 * s), p(.19, .19 * s), .052, PEARL, .92);
    }

    private void debris() {
        // The three stones peel away in the same order as the three server volleys.
        for (int i = 0; i < 3; i++) {
            double exit = ease(launch * 2.3 - .68 * i);
            double angle = 1.62 + i * TAU / 3 + .58 * charge + .37 * exit;
            double radius = .78 - .22 * charge + .39 * exit;
            Vec3 stone = polar(o, angle, radius).add(n.scale(exit * r * .9));
            Vec3 tail = polar(o, angle - .77, radius + .14);
            start(tail, 0);
            next(polar(o, angle - .34, radius), .048);
            next(stone, .086);
            ink.stroke.ribbon(SKY, SILVER, .51);
            Vec3 tip = polar(stone, angle + 1.9, .196);
            Vec3 back = polar(stone, angle - 1.7, .156);
            Vec3 ridge = polar(stone, angle + .27, .125);
            Vec3 side = polar(stone, angle - 2.81, .126);
            ink.face(ridge, tip, side, back, 0x736C70, 1);
            ink.face(ridge, tip, stone, back, SAND, .75);
            line(ridge, tip, .035, IVORY, .82);
            if (i == 0) {
                for (int j = 0; j < 6; j++)
                    dust(polar(stone, j * 2.4, .12 + noise(j) * (.13 + exit * .19)), SAND, .84, j);
            }
        }
    }

    private void obscure() {
        for (int i = 0; i < 3; i++) {
            Vec3 pt = polar(o, i * TAU / 3 + .25 * charge, .32 + .04 * sin(i + time * .26));
            spark(pt, .15, PEARL, .95 - .58 * launch);
        }
        for (int i = 0; i < 10; i++) {
            double angle = TAU * i / 10 + .046 * time;
            double radius = .67 + .10 * sin(time * .53 + i) + .19 * launch * noise(i);
            double sweep = .31 + .25 * noise(i);
            ink.arc(o, x, y, r * radius, angle, sweep, 3, .042 * r, MAUVE, .90 - .36 * launch);
            Vec3 edge = polar(o, angle + sweep, radius);
            line(edge, polar(o, angle + sweep + .06, radius + .14), .031, NIGHT, .96);
            dust(polar(o, angle, radius + .11), MAUVE, .91, i);
        }
    }

    private void rope() {
        Vec3 base = p(-.82, -.68), eyelet = p(.34, .36 + .18 * launch);
        Vec3 tip = p(.67, .78 + .10 * launch);
        for (int s = -1; s <= 1; s += 2) {
            Vec3 prev = base;
            for (int i = 1; i <= 20; ++i) {
                double u = i / 20.0;
                double twist = .038 * s * sin(u * TAU * 4 - .46 * time);
                Vec3 knot = offset(base.lerp(eyelet, u), -twist, twist);
                line(prev, knot, .045, s == 1 ? HONEY : 0xC88738, .98);
                prev = knot;
            }
        }
        start(eyelet, .07);
        next(p(.35, .78 + .10 * launch), .065);
        next(tip, .07);
        next(p(.75, .60), .056);
        next(p(.68, .42), .066);
        next(eyelet, .06);
        ink.stroke.ribbon(AMBER, HONEY, .91);
        for (int i = 0; i < 4; i++) {
            double u = .25 * i + .062 * time;
            spark(base.lerp(eyelet, u - floor(u)), .103, IVORY, .95);
        }
    }

    private void shadow() {
        ink.sight(GLOW, p(0, -.56), r * 1.23, .15 * r, 0, NIGHT, .81);
        line(p(-.96, -.56), p(.96, -.56), .082, NIGHT, .93);
        for (int i = -2; i <= 2; i++) {
            double h = (.69 + .55 * noise(i)) * (.55 + .56 * charge + .21 * launch);
            double w = .19 + .06 * noise(i + 4);
            start(p(.20 * i, -.57), w);
            for (int j = 1; j <= 6; j++) {
                double u = j / 6.0;
                double bend = .16 * u * sin(7 * u - time * .25 + i);
                next(p((.20 + .13 * u) * i + bend, -.57 + u * h), w * (1 - u * u));
            }
            ink.stroke.prepare();
            ink.stroke.band(-.74, .74, NIGHT, .93);
            ink.stroke.band(.49, .75, MAUVE, .81);
            ink.stroke.band(.63, .78, SKY, .66);
        }
    }

    private void discharge() {
        int seed = (int)floor(time * .65);
        for (int s = -1; s <= 1; s += 2) {
            int count = s == -1 ? 7 : 3;
            double end = s == -1 ? .27 * (1 - charge) : .69 - .21 * launch;
            Vec3 prev = p(s * .96, .17 * s);
            for (int i = 1; i <= count; i++) {
                double u = (double)i / count;
                double h = (.17 * s + .48 * (noise(i + seed + 9 * s) - .5)) * (1 - u);
                Vec3 knot = p(s * (.96 + u * (end - .96)), h);
                ink.glow(prev, knot, .039 * r, 0xFFE78A, .97);
                if (i == 2) line(knot, offset(knot, -.14 * s, .18 * s), .028, IVORY, .87);
                prev = knot;
            }
            spark(prev, s == -1 ? .23 : .088, PEARL, .95);
        }
    }

    private void fell() {
        Vec3 core = p(-.29, -.05);
        ink.glow(p(-.91, -.18), core, .11 * r, AMBER, .94);
        spark(core, .32, PEARL, 1);
        for (int i = 0; i < 11; i++) {
            double a = -.96 + i * .207;
            double range = .23 + (.22 + .54 * noise(i)) * (charge * .64 + launch);
            Vec3 chip = polar(core, a, range);
            facet(chip, a + .56 * launch * sin(i), .21 - .067 * range, .052, 0xBE753E, HONEY, .93);
            dust(polar(core, a, range + .26), HONEY, .87, i);
        }
        for (int s = -1; s <= 1; s += 2) {
            Vec3 knot = offset(core, -.12, .46 * s - .28 * launch);
            line(offset(core, -.55, .54 * s), knot, .039, NIGHT, .88);
            line(knot, offset(core, .14, .68 * s), .026, SLATE, .81);
        }
    }

    private void deflect() {
        Vec3 bend = p(.32, -.25);
        start(p(-.72, .87), .012);
        next(p(-.63, .58), .22);
        next(p(-.56, .25), .25);
        for (int i = 0; i <= 12; ++i) {
            double u = i / 12.0, a = PI + u * PI * .51;
            Vec3 pt = offset(bend, .74 * cos(a), .35 * sin(a));
            next(pt, .23 - .065 * u);
        }
        next(p(.98, -.49 + .12 * launch), .031);
        ink.stroke.prepare();
        ink.stroke.band(-.9, .9, 0x507DAC, .51);
        ink.stroke.band(-.52, .47, SKY, .88);
        ink.stroke.band(-.48, -.29, PEARL, .97);
        for (int j = 0; j < 8; j++) {
            double u = j / 8.0 + time * .046;
            u -= floor(u);
            double a = PI + u * PI * .64;
            Vec3 pt = offset(bend, (.88 + .14 * noise(j)) * cos(a), (.53 + .17 * noise(j)) * sin(a));
            Vec3 across = radial(x, y, a, r * .040);
            Vec3 along = radial(x, y, a + PI / 2, r * .102);
            ink.quad(BALL, pt, across, along, SILVER, .92 * sin(u * PI));
            if (!far) ink.quad(BALL, pt, across.scale(.49), along.scale(.77), PEARL, .81 * sin(u * PI));
        }
    }

    private void scatter() {
        for (int i = 0; i < 12; i++) {
            double u = (i + .18 * time) / 12;
            u -= floor(u);
            Vec3 petal = p(-1.02 + .97 * u, .27 * sin(i * 2.4) * (1 - .64 * u));
            facet(petal, -.18 * sin(i * 2.4), .139, .057, NIGHT, SKY, .43 + .54 * sin(PI * u));
        }
        spark(o, .15, SILVER, 1);
        for (int s = -1; s <= 1; s += 2) {
            for (int i = 0; i < 5; i++) {
                double u = .13 + i * .17;
                double a = .33 + .64 * noise(i) + .23 * launch;
                double stride = u * (.49 + .56 * charge + .39 * launch);
                Vec3 pt = polar(o, s * a, stride);
                facet(pt, s * a + sin(time * .21 + i) * .45, .15, .063, NIGHT, SILVER, .92);
            }
        }
    }

    private void column() {
        double end = .70 + .21 * charge + .09 * launch;
        Vec3 head = o;
        for (int i = 0; i <= 13; i++) {
            double u = end * i / 13.0;
            head = p(-.93 + 1.43 * u, .63 - .94 * u * u);
            if (i == 0) start(head, 0);
            else next(head, .1 + .41 * u);
            dust(offset(head, .12 * sin(i + time * .22), .27 * sin(i * 2.4)), SAND, .97, i);
        }
        ink.stroke.prepare();
        ink.stroke.band(-.73, .81, SAND, .30);
        ink.stroke.band(-.54, .33, 0x9B7553, .81);
        ink.stroke.band(.23, .46, HONEY, .89);
        for (int i = 0; i < 5; i++) {
            double a = i * .55 - 1.87;
            Vec3 knee = polar(head, a, .23);
            line(head, knee, .044, IVORY, .96);
            line(knee, polar(knee, a + .4 * sin(i), .14 + .2 * launch), .021, HONEY, .91);
            line(knee, polar(knee, a - .59, .12), .019, SAND, .8);
        }
        spark(head, .22, IVORY, .94);
    }

    private void whip() {
        start(p(-1, -.34), .056);
        Vec3 end = o;
        int count = far ? 10 : 16;
        for (int i = 0; i <= count; i++) {
            double u = (double)i / count;
            end = p(-.64 + u * 1.35, -.28 + .78 * u + (.37 - .16 * launch) * sin(u * TAU));
            next(end, .055 - .023 * u);
        }
        ink.stroke.light(0x417FBB, SKY, PEARL, 1);
        double width = .195 - .071 * charge - .031 * launch;
        Vec3 center = offset(end, width, 0);
        ink.arc(center, x.scale(width / .27), y, .27 * r, PI, TAU, 16, .032 * r, 0x62BDF4, .98);
        spark(offset(center, 0, .27), .171, PEARL, 1);
        for (int i = 0; i < 2; i++) {
            double h = .18 + .10 * i;
            line(offset(end, -.33, h), offset(end, -.06, h + .05), .024, SKY, .64);
        }
    }

    private void blackFlash() {
        double core = .43 - .14 * charge + .17 * sin(PI * launch);
        glow(o, core * 2.1, MAUVE, .83);
        for (int i = 0; i < 14; ++i) {
            double a = TAU * i / 14 + .29 * charge;
            Vec3 base = polar(o, a, core);
            double spike = (.23 + .68 * noise(i) + .18 * sin(time * .62 + i)) * core;
            Vec3 tip = polar(o, a, core + spike);
            ink.face(polar(base, a + PI / 2, .059), tip, polar(base, a - PI / 2, .059), base, MAUVE, .94);
            line(base, tip, .024, PEARL, .93);
        }
        ink.wheel(BALL, o, x, y, r * core * 1.23, 0, MAUVE, .99);
        ink.wheel(BALL, o, x, y, r * core * 1.095, 0, PEARL, 1);
        ink.wheel(BALL, o, x, y, r * core, 0, 0x03010A, 1);
    }

    private void shatter() {
        glow(o, .57, SKY, .49);
        for (int i = 0; i < 8; ++i) {
            double a = TAU * (i + .18 * noise(i)) / 8;
            double d = .32 + .19 * charge + (.15 + .33 * noise(i)) * launch;
            Vec3 knee = polar(o, a - .15, d * .59), root = polar(o, a, d);
            line(o, knee, .029, SILVER, .97 - .52 * launch);
            line(knee, root, .021, SKY, .96 - .48 * launch);
            double spin = a + .98 * sin(i) * launch;
            Vec3 edge = polar(root, spin + .58, .27 + .10 * noise(i));
            Vec3 back = polar(root, spin - .56, .16 + .11 * noise(-i));
            ink.face(root, edge, back, root, i % 2 == 0 ? 0x8560C7 : MAUVE, .62);
            line(root, edge, .025, PEARL, .97);
            line(edge, back, .018, MAUVE, .86);
            if (i % 3 == 1) spark(edge, .113, PEARL, .86);
        }
        spark(o, .19, PEARL, 1);
    }

    private void goldSword() {
        Vec3 base = p(-.37, -.36);
        for (int s = -1; s <= 1; s += 2) {
            start(p(-.94, -.71 + .21 * s), 0);
            next(p(-.67, -.56 + .24 * s + .08 * sin(time * .4)), .17);
            next(base, .16);
            next(p(-.14, -.20 + s * .14), 0);
            ink.stroke.prepare();
            ink.stroke.band(-.59, .60, NIGHT, .96);
            ink.stroke.band(.35, .51, AMBER, .8);
        }
        Vec3 tip = p(.12 + .58 * charge + .19 * launch, .19 + .53 * charge + .15 * launch);
        Vec3 spine = offset(base, -.135, .12), edge = offset(base, .143, -.136);
        Vec3 shoulder = offset(base.lerp(tip, .76), .135, -.105);
        ink.face(spine, tip, shoulder, edge, AMBER, .98);
        ink.face(base, tip, shoulder, edge, HONEY, .97);
        line(edge, shoulder, .038, PEARL, 1);
        line(shoulder, tip, .029, PEARL, 1);
        spark(edge.lerp(shoulder, .22 + .78 * charge), .18, IVORY, 1);
        spark(tip, .13, PEARL, 1);
    }

    private void denseShield() {
        double dent = .11 * charge + .16 * sin(PI * launch);
        Vec3 needle = p(-.13 + dent, 0);
        Vec3 prev = p(.09, -.87);
        for (int i = 1; i <= 20; ++i) {
            double u = i / 10.0 - 1, h = .87 * u;
            double w = sqrt(max(0, 1 - u * u));
            double d = dent * exp(-31 * u * u);
            Vec3 left = p(.09 - .22 * w + d, h), right = p(.09 + .16 * w + .50 * d, h);
            line(left, right, .088, SILVER, .134);
            line(prev, left, .033, SILVER, .94);
            line(right, offset(right, 0, -.061), .02, MAUVE, .78);
            if ((i & 1) != 0) dust(offset(left, -.065, .023), SILVER, .81, i);
            prev = left;
        }
        start(p(-.92, 0), 0);
        next(p(-.49, 0), .048);
        next(needle, .078);
        ink.stroke.ribbon(MAUVE, PEARL, .98);
        spark(needle, .21, PEARL, .91);
    }

    private void rockBreak() {
        Vec3 split = p(0, -.03 + .35 * charge + .11 * launch);
        ink.glow(p(0, -.87), split, .066 * r, SILVER, .96);
        for (int i = 0; i < 9; ++i) {
            double a = i * TAU / 9;
            Vec3 point = polar(split, a, .25 + .14 * noise(i));
            line(split, point, .031, PEARL, .95);
            double drop = i > 4 ? .52 * launch : 0;
            Vec3 rock = offset(polar(point, a, .14 + .18 * launch), 0, -drop);
            facet(rock, a + time * .12, .126, .091, SLATE, SILVER, .90);
        }
        spark(split, .23, PEARL, 1);
    }

    private void singleFlower() {
        Vec3 heart = p(0, -.32 + .39 * charge + .20 * launch);
        glow(heart, .80, HONEY, .48);
        for (int i = 0; i < 9; ++i) {
            double angle = TAU * i / 9 + .17 * charge;
            double length = (.11 + .15 * charge + .04 * launch) * r;
            Vec3 v = radial(x, y, angle, 1);
            Vec3 middle = heart.add(v.scale(length * 1.38));
            Vec3 wide = v.cross(n).scale(length * .44), high = v.scale(length);
            ink.quad(BALL, middle, wide.scale(1.12), high.scale(1.09), SLATE, .74);
            ink.quad(BALL, middle, wide, high, PEARL, .94);
            ink.quad(BALL, middle.add(wide.scale(.21)), wide.scale(.57), high.scale(.81), WHITE, .82);
        }
        ink.wheel(BALL, heart, x, y, .182 * r, 0, AMBER, 1);
        ink.wheel(BALL, heart, x, y, .135 * r, 0, 0xFFDC44, 1);
        spark(offset(heart, -.04, .045), .064, IVORY, 1);
        for (int i = 0; i < 5; ++i)
            dust(offset(heart, sin(i * 4) * .43, .57 + .27 * noise(i) + .12 * launch), HONEY, .87, i);
    }

    private void rescueGolem() {
        Vec3 center = p(0, -.27);
        for (int i = 0; i < 7; ++i) {
            double a = i * PI / 7, b = a + .412;
            double j = (.11 + .24 * noise(i)) * (1 - charge);
            Vec3 lo = polar(center, a, .64 + j), hi = polar(center, b, .64 + j);
            ink.face(lo, polar(center, a, .88 + j), polar(center, b, .88 + j), hi, 0x88594B, .96);
            line(lo, hi, .047, blend(SAND, MINT, charge), .94);
            line(hi, polar(center, b, .88 + j), .022, SAND, .72);
        }
        for (int i = 0; i < 12; i++) {
            double distance = (.21 + .51 * noise(i)) * (1 - .91 * charge) + .27 * launch;
            dust(polar(center, i * 2.4, distance), MINT, .92, i);
        }
        glow(center, .62, MINT, .73 * charge);
        ink.wheel(PLUS, center, x, y, r * (.09 + .25 * charge + .08 * launch), 0, MINT, .26 + .74 * charge);
    }

    private void warArrows() {
        // Ten separated shafts. The leftmost pair leads the descending formation.
        for (int i = 0; i < 10; ++i) {
            double h = -.75 + .17 * i;
            double delay = i < 2 ? -.23 : .14 * sin(i * 3.73);
            double fall = .48 * charge + .56 * launch;
            // Stagger tips along the shafts so adjacent lanes never intersect.
            double height = .13 + delay - fall * .75;
            Vec3 tip = p(h + .40 * height, height);
            double length = .39 + .34 * charge;
            Vec3 tail = offset(tip, .40 * length, length);
            start(tail, 0);
            next(tail.lerp(tip, .40), .027);
            next(tip, .053);
            ink.stroke.ribbon(AMBER, PEARL, .98);
            facet(tip, -1.95, .109, .048, AMBER, IVORY, .97);
            if (i < 2) spark(tip, .13, HONEY, .17 + .83 * launch);
        }
    }

    private void ruin() {
        Vec3 base = p(0, -.48);
        double width = .062 + .127 * charge + .11 * sin(PI * launch);
        double h = .41 + .95 * charge;
        Vec3 top = offset(base, 0, h);
        start(base, width * 1.86);
        next(base.lerp(top, .27), width * 1.5);
        next(base.lerp(top, .87), width * 1.52);
        next(top, width * 1.32);
        next(offset(top, 0, .086), 0);
        ink.stroke.light(0xDC8B3D, HONEY, PEARL, .99);
        for (int s = -1; s <= 1; s += 2) {
            Vec3 tail = offset(base, s * (width + .19), 0);
            start(tail, .022);
            next(offset(base, s * (width + .07), h * .28), .041);
            next(offset(base, s * (width + .026), h * .64), .015);
            next(offset(top, s * (width + .045), .013), 0);
            ink.stroke.ribbon(AMBER, IVORY, .81);
        }
        ink.sight(GLOW, top, .46 * r, .24 * r, 0, IVORY, .51);
        double wave = .32 + .27 * charge + .46 * launch;
        Vec3 minor = y.scale(.32);
        ink.arc(base, x, minor, r * wave, 0, TAU, far ? 16 : 32, .048 * r, HONEY, .97);
        glow(base, .66, AMBER, .63 * (1 - launch));
        for (int i = 0; i < 18; ++i) {
            double a = i * TAU / 18;
            double lift = (time * .044 + noise(i)) % 1;
            Vec3 point = offset(base, cos(a) * wave, sin(a) * .32 * wave + .39 * lift);
            dust(point, i % 3 == 1 ? IVORY : AMBER, sin(PI * lift), i);
        }
    }
}
