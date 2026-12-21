#!/usr/bin/env python3
"""Generates the spell-effect textures that are reworked from Iron's Spells art.

Every texture here is derived from one of Iron's Spells 'n Spellbooks CC assets
inside the installed jar (never copied as-is):

  * teleport_seal.png / mikheit_seal.png - circular seals whose ring cross-section
    uses the soft glow falloff sampled from ``ray/ribbon_glow.png`` and the warm
    white-gold palette of the other Frieren spell textures.
  * teleport_streak.png - a soft vertical light strip built from the same
    ``ribbon_glow.png`` falloff profile (warm gold).
  * flower_wave.png - a soft horizontal ring strip (pink-gold) with the glow
    falloff across U and a bright core in the middle.
  * flower_petal.png - a 64x64 petal reshaped from the crescent alpha of
    ``blood_slash/slash.png`` with a white-to-pink gradient.
  * vollzanbel_tongue.png - Iron's 4-frame ``flame.png`` recoloured into the
    anime hellfire palette (crimson body, near-black indigo heart, pale
    pink-lavender rims) at its native 16x32 frame size (64x32 sheet), no
    blurring upscale - crisp pixels like Iron's own effects.
  * vollzanbel_puff.png - Iron's ``fireball/fire_4.png``..``fire_7.png``
    clusters (4 frames of 48x24, side by side) recoloured in the same palette
    (dark-heart frames 0/2, crimson frames 1/3), native resolution. No new
    artwork is drawn - only Iron's pixels are rearranged and tinted.
  * vollzanbel_streak.png - a white-pink slash strip: soft ribbon falloff
    across U and the broken droplet profile sampled from ``fire_riptide.png``
    along V.
  * vollzanbel_orb.png - a radial white-pink core with a lavender halo built
    from the ``ray/ribbon_glow.png`` falloff profile.
  * detox_aura.png - Iron's green ``acid_orb/acid_orb.png`` swirl kept at its
    native 16x16 resolution (no blur upscale), recoloured to the mint-jade
    healing light of the episode 13 detoxification scene and masked round.
  * detox_glow.png - a radial mint-white core with a jade halo built from the
    ``ray/ribbon_glow.png`` falloff profile (the soft sphere around Sein's
    praying hands).
  * detox_ring.png - a mint-jade ground ring strip with the same glow falloff.
  * diagnosis_swirl.png - Iron's animated ``acid_orb/swirl_0.png``..``swirl_10.png``
    (11 frames of 16x16, native resolution) recoloured to the lime-green
    diagnostic orb of the episode 17 scene.
  * diagnosis_glow.png - a radial lime-green halo built from the
    ``ray/ribbon_glow.png`` falloff profile behind that orb.
  * sharp_wire_thread.png - the razor-thin violet wire of Draht's spell
    (episode 8): the ``ray/ribbon_glow.png`` falloff across an 8-pixel strip,
    crisp lavender-white core with magenta-violet edges and a faint halo.
  * sharp_wire_glint.png - a small radial lavender-white four-point glint for
    the moment the wire tightens around its victim, from the same profile.
  * identify_glow.png / identify_ring.png / identify_spark.png - the pale
    cyan-blue diagnostic light of the poison-identification scene (episode 13):
    a soft halo, a thin ripple ring and a small light droplet, all built from
    the ``ray/ribbon_glow.png`` falloff.
  * item/identify_poison.png - Iron's ``scroll.png`` with its rune lines
    cleared to parchment and a cyan droplet stamped in the middle.
  * three_spears_spear.png - a long golden-white light spear (leaf-shaped head,
    slim shaft) with the ``ray/ribbon_glow.png`` falloff across its width;
    three_spears_glow.png - radial golden halo from the same profile;
    three_spears_burst.png - Iron's white ``lens_flare.png`` recoloured gold in
    a golden halo (the impact flash of episode 15).
  * item/three_spears.png - Iron's ``scroll.png`` with three golden diagonal
    spears stamped in the middle.
  * nephtyr_blade.png - a flat pale-blue ice blade (elongated diamond, tip at
    the top) with the ``ray/ribbon_glow.png`` falloff across its width and the
    icy mottling sampled from Iron's ``ice_spike.png``; nephtyr_glow.png - a
    pale-blue halo from the same profile; nephtyr_shatter.png - Iron's
    ``icicle_projectile.png`` (16x16) enlarged x4 without blur and recoloured
    to ice blue in a pale halo (the impact flash of episode 21).
  * item/nephtyr.png - Iron's ``scroll.png`` with a fan of three blue ice
    arrows stamped in the middle.
  * catastravia_star.png - a golden-white four-pointed star: Iron's white
    ``lens_flare.png`` cross enlarged (plus a rotated smaller cross for an
    eight-ray sparkle), the golden glow of ``guiding_bolt/guiding_bolt.png``
    as the core and a golden halo from ``ray/ribbon_glow.png``;
    catastravia_arrow.png - a golden arrow of light (diamond head, long fading
    tail) with the ribbon falloff across its width; catastravia_burst.png -
    the impact flash: the same lens_flare cross with long spikes and diagonal
    rays in a bright halo; catastravia_glow.png - warm golden halo;
    catastravia_ring.png - shockwave ring from the same falloff profile.
  * item/catastravia.png - Iron's ``scroll.png`` with a golden four-pointed
    star stamped in the middle.

Usage:
    python tools/spell_textures.py [--irons <irons_spellbooks.jar>] [--out <dir>]

Dependencies: Pillow only. The default jar path matches the Prism instance used
by the project verification scripts.
"""
from __future__ import annotations

import argparse
import io
import math
import os
import random
import sys
import zipfile

try:
    from PIL import Image, ImageDraw
except ImportError:  # pragma: no cover - dev helper
    sys.exit("Pillow is required: set PYTHONPATH to the frieren-verify-deps folder")

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
DEFAULT_OUT = os.path.join(ROOT, "src", "main", "resources", "assets", "frieren", "textures", "entity")
ITEM_OUT = os.path.join(ROOT, "src", "main", "resources", "assets", "frieren", "textures", "item")
DEFAULT_JAR = (r"E:\Frieren\04_Prism\PrismLauncher\instances\Frieren NeoForge 1.21.1"
               r"\.minecraft\mods\irons_spellbooks-1.21.1-3.16.4.jar")
PREFIX = "assets/irons_spellbooks/textures/entity/"
ITEM_PREFIX = "assets/irons_spellbooks/textures/item/"


def load_iron(archive: zipfile.ZipFile, name: str) -> Image.Image:
    return Image.open(io.BytesIO(archive.read(PREFIX + name))).convert("RGBA")


def load_iron_item(archive: zipfile.ZipFile, name: str) -> Image.Image:
    return Image.open(io.BytesIO(archive.read(ITEM_PREFIX + name))).convert("RGBA")


