#!/usr/bin/env python3
"""Styled anime cast GIFs for the Frieren mod site.

Every GIF on the site is generated from an original cast frame or clip
(`docs/spells/cast/...`) and gets a custom frame, an accent colour, a spell
title and — mandatory — the episode number and title of the anime scene it
comes from. The look of the GIFs and the way galleries render them are stored
in `docs/gifs.json`, so the site can be restyled without touching code.

Usage (from the repository root):

    python tools/gifs.py list
    python tools/gifs.py add docs/spells/cast/judradjim_ep25.webp \
        --id judradjim --title "Джудраджильм" --title-en "Judradjim" \
        --episode 25 --episode-title "Роковая уязвимость" \
        --episode-title-en "A Fatal Vulnerability" --accent "#c39bff" \
        --tags spell,judradjim --note "Веер фиолетовых молний"
    python tools/gifs.py style --set accent=#c39bff --set frame=glow --set radius=20
    python tools/gifs.py display --set columns=3 --set hover=lift
    python tools/gifs.py restyle            # re-render every GIF with current style
    python tools/gifs.py restyle --id judradjim
    python tools/gifs.py remove judradjim
    python tools/gifs.py build              # render every GIF from docs/gifs/src

Requires Pillow (already present in the project's verification environment).
"""

from __future__ import annotations

import argparse
import io
import json
import os
import shutil
import sys
from pathlib import Path

try:
    from PIL import Image, ImageDraw, ImageFilter, ImageFont, ImageOps, ImageSequence
except ImportError:  # local project environment keeps Pillow in the verification deps
    _fallback = os.environ.get("FRIEREN_PYDEPS") or r"E:\Frieren\08_Temp\opencode\frieren-verify-deps"
    if os.path.isdir(_fallback):
        sys.path.insert(0, _fallback)
    from PIL import Image, ImageDraw, ImageFilter, ImageFont, ImageOps, ImageSequence

ROOT = Path(__file__).resolve().parent.parent
DOCS = ROOT / "docs"
MANIFEST = DOCS / "gifs.json"
GIFS_DIR = DOCS / "gifs"
SRC_DIR = GIFS_DIR / "src"

DEFAULT_STYLE = {
    "width": 440,
    "padding": 14,
    "radius": 18,
    "frame": "glow",              # none | thin | glow | double
    "frame_width": 2,
    "theme": "dark",              # dark | light
    "accent": "#c39bff",
    "background": "#120f1c",
    "caption": True,
    "caption_position": "bottom",  # bottom | top
    "title_format": "{title}",
    "episode_format": "Эпизод {episode} · «{episode_title}»",
    "episode_format_en": "{episode_title_en}",
    "badge": True,
    "badge_format": "ЭП. {episode}",
    "show_watermark": True,
    "watermark": "Frieren: The Last Journey",
    "font": "Arial",
    "font_scale": 1.0,
    "frame_ms": 75,
    "colors": 64,
    "max_frames": 40,
    "ken_burns": True,
    "ken_burns_frames": 20,
    "ken_burns_zoom": 0.08,
}

DEFAULT_DISPLAY = {
    "layout": "grid",             # grid | strip
    "columns": 3,
    "gap": 18,
    "hover": "lift",              # lift | zoom | glow | none
    "show_meta": True,
    "show_tags": True,
    "limit": 12,
    "theme": "dark",
}

FONT_FILES = {
    "Arial": ("arialbd.ttf", "arial.ttf"),
    "Segoe UI": ("segoeuib.ttf", "segoeui.ttf"),
}


# --------------------------------------------------------------------------- manifest

def load_manifest() -> dict:
    if MANIFEST.exists():
        data = json.loads(MANIFEST.read_text(encoding="utf-8"))
    else:
        data = {}
    data.setdefault("version", 1)
    style = dict(DEFAULT_STYLE)
    style.update(data.get("style") or {})
    data["style"] = style
    display = dict(DEFAULT_DISPLAY)
    display.update(data.get("display") or {})
    data["display"] = display
    data.setdefault("gifs", [])
    return data


def save_manifest(data: dict) -> None:
    data["gifs"] = sorted(data.get("gifs", []), key=lambda g: (g.get("order", 100), g.get("episode", 0), g.get("id", "")))
    MANIFEST.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def parse_value(value: str):
    low = value.lower()
    if low in ("true", "false"):
        return low == "true"
    try:
        return int(value)
    except ValueError:
        pass
    try:
        return float(value)
    except ValueError:
        return value


