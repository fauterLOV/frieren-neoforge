# -*- coding: utf-8 -*-
"""Рисует примерные схемы квестовых линий FTB Quests (PNG 1600x1000).

Запуск:  python draw_questlines.py
Результат: pack/concept/questlines/questline_*.png
Шрифты: Segoe UI (C:/Windows/Fonts/segoeui.ttf), при отсутствии — Arial.
"""
import os, math
from PIL import Image, ImageDraw, ImageFont, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "questlines")
os.makedirs(OUT, exist_ok=True)

W, H = 1600, 1000
FONT_REG = next((p for p in [r"C:/Windows/Fonts/segoeui.ttf", r"C:/Windows/Fonts/arial.ttf"] if os.path.exists(p)), None)
FONT_BOLD = next((p for p in [r"C:/Windows/Fonts/segoeuib.ttf", r"C:/Windows/Fonts/arialbd.ttf", FONT_REG] if p and os.path.exists(p)), FONT_REG)

def font(size, bold=False):
    return ImageFont.truetype(FONT_BOLD if bold else FONT_REG, size)

# палитра
BG_TOP = (22, 18, 44)
BG_BOT = (44, 26, 66)
INK = (244, 240, 255)
MUTED = (176, 168, 204)
ACCENTS = {
    "pink":   (255, 138, 190),
    "gold":   (255, 203, 112),
    "violet": (178, 140, 255),
    "teal":   (96, 214, 214),
    "green":  (134, 222, 140),
    "orange": (255, 160, 96),
    "blue":   (120, 170, 255),
}

def gradient_bg():
    img = Image.new("RGB", (W, H), BG_TOP)
    px = img.load()
    for y in range(H):
        t = y / (H - 1)
        r = int(BG_TOP[0] + (BG_BOT[0] - BG_TOP[0]) * t)
        g = int(BG_TOP[1] + (BG_BOT[1] - BG_TOP[1]) * t)
        b = int(BG_TOP[2] + (BG_BOT[2] - BG_TOP[2]) * t)
        for x in range(W):
            px[x, y] = (r, g, b)
    d = ImageDraw.Draw(img, "RGBA")
    # мягкие световые пятна
    for (cx, cy, rad, col) in [(260, 180, 380, (255, 138, 190, 26)), (1380, 760, 460, (120, 170, 255, 24)), (1150, 140, 300, (255, 203, 112, 18))]:
        layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        ld = ImageDraw.Draw(layer)
        ld.ellipse((cx - rad, cy - rad, cx + rad, cy + rad), fill=col)
        layer = layer.filter(ImageFilter.GaussianBlur(90))
        img = Image.alpha_composite(img.convert("RGBA"), layer).convert("RGB")
    # сетка точек
    d = ImageDraw.Draw(img, "RGBA")
    for y in range(40, H, 40):
        for x in range(40, W, 40):
            d.ellipse((x - 1, y - 1, x + 1, y + 1), fill=(255, 255, 255, 18))
    return img

def wrap(draw, text, fnt, maxw):
    words = text.split()
    lines, cur = [], ""
    for w in words:
        t = (cur + " " + w).strip()
        if draw.textlength(t, font=fnt) <= maxw or not cur:
            cur = t
        else:
            lines.append(cur); cur = w
    if cur: lines.append(cur)
    return lines

def node(draw, x, y, w, h, title, sub="", accent="pink", dashed=False, fill_alpha=232):
    col = ACCENTS[accent]
    r = 16
    # тень
    sh = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    ImageDraw.Draw(sh).rounded_rectangle((x + 4, y + 6, x + w + 4, y + h + 6), r, fill=(0, 0, 0, 90))
    sh = sh.filter(ImageFilter.GaussianBlur(8))
    return sh, col

