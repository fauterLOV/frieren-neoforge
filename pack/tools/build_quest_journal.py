"""Build real FTB chapter art and labelled offline layout previews (Pillow required)."""
import importlib.util
import math
from pathlib import Path
import random

from PIL import Image, ImageDraw, ImageEnhance, ImageFilter, ImageFont, ImageOps

SPEC = importlib.util.spec_from_file_location('quests', Path(__file__).with_name('gen_ftbquests.py'))
G = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(G)
PACK = Path(__file__).resolve().parents[1]
ART = PACK / 'resourcepacks/frieren_pack_art/assets/frieren_pack/textures/quest/journal'
PREVIEW = PACK / 'concept/questlines'
W, H, UNIT = 1680, 1200, 120 / G.LAYOUT_SCALE
INK = '#354640'
MUTED = '#7E8278'
PAPER = '#F4F0E6'


def font(size, serif=False, bold=False):
    candidates = ([Path('C:/Windows/Fonts/georgia.ttf')] if serif else []) + [
        Path('C:/Windows/Fonts/segoeuib.ttf' if bold else 'C:/Windows/Fonts/segoeui.ttf'),
        Path('/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf'),
    ]
    for path in candidates:
        if path.is_file():
            return ImageFont.truetype(str(path), size)
    raise RuntimeError('Install a Cyrillic TrueType font or adjust font()')


def xy(x, y):
    return ((x - G.PAGE_BOUNDS[0]) * UNIT, (y - G.PAGE_BOUNDS[1]) * UNIT)


def wrap(draw, text, face, width):
    lines, line = [], ''
    for word in text.split():
        candidate = (line + ' ' + word).strip()
        if line and draw.textlength(candidate, font=face) > width:
            lines.append(line)
            line = word
        else:
            line = candidate
    if line:
        lines.append(line)
    return lines


def star(draw, cx, cy, radius, color):
    points = []
    for i in range(8):
        angle = math.pi * i / 4
        r = radius if i % 2 == 0 else radius * .24
        points.append((cx + math.cos(angle) * r, cy + math.sin(angle) * r))
    draw.polygon(points, fill=color)