# --------------------------------------------------------------------------- drawing helpers

def hex_rgb(value: str, fallback=(195, 155, 255)):
    value = str(value or "").strip().lstrip("#")
    if len(value) == 3:
        value = "".join(c * 2 for c in value)
    try:
        return int(value[0:2], 16), int(value[2:4], 16), int(value[4:6], 16)
    except (ValueError, IndexError):
        return fallback


def mix(a, b, t: float):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3))


def load_font(name: str, size: int, bold: bool = True):
    size = max(8, int(round(size)))
    candidates = []
    files = FONT_FILES.get(name, FONT_FILES["Arial"])
    windir = os.environ.get("WINDIR", r"C:\Windows")
    candidates.append(os.path.join(windir, "Fonts", files[0] if bold else files[1]))
    candidates.append(os.path.join(windir, "Fonts", files[0]))
    try:
        candidates.append(os.path.join(os.path.dirname(ImageFont.__file__), "DejaVuSans-Bold.ttf" if bold else "DejaVuSans.ttf"))
    except Exception:
        pass
    for path in candidates:
        if path and os.path.isfile(path):
            try:
                return ImageFont.truetype(path, size)
            except Exception:
                continue
    return ImageFont.load_default()


def text_w(draw: ImageDraw.ImageDraw, text: str, font) -> int:
    try:
        box = draw.textbbox((0, 0), text, font=font)
        return box[2] - box[0]
    except Exception:
        return int(draw.textlength(text, font=font))


def cover(img: Image.Image, w: int, h: int) -> Image.Image:
    return ImageOps.fit(img.convert("RGB"), (w, h), method=Image.LANCZOS, centering=(0.5, 0.5))


def rounded_mask(w: int, h: int, radius: int) -> Image.Image:
    mask = Image.new("L", (w, h), 0)
    d = ImageDraw.Draw(mask)
    d.rounded_rectangle((0, 0, w - 1, h - 1), radius=max(0, radius), fill=255)
    return mask


def source_frames(entry: dict, eff: dict) -> tuple[list[Image.Image], list[int]]:
    """Frames of the cast clip. Static pictures get a slow Ken Burns move."""
    src = DOCS / entry["source"]
    im = Image.open(src)
    n = getattr(im, "n_frames", 1)
    frames: list[Image.Image] = []
    durations: list[int] = []
    if n > 1:
        all_frames = []
        for i, frame in enumerate(ImageSequence.Iterator(im)):
            all_frames.append(frame.convert("RGBA"))
            durations.append(int(frame.info.get("duration") or eff["frame_ms"]))
        limit = max(2, int(eff["max_frames"]))
        if len(all_frames) > limit:
            step = len(all_frames) / float(limit)
            all_frames = [all_frames[int(i * step)] for i in range(limit)]
            durations = [durations[int(i * step)] for i in range(limit)]
        frames = all_frames
    else:
        still = im.convert("RGBA")
        count = max(2, int(eff["ken_burns_frames"])) if eff["ken_burns"] else 1
        zoom = float(eff["ken_burns_zoom"])
        w, h = still.size
        for i in range(count):
            t = i / max(1, count - 1)
            ease = t * t * (3 - 2 * t)
            scale = 1.0 + zoom * ease
            cw, ch = w / scale, h / scale
            # pan slightly from the upper-left to the centre while zooming in
            cx = w * (0.48 + 0.02 * ease)
            cy = h * (0.48 + 0.02 * ease)
            cx = min(max(cx, cw / 2), w - cw / 2)
            cy = min(max(cy, ch / 2), h - ch / 2)
            box = (cx - cw / 2, cy - ch / 2, cx + cw / 2, cy + ch / 2)
            frames.append(still.resize((w, h), Image.LANCZOS, box=box))
            durations.append(eff["frame_ms"])
    # normalise frame durations a little so GIF stays light and smooth
    durations = [max(40, min(140, d)) for d in durations]
    return frames, durations


