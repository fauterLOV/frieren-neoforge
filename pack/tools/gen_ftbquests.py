# -*- coding: utf-8 -*-
"""Генератор стартовых квестов FTB Quests (формат 2101.x / MC 1.21.1, version 13).

Запуск: python gen_ftbquests.py
Результат: pack/config/ftbquests/quests/{data.snbt, chapter_groups.snbt, chapters/*.snbt, lang/{ru_ru,en_us}.snbt}

IDs детерминированы (md5 от ключа) — повторный запуск даёт те же файлы.
"""
import os, hashlib
import json
from pathlib import Path

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.join(os.path.dirname(HERE), "config", "ftbquests", "quests")


def qid(key):
    # BaseQuestFile.readID uses Long.parseLong(hex, 16), not parseUnsignedLong.
    # Keep already valid IDs; mask only the sign bit of previously invalid IDs.
    value = int(legacy_qid(key), 16) & 0x7FFFFFFFFFFFFFFF
    if value in (0, 1):
        raise ValueError("Reserved FTB ID: " + key)
    return "%016X" % value


def legacy_qid(key):
    return hashlib.md5(("frieren-pack:" + key).encode("utf-8")).hexdigest()[:16].upper()


# ---------------------------------------------------------------- данные
GROUPS = [
    ("journey", "Путь Фрирен", "Frieren's Journey"),
    ("world", "Мир и города", "World & Cities"),
    ("forge", "Кузница и бой", "Forge & Combat"),
]

# задача: ("item", id) | ("item_lvl", id, level) | ("check",) | ("kill", entity, count[, entity_type_tag])
def CH(filename, group, icon, order, bg, ru, en, quests):
    return dict(filename=filename, group=group, icon=icon, order=order, bg=bg, ru=ru, en=en, quests=quests)

def Q(key, x, y, icon, task, ru, en, desc_ru="", desc_en="", deps=(), xp=10, shape="rsquare", size=1.0):
    return dict(key=key, x=x, y=y, icon=icon, task=task, ru=ru, en=en, desc_ru=desc_ru, desc_en=desc_en, deps=list(deps), xp=xp, shape=shape, size=size)