def glow_profile(ribbon: Image.Image) -> list[float]:
    """Alpha falloff across Iron's ribbon: the outer half of its middle row."""
    w, h = ribbon.size
    row = [ribbon.getpixel((x, h // 2))[3] / 255.0 for x in range(w)]
    peak = row.index(max(row))
    half = row[peak:]
    return half


def sample_profile(profile: list[float], t: float) -> float:
    """t in [0,1]: 0 at the ring core, 1 at the outer soft edge."""
    if t < 0 or t >= 1:
        return 0.0
    x = t * (len(profile) - 1)
    i = int(x)
    f = x - i
    a = profile[i]
    b = profile[min(i + 1, len(profile) - 1)]
    return a * (1 - f) + b * f


def mix(c0, c1, t: float):
    t = max(0.0, min(1.0, t))
    return tuple(int(round(c0[i] * (1 - t) + c1[i] * t)) for i in range(3))


WHITE = (255, 252, 240)
GOLD = (255, 222, 140)
AMBER = (255, 196, 96)


def warm_color(level: float):
    """level 0..1 -> amber..gold..white."""
    if level < 0.55:
        return mix(AMBER, GOLD, level / 0.55)
    return mix(GOLD, WHITE, (level - 0.55) / 0.45)


def seg_dist(px, py, ax, ay, bx, by):
    vx, vy = bx - ax, by - ay
    wx, wy = px - ax, py - ay
    denom = vx * vx + vy * vy
    t = 0.0 if denom == 0 else max(0.0, min(1.0, (wx * vx + wy * vy) / denom))
    dx, dy = px - (ax + vx * t), py - (ay + vy * t)
    return math.hypot(dx, dy)


def polygon_edges(points):
    return [(points[i], points[(i + 1) % len(points)]) for i in range(len(points))]


def ring_alpha(profile, r, r0, halfw):
    return sample_profile(profile, abs(r - r0) / halfw)


def make_seal(size, profile, kind):
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    for j in range(size):
        y = (j + 0.5) / size * 2 - 1
        for i in range(size):
            x = (i + 0.5) / size * 2 - 1
            r = math.hypot(x, y)
            ang = math.atan2(y, x)
            alpha = 0.0
            level = 0.0

            def add(a, lv):
                nonlocal alpha, level
                if a > alpha:
                    alpha = a
                    level = lv
                elif a > 0:
                    level = max(level, lv * a)

            if kind == "teleport":
                add(ring_alpha(profile, r, 0.88, 0.085), 0.95)
                add(ring_alpha(profile, r, 0.72, 0.045), 0.8)
                add(ring_alpha(profile, r, 0.655, 0.026), 1.0)
                # eight radial rune ticks between the double rings
                for k in range(8):
                    a0 = k * math.pi / 4 + math.pi / 8
                    ca, sa = math.cos(a0), math.sin(a0)
                    along = x * ca + y * sa
                    across = -x * sa + y * ca
                    if 0.63 < along < 0.80 and abs(across) < 0.020:
                        add(0.85, 1.0)
                # four cardinal diamonds
                for ca, sa in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    along = x * ca + y * sa
                    across = -x * sa + y * ca
                    if abs(along - 0.80) + abs(across) * 1.15 < 0.062:
                        add(0.95, 1.0)
                # hexagram {6/2}: two interlocking triangles inscribed in r=0.56
                for turn in (0.0, math.pi):
                    pts = [(0.56 * math.cos(math.pi / 2 + turn + k * 2 * math.pi / 3),
                            0.56 * math.sin(math.pi / 2 + turn + k * 2 * math.pi / 3))
                           for k in range(3)]
                    for (ax, ay), (bx, by) in polygon_edges(pts):
                        d = seg_dist(x, y, ax, ay, bx, by)
                        if d < 0.055:
                            a = max(0.0, 1 - d / 0.055)
                            add(a * a * 0.55 + (0.45 if d < 0.016 else 0.0), 0.9)
                add(ring_alpha(profile, r, 0.44, 0.045), 0.85)
                # centre star: small core plus four short rays
                add(max(0.0, 1 - r / 0.085), 1.0)
                if (abs(x) < 0.022 and abs(y) < 0.24) or (abs(y) < 0.022 and abs(x) < 0.24):
                    add(0.75, 1.0)
            else:  # mikheit: dashed outer ring, diamonds and an inner eye-like star
                dash = 0.5 + 0.5 * math.cos(ang * 24)
                if dash > 0.18:
                    add(ring_alpha(profile, r, 0.86, 0.075) * min(1.0, (dash - 0.18) / 0.35), 0.9)
                add(ring_alpha(profile, r, 0.66, 0.035), 1.0)
                add(ring_alpha(profile, r, 0.60, 0.020), 0.75)
                # diamond frame |x|+|y| = 0.48 and outer diamond = 0.74
                for target, thick, strength in ((0.48, 0.024, 1.0), (0.74, 0.016, 0.65)):
                    d = abs(abs(x) + abs(y) - target) / math.sqrt(2)
                    if d < thick * 2.2:
                        a = max(0.0, 1 - d / (thick * 2.2))
                        add((a * a * 0.55 + (0.45 if d < thick * 0.55 else 0.0)) * strength, 0.95)
                # four corner dots of the inner diamond
                for cx, cy in ((0.34, 0.34), (-0.34, 0.34), (0.34, -0.34), (-0.34, -0.34)):
                    d = math.hypot(x - cx, y - cy)
                    if d < 0.075:
                        add(max(0.0, 1 - d / 0.075) ** 0.8, 0.8)
                # vertical eye: two arcs meeting at the top and bottom points
                for side in (1, -1):
                    # arc of a circle centred at (side*0.30, 0) radius 0.40 -> lens shape
                    d = abs(math.hypot(x - side * 0.46, y) - 0.52)
                    if d < 0.035 and abs(y) < 0.40:
                        a = max(0.0, 1 - d / 0.035)
                        add(a * a * 0.8 + (0.2 if d < 0.012 else 0.0), 0.9)
                add(max(0.0, 1 - r / 0.14) ** 1.1, 1.0)
                add(ring_alpha(profile, r, 0.20, 0.028), 0.7)

            if alpha > 0.004:
                lv = max(0.0, min(1.0, level))
                cr, cg, cb = warm_color(lv)
                a = int(round(255 * max(0.0, min(1.0, alpha))))
                px[i, j] = (cr, cg, cb, a)
    return img


def make_streak(profile, pink=False, width=32, height=64):
    """Vertical light strip: ribbon_glow falloff across (U), soft fade along (V)."""
    w, h = width, height
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    px = img.load()
    white = (255, 248, 250) if pink else WHITE
    edge = (255, 196, 220) if pink else GOLD
    for j in range(h):
        v = (j + 0.5) / h
        along = math.sin(math.pi * v) ** 0.7
        for i in range(w):
            u = (i + 0.5) / w
            a = sample_profile(profile, abs(u - 0.5) * 2.0) * along
            if a <= 0.004:
                continue
            cr, cg, cb = mix(edge, white, min(1.0, a * 1.1))
            px[i, j] = (cr, cg, cb, int(round(255 * min(1.0, a))))
    return img


def make_ring(profile, width=128, height=8):
    """Horizontal ground-ring strip: bright core across the middle of U, soft at both edges."""
    w, h = width, height
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    px = img.load()
    white = (255, 244, 248)
    edge = (255, 186, 214)
    for j in range(h):
        for i in range(w):
            u = (i + 0.5) / w
            a = sample_profile(profile, abs(u - 0.5) * 2.0)
            if a <= 0.004:
                continue
            cr, cg, cb = mix(edge, white, min(1.0, a * 1.15))
            px[i, j] = (cr, cg, cb, int(round(255 * min(1.0, a))))
    return img


def make_petal(slash, profile):
    """Petal reshaped from Iron's blood_slash crescent alpha, drawn at 64x64 for soft edges."""
    size = 64
    sw, sh = slash.size
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    for j in range(size):
        # t=0 at the rounded base (bottom), t=1 at the pointed tip (top)
        t = 1.0 - (j + 0.5) / size
        half = 23.0 * (math.sin(math.pi * t) ** 0.72) * (0.62 + 0.38 * (1 - t))
        bend = 3.2 * math.sin(math.pi * t)
        for i in range(size):
            x = (i + 0.5) - size / 2 - bend
            u = abs(x) / max(half, 1e-3)
            if u >= 1.0:
                continue
            # sample the crescent's alpha across its thickness (its soft edge)
            sx = int(round((u * 0.5 + 0.5) * (sw - 1)))
            sy = int(round(min(sh - 1, max(0, (0.10 + 0.34 * t) * (sh - 1)))))
            a_edge = slash.getpixel((sx, sy))[3] / 255.0
            soft = max(0.0, 1 - u * u)
            alpha = (0.35 + 0.65 * a_edge) * (soft ** 0.55) * (0.82 + 0.18 * math.sin(math.pi * t))
            # base rounded, tip pointed
            if t < 0.06:
                alpha *= t / 0.06
            if alpha <= 0.01:
                continue
            # white heart near the base/middle, faint pink toward the tip and rim
            pink = (255, 206, 228)
            white = (255, 250, 248)
            col = mix(pink, white, max(0.0, (1 - t) * 0.55 + (1 - u) * 0.45))
            px[i, j] = (*col, int(round(255 * min(1.0, alpha))))
    return img


# Hellfire palettes for Vollzanbel: luminance stops sampled from Iron's flames.
VOLLZ_FIRE = {
    "crimson": [(0.0, (84, 10, 26)), (0.35, (150, 18, 36)), (0.55, (214, 30, 46)),
                (0.72, (240, 62, 80)), (0.86, (255, 128, 158)), (0.95, (255, 190, 214)),
                (1.0, (255, 236, 244))],
    "dark": [(0.0, (255, 214, 236)), (0.40, (255, 150, 196)), (0.55, (214, 34, 54)),
             (0.68, (160, 22, 48)), (0.80, (52, 18, 92)), (0.90, (22, 8, 46)),
             (1.0, (12, 4, 28))],
    "indigo": [(0.0, (255, 200, 230)), (0.38, (226, 170, 255)), (0.55, (120, 70, 210)),
               (0.68, (62, 28, 120)), (0.80, (32, 14, 68)), (1.0, (12, 6, 30))],
}


def sample_stops(stops, t):
    if t <= stops[0][0]:
        return stops[0][1]
    for (p0, c0), (p1, c1) in zip(stops, stops[1:]):
        if t <= p1:
            return mix(c0, c1, (t - p0) / (p1 - p0))
    return stops[-1][1]


def recolor_flame(img, style):
    """Recolours one of Iron's fire textures into the Frieren hellfire palette."""
    stops = VOLLZ_FIRE[style]
    out = Image.new("RGBA", img.size, (0, 0, 0, 0))
    src = img.load()
    dst = out.load()
    for y in range(img.size[1]):
        for x in range(img.size[0]):
            r, g, b, a = src[x, y]
            if a <= 0:
                continue
            lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
            cr, cg, cb = sample_stops(stops, lum)
            dst[x, y] = (cr, cg, cb, a)
    return out


def make_vollzanbel_tongue(flame, styles=("crimson", "dark", "indigo", "dark")):
    """Iron's flame.png frames recoloured at their native 16x32 size (64x32 sheet)."""
    fw, fh = 16, 32
    out = Image.new("RGBA", (fw * len(styles), fh), (0, 0, 0, 0))
    for k, style in enumerate(styles):
        frame = flame.crop((k * fw, 0, (k + 1) * fw, fh))
        out.paste(recolor_flame(frame, style), (k * fw, 0))
    return out


def make_vollzanbel_puff(fires, styles=("dark", "crimson", "indigo", "crimson")):
    """Iron's fire_4..7 clusters recoloured at their native 48x24 size (192x24 sheet)."""
    w, h = fires[0].size
    out = Image.new("RGBA", (w * len(fires), h), (0, 0, 0, 0))
    for k, (fire, style) in enumerate(zip(fires, styles)):
        out.paste(recolor_flame(fire, style), (k * w, 0))
    return out


def make_vollzanbel_streak(profile, riptide, width=32, height=64):
    """White-pink slash: ribbon_glow across U, fire_riptide droplet rows along V."""
    rw, rh = riptide.size
    rows = []
    for y in range(rh):
        total = sum(riptide.getpixel((x, y))[3] for x in range(rw)) / (255.0 * rw)
        rows.append(total)
    peak = max(rows) or 1.0
    img = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    px = img.load()
    for j in range(height):
        v = (j + 0.5) / height
        burst = 0.35 + 0.65 * rows[min(rh - 1, int(v * rh))] / peak
        along = (math.sin(math.pi * v) ** 0.55) * burst
        for i in range(width):
            u = (i + 0.5) / width
            a = sample_profile(profile, abs(u - 0.5) * 2.0) * along
            if a <= 0.004:
                continue
            if a < 0.5:
                col = mix((178, 128, 255), (255, 170, 208), a / 0.5)
            else:
                col = mix((255, 170, 208), (255, 246, 250), (a - 0.5) / 0.5)
            px[i, j] = (*col, int(round(255 * min(1.0, a))))
    return img


def make_vollzanbel_orb(profile, size=64):
    """Radial white-pink core with a lavender halo from the ribbon_glow falloff."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    for j in range(size):
        y = (j + 0.5) / size * 2 - 1
        for i in range(size):
            x = (i + 0.5) / size * 2 - 1
            r = math.hypot(x, y)
            a = sample_profile(profile, r)
            if a <= 0.004:
                continue
            col = mix((196, 150, 255), (255, 190, 226), min(1.0, a * 1.6))
            col = mix(col, (255, 250, 250), max(0.0, (a - 0.55) / 0.45))
            px[i, j] = (*col, int(round(255 * min(1.0, a * 1.15))))
    return img


# Healing light of the detoxification scene: mint-jade instead of Iron's acid green.
DETOX_STOPS = [(0.0, (22, 98, 86)), (0.30, (52, 176, 142)), (0.55, (110, 226, 172)),
               (0.78, (186, 250, 216)), (1.0, (240, 255, 246))]


def make_detox_aura(swirl, profile):
    """Iron's acid_orb swirl at its native 16x16, recoloured to mint-jade and masked
    round by the ribbon-glow falloff so the opaque sprite becomes a crisp aura."""
    w, h = swirl.size
    src = swirl.load()
    out = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    dst = out.load()
    for y in range(h):
        for x in range(w):
            r, g, b, a = src[x, y]
            if a <= 0:
                continue
            lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
            dx = (x + 0.5) / w * 2 - 1
            dy = (y + 0.5) / h * 2 - 1
            mask = sample_profile(profile, math.hypot(dx, dy) * 0.98)
            # The swirl's bright strokes stay crisp, the flat green field melts away.
            stroke = max(0.0, min(1.0, (lum - 0.34) / 0.36))
            alpha = min(1.0, mask * (0.16 + 1.05 * stroke) * 1.55)
            if alpha <= 0.01:
                continue
            col = sample_stops(DETOX_STOPS, min(1.0, lum + 0.18 * stroke))
            dst[x, y] = (*col, int(round(255 * alpha)))
    return out


def make_detox_glow(profile, size=64):
    """Radial mint-white core with a jade halo from the ribbon_glow falloff."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    for j in range(size):
        y = (j + 0.5) / size * 2 - 1
        for i in range(size):
            x = (i + 0.5) / size * 2 - 1
            r = math.hypot(x, y)
            a = sample_profile(profile, r)
            if a <= 0.004:
                continue
            col = mix((60, 196, 158), (140, 242, 196), min(1.0, a * 1.7))
            col = mix(col, (240, 255, 246), max(0.0, (a - 0.55) / 0.45))
            px[i, j] = (*col, int(round(255 * min(1.0, a * 1.15))))
    return img


def make_detox_ring(profile, width=128, height=8):
    """Horizontal ground-ring strip: mint core in the middle of U, jade at the edges."""
    img = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    px = img.load()
    core = (224, 255, 240)
    edge = (70, 206, 162)
    for j in range(height):
        for i in range(width):
            u = (i + 0.5) / width
            a = sample_profile(profile, abs(u - 0.5) * 2.0)
            if a <= 0.004:
                continue
            cr, cg, cb = mix(edge, core, min(1.0, a * 1.15))
            px[i, j] = (cr, cg, cb, int(round(255 * min(1.0, a))))
    return img


# Lime-green diagnostic orb of the illness-identification scene (episode 17).
DIAGNOSIS_STOPS = [(0.0, (36, 128, 52)), (0.35, (98, 206, 74)), (0.62, (176, 244, 104)),
                   (0.85, (224, 255, 178)), (1.0, (244, 255, 224))]


def make_diagnosis_swirl(swirls):
    """Iron's animated acid swirl frames (native 16x16 each) recoloured lime-green."""
    w, h = swirls[0].size
    out = Image.new("RGBA", (w * len(swirls), h), (0, 0, 0, 0))
    for k, swirl in enumerate(swirls):
        src = swirl.load()
        for y in range(h):
            for x in range(w):
                r, g, b, a = src[x, y]
                if a <= 0:
                    continue
                lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
                col = sample_stops(DIAGNOSIS_STOPS, lum)
                out.putpixel((k * w + x, y), (*col, a))
    return out


def make_diagnosis_glow(profile, size=64):
    """Radial lime-green halo from the ribbon_glow falloff (soft light, as in the frame)."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    for j in range(size):
        y = (j + 0.5) / size * 2 - 1
        for i in range(size):
            x = (i + 0.5) / size * 2 - 1
            r = math.hypot(x, y)
            a = sample_profile(profile, r)
            if a <= 0.004:
                continue
            col = mix((88, 196, 70), (170, 240, 100), min(1.0, a * 1.7))
            col = mix(col, (240, 255, 208), max(0.0, (a - 0.55) / 0.45))
            px[i, j] = (*col, int(round(255 * min(1.0, a * 1.15))))
    return img


# Razor wire of Draht's spell (episode 8): muted lavender-magenta in the dark
# frame, brightened into an emissive thread so it stays readable in game.
SHARP_WIRE_STOPS = [(0.0, (104, 54, 150)), (0.28, (150, 92, 214)), (0.55, (206, 164, 255)),
                    (0.82, (244, 232, 255)), (1.0, (255, 250, 255))]


def make_sharp_wire_thread(profile, width=16, height=8):
    """Thin wire strip: ribbon_glow falloff across V, crisp core, violet fringe."""
    img = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    px = img.load()
    for j in range(height):
        v = (j + 0.5) / height
        a = sample_profile(profile, abs(v - 0.5) * 2.0)
        if a <= 0.004:
            continue
        col = sample_stops(SHARP_WIRE_STOPS, a)
        alpha = int(round(255 * min(1.0, a)))
        for i in range(width):
            px[i, j] = (*col, alpha)
    return img


def make_sharp_wire_glint(profile, size=32):
    """Radial lavender-white glint with four thin rays from the ribbon_glow falloff."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    for j in range(size):
        y = (j + 0.5) / size * 2 - 1
        for i in range(size):
            x = (i + 0.5) / size * 2 - 1
            r = math.hypot(x, y)
            a = sample_profile(profile, r)
            # crisp four-point star: two thin tapered bars through the centre
            ray_h = max(0.0, 1.0 - abs(y) * 9.0) * max(0.0, 1.0 - abs(x) * 1.05)
            ray_v = max(0.0, 1.0 - abs(x) * 9.0) * max(0.0, 1.0 - abs(y) * 1.05)
            a = max(a * 0.92, 0.95 * max(ray_h, ray_v))
            if a <= 0.004:
                continue
            col = mix((150, 92, 214), (226, 196, 255), min(1.0, a * 1.6))
            col = mix(col, (255, 248, 255), max(0.0, (a - 0.62) / 0.38))
            px[i, j] = (*col, int(round(255 * min(1.0, a * 1.1))))
    return img


# Pale cyan-blue diagnostic light of the poison-identification scene (episode
# 13): Frieren's outstretched hand glows soft blue around Stark's bitten arm.
IDENTIFY_STOPS = [(0.0, (22, 92, 148)), (0.30, (52, 158, 226)), (0.58, (118, 208, 255)),
                  (0.82, (196, 240, 255)), (1.0, (240, 252, 255))]


def make_identify_glow(profile, size=64):
    """Soft cyan halo from the ribbon_glow falloff (the blue hand-glow of ep 13)."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    for j in range(size):
        y = (j + 0.5) / size * 2 - 1
        for i in range(size):
            x = (i + 0.5) / size * 2 - 1
            r = math.hypot(x, y)
            a = sample_profile(profile, r)
            if a <= 0.004:
                continue
            col = mix((52, 158, 226), (118, 208, 255), min(1.0, a * 1.7))
            col = mix(col, (236, 250, 255), max(0.0, (a - 0.55) / 0.45))
            px[i, j] = (*col, int(round(255 * min(1.0, a * 1.15))))
    return img


def make_identify_ring(profile, size=64, radius=0.68, halfw=0.13):
    """Thin cyan ripple ring: concentric ring_alpha falloff from ribbon_glow."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    for j in range(size):
        y = (j + 0.5) / size * 2 - 1
        for i in range(size):
            x = (i + 0.5) / size * 2 - 1
            r = math.hypot(x, y)
            a = ring_alpha(profile, r, radius, halfw)
            if a <= 0.004:
                continue
            col = sample_stops(IDENTIFY_STOPS, a)
            px[i, j] = (*col, int(round(255 * min(1.0, a))))
    return img


def make_identify_spark(profile, size=32):
    """Small cyan-white droplet of light: round core from the ribbon_glow
    falloff with a short vertical drip, echoing the pale droplets drifting in
    the episode 13 glow."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    for j in range(size):
        y = (j + 0.5) / size * 2 - 1
        for i in range(size):
            x = (i + 0.5) / size * 2 - 1
            r = math.hypot(x, y)
            a = sample_profile(profile, r)
            drop = max(0.0, 1.0 - abs(x) * 5.5) * max(0.0, 1.0 - abs(y + 0.18) * 1.05)
            a = max(a * 0.95, 0.92 * drop)
            if a <= 0.004:
                continue
            col = mix((66, 176, 238), (186, 236, 255), min(1.0, a * 1.6))
            col = mix(col, (248, 254, 255), max(0.0, (a - 0.6) / 0.4))
            px[i, j] = (*col, int(round(255 * min(1.0, a * 1.1))))
    return img


# Spell icons: Iron's scroll.png with its rune lines cleared to parchment and a
# small emblem stamped in the middle, so every own scroll shares one silhouette.
SCROLL_RUNE = {(0x42, 0x3c, 0x2d), (0x52, 0x4b, 0x39), (0x39, 0x33, 0x25)}


def make_scroll_icon(scroll, emblem, palette, x0, y0):
    """Iron's 16x16 scroll.png with rune pixels cleared to parchment and the
    emblem rows stamped at (x0, y0). Palette maps each character to an RGB."""
    img = scroll.copy()
    px = img.load()
    w, h = img.size
    for y in range(h):
        for x in range(w):
            r, g, b, a = px[x, y]
            if a > 0 and (r, g, b) in SCROLL_RUNE:
                px[x, y] = (0xda, 0xd2, 0xbc, 255)
    for row_i, row in enumerate(emblem):
        for col_i, ch in enumerate(row):
            if ch in palette:
                px[x0 + col_i, y0 + row_i] = (*palette[ch], 255)
    return img


# Own scrolls (beta.33): a reworked parchment with the mod's white-blue ribbon
# plus a separate per-spell seal layer on top (own item model, not Iron's scroll).
SCROLL_RIBBON = {
    (73, 44, 30): (54, 72, 128),
    (91, 53, 35): (74, 100, 168),
    (124, 75, 52): (128, 168, 232),
}


def make_scroll_base(scroll):
    """Own scroll parchment: Iron's scroll.png with rune lines cleared to
    parchment and the brown ribbon ends recoloured to the mod's white-blue."""
    img = make_scroll_icon(scroll, [], {}, 0, 0)
    px = img.load()
    w, h = img.size
    for y in range(h):
        for x in range(w):
            r, g, b, a = px[x, y]
            if a > 0 and (r, g, b) in SCROLL_RIBBON:
                px[x, y] = (*SCROLL_RIBBON[(r, g, b)], 255)
    return img


def make_scroll_seal(icon, cleaned):
    """Extracts the spell emblem (pixels differing from the plain cleaned
    parchment) into a transparent 16x16 overlay for the own scroll model."""
    out = Image.new("RGBA", icon.size, (0, 0, 0, 0))
    ip, cp, op = icon.load(), cleaned.load(), out.load()
    w, h = icon.size
    for y in range(h):
        for x in range(w):
            if ip[x, y] != cp[x, y]:
                op[x, y] = ip[x, y]
    return out


# Cyan droplet for Identify Poison (episode 13).
IDENTIFY_ICON_PALETTE = {
    "o": (0x1e, 0x4a, 0x70),
    "c": (0x4c, 0xc8, 0xff),
    "h": (0xd8, 0xf4, 0xff),
}
IDENTIFY_ICON_EMBLEM = [
    "   o   ",
    "  oco  ",
    " ochco ",
    " occco ",
    " occco ",
    "  ooo  ",
]


def make_identify_poison_icon(scroll):
    return make_scroll_icon(scroll, IDENTIFY_ICON_EMBLEM, IDENTIFY_ICON_PALETTE, 5, 6)


# Golden-white light spears of Sein's Three Spears of the Goddess (episode 15):
# long shafts with a leaf-shaped head and a white-hot core, amber at the rims.
THREE_SPEARS_STOPS = [(0.0, (150, 96, 30)), (0.30, (226, 164, 64)), (0.58, (255, 214, 118)),
                      (0.82, (255, 240, 196)), (1.0, (255, 252, 236))]


def make_three_spears_spear(profile, width=32, height=128):
    """A long golden spear pointing up (tip at the top row): the ribbon_glow
    falloff across U gives the soft rim, a leaf-shaped head widens over the top
    third and tapers into a slim shaft with a small flare at the tail."""
    img = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    px = img.load()
    for j in range(height):
        v = (j + 0.5) / height  # 0 at the tip, 1 at the tail
        if v < 0.32:
            t = v / 0.32
            halfw = 12.5 * (math.sin(t * math.pi * 0.5) ** 0.8) * (1.0 - 0.62 * max(0.0, t - 0.55) / 0.45)
        else:
            t = (v - 0.32) / 0.68
            halfw = 5.6 - 1.2 * t + 1.8 * max(0.0, t - 0.80) / 0.20
        halfw = max(halfw, 0.6)
        # fade the tail out softly so the spear seems to trail off
        tail = 1.0 - max(0.0, (v - 0.90) / 0.10)
        for i in range(width):
            d = abs((i + 0.5) / width * 2 - 1) * (width / 2.0)
            if d >= halfw:
                continue
            a = sample_profile(profile, d / halfw) * tail
            if a <= 0.004:
                continue
            col = sample_stops(THREE_SPEARS_STOPS, a)
            px[i, j] = (*col, int(round(255 * min(1.0, a * 1.5))))
    return img


def make_three_spears_glow(profile, size=64):
    """Radial golden halo from the ribbon_glow falloff (the light gathering in Sein's hands)."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    for j in range(size):
        y = (j + 0.5) / size * 2 - 1
        for i in range(size):
            x = (i + 0.5) / size * 2 - 1
            r = math.hypot(x, y)
            a = sample_profile(profile, r)
            if a <= 0.004:
                continue
            col = mix((226, 164, 64), (255, 214, 118), min(1.0, a * 1.7))
            col = mix(col, (255, 250, 228), max(0.0, (a - 0.55) / 0.45))
            px[i, j] = (*col, int(round(255 * min(1.0, a * 1.6))))
    return img


def make_three_spears_burst(lens, profile, size=64):
    """Impact flash: Iron's white four-point lens_flare.png recoloured gold and
    seated in a soft golden halo from the ribbon_glow falloff."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    for j in range(size):
        y = (j + 0.5) / size * 2 - 1
        for i in range(size):
            x = (i + 0.5) / size * 2 - 1
            r = math.hypot(x, y)
            a = min(1.0, sample_profile(profile, r) * 1.55)
            if a > 0.004:
                col = mix((232, 168, 62), (255, 228, 156), min(1.0, a * 1.9))
                px[i, j] = (*col, int(round(255 * min(1.0, a * 1.3))))
    lw, lh = lens.size
    src = lens.load()
    for j in range(lh):
        for i in range(lw):
            r, g, b, a = src[i, j]
            if a <= 0:
                continue
            lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
            col = sample_stops(THREE_SPEARS_STOPS, lum)
            lx = i * size // lw
            ly = j * size // lh
            base = px[lx, ly]
            if a > base[3]:
                px[lx, ly] = (*col, a)
    return img


# Three golden diagonal spears for the scroll icon.
THREE_SPEARS_ICON_PALETTE = {
    "h": (0xff, 0xfa, 0xe0),
    "g": (0xff, 0xce, 0x60),
    "d": (0xc4, 0x80, 0x2c),
}
THREE_SPEARS_ICON_EMBLEM = [
    "..h.h.h",
    ".g.g.g.",
    "g.g.g..",
    ".d.d...",
    "d.d....",
]


def make_three_spears_icon(scroll):
    return make_scroll_icon(scroll, THREE_SPEARS_ICON_EMBLEM, THREE_SPEARS_ICON_PALETTE, 5, 6)


# Flat ice blades of Lawine's Nephtyr (episode 21): elongated pale-blue
# diamonds with a white-hot ridge and a deep blue rim, their body mottled from
# Iron's ice_spike texture.
NEPHTYR_STOPS = [(0.0, (44, 112, 200)), (0.32, (86, 170, 240)), (0.62, (170, 224, 255)),
                 (0.84, (222, 244, 255)), (1.0, (246, 252, 255))]


def make_nephtyr_blade(ice_spike, profile, width=32, height=128):
    """A flat ice blade pointing up (tip at the top row): a wide leaf-shaped
    front tapering to a short pointed tail, the ribbon_glow falloff across U
    for the hard icy body, the ice_spike texture's white/blue mottling inside
    and a deep blue rim along the edges."""
    img = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    px = img.load()
    iw, ih = ice_spike.size
    src = ice_spike.load()
    # Iron's ice_spike sheet holds four ice blocks; the left-middle face
    # (x 0..iw/2, y ih/4..3ih/4) supplies the white/blue mottling.
    for j in range(height):
        v = (j + 0.5) / height  # 0 at the tip, 1 at the tail
        if v < 0.36:
            halfw = 13.0 * (v / 0.36) ** 0.9
        else:
            halfw = 13.0 * ((1.0 - v) / 0.64) ** 1.15
        for i in range(width):
            x = (i + 0.5) / width * 2 - 1  # -1..1
            d = abs(x) * (width / 2.0)
            edge = halfw - d
            if edge <= 0:
                continue
            a = min(1.0, edge / 1.1)  # crisp shard edge with a 1px antialias
            t = d / max(halfw, 0.001)
            sx = (i * 3 + 5) % max(1, iw // 2)
            sy = ih // 4 + (j // 2) % max(1, ih // 2)
            lum = 0.0
            for ox, oy in ((0, 0), (1, 0), (0, 1), (1, 1)):
                r, g, b, sa = src[(sx + ox) % max(1, iw // 2), ih // 4 + ((sy - ih // 4) + oy) % max(1, ih // 2)]
                lum += 0.78 if sa < 64 else (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
            lum = min(1.0, max(0.55, lum / 4.0))
            # flat plate in two facets: the left face catches the light, the
            # right face is shaded, a bright ridge runs down the middle
            side = 1.0 if x < 0 else 0.0
            ridge = max(0.0, 1.0 - t / 0.22)
            level = 0.38 + 0.30 * side + 0.22 * ridge + (lum - 0.72) * 0.35
            col = sample_stops(NEPHTYR_STOPS, min(1.0, max(0.0, level)))
            if t > 0.84:
                col = mix(col, (44, 112, 200), min(1.0, (t - 0.84) / 0.16))
            px[i, j] = (*col, int(round(255 * a)))
    return img


def make_nephtyr_glow(profile, size=64):
    """Radial pale-blue halo from the ribbon_glow falloff (the frost gathering around the caster)."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    for j in range(size):
        y = (j + 0.5) / size * 2 - 1
        for i in range(size):
            x = (i + 0.5) / size * 2 - 1
            r = math.hypot(x, y)
            a = sample_profile(profile, r)
            if a <= 0.004:
                continue
            col = mix((86, 170, 240), (170, 224, 255), min(1.0, a * 1.8))
            col = mix(col, (240, 250, 255), max(0.0, (a - 0.6) / 0.4))
            px[i, j] = (*col, int(round(255 * min(1.0, a * 1.5))))
    return img


def make_nephtyr_shatter(icicle, profile, size=64):
    """Impact flash: Iron's white-blue icicle_projectile.png (16x16) enlarged
    x4 without blur, recoloured to the ice palette and seated in a pale-blue
    halo from the ribbon_glow falloff."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    for j in range(size):
        y = (j + 0.5) / size * 2 - 1
        for i in range(size):
            x = (i + 0.5) / size * 2 - 1
            r = math.hypot(x, y)
            a = min(1.0, sample_profile(profile, r) * 1.4)
            if a <= 0.004:
                continue
            col = mix((86, 170, 240), (190, 232, 255), min(1.0, a * 1.8))
            px[i, j] = (*col, int(round(255 * min(1.0, a * 1.05))))
    iw, ih = icicle.size
    src = icicle.load()
    scale = size // max(iw, ih)
    for j in range(ih):
        for i in range(iw):
            r, g, b, a = src[i, j]
            if a <= 8:
                continue
            lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
            col = sample_stops(NEPHTYR_STOPS, min(1.0, lum * 1.02))
            for dy in range(scale):
                for dx in range(scale):
                    px[i * scale + dx, j * scale + dy] = (*col, a)
    return img


# A fan of three blue ice arrows for the scroll icon.
NEPHTYR_ICON_PALETTE = {
    "h": (0xf2, 0xfb, 0xff),
    "c": (0x9f, 0xdc, 0xff),
    "b": (0x4d, 0x9f, 0xe8),
    "d": (0x2f, 0x6f, 0xc4),
}
NEPHTYR_ICON_EMBLEM = [
    "b.b.b..",
    "h.h.h..",
    "c.c.c..",
    "b.b.b..",
    ".b.b.b.",
    ".d.d.d.",
]


def make_nephtyr_icon(scroll):
    return make_scroll_icon(scroll, NEPHTYR_ICON_EMBLEM, NEPHTYR_ICON_PALETTE, 5, 6)


# Golden-white four-pointed stars of Denken's Catastravia (episode 21): a ring
# of stars lights up around the caster, then each falls on the target as an
# arrow of light and bursts in a four-pointed flash.
CATASTRAVIA_STOPS = [(0.0, (176, 104, 36)), (0.28, (232, 168, 72)), (0.55, (255, 214, 128)),
                     (0.80, (255, 240, 196)), (1.0, (255, 252, 236))]


def _lens_sample(lens, x, y, scale, angle=0.0):
    """Sample Iron's lens_flare.png in normalised -1..1 coordinates with an
    optional rotation (radians) and scale (<1 enlarges the cross); returns
    (alpha 0..1, luminance 0..1)."""
    if angle:
        cs, sn = math.cos(angle), math.sin(angle)
        x, y = x * cs - y * sn, x * sn + y * cs
    sx, sy = x * scale, y * scale
    lw, lh = lens.size
    i = int((sx * 0.5 + 0.5) * lw)
    j = int((sy * 0.5 + 0.5) * lh)
    if i < 0 or j < 0 or i >= lw or j >= lh:
        return 0.0, 0.0
    r, g, b, a = lens.getpixel((i, j))
    if a <= 0:
        return 0.0, 0.0
    return a / 255.0, (0.299 * r + 0.587 * g + 0.114 * b) / 255.0


def _catastravia_halo(px, size, profile, gain, alpha_gain):
    for j in range(size):
        y = (j + 0.5) / size * 2 - 1
        for i in range(size):
            x = (i + 0.5) / size * 2 - 1
            r = math.hypot(x, y)
            a = min(1.0, sample_profile(profile, r) * gain)
            if a <= 0.004:
                continue
            col = mix((226, 164, 64), (255, 214, 128), min(1.0, a * 1.8))
            col = mix(col, (255, 250, 228), max(0.0, (a - 0.55) / 0.45))
            px[i, j] = (*col, int(round(255 * min(1.0, a * alpha_gain))))


def _catastravia_cross(px, lens, size, scale, angle, gain, bright=0.15, floor=0.0):
    for j in range(size):
        y = (j + 0.5) / size * 2 - 1
        for i in range(size):
            x = (i + 0.5) / size * 2 - 1
            a, lum = _lens_sample(lens, x, y, scale, angle)
            a *= gain
            if a <= 0.004:
                continue
            col = sample_stops(CATASTRAVIA_STOPS, min(1.0, floor + lum * (1.0 - floor) + bright))
            alpha = int(round(255 * min(1.0, a * 1.25)))
            if alpha >= px[i, j][3]:
                px[i, j] = (*col, alpha)


def _catastravia_core(px, bolt, profile, size, radius=0.40):
    """Round white-gold core: the ribbon_glow radial falloff inside a small
    circle, mottled by the luminance of Iron's guiding_bolt.png."""
    bw, bh = bolt.size
    src = bolt.load()
    for j in range(size):
        y = (j + 0.5) / size * 2 - 1
        for i in range(size):
            x = (i + 0.5) / size * 2 - 1
            r = math.hypot(x, y)
            if r >= radius:
                continue
            a = sample_profile(profile, r / radius)
            if a <= 0.004:
                continue
            bx = max(0, min(bw - 1, int((x / radius * 0.5 + 0.5) * bw)))
            by = max(0, min(bh - 1, int((y / radius * 0.5 + 0.5) * bh)))
            br, bg_, bb, ba = src[bx, by]
            lum = (0.299 * br + 0.587 * bg_ + 0.114 * bb) / 255.0
            col = sample_stops(CATASTRAVIA_STOPS, min(1.0, 0.62 + lum * 0.38 + a * 0.15))
            alpha = int(round(255 * min(1.0, a * 1.25 * (0.55 + 0.45 * ba / 255.0))))
            if alpha >= px[i, j][3]:
                px[i, j] = (*col, alpha)


def make_catastravia_star(lens, bolt, profile, size=64):
    """Four-pointed star of the Catastravia ring: Iron's lens_flare.png cross
    enlarged with a rotated smaller cross (eight-ray sparkle), the golden
    guiding_bolt glow as the white-gold core and a golden halo."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    _catastravia_halo(px, size, profile, 1.35, 1.25)
    _catastravia_cross(px, lens, size, 0.82, math.pi / 4, 0.55, bright=0.10, floor=0.35)
    _catastravia_cross(px, lens, size, 0.70, 0.0, 1.0, bright=0.15, floor=0.40)
    _catastravia_core(px, bolt, profile, size, 0.34)
    return img


def make_catastravia_arrow(profile, width=32, height=128):
    """A golden-white arrow of light pointing up (tip at the top row): a
    diamond head over the top quarter and a long tail tapering and fading to
    the bottom, the ribbon_glow falloff across U for the glow."""
    img = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    px = img.load()
    for j in range(height):
        v = (j + 0.5) / height  # 0 at the tip, 1 at the tail
        if v < 0.24:
            t = v / 0.24
            halfw = 12.0 * (math.sin(t * math.pi * 0.5) ** 0.85) * (1.0 - 0.70 * max(0.0, t - 0.55) / 0.45)
        else:
            t = (v - 0.24) / 0.76
            halfw = 3.8 * (1.0 - 0.55 * t) + 0.8
        halfw = max(halfw, 0.7)
        tail = 1.0 - max(0.0, (v - 0.80) / 0.20)
        for i in range(width):
            d = abs((i + 0.5) / width * 2 - 1) * (width / 2.0)
            if d >= halfw:
                continue
            a = sample_profile(profile, d / halfw) * tail
            if a <= 0.004:
                continue
            col = sample_stops(CATASTRAVIA_STOPS, a)
            px[i, j] = (*col, int(round(255 * min(1.0, a * 1.45))))
    return img


def make_catastravia_burst(lens, bolt, profile, size=64):
    """Impact flash: Iron's lens_flare.png cross stretched into long spikes,
    diagonal rays and the guiding_bolt core inside a bright golden halo."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    _catastravia_halo(px, size, profile, 1.55, 1.35)
    _catastravia_cross(px, lens, size, 0.78, math.pi / 4, 0.65, bright=0.12, floor=0.35)
    _catastravia_cross(px, lens, size, 0.56, 0.0, 1.0, bright=0.2, floor=0.45)
    _catastravia_core(px, bolt, profile, size, 0.44)
    return img


def make_catastravia_glow(profile, size=64):
    """Warm golden halo from the ribbon_glow falloff (the light gathering around the caster)."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    _catastravia_halo(px, size, profile, 1.55, 1.5)
    return img


def make_catastravia_ring(profile, size=64):
    """Shockwave ring: golden-white annulus from the ribbon_glow falloff."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    for j in range(size):
        y = (j + 0.5) / size * 2 - 1
        for i in range(size):
            x = (i + 0.5) / size * 2 - 1
            r = math.hypot(x, y)
            a = ring_alpha(profile, r, 0.72, 0.14)
            if a <= 0.004:
                continue
            col = sample_stops(CATASTRAVIA_STOPS, a)
            px[i, j] = (*col, int(round(255 * min(1.0, a * 1.15))))
    return img


# A golden four-pointed star for the scroll icon.
CATASTRAVIA_ICON_PALETTE = {
    "h": (0xff, 0xf6, 0xce),
    "g": (0xff, 0xc4, 0x54),
    "d": (0xc4, 0x80, 0x2c),
}
CATASTRAVIA_ICON_EMBLEM = [
    "....d....",
    "...ghg...",
    "gghhhhhgg",
    "...ghg...",
    "....d....",
]


def make_catastravia_icon(scroll):
    return make_scroll_icon(scroll, CATASTRAVIA_ICON_EMBLEM, CATASTRAVIA_ICON_PALETTE, 3, 5)


# Defensive magic (beta.34): blue honeycomb sphere in the Frieren Spells style —
# tileable hex cells with bright cyan edges, a crack overlay and a soft glow.
def make_defense_hex(size=128):
    """Tileable pointy-top hex honeycomb: deep navy cells, bright cyan edges."""
    import random
    ss = 4
    big = size * ss
    img = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    d = ImageDraw.Draw(img, "RGBA")
    rows = 8
    s = big / (1.5 * rows)
    cols = int(round(big / (math.sqrt(3.0) * s)))
    hx = math.sqrt(3.0) * s
    vy = 1.5 * s
    for row in range(-1, rows + 2):
        for col in range(-1, cols + 2):
            cx = hx * (col + 0.5 * (row & 1)) + 0.5 * hx
            cy = vy * row + 0.5 * s
            pts = [(cx + s * math.cos(math.radians(90 + 60 * k)), cy + s * math.sin(math.radians(90 + 60 * k)))
                   for k in range(6)]
            # soft glowing cell fill (anime: pale ice-blue honeycomb, not dark navy)
            d.polygon(pts, fill=(122, 196, 238, 122))
            # outer glow line then crisp bright edge
            d.line(pts + [pts[0]], fill=(170, 228, 252, 130), width=max(2, int(1.1 * ss)))
            d.line(pts + [pts[0]], fill=(236, 250, 255, 240), width=max(1, int(0.55 * ss)))
    return img.resize((size, size), Image.LANCZOS)


def make_defense_crack(size=128):
    """Transparent overlay with jagged bright cracks for a damaged barrier."""
    import random
    rng = random.Random(7)
    ss = 4
    big = size * ss
    img = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    d = ImageDraw.Draw(img, "RGBA")
    for _ in range(11):
        ang = rng.uniform(0, 2 * math.pi)
        r = rng.uniform(0.05, 0.35) * big
        x = big / 2 + math.cos(ang) * r
        y = big / 2 + math.sin(ang) * r
        heading = ang + rng.uniform(-0.6, 0.6)
        pts = [(x, y)]
        for _step in range(rng.randint(5, 10)):
            heading += rng.uniform(-0.7, 0.7)
            step = rng.uniform(0.05, 0.11) * big
            x += math.cos(heading) * step
            y += math.sin(heading) * step
            pts.append((x, y))
            if rng.random() < 0.35:
                # short side branch
                bh = heading + rng.choice([-1, 1]) * rng.uniform(0.7, 1.3)
                bx, by = x, y
                bp = [(bx, by)]
                for _b in range(rng.randint(2, 4)):
                    bh += rng.uniform(-0.5, 0.5)
                    bs = rng.uniform(0.03, 0.06) * big
                    bx += math.cos(bh) * bs
                    by += math.sin(bh) * bs
                    bp.append((bx, by))
                d.line(bp, fill=(150, 215, 255, 120), width=max(2, int(0.8 * ss)))
                d.line(bp, fill=(230, 246, 255, 220), width=max(1, int(0.35 * ss)))
        d.line(pts, fill=(150, 215, 255, 140), width=max(3, int(1.1 * ss)))
        d.line(pts, fill=(235, 248, 255, 235), width=max(1, int(0.45 * ss)))
    return img.resize((size, size), Image.LANCZOS)


def make_defense_glow(profile, size=64):
    """Soft white-blue halo from the ribbon_glow falloff."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    for j in range(size):
        y = (j + 0.5) / size * 2 - 1
        for i in range(size):
            x = (i + 0.5) / size * 2 - 1
            r = math.hypot(x, y)
            if r >= 1.0:
                continue
            # bright core with a long soft skirt, no hole in the middle
            a = max((1.0 - r) ** 2.2, math.exp(-r * r * 7.0))
            if a <= 0.004:
                continue
            cr, cg, cb = mix((86, 168, 255), (240, 250, 255), min(1.0, a * 1.2))
            px[i, j] = (cr, cg, cb, int(round(255 * min(1.0, a))))
    return img


def make_defense_shard(size=32):
    """A hexagonal shard of the shattered barrier: bright cyan rim, pale core."""
    ss = 4
    big = size * ss
    img = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    d = ImageDraw.Draw(img, "RGBA")
    cx, cy, s = big * 0.5, big * 0.5, big * 0.38
    pts = [(cx + s * math.cos(math.radians(90 + 60 * k)), cy + s * math.sin(math.radians(90 + 60 * k)))
           for k in range(6)]
    d.polygon(pts, fill=(120, 190, 255, 150))
    d.polygon([(cx + 0.55 * (x - cx), cy + 0.55 * (y - cy)) for x, y in pts], fill=(220, 244, 255, 220))
    d.line(pts + [pts[0]], fill=(235, 248, 255, 245), width=max(2, int(0.9 * ss)))
    return img.resize((size, size), Image.LANCZOS)


# A blue honeycomb hexagon for the defensive magic scroll icon.
DEFENSE_ICON_PALETTE = {"B": (170, 235, 255), "L": (120, 196, 250), "D": (56, 128, 214)}
DEFENSE_ICON_EMBLEM = [
    "..BBB..",
    ".BLLLB.",
    "BLLDLLB",
    "BLDDDLB",
    "BLLDLLB",
    ".BLLLB.",
    "..BBB..",
]


def make_defense_icon(scroll):
    return make_scroll_icon(scroll, DEFENSE_ICON_EMBLEM, DEFENSE_ICON_PALETTE, 5, 5)


def make_defense_plate(size=64):
    """One floating hexagon shield plate (the separate-hexes form of defensive magic)."""
    ss = 4
    big = size * ss
    img = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    d = ImageDraw.Draw(img, "RGBA")
    cx, cy, s = big * 0.5, big * 0.5, big * 0.44

    def hexpts(scale):
        return [(cx + s * scale * math.cos(math.radians(90 + 60 * k)),
                 cy + s * scale * math.sin(math.radians(90 + 60 * k))) for k in range(6)]

    d.polygon(hexpts(1.0), fill=(96, 178, 232, 128))
    d.polygon(hexpts(0.86), fill=(150, 214, 248, 120))
    d.polygon(hexpts(0.52), fill=(208, 238, 255, 110))
    d.line(hexpts(1.0) + [hexpts(1.0)[0]], fill=(170, 228, 252, 150), width=max(3, int(1.6 * ss)))
    d.line(hexpts(0.93) + [hexpts(0.93)[0]], fill=(240, 252, 255, 245), width=max(1, int(0.55 * ss)))
    return img.resize((size, size), Image.LANCZOS)


# Zoltraak (beta.35): white-line magic circle (tinted per version), beam strip,
# lens flare and impact burst in the Frieren Spells style.
def make_zoltraak_circle(size=2048):
    """Filled pale-blue magic circle in the Frieren Spells language: a wide
    rune-band annulus with glyph cut-outs, a six-fold rosette of layered rings
    on petals with smaller leaves between them, and a centre medallion — one
    solid silhouette with transparent cut lines, 2048x2048 like the addon's."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img, "RGBA")
    W = (240, 251, 255, 255)
    T = (0, 0, 0, 0)
    cx = cy = size * 0.5
    R = size * 0.48

    def disc(r, fill):
        d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=fill)

    def ring(ro, ri, fill=W):
        disc(ro, fill)
        disc(ri, T)

    def at(a, rr):
        return cx + math.cos(a) * R * rr, cy + math.sin(a) * R * rr

    # outer rune band: wide annulus with cut lines and varied glyph cut-outs
    ring(R, R * 0.790, W)
    ring(R * 0.980, R * 0.962, T)
    ring(R * 0.945, R * 0.932, T)
    ring(R * 0.812, R * 0.790, T)
    for k in range(40):
        a = 2 * math.pi * k / 40
        px, py = at(a, 0.885)
        kind = k % 5
        if kind == 0:
            s2 = R * 0.034
            pts = [(px + math.cos(a) * s2, py + math.sin(a) * s2),
                   (px - math.sin(a) * s2 * 0.75, py + math.cos(a) * s2 * 0.75),
                   (px - math.cos(a) * s2, py - math.sin(a) * s2),
                   (px + math.sin(a) * s2 * 0.75, py - math.cos(a) * s2 * 0.75)]
            d.polygon(pts, fill=T)
        elif kind == 1:
            s2 = R * 0.028
            d.line((px - math.cos(a) * s2 * 0.4, py - math.sin(a) * s2 * 0.4,
                    px + math.cos(a) * s2 * 0.9, py + math.sin(a) * s2 * 0.9), fill=T, width=max(2, int(R * 0.013)))
        elif kind == 2:
            s2 = R * 0.019
            d.ellipse((px - s2, py - s2, px + s2, py + s2), fill=T)
        elif kind == 3:
            s2 = R * 0.024
            for sgn in (-1, 1):
                ox = -math.sin(a) * s2 * sgn
                oy = math.cos(a) * s2 * sgn
                d.line((px + ox, py + oy, px + ox + math.cos(a) * s2 * 0.9, py + oy + math.sin(a) * s2 * 0.9),
                       fill=T, width=max(2, int(R * 0.011)))
        else:
            # small chevron
            s2 = R * 0.026
            for sgn in (-1, 1):
                ox = -math.sin(a) * s2 * sgn
                oy = math.cos(a) * s2 * sgn
                d.line((px + ox, py + oy, px + math.cos(a) * s2, py + math.sin(a) * s2),
                       fill=T, width=max(2, int(R * 0.012)))
    # inner ring with twelve bead cut-outs
    ring(R * 0.768, R * 0.742, W)
    for k in range(12):
        a = 2 * math.pi * k / 12 + math.pi / 12
        px, py = at(a, 0.755)
        gs = R * 0.030
        d.ellipse((px - gs, py - gs, px + gs, py + gs), fill=T)

    # six-fold rosette: petals (wide filled leaves) from the centre to six layered rings
    for k in range(6):
        a = 2 * math.pi * k / 6 - math.pi / 2
        pcx, pcy = at(a, 0.32)
        rx, ry = R * 0.37, R * 0.125
        pts = []
        for t in range(0, 360, 4):
            tt = math.radians(t)
            ex, ey = rx * math.cos(tt), ry * math.sin(tt)
            pts.append((pcx + ex * math.cos(a) - ey * math.sin(a), pcy + ex * math.sin(a) + ey * math.cos(a)))
        d.polygon(pts, fill=W)
        # inner vein cut along the petal
        x0, y0 = at(a, 0.14)
        x1, y1 = at(a, 0.52)
        d.line((x0, y0, x1, y1), fill=T, width=max(2, int(R * 0.012)))
        # layered ring: outer annulus, inner annulus, small hub, centre hole
        rcx, rcy = at(a, 0.575)
        ro, ri = R * 0.255, R * 0.190
        d.ellipse((rcx - ro, rcy - ro, rcx + ro, rcy + ro), fill=W)
        d.ellipse((rcx - ri, rcy - ri, rcx + ri, rcy + ri), fill=T)
        ro2, ri2 = R * 0.168, R * 0.128
        d.ellipse((rcx - ro2, rcy - ro2, rcx + ro2, rcy + ro2), fill=W)
        d.ellipse((rcx - ri2, rcy - ri2, rcx + ri2, rcy + ri2), fill=T)
        d.ellipse((rcx - R * 0.085, rcy - R * 0.085, rcx + R * 0.085, rcy + R * 0.085), fill=W)
        d.ellipse((rcx - R * 0.030, rcy - R * 0.030, rcx + R * 0.030, rcy + R * 0.030), fill=T)
        # small petal hole mid-way
        hx, hy = at(a, 0.37)
        hs = R * 0.024
        d.ellipse((hx - hs, hy - hs, hx + hs, hy + hs), fill=T)

    # smaller leaves between the main petals, with their own little rings
    for k in range(6):
        a = 2 * math.pi * k / 6 - math.pi / 2 + math.pi / 6
        pcx, pcy = at(a, 0.42)
        rx, ry = R * 0.20, R * 0.062
        pts = []
        for t in range(0, 360, 6):
            tt = math.radians(t)
            ex, ey = rx * math.cos(tt), ry * math.sin(tt)
            pts.append((pcx + ex * math.cos(a) - ey * math.sin(a), pcy + ex * math.sin(a) + ey * math.cos(a)))
        d.polygon(pts, fill=W)
        rcx, rcy = at(a, 0.615)
        d.ellipse((rcx - R * 0.058, rcy - R * 0.058, rcx + R * 0.058, rcy + R * 0.058), fill=W)
        d.ellipse((rcx - R * 0.028, rcy - R * 0.028, rcx + R * 0.028, rcy + R * 0.028), fill=T)
    # thin cut lines between neighbouring petals
    for k in range(6):
        a = 2 * math.pi * k / 6 - math.pi / 2 + math.pi / 6
        x0, y0 = at(a, 0.20)
        x1, y1 = at(a, 0.56)
        d.line((x0, y0, x1, y1), fill=T, width=max(2, int(R * 0.014)))
    # cut ring separating the petals from the centre medallion
    ring(R * 0.225, R * 0.205, T)
    # centre medallion: ring, hub, star cut and hole
    ring(R * 0.185, R * 0.140, W)
    ring(R * 0.128, R * 0.108, T)
    disc(R * 0.090, W)
    for k in range(8):
        a = 2 * math.pi * k / 8 + math.pi / 8
        s2 = R * 0.082 if k % 2 == 0 else R * 0.055
        d.line((cx, cy, cx + math.cos(a) * s2, cy + math.sin(a) * s2), fill=T, width=max(2, int(R * 0.015)))
    disc(R * 0.016, T)
    return img


def make_zoltraak_beam(width=64, height=32):
    """Beam strip: bright white core, pale-blue edge, soft halo and travelling streaks across U."""
    img = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    px = img.load()
    for j in range(height):
        v = abs((j + 0.5) / height * 2 - 1)  # 0 at the centre line, 1 at the edges
        for i in range(width):
            u = (i + 0.5) / width
            core = max(0.0, 1.0 - v / 0.26)
            edge = math.exp(-((v / 0.52) ** 2)) * 0.78
            halo = math.exp(-((v / 0.95) ** 2)) * 0.32
            streak = (0.5 + 0.5 * math.sin(u * 46.0 + v * 9.0)) ** 6 * math.exp(-v * 3.2) * 0.22
            a = min(1.0, core + edge + halo + streak)
            if a <= 0.004:
                continue
            cr, cg, cb = mix((150, 198, 255), (255, 255, 255), min(1.0, core * 1.15 + edge * 0.35))
            px[i, j] = (cr, cg, cb, int(round(255 * a)))
    return img


def make_zoltraak_lens(size=64):
    """Lens flare at the muzzle: hot core, four spikes and a thin ring."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    for j in range(size):
        y = (j + 0.5) / size * 2 - 1
        for i in range(size):
            x = (i + 0.5) / size * 2 - 1
            r = math.hypot(x, y)
            a = math.atan2(y, x)
            if r >= 1.0:
                continue
            core = math.exp(-r * r * 38.0) * 1.7
            spikes = (abs(math.cos(2 * a)) ** 26) * math.exp(-r * 3.2) * 0.95
            ring = math.exp(-abs(r - 0.34) * 42.0) * 0.45
            v = min(1.0, core + spikes + ring)
            if v <= 0.004:
                continue
            cr, cg, cb = mix((130, 185, 255), (255, 255, 255), min(1.0, v * 1.1))
            px[i, j] = (cr, cg, cb, int(round(255 * v)))
    return img


def make_zoltraak_impact(size=64):
    """Impact burst: eight-point star flash inside a soft ring."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    for j in range(size):
        y = (j + 0.5) / size * 2 - 1
        for i in range(size):
            x = (i + 0.5) / size * 2 - 1
            r = math.hypot(x, y)
            a = math.atan2(y, x)
            if r >= 1.0:
                continue
            core = math.exp(-r * r * 26.0) * 1.6
            star = (abs(math.cos(4 * a)) ** 10) * math.exp(-r * 4.2) * 0.9
            ring = math.exp(-abs(r - 0.52) * 26.0) * 0.5
            v = min(1.0, core + star + ring)
            if v <= 0.004:
                continue
            cr, cg, cb = mix((130, 185, 255), (255, 255, 255), min(1.0, v * 1.1))
            px[i, j] = (cr, cg, cb, int(round(255 * v)))
    return img


# Scroll emblems: a four-pointed beam star (white and black Zoltraak).
ZOLTRAAK_ICON_PALETTE = {"W": (240, 250, 255), "B": (150, 205, 255), "D": (90, 150, 235)}
ZOLTRAAK_ICON_EMBLEM = [
    "...B...",
    "...W...",
    ".B.W.B.",
    "BWWWWWB",
    ".B.W.B.",
    "...W...",
    "...B...",
]
BLACK_ZOLTRAAK_ICON_PALETTE = {"W": (120, 80, 170), "B": (70, 40, 110), "D": (40, 20, 70)}
BLACK_ZOLTRAAK_ICON_EMBLEM = [
    "...B...",
    "...W...",
    ".B.W.B.",
    "BWWWWWB",
    ".B.W.B.",
    "...W...",
    "...B...",
]


def make_zoltraak_icon(scroll):
    return make_scroll_icon(scroll, ZOLTRAAK_ICON_EMBLEM, ZOLTRAAK_ICON_PALETTE, 5, 5)


def make_black_zoltraak_icon(scroll):
    return make_scroll_icon(scroll, BLACK_ZOLTRAAK_ICON_EMBLEM, BLACK_ZOLTRAAK_ICON_PALETTE, 5, 5)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--irons", default=DEFAULT_JAR)
    ap.add_argument("--out", default=DEFAULT_OUT)
    args = ap.parse_args()
    os.makedirs(args.out, exist_ok=True)
    with zipfile.ZipFile(args.irons) as archive:
        ribbon = load_iron(archive, "ray/ribbon_glow.png")
        slash = load_iron(archive, "blood_slash/slash.png")
        flame = load_iron(archive, "flame.png")
        fires = [load_iron(archive, f"fireball/fire_{k}.png") for k in (4, 5, 6, 7)]
        riptide = load_iron(archive, "fire_riptide.png")
        acid_swirl = load_iron(archive, "acid_orb/acid_orb.png")
        swirls = [load_iron(archive, f"acid_orb/swirl_{k}.png") for k in range(11)]
        scroll = load_iron_item(archive, "scroll.png")
        lens = load_iron(archive, "lens_flare.png")
        ice_spike = load_iron(archive, "ice_spike.png")
        icicle = load_iron(archive, "icicle_projectile.png")
        bolt = load_iron(archive, "guiding_bolt/guiding_bolt.png")
    profile = glow_profile(ribbon)
    outputs = {
        "teleport_seal.png": make_seal(64, profile, "teleport"),
        "mikheit_seal.png": make_seal(64, profile, "mikheit"),
        "teleport_streak.png": make_streak(profile, pink=False, width=32, height=64),
        "flower_wave.png": make_ring(profile, width=128, height=8),
        "flower_petal.png": make_petal(slash, profile),
        "vollzanbel_tongue.png": make_vollzanbel_tongue(flame),
        "vollzanbel_puff.png": make_vollzanbel_puff(fires),
        "vollzanbel_streak.png": make_vollzanbel_streak(profile, riptide),
        "vollzanbel_orb.png": make_vollzanbel_orb(profile),
        "detox_aura.png": make_detox_aura(acid_swirl, profile),
        "detox_glow.png": make_detox_glow(profile),
        "detox_ring.png": make_detox_ring(profile),
        "diagnosis_swirl.png": make_diagnosis_swirl(swirls),
        "diagnosis_glow.png": make_diagnosis_glow(profile),
        "sharp_wire_thread.png": make_sharp_wire_thread(profile),
        "sharp_wire_glint.png": make_sharp_wire_glint(profile),
        "identify_glow.png": make_identify_glow(profile),
        "identify_ring.png": make_identify_ring(profile),
        "identify_spark.png": make_identify_spark(profile),
        "three_spears_spear.png": make_three_spears_spear(profile),
        "three_spears_glow.png": make_three_spears_glow(profile),
        "three_spears_burst.png": make_three_spears_burst(lens, profile),
        "nephtyr_blade.png": make_nephtyr_blade(ice_spike, profile),
        "nephtyr_glow.png": make_nephtyr_glow(profile),
        "nephtyr_shatter.png": make_nephtyr_shatter(icicle, profile),
        "catastravia_star.png": make_catastravia_star(lens, bolt, profile),
        "catastravia_arrow.png": make_catastravia_arrow(profile),
        "catastravia_burst.png": make_catastravia_burst(lens, bolt, profile),
        "catastravia_glow.png": make_catastravia_glow(profile),
        "catastravia_ring.png": make_catastravia_ring(profile),
        "defense_hex.png": make_defense_hex(128),
        "defense_crack.png": make_defense_crack(128),
        "defense_glow.png": make_defense_glow(profile),
        "defense_shard.png": make_defense_shard(32),
        "defense_plate.png": make_defense_plate(64),
        # zoltraak_circle.png (2048x2048) and zoltraak_glow.png (256x256) are taken
        # verbatim from Frieren Spells (frierenvoid, MIT, (c) 2026 HanHoYoung) —
        # see THIRD_PARTY_NOTICES.md — so they are not generated here.
        "zoltraak_beam.png": make_zoltraak_beam(64, 32),
        "zoltraak_lens.png": make_zoltraak_lens(64),
        "zoltraak_impact.png": make_zoltraak_impact(64),
    }
    for name, image in outputs.items():
        path = os.path.join(args.out, name)
        image.save(path)
        print(f"{name}: {image.size[0]}x{image.size[1]} {os.path.getsize(path)} bytes")
    os.makedirs(ITEM_OUT, exist_ok=True)
    icons = {
        "identify_poison.png": make_identify_poison_icon(scroll),
        "three_spears.png": make_three_spears_icon(scroll),
        "nephtyr.png": make_nephtyr_icon(scroll),
        "catastravia.png": make_catastravia_icon(scroll),
        "defense.png": make_defense_icon(scroll),
        "zoltraak.png": make_zoltraak_icon(scroll),
        "black_zoltraak.png": make_black_zoltraak_icon(scroll),
    }
    for name, image in icons.items():
        path = os.path.join(ITEM_OUT, name)
        image.save(path)
        print(f"item/{name}: {image.size[0]}x{image.size[1]} {os.path.getsize(path)} bytes")
    base = make_scroll_base(scroll)
    base_path = os.path.join(ITEM_OUT, "scroll_base.png")
    base.save(base_path)
    print(f"item/scroll_base.png: {base.size[0]}x{base.size[1]} {os.path.getsize(base_path)} bytes")
    cleaned = make_scroll_icon(scroll, [], {}, 0, 0)
    own_spells = ["flower_field", "mikheit", "sorganeil", "reelseiden", "judradjim", "vollzanbel",
                  "detox", "diagnosis", "sharp_wire", "identify_poison", "three_spears", "nephtyr",
                  "catastravia", "defense", "zoltraak", "black_zoltraak"]
    for spell in own_spells:
        icon_path = os.path.join(ITEM_OUT, spell + ".png")
        if not os.path.exists(icon_path):
            print("missing icon for seal:", spell)
            continue
        icon = Image.open(icon_path).convert("RGBA")
        seal = make_scroll_seal(icon, cleaned)
        seal_path = os.path.join(ITEM_OUT, "seal_" + spell + ".png")
        seal.save(seal_path)
        print(f"item/seal_{spell}.png: {seal.size[0]}x{seal.size[1]} {os.path.getsize(seal_path)} bytes")


if __name__ == "__main__":
    main()