def render_entry(entry: dict, style: dict) -> Path:
    eff = dict(style)
    eff.update(entry.get("style") or {})
    for key in ("accent", "badge", "caption", "frame", "theme"):
        if key in entry and entry[key] is not None:
            eff[key] = entry[key]
    accent = hex_rgb(eff["accent"])
    theme = eff.get("theme", "dark")
    dark = theme != "light"
    bg_top = hex_rgb(eff["background"]) if dark else (248, 244, 255)
    bg_bottom = mix(bg_top, accent, 0.22 if dark else 0.16)
    text_main = (246, 242, 255) if dark else (32, 24, 46)
    text_muted = (176, 166, 196) if dark else (110, 98, 132)
    card_bg = (22, 18, 34) if dark else (255, 255, 255)

    width = int(eff["width"])
    pad = int(eff["padding"])
    radius = int(eff["radius"])
    scale = float(eff["font_scale"])
    cw = width - pad * 2
    ch = int(round(cw * 9 / 16))

    title_font = load_font(eff["font"], 23 * scale, True)
    ep_font = load_font(eff["font"], 15 * scale, True)
    en_font = load_font(eff["font"], 12 * scale, False)
    badge_font = load_font(eff["font"], 12 * scale, True)
    mark_font = load_font(eff["font"], 10 * scale, False)

    title = eff["title_format"].format(**entry_fields(entry))
    ep_line = eff["episode_format"].format(**entry_fields(entry))
    ep_en = eff.get("episode_format_en", "").format(**entry_fields(entry)) if entry.get("episode_title_en") else ""
    badge_text = eff["badge_format"].format(**entry_fields(entry)) if eff.get("badge") else ""
    caption = bool(eff.get("caption", True))
    cap_h = 0
    if caption:
        cap_h = int(round((44 if ep_en else 32) * scale)) + 10

    total_h = pad + ch + (cap_h if eff.get("caption_position", "bottom") == "bottom" else 0) + pad
    if caption and eff.get("caption_position", "bottom") == "top":
        total_h += cap_h

    frames, durations = source_frames(entry, eff)
    mask = rounded_mask(cw, ch, max(0, radius - 6))

    out_frames: list[Image.Image] = []
    for frame in frames:
        canvas = Image.new("RGBA", (width, total_h), (0, 0, 0, 255))
        # vertical gradient background
        grad = Image.new("RGBA", (1, total_h))
        gp = grad.load()
        for y in range(total_h):
            gp[0, y] = (*mix(bg_top, bg_bottom, y / max(1, total_h - 1)), 255)
        canvas.paste(grad.resize((width, total_h)), (0, 0))

        media_y = pad + (cap_h if caption and eff.get("caption_position", "bottom") == "top" else 0)
        media_box = (pad, media_y, pad + cw, media_y + ch)

        # outer glow behind the frame
        if eff.get("frame") == "glow":
            glow = Image.new("RGBA", (width, total_h), (0, 0, 0, 0))
            gd = ImageDraw.Draw(glow)
            gd.rounded_rectangle((pad - 2, media_y - 2, pad + cw + 2, media_y + ch + 2),
                                 radius=radius, outline=(*accent, 235), width=max(3, int(eff["frame_width"]) + 3))
            glow = glow.filter(ImageFilter.GaussianBlur(9))
            canvas.alpha_composite(glow)

        content = cover(frame, cw, ch)
        canvas.paste(content, (pad, media_y), mask)

        draw = ImageDraw.Draw(canvas)
        # frame outline
        if eff.get("frame") in ("thin", "glow", "double"):
            fw = max(1, int(eff["frame_width"]))
            draw.rounded_rectangle(media_box, radius=radius, outline=(*accent, 255), width=fw)
            if eff.get("frame") == "double":
                draw.rounded_rectangle((pad + fw + 2, media_y + fw + 2, pad + cw - fw - 2, media_y + ch - fw - 2),
                                       radius=max(0, radius - 4), outline=(*mix(accent, (255, 255, 255), 0.45), 200), width=1)

        # episode badge on the media
        if badge_text:
            bw = text_w(draw, badge_text, badge_font) + 18
            bh = int(round(24 * scale))
            bx, by = pad + 10, media_y + 10
            badge_bg = (*mix(accent, (10, 8, 18), 0.25), 235) if dark else (*accent, 245)
            draw.rounded_rectangle((bx, by, bx + bw, by + bh), radius=bh // 2, fill=badge_bg)
            tc = (250, 246, 255) if dark else (28, 20, 44)
            draw.text((bx + 9, by + (bh - int(14 * scale)) // 2 - 1), badge_text, font=badge_font, fill=tc)

        # caption
        if caption:
            cy = media_y + ch + 8 if eff.get("caption_position", "bottom") == "bottom" else pad - cap_h + 2
            draw.text((pad + 2, cy), title, font=title_font, fill=text_main)
            draw.text((pad + 2, cy + int(round(27 * scale))), ep_line, font=ep_font, fill=accent)
            if ep_en:
                en_y = cy + int(round(46 * scale))
                draw.text((pad + 2, en_y), ep_en, font=en_font, fill=text_muted)
            if eff.get("show_watermark"):
                wm = eff.get("watermark", "")
                if wm:
                    ww = text_w(draw, wm, mark_font)
                    wh = int(round(20 * scale))
                    wx = width - pad - ww - 20
                    wy = media_y + 10
                    draw.rounded_rectangle((wx, wy, wx + ww + 16, wy + wh), radius=wh // 2,
                                           fill=(12, 10, 20, 150) if dark else (255, 255, 255, 190))
                    draw.text((wx + 8, wy + (wh - int(11 * scale)) // 2 - 1), wm, font=mark_font,
                              fill=(228, 222, 240) if dark else (60, 50, 80))

        out_frames.append(canvas.convert("RGB"))

    target = DOCS / entry["file"]
    target.parent.mkdir(parents=True, exist_ok=True)
    colors = max(16, min(256, int(eff.get("colors", 64))))
    pal_frames = [f.quantize(colors=colors, method=Image.Quantize.MEDIANCUT, dither=Image.Dither.FLOYDSTEINBERG) for f in out_frames]
    pal_frames[0].save(target, save_all=True, append_images=pal_frames[1:], duration=durations,
                       loop=0, disposal=2, optimize=True)
    entry["width"], entry["height"] = out_frames[0].size
    entry["bytes"] = target.stat().st_size
    entry["frames"] = len(out_frames)
    return target


def entry_fields(entry: dict) -> dict:
    fields = {
        "id": entry.get("id", ""),
        "title": entry.get("title", entry.get("id", "")),
        "title_en": entry.get("title_en", ""),
        "episode": entry.get("episode", 0),
        "episode_title": entry.get("episode_title", ""),
        "episode_title_en": entry.get("episode_title_en", ""),
        "note": entry.get("note", ""),
    }
    fields.update(entry.get("fields") or {})
    return fields


# --------------------------------------------------------------------------- commands

def cmd_list(args) -> int:
    data = load_manifest()
    print(f"{'id':<12} {'ep':>3}  {'title':<18} {'file':<24} {'size':>8}  episode title")
    for g in data["gifs"]:
        size = g.get("bytes")
        size_s = f"{size / 1024:.0f} KB" if size else "—"
        print(f"{g.get('id', ''):<12} {g.get('episode', 0):>3}  {g.get('title', '')[:18]:<18} {g.get('file', ''):<24} {size_s:>8}  {g.get('episode_title', '')}")
    return 0


def cmd_style(args) -> int:
    data = load_manifest()
    if not args.set:
        print(json.dumps(data["style"], ensure_ascii=False, indent=2))
        return 0
    for pair in args.set:
        if "=" not in pair:
            print(f"expected key=value, got {pair!r}", file=sys.stderr)
            return 2
        key, value = pair.split("=", 1)
        key = key.strip()
        if key not in DEFAULT_STYLE:
            print(f"unknown style key {key!r}; known: {', '.join(DEFAULT_STYLE)}", file=sys.stderr)
            return 2
        data["style"][key] = parse_value(value.strip())
        print(f"style.{key} = {data['style'][key]}")
    save_manifest(data)
    return 0


def cmd_display(args) -> int:
    data = load_manifest()
    if not args.set:
        print(json.dumps(data["display"], ensure_ascii=False, indent=2))
        return 0
    for pair in args.set:
        if "=" not in pair:
            print(f"expected key=value, got {pair!r}", file=sys.stderr)
            return 2
        key, value = pair.split("=", 1)
        key = key.strip()
        if key not in DEFAULT_DISPLAY:
            print(f"unknown display key {key!r}; known: {', '.join(DEFAULT_DISPLAY)}", file=sys.stderr)
            return 2
        data["display"][key] = parse_value(value.strip())
        print(f"display.{key} = {data['display'][key]}")
    save_manifest(data)
    return 0


def cmd_add(args) -> int:
    src = Path(args.source)
    if not src.is_absolute():
        src = (ROOT / src).resolve()
    if not src.is_file():
        print(f"source not found: {src}", file=sys.stderr)
        return 2
    if not args.episode:
        print("--episode is required: every GIF must name its anime episode", file=sys.stderr)
        return 2
    data = load_manifest()
    gid = args.id or src.stem.lower().replace(" ", "-")
    SRC_DIR.mkdir(parents=True, exist_ok=True)
    for old in SRC_DIR.glob(gid + ".*"):
        old.unlink()
    dest = SRC_DIR / (gid + src.suffix.lower())
    shutil.copyfile(src, dest)
    entry = next((g for g in data["gifs"] if g.get("id") == gid), None)
    if entry is None:
        entry = {"id": gid}
        data["gifs"].append(entry)
    entry.update({
        "title": args.title or entry.get("title") or gid,
        "title_en": args.title_en or entry.get("title_en", ""),
        "episode": int(args.episode),
        "episode_title": args.episode_title or entry.get("episode_title", ""),
        "episode_title_en": args.episode_title_en or entry.get("episode_title_en", ""),
        "source": dest.relative_to(DOCS).as_posix(),
        "file": f"gifs/{gid}.gif",
        "tags": [t.strip() for t in args.tags.split(",") if t.strip()] if args.tags else entry.get("tags", []),
        "note": args.note if args.note is not None else entry.get("note", ""),
        "accent": args.accent or entry.get("accent", data["style"]["accent"]),
        "order": int(args.order) if args.order is not None else entry.get("order", 100),
    })
    if args.no_render:
        save_manifest(data)
        print(f"added {gid} (not rendered; run restyle)")
        return 0
    target = render_entry(entry, data["style"])
    save_manifest(data)
    print(f"added {gid}: {target.relative_to(ROOT)} ({entry['width']}x{entry['height']}, {entry['frames']} frames, {entry['bytes'] // 1024} KB)")
    return 0


def cmd_restyle(args) -> int:
    data = load_manifest()
    wanted = set(args.id or [])
    rendered = 0
    for entry in data["gifs"]:
        if wanted and entry.get("id") not in wanted:
            continue
        if not (DOCS / entry.get("source", "")).is_file():
            print(f"skip {entry.get('id')}: source {entry.get('source')} missing", file=sys.stderr)
            continue
        target = render_entry(entry, data["style"])
        rendered += 1
        print(f"rendered {entry['id']}: {target.relative_to(ROOT)} ({entry['width']}x{entry['height']}, {entry['frames']} frames, {entry['bytes'] // 1024} KB)")
    save_manifest(data)
    if not rendered:
        print("nothing rendered", file=sys.stderr)
        return 1
    return 0


def cmd_remove(args) -> int:
    data = load_manifest()
    entry = next((g for g in data["gifs"] if g.get("id") == args.id), None)
    if entry is None:
        print(f"no gif with id {args.id!r}", file=sys.stderr)
        return 1
    for rel in (entry.get("file"), entry.get("source")):
        if rel:
            path = DOCS / rel
            if path.is_file():
                path.unlink()
    data["gifs"].remove(entry)
    save_manifest(data)
    print(f"removed {args.id}")
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description="Styled anime cast GIFs for the Frieren mod site")
    sub = parser.add_subparsers(dest="command", required=True)

    sub.add_parser("list", help="list registered GIFs").set_defaults(func=cmd_list)
    sub.add_parser("build", help="render every registered GIF").set_defaults(func=cmd_restyle, id=None)

    p = sub.add_parser("style", help="show or change the baked GIF look")
    p.add_argument("--set", action="append", metavar="KEY=VALUE")
    p.set_defaults(func=cmd_style)

    p = sub.add_parser("display", help="show or change how galleries render on the site")
    p.add_argument("--set", action="append", metavar="KEY=VALUE")
    p.set_defaults(func=cmd_display)

    p = sub.add_parser("add", help="register a cast clip or frame and render its styled GIF")
    p.add_argument("source")
    p.add_argument("--id")
    p.add_argument("--title", required=True)
    p.add_argument("--title-en", default="")
    p.add_argument("--episode", type=int, required=True)
    p.add_argument("--episode-title", default="")
    p.add_argument("--episode-title-en", default="")
    p.add_argument("--accent", default="")
    p.add_argument("--tags", default="")
    p.add_argument("--note", default=None)
    p.add_argument("--order", type=int, default=None)
    p.add_argument("--no-render", action="store_true")
    p.set_defaults(func=cmd_add)

    p = sub.add_parser("restyle", help="re-render GIFs from their stored sources")
    p.add_argument("--id", action="append")
    p.set_defaults(func=cmd_restyle)

    p = sub.add_parser("remove", help="remove a GIF and its files")
    p.add_argument("id")
    p.set_defaults(func=cmd_remove)

    args = parser.parse_args()
    return args.func(args)


if __name__ == "__main__":
    sys.exit(main())