class Diagram:
    def __init__(self, title, subtitle, accent="pink"):
        self.img = gradient_bg()
        self.d = ImageDraw.Draw(self.img, "RGBA")
        self.nodes = {}
        self.shadow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        self.sd = ImageDraw.Draw(self.shadow, "RGBA")
        self.edges = []
        self.panels = []
        self.title = title; self.subtitle = subtitle; self.accent = accent

    def panel(self, x, y, w, h, title, lines, accent="teal"):
        self.panels.append(dict(x=x, y=y, w=w, h=h, title=title, lines=lines, accent=accent))

    def add(self, nid, x, y, w, h, title, sub="", accent="pink", kind="quest"):
        self.nodes[nid] = dict(x=x, y=y, w=w, h=h, title=title, sub=sub, accent=accent, kind=kind)

    def edge(self, a, b, label="", dashed=False, side_a="auto", side_b="auto", accent=None):
        self.edges.append(dict(a=a, b=b, label=label, dashed=dashed, side_a=side_a, side_b=side_b, accent=accent))

    def _anchor(self, n, side):
        x, y, w, h = n["x"], n["y"], n["w"], n["h"]
        if side == "left": return (x, y + h / 2)
        if side == "right": return (x + w, y + h / 2)
        if side == "top": return (x + w / 2, y)
        return (x + w / 2, y + h)  # bottom

    def _pick_sides(self, na, nb, sa, sb):
        if sa != "auto" and sb != "auto": return sa, sb
        ax, ay = na["x"] + na["w"] / 2, na["y"] + na["h"] / 2
        bx, by = nb["x"] + nb["w"] / 2, nb["y"] + nb["h"] / 2
        if abs(bx - ax) > abs(by - ay) * 1.2:
            return ("right", "left") if bx > ax else ("left", "right")
        return ("bottom", "top") if by > ay else ("top", "bottom")

    def draw_edges(self):
        layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        ld = ImageDraw.Draw(layer, "RGBA")
        for e in self.edges:
            na, nb = self.nodes[e["a"]], self.nodes[e["b"]]
            sa, sb = self._pick_sides(na, nb, e["side_a"], e["side_b"])
            p0 = self._anchor(na, sa); p1 = self._anchor(nb, sb)
            col = ACCENTS[e["accent"] or nb["accent"]]
            line_col = col + (235,)
            pts = [p0]
            if sa in ("left", "right") and sb in ("left", "right"):
                mx = (p0[0] + p1[0]) / 2
                pts += [(mx, p0[1]), (mx, p1[1])]
            elif sa in ("top", "bottom") and sb in ("top", "bottom"):
                my = (p0[1] + p1[1]) / 2
                pts += [(p0[0], my), (p1[0], my)]
            else:
                if sa in ("left", "right"):
                    pts += [(p1[0], p0[1])]
                else:
                    pts += [(p0[0], p1[1])]
            pts.append(p1)
            # сглаживание скруглением не делаем — рисуем сегменты
            for i in range(len(pts) - 1):
                (x1, y1), (x2, y2) = pts[i], pts[i + 1]
                if e["dashed"]:
                    self._dash(ld, x1, y1, x2, y2, line_col, 3)
                else:
                    ld.line((x1, y1, x2, y2), fill=line_col, width=3)
            # стрелка
            self._arrow(ld, pts[-2], pts[-1], line_col)
            if e["label"]:
                mx = (pts[-2][0] + pts[-1][0]) / 2; my = (pts[-2][1] + pts[-1][1]) / 2
                f = font(14, True)
                tw = ld.textlength(e["label"], font=f)
                if abs(pts[-1][0] - pts[-2][0]) < 4:
                    bx = mx + 8; by = my - 10
                else:
                    bx = mx - tw / 2; by = my - 24
                ld.rounded_rectangle((bx - 6, by - 2, bx + tw + 6, by + 20), 6, fill=(22, 18, 44, 235), outline=col + (200,))
                ld.text((bx, by), e["label"], font=f, fill=col)
        self.img = Image.alpha_composite(self.img.convert("RGBA"), layer).convert("RGB")
        self.d = ImageDraw.Draw(self.img, "RGBA")

    def _dash(self, ld, x1, y1, x2, y2, col, width=3, dash=12, gap=9):
        dist = math.hypot(x2 - x1, y2 - y1)
        if dist < 1: return
        ux, uy = (x2 - x1) / dist, (y2 - y1) / dist
        pos = 0.0
        while pos < dist:
            end = min(pos + dash, dist)
            ld.line((x1 + ux * pos, y1 + uy * pos, x1 + ux * end, y1 + uy * end), fill=col, width=width)
            pos += dash + gap

    def _arrow(self, ld, p0, p1, col, size=11):
        ang = math.atan2(p1[1] - p0[1], p1[0] - p0[0])
        a1 = (p1[0] - size * math.cos(ang - 0.42), p1[1] - size * math.sin(ang - 0.42))
        a2 = (p1[0] - size * math.cos(ang + 0.42), p1[1] - size * math.sin(ang + 0.42))
        ld.polygon([p1, a1, a2], fill=col)

    def draw_nodes(self):
        sd = ImageDraw.Draw(self.shadow, "RGBA")
        d = ImageDraw.Draw(self.img, "RGBA")
        for nid, n in self.nodes.items():
            x, y, w, h = n["x"], n["y"], n["w"], n["h"]
            col = ACCENTS[n["accent"]]
            sd.rounded_rectangle((x + 4, y + 7, x + w + 4, y + h + 7), 16, fill=(0, 0, 0, 110))
            kind = n["kind"]
            if kind == "future":
                d.rounded_rectangle((x, y, x + w, y + h), 16, fill=(30, 24, 58, 205), outline=col + (255,), width=2)
                # пунктирная рамка
                self._dash_rect(d, x, y, w, h, col + (255,), 2, 10, 7)
            elif kind == "reward":
                d.rounded_rectangle((x, y, x + w, y + h), 16, fill=(38, 30, 58, 245), outline=col + (255,), width=3)
            elif kind == "boss":
                d.rounded_rectangle((x, y, x + w, y + h), 16, fill=(30, 20, 42, 245), outline=col + (255,), width=3)
            else:
                d.rounded_rectangle((x, y, x + w, y + h), 16, fill=(28, 23, 54, 240), outline=col + (210,), width=2)
            # акцентная полоса слева
            d.rounded_rectangle((x, y, x + 7, y + h), 4, fill=col + (255,))
            pad = 20
            f1 = font(19, True); f2 = font(13)
            lines = wrap(d, n["title"], f1, w - pad - 16)
            sub_lines = wrap(d, n["sub"], f2, w - pad - 16) if n["sub"] else []
            total = len(lines) * 23 + (len(sub_lines) * 17 + 4 if sub_lines else 0)
            ty = y + (h - total) / 2
            for ln in lines:
                d.text((x + pad, ty), ln, font=f1, fill=INK); ty += 23
            if sub_lines: ty += 3
            for ln in sub_lines:
                d.text((x + pad, ty), ln, font=f2, fill=MUTED); ty += 17

    def _dash_rect(self, d, x, y, w, h, col, width, dash, gap):
        for (x1, y1, x2, y2) in [(x + 14, y, x + w - 14, y), (x + 14, y + h, x + w - 14, y + h), (x, y + 14, x, y + h - 14), (x + w, y + 14, x + w, y + h - 14)]:
            self._dash(d, x1, y1, x2, y2, col, width, dash, gap)

    def finish(self, legend=True):
        self.draw_edges()
        self.shadow = self.shadow.filter(ImageFilter.GaussianBlur(9))
        self.img = Image.alpha_composite(self.img.convert("RGBA"), self.shadow).convert("RGB")
        self.d = ImageDraw.Draw(self.img, "RGBA")
        self.draw_nodes()
        d = self.d
        for pn in self.panels:
            col = ACCENTS[pn["accent"]]
            x, y, w, h = pn["x"], pn["y"], pn["w"], pn["h"]
            d.rounded_rectangle((x, y, x + w, y + h), 16, fill=(26, 30, 52, 200), outline=col + (255,), width=2)
            self._dash_rect(d, x, y, w, h, col + (255,), 2, 10, 7)
            d.text((x + 24, y + 16), pn["title"], font=font(20, True), fill=col)
            ty = y + 52
            for ln in pn["lines"]:
                d.ellipse((x + 26, ty + 7, x + 34, ty + 15), fill=col + (255,))
                d.text((x + 46, ty), ln, font=font(16), fill=INK)
                ty += 28
        # заголовок
        d.rounded_rectangle((48, 40, 58, 118), 5, fill=ACCENTS[self.accent] + (255,))
        d.text((76, 36), self.title, font=font(40, True), fill=INK)
        d.text((78, 88), self.subtitle, font=font(17), fill=MUTED)
        if legend:
            ly = H - 44
            d.line((60, ly + 9, 110, ly + 9), fill=ACCENTS["pink"] + (235,), width=3)
            d.text((120, ly), "зависимость квестов", font=font(15), fill=MUTED)
            self._dash(d, 330, ly + 9, 380, ly + 9, ACCENTS["teal"] + (235,), 3, 10, 7)
            d.text((392, ly), "будущая интеграция: триггер по действию в моде (stat / observation)", font=font(15), fill=MUTED)
            d.text((W - 300, ly), "Frieren Pack · concept", font=font(15, True), fill=(140, 132, 170))
        return self.img