CHAPTERS = [
    CH("01_prologue", "journey", "frieren:grimoire", 0, "bg_01_flower_field.png",
       "Начало пути", "The Journey Begins",
       [
        Q("wake", 0.0, 0.0, "frieren:grimoire", ("check",),
          "Пробуждение", "Awakening",
          "Осмотритесь в новом мире. Откройте квестовую книгу (клавиша «Квесты») и начните путешествие.",
          "Look around the new world. Open the quest book and begin your journey.", xp=10),
        Q("grim", 2.0, 0.0, "frieren:grimoire", ("item", "frieren:grimoire"),
          "Гримуар", "The Grimoire",
          "Скрафтите стартовый гримуар — он открывает доступ к посоху и заклинаниям.",
          "Craft the starter grimoire — it unlocks the staff and spells.", deps=["wake"], xp=20),
        Q("staff", 4.0, 0.0, "frieren:staff", ("item", "frieren:staff"),
          "Посох", "The Staff",
          "Скрафтите посох. ПКМ применяет выбранное заклинание, слот переключается командой /frieren staff.",
          "Craft the staff. Right-click casts the selected spell; switch slots with /frieren staff.", deps=["grim"], xp=30),
        Q("zolt", 6.0, 0.0, "frieren:zoltraak_charge", ("check",),
          "Первый зольтраак", "First Zoltraak",
          "Выберите Зольтраак и примените его посохом по безопасной учебной цели. Это игровая адаптация магии, а не пересказ боя с Квалем.",
          "Select Zoltraak and cast it at a safe practice target. This is a gameplay adaptation, not a recreation of the fight with Qual.", deps=["staff"], xp=50),
        Q("fly", 4.0, -1.5, "frieren:flight_scroll", ("item", "frieren:flight_scroll"),
          "Свиток полёта", "Flight Scroll",
          "Скрафтите свиток полёта — короткий управляемый полёт в духе Фрирен.",
          "Craft the flight scroll — a short controlled flight.", deps=["grim"], xp=40),
       ]),
    CH("02_flower", "journey", "frieren:flower_field", 1, "bg_01_flower_field.png",
       "Магия цветочного поля", "Flower Field Magic",
       [
        Q("f1", 0.0, 0.0, "frieren:flower_field", ("item", "frieren:flower_field"),
          "Цветочное поле I", "Flower Field I",
          "Свиток «Цветочное поле» I уровня: радиус 6 блоков, 25 маны, КД 8 с. Крафт: бумага, костная мука, ромашка, одуванчик, розовый тюльпан, василёк.",
          "Flower Field scroll, level I: radius 6, 25 mana, 8 s cooldown.", xp=50),
        Q("f2", 2.5, 0.0, "frieren:flower_field", ("item_lvl", "frieren:flower_field", 2),
          "Цветочное поле II", "Flower Field II",
          "Улучшите свиток: цветочное поле + 2 аметиста + светокамень + золотой слиток. Радиус 18, 50 маны, КД 12 с.",
          "Upgrade the scroll: flower field + 2 amethyst shards + glowstone dust + gold ingot. Radius 18, 50 mana, 12 s.", deps=["f1"], xp=100),
        Q("f3", 5.0, 0.0, "frieren:flower_field", ("item_lvl", "frieren:flower_field", 3),
          "Цветочное поле III", "Flower Field III",
          "Максимальный уровень: цветочное поле + 2 алмаза + блок изумруда + блок аметиста + светокамень. Радиус 32, 90 маны, КД 16 с.",
          "Max level: flower field + 2 diamonds + block of emerald + block of amethyst + glowstone. Radius 32, 90 mana, 16 s.", deps=["f2"], xp=200),
        Q("cast3", 7.5, 0.0, "frieren:staff", ("check",),
          "Цветущий луг", "Blooming Meadow",
          "Наложите цветочное поле III уровня посохом или свитком (нужна трава/земля и 90 маны).",
          "Cast a level III flower field with the staff or scroll (needs grass/dirt and 90 mana).", deps=["f3"], xp=150),
        Q("suit", 0.0, 2.0, "frieren:suitcase", ("item", "frieren:suitcase"),
          "Чемодан", "The Suitcase",
          "Скрафтите чемодан. Shift+ПКМ подбирает его вместе с содержимым, ПКМ — ставит обратно.",
          "Craft the suitcase. Shift+Right-click picks it up with its contents, right-click places it back.", xp=80),
        Q("mimic", 2.5, 2.0, "frieren:coffer_mimic_spawn_egg", ("kill", "frieren:coffer_mimic", 1),
          "Миник", "Mimic",
          "Победите кофр-мимика. В подземельях мимики прячутся в сундуках — не открывайте всё подряд!",
          "Defeat a coffer mimic. In dungeons mimics hide in chests — don't open everything!", xp=60),
        Q("frieren", 5.0, 2.0, "frieren:frieren_spawn_egg", ("check",),
          "Спутница Фрирен", "Frieren the Companion",
          "Встретьте Фрирен или используйте гримуар и отправляйтесь в путь вместе. Для знакомства не нужно сначала убивать мимика.",
          "Meet Frieren or use the grimoire and travel together. Meeting her does not require killing a mimic first.", deps=["grim"], xp=80),
       ]),
    CH("03_cities", "world", "minecolonies:supplycampdeployer", 2, "bg_02_colony_town.png",
       "Города и колонии", "Cities & Colonies",
       [
        Q("village", 0.0, 0.0, "minecraft:bell", ("check",),
          "Найти деревню", "Find a Village",
          "Найдите деревню (ChoiceTheorem's Overhauled Village, Towns and Towers, MineColonies).",
          "Find a village (ChoiceTheorem's Overhauled Village, Towns and Towers, MineColonies).", xp=30),
        Q("camp", 2.5, 0.0, "minecolonies:supplycampdeployer", ("item", "minecolonies:supplycampdeployer"),
          "Лагерь колонии", "Supply Camp",
          "Скрафтите и поставьте лагерь снабжения — с него начинается ваша колония.",
          "Craft and place a supply camp — it starts your colony.", deps=["village"], xp=50),
        Q("clip", 5.0, 0.0, "minecolonies:clipboard", ("item", "minecolonies:clipboard"),
          "Ратуша и строитель", "Town Hall & Builder",
          "Постройте ратушу, наймите строителя и выдайте ему план постройки из буфера обмена.",
          "Build a town hall, hire a builder and give them a build order from the clipboard.", deps=["camp"], xp=60),
        Q("scan", 7.5, 0.0, "minecolonies:scan_analyzer", ("item", "minecolonies:scan_analyzer"),
          "Анализатор схем", "Schematic Analyzer",
          "Получите Scan Analyzer MineColonies — инструмент работы со схемами построек, не сканер руд. Эта ветка — необязательное строительство, не сюжет аниме.",
          "Obtain the MineColonies Scan Analyzer, a schematic tool, not an ore detector. Colony building is optional gameplay, not the anime storyline.", deps=["clip"], xp=60),
        Q("mayor", 5.0, 1.5, "minecolonies:build_goggles", ("check",),
          "Мэр", "Mayor",
          "Доведите колонию до 10 жителей и 5 построек. (Будущая интеграция: авто-проверка по статистике колонии.)",
          "Grow the colony to 10 citizens and 5 buildings. (Future: automatic check via colony stats.)", deps=["clip"], xp=150),
        Q("trade", 0.0, 2.0, "minecraft:emerald", ("check",),
          "Дорожная торговля", "Travel Supplies",
          "Поторгуйтесь с жителями и пополните дорожные припасы. Доска объявлений не требуется: мод заданий с доской не входит в манифест.",
          "Trade with villagers and replenish travel supplies. No bounty board is required; the pack does not include a bounty-board mod.", deps=["village"], xp=40),
       ]),
    CH("04_dungeons", "world", "frieren:coffer_mimic_spawn_egg", 3, "bg_03_dungeon_dragon.png",
       "Подземелья и драконы", "Dungeons & Dragons",
       [
        Q("dungeon", 0.0, 0.0, "minecraft:iron_pickaxe", ("check",),
          "Первое подземелье", "First Dungeon",
          "Исследуйте подземелье: YUNG's Better Dungeons, When Dungeons Arise, Explore.",
          "Explore a dungeon: YUNG's Better Dungeons, When Dungeons Arise, Explorify.", xp=60),
        Q("grave", 2.5, 0.0, "minecraft:bone", ("check",),
          "Погост и склеп", "Graveyard & Crypt",
          "Найдите структуру The Graveyard (погост, склеп, алтарь). Мобы кладбища появляются только в структурах.",
          "Find a Graveyard structure (graveyard, crypt, altar). Graveyard mobs spawn only in structures.", deps=["dungeon"], xp=80),
        Q("boss", 5.0, 0.0, "minecraft:nether_star", ("check",),
           "Дополнительно: босс Катаклизма", "Optional: Cataclysm Boss",
           "Необязательное испытание сборки, не канон Фрирен. Победите одного из боссов L_Ender's Cataclysm; они не заменяют демонов аниме.",
           "Optional non-canon challenge: defeat a Cataclysm boss. These bosses do not represent Frieren's demons.", deps=["grave"], xp=200, shape="hexagon", size=1.5),
         Q("dragon", 0.0, 2.0, "minecraft:dragon_egg", ("check",),
           "Наблюдение за драконом", "Observe a Dragon",
           "Найдите взрослого дракона Ice and Fire или DMR, оцените местность и подготовьте план защиты деревни. Не убивайте детёнышей и чужих питомцев ради квеста. В аниме солнечного дракона побеждает Штарк (серия 6); драконы сборки — игровой аналог, не этот персонаж.",
           "Find an adult Ice and Fire or DMR dragon, survey the terrain and plan how to protect a village. Do not kill hatchlings or other players' pets for this quest. Stark defeats the Solar Dragon in anime episode 6; the dragons in the pack are only gameplay analogues.", deps=["dungeon"], xp=80, shape="hexagon", size=1.5),
        Q("ride", 2.5, 2.0, "minecraft:saddle", ("check",),
           "Дополнительно: наездник", "Optional: Dragon Rider",
           "Фанатская механика DMR: вырастите, приручите и оседлайте своего дракона. Это не каноничный этап путешествия Фрирен и не обязательное продолжение охоты.",
           "Non-canon DMR gameplay: raise, tame and ride your own dragon. This is optional and is not part of Frieren's canonical journey.", deps=["dungeon"], xp=120),
        Q("twilight", 7.5, 0.0, "twilightforest:moonworm_queen", ("check",),
           "Дополнительно: Сумеречный лес", "Optional: Twilight Forest",
          "Откройте портал в Сумеречный лес и исследуйте его измерения.",
          "Open the Twilight Forest portal and explore its dimension.", deps=["boss"], xp=150),
        Q("ice", 0.0, 4.0, "minecraft:packed_ice", ("check",),
          "Ледяной лабиринт", "Ice Maze",
           "Необязательное приключение вне канона: найдите ледяной лабиринт Aquamirae. Встреча с Разрушителем не требуется: его природный спавн в сборке выключен.",
           "Optional non-canon adventure: find the Aquamirae ice maze. A Shipbreaker encounter is not required because its natural spawning is disabled in this pack.", deps=["dungeon"], xp=120),
       ]),
    CH("05_forge", "forge", "simplyswords:iron_longsword", 4, "bg_04_forge.png",
       "Кузница и бой", "Forge & Combat",
       [
        Q("forge", 0.0, 0.0, "minecraft:anvil", ("check",),
          "Кузница", "The Forge",
          "Скрафтите наковальню, молот и начните ковать оружие.",
          "Craft an anvil, a hammer and start forging weapons.", xp=20),
        Q("ss", 2.5, 0.0, "simplyswords:iron_longsword", ("item", "simplyswords:iron_longsword"),
          "Simply Swords", "Simply Swords",
          "Скуйте железный длинный меч Simply Swords.",
          "Forge an iron longsword from Simply Swords.", deps=["forge"], xp=50),
        Q("katana", 5.0, 0.0, "simplyswords:iron_katana", ("item", "simplyswords:iron_katana"),
          "Катана", "Katana",
          "Скуйте катану — быстрый клинок с широкими дугами ударов.",
          "Forge a katana — a fast blade with wide swings.", deps=["ss"], xp=70),
        Q("scythe", 5.0, 1.5, "simplyswords:iron_scythe", ("item", "simplyswords:iron_scythe"),
          "Коса", "Scythe",
          "Скуйте косу — оружие для широких круговых ударов.",
          "Forge a scythe for sweeping circular attacks.", deps=["ss"], xp=70),
        Q("rune", 7.5, 0.0, "simplyswords:runic_tablet", ("item", "simplyswords:runic_tablet"),
          "Руническая табличка", "Runic Tablet",
          "Создайте руническую табличку и откройте рунические клинки.",
          "Craft a runic tablet and unlock runic weapons.", deps=["katana"], xp=150, shape="hexagon", size=1.25),
        Q("ek", 2.5, -1.5, "magistuarmory:iron_kiteshield", ("item", "magistuarmory:iron_kiteshield"),
          "Epic Knights", "Epic Knights",
          "Скуйте каплевидный щит Epic Knights.",
          "Forge an iron kite shield from Epic Knights.", deps=["forge"], xp=60),
        Q("claymore", 5.0, -1.5, "magistuarmory:iron_claymore", ("item", "magistuarmory:iron_claymore"),
          "Клеймор", "Claymore",
          "Скуйте двуручный клеймор.",
          "Forge a two-handed claymore.", deps=["ek"], xp=80),
        Q("spartan", 2.5, 3.0, "spartanweaponry:iron_saber", ("item", "spartanweaponry:iron_saber"),
          "Spartan Weaponry", "Spartan Weaponry",
          "Скуйте железную саблю Spartan Weaponry Reborn.",
          "Forge an iron saber from Spartan Weaponry Reborn.", deps=["forge"], xp=60),
        Q("spear", 5.0, 3.0, "spartanweaponry:iron_spear", ("item", "spartanweaponry:iron_spear"),
          "Копьё", "Spear",
          "Скуйте железное копьё — оружие с увеличенной дальностью.",
          "Forge an iron spear with extended reach.", deps=["spartan"], xp=70),
        Q("combat", 7.5, -1.5, "minecraft:iron_sword", ("check",),
          "Боевая стойка", "Combat Stance",
          "Победите босса в ближнем бою с Better Combat (двуручный хват, комбо-удары).",
          "Defeat a boss in melee with Better Combat (two-handed grip, combos).", deps=["claymore"], xp=150),
        Q("master", 7.5, 1.5, "minecraft:netherite_sword", ("check",),
          "Мастер клинка", "Blade Master",
          "Одержите 25 побед саблей или катаной. (Будущая интеграция: счётчик убийств по типу оружия.)",
          "Win 25 fights with a saber or katana. (Future: kill counter by weapon type.)", deps=["katana"], xp=150),
       ]),
]