def paper(size, seed):
    rng = random.Random(seed)
    img = Image.new('RGB', size, PAPER)
    d = ImageDraw.Draw(img)
    for _ in range(size[0] * size[1] // 100):
        x, y = rng.randrange(size[0]), rng.randrange(size[1])
        d.point((x, y), fill=rng.choice(['#EAE5D9', '#F9F6EE', '#EEE9DD']))
    return img


LABELS = {
    'wake': 'Первый привал', 'grim': 'Книга · по желанию', 'staff': 'Посох', 'zolt': 'Зольтраак', 'fly': 'Полёт',
    'f1': 'Цветочное поле I', 'f2': 'Цветочное поле II', 'f3': 'Цветочное поле III', 'cast3': 'Цветущий луг',
    'suit': 'Чемодан', 'mimic': 'Мимик', 'frieren': 'Спутница', 'village': 'Деревня', 'camp': 'Лагерь',
    'clip': 'Ратуша и строитель', 'scan': 'Анализатор схем', 'mayor': 'Мэр', 'trade': 'Торговля',
    'dungeon': 'Подземелье', 'grave': 'Склеп', 'boss': 'Катаклизм', 'dragon': 'Наблюдение',
    'ride': 'Наездник · фанон', 'twilight': 'Сумеречный лес', 'ice': 'Ледяной лабиринт',
    'forge': 'Кузница', 'ss': 'Длинный меч', 'katana': 'Катана', 'scythe': 'Коса', 'rune': 'Руны',
    'ek': 'Каплевидный щит', 'claymore': 'Клеймор', 'spartan': 'Сабля', 'spear': 'Копьё',
    'combat': 'Боевая стойка', 'master': 'Мастер клинка',
}


def page(ch, number, labels=LABELS):
    visual = G.VISUALS[ch['filename']]
    accent = visual['accent']
    img = paper((W, H), number)
    d = ImageDraw.Draw(img)
    d.rounded_rectangle((18, 18, W - 19, H - 19), 24, fill='#FBF7ED', outline='#C8BDA7', width=3)
    d.rounded_rectangle((34, 34, W - 35, 324), 16, fill='#294B43')
    # Binding and a small existing chapter illustration; no new icon drawings.
    d.line((64, 345, 64, H-58), fill='#DED5C2', width=3)
    for y in range(375, H-75, 56):
        d.ellipse((49, y, 57, y+8), fill='#BDAE91')
    source = PACK / 'concept/backgrounds' / ch['bg']
    photo = ImageOps.fit(Image.open(source).convert('RGB'), (480, 238))
    photo = ImageEnhance.Color(photo).enhance(.55)
    photo = Image.blend(photo, Image.new('RGB', photo.size, '#C5D4C2'), .2)
    img.paste(photo, (1150, 60))
    d = ImageDraw.Draw(img)
    d.text((102, 68), 'FRIEREN THE LAST JOURNEY', font=font(25, bold=True), fill='#D9C58F')
    d.text((102, 104), 'Провожающая в последний путь Фрирен', font=font(21), fill='#CCD7CA')
    d.text((100, 150), ['I', 'II', 'III', 'IV', 'V'][number - 1], font=font(66, serif=True), fill='#D2B87D')
    title_font = font(49, serif=True)
    for index, line in enumerate(wrap(d, ch['ru'], title_font, 740)):
        d.text((225, 150 + index * 54), line, font=title_font, fill='#F8F2E4')
    d.text((104, 262), '%02d заданий    /    Небольшие открытия. Долгая дорога.' % len(ch['quests']), font=font(23), fill='#CCD7CA')
    # Typography and labels are decorative only; tasks, icons and lines are native widgets.
    for i, (y, label) in enumerate(visual['lanes']):
        _, py = xy(0, y)
        d.text((106, py - 31), '%02d  /  %s' % (i+1, label.upper()), font=font(23, bold=True), fill=accent)
        d.line((106, py + 8, W - 85, py + 8), fill='#DED9CC', width=2)
    for q in ch['quests']:
        x, y = xy(q['x'], q['y'])
        for i, text in enumerate(wrap(d, labels[q['key']], font(24, bold=True), 255)):
            d.text((x, y + 102 + i*29), text, font=font(24, bold=True), fill=INK, anchor='mt')
    d.line((100, 1112, W - 85, 1112), fill='#D1C7B5', width=2)
    for cx, name, label in [(115, 'circle', 'открытие'), (370, 'hexagon', 'веха'), (570, 'diamond', 'побочный путь')]:
        shape(d, cx, 1150, 10, name, PAPER, accent)
        d.text((cx + 23, 1133), label, font=font(24), fill=MUTED)
    d.text((W-104, 1148), 'FTB TEAMS  /  МОЖНО ВМЕСТЕ', font=font(20, bold=True), fill=accent, anchor='rm')
    return img


def shape(draw, cx, cy, radius, name, fill, outline):
    if name == 'circle':
        draw.ellipse((cx - radius, cy - radius, cx + radius, cy + radius), fill=fill, outline=outline, width=3)
    else:
        n = 4 if name == 'diamond' else 6
        points = [(cx + math.cos(-math.pi / 2 + i * 2 * math.pi / n) * radius,
                   cy + math.sin(-math.pi / 2 + i * 2 * math.pi / n) * radius) for i in range(n)]
        if fill is not None:
            draw.polygon(points, fill=fill)
        draw.line(points + [points[0]], fill=outline, width=3)


def preview(ch, background):
    img = background.copy()
    d = ImageDraw.Draw(img)
    quests = {q['key']: q for q in ch['quests']}
    accent = G.VISUALS[ch['filename']]['accent']
    for q in ch['quests']:
        for dep in q['deps']:
            if dep not in quests:
                continue
            start = xy(quests[dep]['x'], quests[dep]['y'])
            end = xy(q['x'], q['y'])
            d.line((start, end), fill='#AE9B7B', width=3)
    for index, q in enumerate(ch['quests']):
        x, y = xy(q['x'], q['y'])
        shape(d, x, y, 59 * q['size'] / G.LAYOUT_SCALE, q['shape'], '#F9F6EF', accent)
        # Preview placeholder only. All actual icons are native item models.
        d.text((x, y), '◆', font=font(32), fill=accent, anchor='mm')
    # Explicit watermark prevents confusing this preview with a real client screenshot.
    d.rectangle((25, H - 48, W - 25, H - 25), fill=PAPER)
    d.text((W / 2, H - 40), 'МАКЕТ · НЕ СКРИНШОТ ИГРЫ · ◆ ОБОЗНАЧАЕТ НАТИВНУЮ ПРЕДМЕТНУЮ ИКОНКУ', font=font(13), fill=MUTED, anchor='mt')
    return img


def grimoire_page():
    """Build only the alternate chapter with its current printed quest labels."""
    labels = {**LABELS, 'f1': 'Гримуар Севера', 'f2': 'Один цветок', 'f3': 'Василёк'}
    chapter = next(ch for ch in G.CHAPTERS if ch['filename'] == '02_flower')
    target = PACK / 'fantasy/grimoire/02_flower.png'
    page(chapter, 2, labels).save(target, optimize=True)
    print('Built', target)


def main():
    import argparse
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--grimoire', action='store_true', help='only build the alternate Grimoire chapter')
    if parser.parse_args().grimoire:
        grimoire_page()
        return
    ART.mkdir(parents=True, exist_ok=True)
    PREVIEW.mkdir(parents=True, exist_ok=True)
    paper((128, 128), 17).save(ART / 'paper_tile.png', optimize=True)
    thumbs = []
    for number, ch in enumerate(G.CHAPTERS, 1):
        background = page(ch, number)
        background.save(ART / (ch['filename'] + '.png'), optimize=True)
        mock = preview(ch, background)
        mock.save(PREVIEW / ('journal_' + ch['filename'] + '.png'), optimize=True)
        thumbs.append(ImageOps.contain(mock, (840, 600)))
    overview = Image.new('RGB', (1680, 1800), '#E5DFD2')
    for i, thumb in enumerate(thumbs):
        overview.paste(thumb, ((i % 2) * 840, (i // 2) * 600))
    overview.save(PREVIEW / 'journal_overview.png', optimize=True)
    print('Built 5 chapter pages, FTB paper tile, 5 previews and overview')


if __name__ == '__main__':
    main()