def q1():
    dg = Diagram("Путь Фрирен", "Глава 1–2 · пролог, магия цветочного поля, посох, спутники и багаж", "pink")
    # ряд 1 — основа
    dg.add("wake", 70, 170, 250, 78, "Пробуждение", "checkmark · осмотреться", "pink")
    dg.add("grim", 390, 170, 250, 78, "Гримуар", "item · frieren:grimoire", "pink")
    dg.add("staff", 710, 170, 250, 78, "Посох", "item · frieren:staff", "gold")
    dg.add("zolt", 1030, 170, 250, 78, "Первый зольтраак", "применить заклинание посохом", "gold")
    dg.add("fly", 1350, 170, 190, 78, "Свиток полёта", "frieren:flight_scroll", "blue")
    # ряд 2 — цветочное поле
    dg.add("f1", 390, 380, 250, 78, "Цветочное поле I", "радиус 6 · мана 25 · КД 8 с", "green")
    dg.add("f2", 710, 380, 250, 78, "Цветочное поле II", "радиус 18 · мана 50 · КД 12 с", "green")
    dg.add("f3", 1030, 380, 250, 78, "Цветочное поле III", "радиус 32 · мана 90 · КД 16 с", "green")
    # ряд 3 — багаж и спутники
    dg.add("suit", 390, 590, 250, 78, "Чемодан", "item · frieren:suitcase", "violet")
    dg.add("mimic", 710, 590, 250, 78, "Миник", "kill · frieren:coffer_mimic", "orange", kind="boss")
    dg.add("frieren", 1030, 590, 250, 78, "Спутница Фрирен", "встретить frieren:frieren", "pink")
    # связи
    dg.edge("wake", "grim"); dg.edge("grim", "staff"); dg.edge("staff", "zolt"); dg.edge("zolt", "fly")
    dg.edge("grim", "f1", "рецепт", side_a="bottom", side_b="top")
    dg.edge("f1", "f2"); dg.edge("f2", "f3")
    dg.edge("f1", "suit", "снаряжение", side_a="bottom", side_b="top")
    dg.edge("suit", "mimic"); dg.edge("mimic", "frieren")
    # панель будущей интеграции
    dg.panel(70, 740, 1470, 160, "Будущая интеграция: квесты по действиям мода (stat / observation / custom trigger)", [
        "«Мастер цветов» — наложить цветочное поле III уровня 5 раз (радиус 32, 90 маны, КД 16 с)",
        "«Коллекционер заклинаний» — открыть 5 заклинаний посоха; «Первый зольтраак» засчитать по факту каста",
        "«Хранитель багажа» — поднять чемодан (Shift+ПКМ) 3 раза; «Укротитель мимиков» — победить 3 миников",
    ], "teal")
    return dg.finish()