# Editorial content is separate from the stable graph/IDs and shared with the handbook.
CONTENT = json.loads(Path(__file__).with_name("quest_story.json").read_text(encoding="utf-8"))
for chapter in CHAPTERS:
    chapter["intro"] = CONTENT["chapters"][chapter["filename"]]
    for lang in ('ru', 'en'):
        chapter[lang] = chapter['intro'][lang].split(' — ', 1)[0].split('. ', 1)[1]
    for quest in chapter["quests"]:
        entry = CONTENT["quests"][quest["key"]]
        if "title" in entry:
            quest["ru"], quest["en"] = entry["title"]
        quest["desc_ru"], quest["desc_en"] = entry["ru"], entry["en"]


# Visual layout is shared by the FTB configuration and the offline previews.
# Geometry is independent of the signed-ID correction and task validation.
PAGE_BOUNDS = (-2.0, -4.0, 12.0, 6.0)
VISUALS = {
    "01_prologue": dict(accent="#768c82", lanes=[(-0.9, "Первые шаги"), (1.1, "Магия в дороге")],
        positions={"wake": (0, 0), "staff": (4.5, 0), "zolt": (9, 0), "grim": (0, 2), "fly": (4.5, 2)}),
    "02_flower": dict(accent="#9b7e97", lanes=[(-0.9, "От поляны к цветущему лугу"), (2.1, "Спутники и дорожные находки")],
        positions={"f1": (0, 0), "f2": (3, 0), "f3": (6, 0), "cast3": (9, 0), "suit": (0, 3), "mimic": (4.5, 3), "frieren": (9, 3)}),
    "03_cities": dict(accent="#a08355", lanes=[(-0.9, "От привала к своему городу"), (2.1, "Жизнь поселения")],
        positions={"village": (0, 0), "camp": (3, 0), "clip": (6, 0), "mayor": (9, 0), "trade": (0, 3), "scan": (6, 3)}),
    "04_dungeons": dict(accent="#71869c", lanes=[(-0.9, "Исследование и наблюдение"), (2.1, "Дополнительные испытания · вне канона")],
        positions={"dungeon": (4.5, 0), "dragon": (1, 0), "ride": (9, 0), "grave": (0, 3), "boss": (3, 3), "twilight": (6, 3), "ice": (9, 3)}),
    "05_forge": dict(accent="#ab785f", lanes=[(-0.9, "Клинки и руны"), (1.1, "Защита и боевая стойка"), (3.1, "Другие пути мастерства")],
        positions={"forge": (0, 0), "ss": (3, 0), "katana": (6, 0), "rune": (9, 0), "ek": (3, 2), "claymore": (6, 2), "combat": (9, 2), "spartan": (0, 4), "spear": (3, 4), "scythe": (6, 4), "master": (9, 4)}),
}
MILESTONES = {"zolt", "cast3", "frieren", "mayor", "dragon", "rune", "master"}
SIDE_ADVENTURES = {"ride", "grave", "boss", "twilight", "ice"}
# Only native item icons. Level scrolls retain their real level component.
NATIVE_ICONS = {
    "wake": "minecraft:writable_book", "cast3": "minecraft:flowering_azalea",
    "mimic": "minecraft:chest", "frieren": "frieren:grimoire",
    "dungeon": "minecraft:lantern", "grave": "minecraft:soul_lantern",
    "dragon": "minecraft:spyglass", "mayor": "minecraft:bell",
}
CHAPTER_ICONS = dict(zip([c["filename"] for c in CHAPTERS],
                        ["minecraft:compass", "frieren:flower_field", "minecraft:bell",
                         "minecraft:dragon_head", "minecraft:anvil"]))
