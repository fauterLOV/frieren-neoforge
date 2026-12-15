# Мобы сборки и бестиарий аниме «Провожающая в последний путь Фрирен»

Сравнение мобов из модов-монстров с существами, которые есть в аниме/манге, и решение по каждому семейству: **оставить природный спавн** или **выключить** (моб остаётся доступен яйцом призыва, спавнером или как босс структуры).

## Что есть в аниме

| Существо | Как выглядит в «Фрирен» | Прямой аналог в сборке |
|---|---|---|
| Мимики | Сундуки-ловушки в подземельях, любимая «слабость» Фрирен | `frieren:coffer_mimic` (наш мод) |
| Драконы | Редкие древние драконы в горах; дракон, побеждённый Фрирен в начале пути | `dmr:dragon` (Dragon Mounts Remastered) |
| Демоны | Рогатые гуманоиды-маги (Кваль, Аура, Люгнер, Линие, Драхт, Тот, Граузам, Махт и др.) | **аналога нет** — в сборке нет мобов-демонов; кандидат на будущее (собственные мобы мода) |
| Цветок хаоса | Растение-хищник, создающее иллюзию цветочного поля | `mowziesmobs:foliaath` (+ детёныш) — растение-хищник, близкий аналог |
| Духи и призраки | Мирные души умерших (край, где упокоены души), не враждебны | прямого аналога нет: враждебные призраки Graveyard/Born in Chaos не подходят |
| Големы, каменные/металлические стражи | Стражи подземелий и руин | близко по духу: боссы-големы (`cataclysm:coral_golem`, `cataclysm:ender_golem`, `mowziesmobs:wroughtnaut`, `twilightforest:carminite_golem`) — остаются как боссы структур/измерения |

Всё остальное в модах (нежить, тыквоголовые, Крампус, клоуны, морские твари, птицелюди, наги, йети, демоны-ифриты и т. п.) в аниме не встречается — природный спавн таких мобов выключен.

## Решение по модам

### Оставлен природный спавн

| Мод | Мобы | Почему |
|---|---|---|
| Frieren (наш мод) | `frieren:coffer_mimic` (миник), `frieren:frieren` (спутница) | Мимик — прямой аналог; Фрирен — спутница |
| Dragon Mounts Remastered | `dmr:dragon` и его породы | Драконы — прямые аналоги, спавн редкий (вес 1) |
| Mowzie's Mobs | `foliaath`, детёныш `foliaath` | Растение-хищник ≈ цветок хаоса (спавн только в джунглях, `spawn_rate = 70`) |

### Спавн выключен, контент доступен иначе

