# -*- coding: utf-8 -*-
"""Генератор стартовых квестов FTB Quests (формат 2101.x / MC 1.21.1, version 13).

Запуск: python gen_ftbquests.py
Результат: pack/config/ftbquests/quests/{data.snbt, chapter_groups.snbt, chapters/*.snbt, lang/{ru_ru,en_us}/...}

IDs детерминированы (md5 от ключа) — повторный запуск даёт те же файлы.
"""
import os, hashlib

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.join(os.path.dirname(HERE), "config", "ftbquests", "quests")


def qid(key):
    return hashlib.md5(("frieren-pack:" + key).encode("utf-8")).hexdigest()[:16].upper()


# ---------------------------------------------------------------- данные
GROUPS = [
    ("journey", "Путь Фрирен", "Frieren's Journey"),
    ("world", "Мир и города", "World & Cities"),
    ("forge", "Кузница и бой", "Forge & Combat"),
]

# задача: ("item", id) | ("item_lvl", id, level) | ("check",) | ("kill", entity, count)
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
          "Примените любое заклинание посохом. Позже квест будет засчитываться автоматически по факту каста.",
          "Cast any staff spell. Later this quest will be checked automatically when you cast.", deps=["staff"], xp=50),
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
          "Встретьте Фрирен в мире или призовите яйцом-призывателем и отправляйтесь в путь вместе.",
          "Meet Frieren in the world or summon her with a spawn egg and travel together.", deps=["mimic"], xp=80),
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
          "Сканер ресурсов", "Resource Scanner",
          "Скрафтите анализатор руды — он показывает залежи ресурсов вокруг колонии.",
          "Craft a scan analyzer — it highlights ore deposits around the colony.", deps=["clip"], xp=60),
        Q("mayor", 5.0, 1.5, "minecolonies:build_goggles", ("check",),
          "Мэр", "Mayor",
          "Доведите колонию до 10 жителей и 5 построек. (Будущая интеграция: авто-проверка по статистике колонии.)",
          "Grow the colony to 10 citizens and 5 buildings. (Future: automatic check via colony stats.)", deps=["clip"], xp=150),
        Q("trade", 0.0, 2.0, "minecraft:emerald", ("check",),
          "Торговля и задания", "Trade & Bounties",
          "Поторгуйтесь с жителями (VillagersTradingPlus) и выполните первое задание на доске объявлений.",
          "Trade with villagers (VillagersTradingPlus) and complete your first bounty.", deps=["village"], xp=40),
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
          "Босс Катаклизма", "Cataclysm Boss",
          "Победите одного из боссов L_Ender's Cataclysm: Игниса, Нетеритовое Чудовище, Стража Края, Левиафана, Сциллу или Древнего Остатка.",
          "Defeat a L_Ender's Cataclysm boss: Ignis, Netherite Monstrosity, Ender Guardian, Leviathan, Scylla or Ancient Remnant.", deps=["grave"], xp=200, shape="hexagon", size=1.5),
        Q("dragon", 0.0, 2.0, "minecraft:dragon_egg", ("kill", "dmr:dragon", 1),
          "Дракон", "Dragon",
          "Победите дракона (Dragon Mounts Remastered). Драконы — редкие природные существа этого мира.",
          "Defeat a dragon (Dragon Mounts Remastered). Dragons are rare natural creatures of this world.", deps=["dungeon"], xp=200, shape="hexagon", size=1.5),
        Q("ride", 2.5, 2.0, "minecraft:saddle", ("check",),
          "Наездник", "Dragon Rider",
          "Приручите и оседлайте дракона. (Будущая интеграция: триггер по езде на драконе.)",
          "Tame and ride a dragon. (Future: trigger when riding a dragon.)", deps=["dragon"], xp=120),
        Q("twilight", 7.5, 0.0, "twilightforest:moonworm_queen", ("check",),
          "Сумеречный лес", "Twilight Forest",
          "Откройте портал в Сумеречный лес и исследуйте его измерения.",
          "Open the Twilight Forest portal and explore its dimension.", deps=["boss"], xp=150),
        Q("ice", 0.0, 4.0, "minecraft:packed_ice", ("check",),
          "Ледяной лабиринт", "Ice Maze",
          "Найдите ледяной лабиринт Aquamirae в холодных океанах и переживите встречу с «Разрушителем».",
          "Find the Aquamirae ice maze in cold oceans and survive the Shipbreaker.", deps=["dungeon"], xp=120),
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
          "Рунический стол", "Runic Table",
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


# ---------------------------------------------------------------- SNBT
def snbt_str(s):
    return '"' + s.replace("\\", "\\\\").replace('"', '\\"').replace("\n", "\\n") + '"'