LAYOUT_SCALE = .60
PAGE_BOUNDS = tuple(v * LAYOUT_SCALE for v in PAGE_BOUNDS)
for chapter in CHAPTERS:
    visual = VISUALS[chapter["filename"]]
    chapter["icon"] = CHAPTER_ICONS[chapter["filename"]]
    visual["positions"] = {key: (x * LAYOUT_SCALE, y * LAYOUT_SCALE)
                           for key, (x, y) in visual["positions"].items()}
    visual["lanes"] = [(y * LAYOUT_SCALE, label) for y, label in visual["lanes"]]
    for quest in chapter["quests"]:
        quest["x"], quest["y"] = visual["positions"][quest["key"]]
        quest["shape"] = "diamond" if quest["key"] in SIDE_ADVENTURES else "hexagon" if quest["key"] in MILESTONES else "circle"
        quest["size"] = .92 if quest["key"] in MILESTONES else .8
        quest["icon"] = NATIVE_ICONS.get(quest["key"], quest["icon"])
        # Meeting a person and learning magic do not require crafting a summon.
        if quest["key"] == "frieren":
            quest["deps"] = []
        elif quest["key"] in {"staff", "fly"}:
            quest["deps"] = ["staff"] if quest["key"] == "fly" else ["wake"]
        elif quest["key"] == "twilight":
            quest["deps"] = ["dungeon"]
        elif quest["key"] == "rune":
            quest["deps"] = []
        elif quest["key"] == "grim":
            quest["shape"] = "diamond"