| Мод | Семейства мобов | Аналог в аниме | Как выключено | Что осталось доступным |
|---|---|---|---|---|
| Born in Chaos | 45 спавн-записей: скелеты и зомби (baby_skeleton, decaying_zombie, decrepit_skeleton, barrel_zombie, bonescaller, supreme_bonescaller, skeleton_demoman, skeleton_thrasher, siamese_skeletons, zombie_bruiser/clown/fisherman/lumberjack, bone_imp…), тыквоголовые (mr/mrs_pumpkin, pumpkinhead, sir_pumpkinhead, lord_pumpkinhead, pumpkin_bruiser/dunce/spirit, senor_pumpkin…), Крампус и прислужники, псы (dread_hound, dire_hound_leader, felsteed), духи (restless/seared/infernal_spirit, spirit_guide…), рыцари (fallen_chaos_knight, door_knight, nightmare_stalker, lifestealer, scarlet_persecutor, sir/lord_the_headless…), пауки и насекомые (baby_spider, mother_spider, swarmer, bloody_gadfly, corpse_fly, maggot, diamond_termite, thornshell_crab), рыбы (corpse_fish, glutton_fish) | нет | Датапак `frieren_pack_spawns` (Paxi): 45 файлов `data/born_in_chaos_v1/neoforge/biome_modifier/*.json` перекрыты на `{"type": "neoforge:none"}` | Яйца призыва, структуры мода, оружие и блоки; руды и цветы мода не тронуты |
| L_Ender's Cataclysm | Природные спавны: `deepling`, `deepling_brute`, `deepling_angler`, `deepling_priest`, `deepling_warlock`, `coral_golem`, `amethyst_crab`, `koboleton`, `ignited_berserker` | нет | `cataclysm-common.toml`, секция `[spawning]`: 9 × `*_spawn_weight = 0` | Боссы и структуры (Ignis, Netherite Monstrosity, Ender Guardian, Leviathan, Scylla, Ancient Remnant, Harbinger, Maledictus, Aptrgangr, Wadjet, The Prowler, The Watcher и др.) |
| The Graveyard | `ghoul`, `reaper`, `wraith`, `revenant`, `nightmare`, `nameless_hanged`, `tormented_villager`, `skeleton_creeper`, `corrupted_evoker/pillager/vindicator`, `acolyte`, `lich` (Corrupted Champion), `crow`, `raven`, `magpie` | нет (духи в аниме мирные) | `graveyard/graveyard.json5`: `general.structuresOnly: true`, `hordes.enabled: false` | Структуры (погосты, склепы, алтарь, тюрьма Лича) и их спавнеры; яйца призыва |
| Aquamirae | `maw`, `anglerfish`, `scuttler`, `spinefish`, `abyssal_scyphoid`, `eel`, `shellback`, `golden_moth`, `tortured_soul`, `maze_mother`, «Разрушитель» (Shipbreaker), капитан Корнелия | нет | `obscuria/aquamirae-common.toml`: `biome_spawner_mode = "NONE"`, `enable_shipbreaker_spawning = false` и все `enable_*_spawning = false` | Ледяной лабиринт, корабли и аутпосты, предметы и оружие мода |
| Mowzie's Mobs (кроме Foliaath) | `grottol`, `lantern`, `umvuthana` (+ crane/raptor), `naga`, `bluff`, `elokosa` (+ howler) | нет | `mowziesmobs-common.toml`: `spawn_rate = 0` у шести мобов | Боссы структур: `frostmaw`, `umvuthi`, `ferrous_wroughtnaut` (голем-страж), `sculptor` |

### Не тронуто

| Мод | Почему |
|---|---|
| The Twilight Forest | Отдельное измерение: его 50+ существ и боссов в обычном мире не спавнятся. Это самостоятельный приключенческий контент, доступный через портал |
| MineColonies, Structurize, BlockUI, Domum Ornamentum | Жители колоний, рейдеры-люди (варвары, пираты) — не монстры |
| Terralith, Tectonic, Biomes O' Plenty, Regions Unexplored, Where Winds Blow, Farmer's Delight, YUNG's, Dungeons Arise, CTOV, Towns and Towers, MVS, Explorify | Не добавляют враждебных мобов (только биомы, структуры, растительность, еду) |

## Как проверить в игре

- Природный спавн: ночью в обычном биоме не должно быть мобов Born in Chaos, нежити Graveyard, глубинных тварей Cataclysm, морских тварей Aquamirae и лишних мобов Mowzie's; драконы DMR и Foliaath в джунглях — должны встречаться.
- Яйца призыва и `/summon` работают для всех мобов (например, `/summon born_in_chaos_v1:mr_pumpkin`).
- Структуры и боссы на месте: `/locate structure cataclysm:cursed_pyramid`, `/locate structure graveyard:large_graveyard`.
- Датапак виден в списке активных: в логе сервера строка `There are 7 data pack(s) enabled: … [frieren_pack_spawns (paxi)]`, на сервере — `/datapack list enabled`.

## Сводка по числам

- Природный спавн оставлен: 2 семейства (драконы DMR, Foliaath) + миник и спутница нашего мода.
- Выключено спавн-записей: 45 (Born in Chaos) + 9 весов (Cataclysm) + 14 мобов и орды (Graveyard) + 7 переключателей (Aquamirae) + 6 мобов (Mowzie's) = **81 позиция**.
- Ни один моб не удалён из игры: всё доступно через яйца призыва, спавнеры, структуры и измерения.