def q2():
    dg = Diagram("Мир и города", "Глава 3–4 · колонии и города, подземелья и боссы, драконы и Сумеречный лес", "gold")
    # города
    dg.add("village", 70, 180, 250, 78, "Найти деревню", "CTOV · Towns and Towers", "gold")
    dg.add("camp", 390, 180, 250, 78, "Лагерь колонии", "minecolonies:supplycampdeployer", "gold")
    dg.add("townhall", 710, 180, 250, 78, "Ратуша и строитель", "minecolonies:clipboard", "gold")
    dg.add("trade", 1030, 180, 250, 78, "Торговля и задания", "VillagersTradingPlus · FTB Quests", "gold")
    # подземелья
    dg.add("dungeon", 70, 420, 250, 78, "Первое подземелье", "YUNG's · Dungeons Arise", "blue")
    dg.add("graveyard", 390, 420, 250, 78, "Погост и склеп", "The Graveyard · структуры", "blue")
    dg.add("boss", 710, 420, 250, 78, "Босс Катаклизма", "L_Ender's Cataclysm", "orange", kind="boss")
    dg.add("dragon", 1030, 420, 250, 78, "Дракон", "kill · dmr:dragon", "pink", kind="boss")
    dg.add("twilight", 1350, 420, 190, 78, "Сумеречный лес", "портал · Twilight Forest", "violet")
    # глубже
    dg.add("ice", 70, 660, 250, 78, "Ледяной лабиринт", "Aquamirae · корабль «Разрушитель»", "teal")
    dg.add("abyss", 390, 660, 250, 78, "Глубины Катаклизма", "Левиафан · Сцилла · Игнис", "orange", kind="boss")
    dg.add("fut1", 710, 660, 250, 78, "Мэр колонии", "future: 10 жителей, 5 построек", "teal", kind="future")
    dg.add("fut2", 1030, 660, 250, 78, "Драконья упряжь", "future: оседлать дракона", "teal", kind="future")
    # награда
    dg.add("reward", 1350, 660, 190, 78, "Награда", "рунический стол · опыт", "gold", kind="reward")
    # связи
    dg.edge("village", "camp"); dg.edge("camp", "townhall"); dg.edge("townhall", "trade")
    dg.edge("village", "dungeon", side_a="bottom", side_b="top")
    dg.edge("dungeon", "graveyard"); dg.edge("graveyard", "boss"); dg.edge("boss", "dragon"); dg.edge("dragon", "twilight")
    dg.edge("dungeon", "ice", side_a="bottom", side_b="top")
    dg.edge("boss", "abyss", side_a="bottom", side_b="top")
    dg.edge("townhall", "fut1", "future", dashed=True, side_a="bottom", side_b="top")
    dg.edge("dragon", "fut2", "future", dashed=True, side_a="bottom", side_b="top")
    dg.edge("twilight", "reward", side_a="bottom", side_b="top")
    return dg.finish()