# ---------------------------------------------------------------- SNBT
def snbt_str(s):
    return '"' + s.replace("\\", "\\\\").replace('"', '\\"').replace("\n", "\\n") + '"'


def icon_snbt(item_id, ind, level=None):
    if level is not None:
        return '%sicon: { id: %s, components: { "frieren:flower_field_level": %d } }' % (ind, snbt_str(item_id), level)
    return "%sicon: {\n%s\tid: %s\n%s}" % (ind, ind, snbt_str(item_id), ind)


def task_snbt(task, qkey, ind):
    tid = qid("task:" + qkey)
    kind = task[0]
    if kind == "check":
        return "%stasks: [{\n%s\tid: %s\n%s\ttype: \"checkmark\"\n%s}]" % (ind, ind, snbt_str(tid), ind, ind)
    if kind == "item":
        return ("%stasks: [{\n%s\tid: %s\n%s\titem: { count: 1, id: %s }\n%s\ttype: \"item\"\n%s}]"
                % (ind, ind, snbt_str(tid), ind, snbt_str(task[1]), ind, ind))
    if kind == "item_lvl":
        return ("%stasks: [{\n%s\tid: %s\n%s\titem: {\n%s\t\tcomponents: { \"frieren:flower_field_level\": %d }\n%s\t\tcount: 1\n%s\t\tid: %s\n%s\t}\n%s\tmatch_components: \"fuzzy\"\n%s\ttype: \"item\"\n%s}]"
                % (ind, ind, snbt_str(tid), ind, ind, task[2], ind, ind, snbt_str(task[1]), ind, ind, ind, ind))
    if kind == "kill":
        # FTB 2101.1.41 uses entityTypeTag in preference to the individual entity.
        tag = f"{ind}\tentityTypeTag: {snbt_str(task[3])}\n" if len(task) == 4 else ""
        return (f"{ind}tasks: [{{\n{ind}\tentity: {snbt_str(task[1])}\n{tag}"
                f"{ind}\tid: {snbt_str(tid)}\n{ind}\ttype: \"kill\"\n{ind}\tvalue: {task[2]}L\n{ind}}}]")
    raise ValueError(task)