def icon_snbt(item_id, ind):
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
        return ("%stasks: [{\n%s\tid: %s\n%s\titem: {\n%s\t\tcomponents: { \"frieren:flower_field_level\": %d }\n%s\t\tcount: 1\n%s\t\tid: %s\n%s\t}\n%s\ttype: \"item\"\n%s}]"
                % (ind, ind, snbt_str(tid), ind, ind, task[2], ind, ind, snbt_str(task[1]), ind, ind, ind))
    if kind == "kill":
        return ("%stasks: [{\n%s\tentity: %s\n%s\tid: %s\n%s\ttype: \"kill\"\n%s\tvalue: %dL\n%s}]"
                % (ind, ind, snbt_str(task[1]), ind, snbt_str(tid), ind, ind, task[2], ind))
    raise ValueError(task)


def quest_snbt(q, ind="\t\t"):
    out = []
    out.append(ind + "{")
    if q["deps"]:
        out.append("%sdependencies: [%s]" % (ind + "\t", ", ".join(snbt_str(qid("quest:" + d)) for d in q["deps"])))
    out.append(icon_snbt(q["icon"], ind + "\t"))
    out.append("%sid: %s" % (ind + "\t", snbt_str(qid("quest:" + q["key"]))))
    out.append("%srewards: [{\n%s\tid: %s\n%s\ttype: \"xp\"\n%s\txp: %d\n%s}]" % (ind + "\t", ind + "\t", snbt_str(qid("reward:" + q["key"])), ind + "\t", ind + "\t", q["xp"], ind + "\t"))
    out.append("%sshape: %s" % (ind + "\t", snbt_str(q["shape"])))
    out.append("%ssize: %.2fd" % (ind + "\t", q["size"]))
    out.append(task_snbt(q["task"], q["key"], ind + "\t"))
    out.append("%sx: %.1fd" % (ind + "\t", q["x"]))
    out.append("%sy: %.1fd" % (ind + "\t", q["y"]))
    out.append(ind + "}")
    return "\n".join(out)


def chapter_snbt(ch):
    cid = qid("chapter:" + ch["filename"])
    gid = qid("group:" + ch["group"])
    img = ("\timages: [\n\t\t{\n\t\t\theight: 4.0d\n\t\t\timage: \"frieren_pack:textures/quest/%s\"\n"
           "\t\t\trotation: 0.0d\n\t\t\twidth: 7.111d\n\t\t\tx: 3.0d\n\t\t\ty: -4.75d\n\t\t}\n\t]\n") % ch["bg"]
    quests = ",\n".join(quest_snbt(q) for q in ch["quests"])
    return ("{\n"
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
            "}\n") % (snbt_str(ch["filename"]), snbt_str(gid), icon_snbt(ch["icon"], "\t"), snbt_str(cid), img, ch["order"], quests)


def lang_files(lang):
    idx = 0 if lang == "ru_ru" else 1
    groups = "{\n" + "\n".join("\tchapter_group.%s.title: %s" % (qid("group:" + g[0]), snbt_str(g[1 + idx])) for g in GROUPS) + "\n}\n"
    chapters = "{\n" + "\n".join("\tchapter.%s.title: %s" % (qid("chapter:" + c["filename"]), snbt_str(c["ru" if idx == 0 else "en"])) for c in CHAPTERS) + "\n}\n"
    per_chapter = {}
    for c in CHAPTERS:
        lines = []
        for q in c["quests"]:
            qq = qid("quest:" + q["key"])
            lines.append("\tquest.%s.title: %s" % (qq, snbt_str(q["ru" if idx == 0 else "en"])))
            desc = q["desc_ru" if idx == 0 else "desc_en"]
            if desc:
                lines.append("\tquest.%s.quest_desc: [%s]" % (qq, snbt_str(desc)))
        per_chapter[c["filename"]] = "{\n" + "\n".join(lines) + "\n}\n"
    return groups, chapters, per_chapter


def main():
    for sub in ["chapters", "lang/ru_ru/chapters", "lang/en_us/chapters"]:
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
        g, ch, per = lang_files(lang)
        base = os.path.join(ROOT, "lang", lang)
        open(os.path.join(base, "chapter_group.snbt"), "w", encoding="utf-8", newline="\n").write(g)
        open(os.path.join(base, "chapter.snbt"), "w", encoding="utf-8", newline="\n").write(ch)
        for fn, txt in per.items():
            open(os.path.join(base, "chapters", fn + ".snbt"), "w", encoding="utf-8", newline="\n").write(txt)
    print("FTB Quests written to", ROOT, "| chapters:", len(CHAPTERS), "| quests:", sum(len(c["quests"]) for c in CHAPTERS))


if __name__ == "__main__":
    main()