def q3():
    dg = Diagram("Кузница и бой", "Глава 5 · оружие, щиты, стойки и награды за боевой стиль", "orange")
    dg.add("start", 70, 190, 250, 78, "Кузница", "checkmark · крафт наковальни", "orange")
    dg.add("ss", 390, 190, 250, 78, "Simply Swords", "simplyswords:iron_longsword", "violet")
    dg.add("ss2", 710, 190, 250, 78, "Катана и коса", "iron_katana · iron_scythe", "violet")
    dg.add("rune", 1030, 190, 250, 78, "Рунический стол", "simplyswords:runic_tablet", "gold", kind="reward")
    dg.add("ek", 390, 420, 250, 78, "Epic Knights", "iron_kiteshield · iron_claymore", "blue")
    dg.add("spartan", 390, 650, 250, 78, "Spartan Weaponry", "iron_saber · iron_spear", "green")
    dg.add("combat", 710, 420, 250, 78, "Боевая стойка", "Better Combat · двуручный хват", "pink")
    dg.add("boss", 1030, 420, 250, 78, "Испытание в бою", "победить босса любым оружием", "orange", kind="boss")
    dg.add("reward", 1030, 650, 250, 78, "Награда главы", "опыт · редкие материалы", "gold", kind="reward")
    dg.add("fut", 710, 650, 250, 78, "Мастер клинка", "future: 25 убийств саблей/катаной", "teal", kind="future")
    dg.edge("start", "ss"); dg.edge("ss", "ss2"); dg.edge("ss2", "rune", "руны", side_a="right", side_b="left")
    dg.edge("start", "ek", side_a="bottom", side_b="left")
    dg.edge("ek", "spartan", side_a="bottom", side_b="top")
    dg.edge("ss2", "combat", side_a="bottom", side_b="top")
    dg.edge("combat", "boss")
    dg.edge("boss", "reward", side_a="bottom", side_b="top")
    dg.edge("combat", "fut", "future", dashed=True, side_a="bottom", side_b="top")
    return dg.finish()


if __name__ == "__main__":
    # Current previews must use the same graph/layout as the installed SNBT.
    # Legacy diagram helpers above are retained, but no longer generate the published preview.
    import runpy
    runpy.run_path(os.path.join(HERE, "..", "tools", "build_quest_journal.py"), run_name="__main__")