def quest_snbt(q, ind="\t\t"):
    out = []
    out.append(ind + "{")
    if q["deps"]:
        out.append("%sdependencies: [%s]" % (ind + "\t", ", ".join(snbt_str(qid("quest:" + d)) for d in q["deps"])))
    out.append(icon_snbt(q["icon"], ind + "\t", q['task'][2] if q['task'][0] == 'item_lvl' else None))
    out.append("%sid: %s" % (ind + "\t", snbt_str(qid("quest:" + q["key"]))))
    out.append("%srewards: [{\n%s\tid: %s\n%s\ttype: \"xp\"\n%s\txp: %d\n%s}]" % (ind + "\t", ind + "\t", snbt_str(qid("reward:" + q["key"])), ind + "\t", ind + "\t", q["xp"], ind + "\t"))
    out.append("%sshape: %s" % (ind + "\t", snbt_str(q["shape"])))
    out.append("%ssize: %.2fd" % (ind + "\t", q["size"]))
    out.append(task_snbt(q["task"], q["key"], ind + "\t"))
    out.append("%sx: %.3fd" % (ind + "\t", q["x"]))
    out.append("%sy: %.3fd" % (ind + "\t", q["y"]))
    out.append(ind + "}")
    return "\n".join(out)


def chapter_snbt(ch):
    cid = qid("chapter:" + ch["filename"])
    gid = qid("group:" + ch["group"])
    image_id = qid("image:" + ch["filename"])
    img = ("\timages: [{\n\t\theight: %.3fd\n\t\tid: %s\n\t\timage: \"frieren_pack:textures/quest/journal/%s.png\"\n"
           "\t\torder: -100\n\t\tposition_locked: true\n\t\trotation: 0.0d\n\t\twidth: %.3fd\n\t\tx: %.3fd\n\t\ty: %.3fd\n\t}]\n") % (10 * LAYOUT_SCALE, snbt_str(image_id), ch["filename"], 14 * LAYOUT_SCALE, 5 * LAYOUT_SCALE, LAYOUT_SCALE)
    quests = ",\n".join(quest_snbt(q) for q in ch["quests"])
    return ("{\n"
            "\tautofocus_id: %s\n"
            "\tdefault_hide_dependency_lines: false\n"
            "\tdefault_quest_shape: \"\"\n"
            "\tfilename: %s\n"
            "\tgroup: %s\n"
            "%s"
            "\tid: %s\n"
            "%s"
            "\torder_index: %d\n"
            "\tprogression_mode: \"flexible\"\n"
            "\tquest_links: [ ]\n"
            "\tquests: [\n%s\n\t]\n"
            "}\n") % (snbt_str(image_id), snbt_str(ch["filename"]), snbt_str(gid), icon_snbt(ch["icon"], "\t") + "\n", snbt_str(cid), img, ch["order"], quests)


def lang_files(lang, chapters_data=CHAPTERS):
    idx = 0 if lang == "ru_ru" else 1
    groups = "{\n" + "\n".join("\tchapter_group.%s.title: %s" % (qid("group:" + g[0]), snbt_str(g[1 + idx])) for g in GROUPS) + "\n}\n"
    chapters = "{\n" + "\n".join("\tchapter.%s.title: %s" % (qid("chapter:" + c["filename"]), snbt_str(c["ru" if idx == 0 else "en"])) for c in chapters_data) + "\n}\n"
    per_chapter = {}
    for c in chapters_data:
        lines = []
        for q in c["quests"]:
            qq = qid("quest:" + q["key"])
            lines.append("\tquest.%s.title: %s" % (qq, snbt_str(q["ru" if idx == 0 else "en"])))
            desc = description(c, q, lang)
            lines.append("\tquest.%s.quest_desc: [\n%s\n\t]" % (qq, "\n".join("\t\t" + snbt_str(p) for p in desc)))
        per_chapter[c["filename"]] = "{\n" + "\n".join(lines) + "\n}\n"
    return groups, chapters, per_chapter


def description(chapter, quest, lang):
    ru = lang == "ru_ru"
    key = "ru" if ru else "en"
    paragraphs = list(quest["desc_" + key])
    paragraphs += [""] + media_lines(chapter, quest, lang)
    if quest is chapter["quests"][0]:
        paragraphs = [chapter["intro"][key], ""] + paragraphs
    if quest["key"] == "wake":
        paragraphs += ["", "ОГЛАВЛЕНИЕ" if ru else "CONTENTS"]
        paragraphs += [c[key] for c in CHAPTERS]
        paragraphs += ["", ("FTB Teams: кнопка команды — в инвентаре. Прогресс общий, опыт каждый забирает сам."
                            if ru else "FTB Teams: the team button is in your inventory. Progress is shared; claim your own XP.")]
    kind = quest["task"][0]
    if kind == "check":
        detection = ("Ручная отметка: после выполнения нажмите значок задачи." if ru else
                     "Manual checkmark: click the task icon after completing the goal.")
    elif kind == "kill" and len(quest["task"]) == 4:
        detection = ("Дневник засчитает победу над одним мимиком любого из двух видов. Добыча не требуется." if ru else
                     "The journal counts one kill of either mimic type. No loot is required.")
    elif kind == "kill":
        detection = (("Автопроверка: победите кофр-мимика (%d) после открытия задачи; другие виды мимиков не засчитываются." if ru else
                      "Automatic: defeat %d coffer mimic after unlocking the task; other mimic species do not count.") % quest["task"][2])
    else:
        detection = ("Автопроверка: держите указанный предмет в инвентаре несколько секунд; он не расходуется."
                     if ru else "Automatic: keep the indicated item in your inventory for a few seconds; it is not consumed.")
        if kind == "item_lvl":
            detection += ((" Нужен уровень %d; предыдущий не подходит." if ru else " Tier %d is required; the earlier tier does not count.") % quest["task"][2])
    paragraphs += ["", detection, ("Награда: %d опыта." if ru else "Reward: %d XP.") % quest["xp"]]
    return paragraphs


def media_lines(chapter, quest, lang):
    """Native 2101.1.41 rich content; no external renderer or downloaded icons."""
    blocks = []
    if quest is chapter['quests'][0] or quest['key'] == 'frieren':
        blocks.append(json.dumps({"ftb:custom": "image", "image_id": "frieren_pack:textures/quest/" + chapter['bg'],
                                  "width": 240, "height": 90, "align": "center", "fit": True,
                                  "tooltip": "Иллюстрация главы" if lang == 'ru_ru' else "Chapter illustration"}, ensure_ascii=False))
    task = quest['task']
    if task[0] in {'item', 'item_lvl'}:
        stack = {"id": task[1], "count": 1}
        if task[0] == 'item_lvl':
            stack['components'] = {"frieren:flower_field_level": task[2]}
        blocks += ["Предмет и рецепты — нажмите ниже:" if lang == 'ru_ru' else "Item and recipes — click below:",
                   json.dumps({"ftb:custom": "item", "stack": stack, "width": 220, "height": 24,
                               "align": "center", "bg_color": "#E7E8DA", "text_color": "#30433B"}, ensure_ascii=False)]
    return blocks


def locale_snbt(lang, chapters_data=CHAPTERS):
    # TranslationManager in FTB 2101.1.41 scans lang/*.snbt, NOT subdirectories.
    groups, chapters, per = lang_files(lang, chapters_data)
    bodies = [text.strip()[1:-1].strip() for text in [groups, chapters, *per.values()]]
    return "{\n" + "\n".join(bodies) + "\n}\n"


def handbook():
    """Readable complete contents generated from the same source as the in-game book."""
    out = ["# Frieren The Last Journey", "", "**Провожающая в последний путь Фрирен** — путевой дневник.", "", "> Сгенерировано gen_ftbquests.py. Источник: tools/quest_story.json. Прежние технические черновики в quest_content.json не используются.", "", "## Оглавление", ""]
    for c in CHAPTERS:
        out.append("- [%s](#%s) — %d заданий" % (c["ru"], c["filename"], len(c["quests"])))
    for c in CHAPTERS:
        out += ["", '<a id="%s"></a>' % c["filename"], "## " + c["ru"], "", c["intro"]["ru"]]
        for q in c["quests"]:
            out += ["", "### " + q["ru"], "", "ID: `%s` · ключ: `%s`" % (qid("quest:" + q["key"]), q["key"]), ""]
            out += handbook_paragraphs(description(c, q, "ru_ru"))
            out += ["", "<details><summary>English — %s</summary>" % q["en"], ""]
            out += handbook_paragraphs(description(c, q, "en_us"))
            out += ["", "</details>"]
    return "\n\n".join(out) + "\n"


def handbook_paragraphs(paragraphs):
    out = []
    for p in paragraphs:
        if p.startswith('{"ftb:custom":'):
            block = json.loads(p)
            if block['ftb:custom'] == 'image':
                filename = block['image_id'].split('/')[-1]
                out.append('![Иллюстрация](resourcepacks/frieren_pack_art/assets/frieren_pack/textures/quest/' + filename + ')')
            elif block['ftb:custom'] == 'item':
                out.append('> В игре: предмет `' + block['stack']['id'] + '` с открытием рецептов через JEI.')
        else:
            out.append(p)
    return out


def main():
    for sub in ["chapters", "lang"]:
        os.makedirs(os.path.join(ROOT, sub), exist_ok=True)
    with open(os.path.join(ROOT, "data.snbt"), "w", encoding="utf-8", newline="\n") as f:
        f.write("""{
\tdefault_autoclaim_rewards: "disabled"
\tdefault_consume_items: false
\tdefault_quest_disable_jei: false
\tdefault_quest_shape: "circle"
\tdefault_reward_team: false
\tdetection_delay: 60
\tdisable_gui: false
\tdrop_loot_crates: false
\temergency_items_cooldown: 300
\tgrid_scale: 0.5d
\ticon: {
\t\tid: "frieren:flower_field"
\t}
\tlock_message: ""
\tloot_crate_no_drop: {
\t\tboss: 0
\t\tmonster: 600
\t\tpassive: 4000
\t}
\tpause_game: false
\tprogression_mode: "flexible"
\tshow_lock_icons: true
\tversion: 13
}
""")
    with open(os.path.join(ROOT, "chapter_groups.snbt"), "w", encoding="utf-8", newline="\n") as f:
        f.write("{\n\tchapter_groups: [\n" + "\n".join('\t\t{ id: "%s" }' % qid("group:" + g[0]) for g in GROUPS) + "\n\t]\n}\n")
    for c in CHAPTERS:
        with open(os.path.join(ROOT, "chapters", c["filename"] + ".snbt"), "w", encoding="utf-8", newline="\n") as f:
            f.write(chapter_snbt(c))
    for lang in ("ru_ru", "en_us"):
        Path(ROOT, "lang", lang + ".snbt").write_text(locale_snbt(lang), encoding="utf-8")
    Path(HERE).parent.joinpath("QUEST-BOOK.md").write_text(handbook(), encoding="utf-8")
    keys = (["group:" + g[0] for g in GROUPS] + ["chapter:" + c["filename"] for c in CHAPTERS] +
            [kind + ":" + q["key"] for c in CHAPTERS for q in c["quests"] for kind in ("quest", "task", "reward")])
    migration = {k: {"old_generated": legacy_qid(k), "new": qid(k)} for k in keys if legacy_qid(k) != qid(k)}
    Path(HERE).parent.joinpath("quest-id-migration.json").write_text(json.dumps({
        "warning": "Old out-of-range IDs were randomized by FTB; this map is NOT an automatic migration of existing team progress. Back up and inspect actual saved IDs.",
        "changed": migration}, ensure_ascii=False, indent=2), encoding="utf-8")
    print("FTB Quests written to", ROOT, "| chapters:", len(CHAPTERS), "| quests:", sum(len(c["quests"]) for c in CHAPTERS))


if __name__ == "__main__":
    main()
