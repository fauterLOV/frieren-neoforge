# Frieren Pack — фэнтезийная сборка для NeoForge 1.21.1

Сборка вокруг нашего мода **Frieren: The Last Journey** (`frieren-1.5.0-beta.17`): фэнтезийные города и колонии, генерация мира «под аниме», подземелья и боссы, монстры с фильтром по бестиарию аниме, оружие и боевые стойки, FTB Quests с заделом под автоматические квесты, датапак управления спавном и концепт-арт фонов и квестовых линий.

- Версия игры: **Minecraft 1.21.1**, **NeoForge 21.1.268**
- Модов в манифесте: **72** (73 jar в `mods/` с учётом вложенных библиотек)
- Манифест с хэшами: [`mods.json`](mods.json)
- Сравнение мобов с аниме и таблица выключенных спавнов: [`MOBS.md`](MOBS.md)

## Состав сборки

| Категория | Моды | Зачем |
|---|---|---|
| Наш мод и магия | Frieren (beta.17), Iron's Spells 'n Spellbooks, Iron's Library, Frieren Void, Curios, GeckoLib, Player Animation Library, Fresh Player Port, Fresh Touch, EMF, ETF | Заклинания, посох, цветочное поле I–III, чемодан, миник, спутница Фрирен |
| Города и колонии | **MineColonies** + Structurize, BlockUI, Domum Ornamentum; ChoiceTheorem's Overhauled Village, Towns and Towers (+ Cristel Lib), Moog's Voyager Structures (+ Moog's Structure Lib), Explorify | Строительство колонии и фэнтезийные деревни/структуры |
| Подземелья | YUNG's API и Better Dungeons / Strongholds / Mineshafts / Nether Fortresses / Jungle Temples / Ocean Monuments / End Island; When Dungeons Arise; The Twilight Forest | Подземелья и отдельное измерение |
| Генерация мира | Terralith, Tectonic, Biomes O' Plenty, Regions Unexplored, TerraBlender, Lithostitched, Apollib, Serene Seasons (+ GlitchCore) | Разнообразные биомы и рельеф в духе аниме-путешествия |
| Атмосфера | **Where Winds Blow** (+ toucanLib, YACL), Farmer's Delight | Живая растительность, ветер, фермерство |
| Квесты | **FTB Quests**, FTB Library, FTB Teams, Architectury API | Квестовые главы (см. ниже) |
| Монстры | Born in Chaos, Mowzie's Mobs, L_Ender's Cataclysm (+ Lionfish API), The Graveyard (+ VillagersTradingPlus), Aquamirae (+ Fragmentum), Dragon Mounts Remastered | Драконы и боссы; природный спавн «не-аниме»-мобов выключен (см. `MOBS.md`) |
| Оружие и бой | Simply Swords (+ Simply Tooltips, Fzzy Config, Kotlin for Forge), Epic Knights, Spartan Weaponry Reborn, Better Combat (+ Cloth Config) | Мечи, сабли, катаны, косы, копья, щиты, стойки |
| Глобальные датапаки | **Paxi** | Загружает датапак `frieren_pack_spawns` из `config/paxi/datapacks` |
| Fabric-совместимость | **Sinytra Connector**, Forgified Fabric API | Запуск **Olaf's Relatively Placed Blocks** (Fabric) на NeoForge |
| База профиля | Sodium, Lithium, FerriteCore | Производительность (уже были в инстансе) |

### Найденные аналоги и осознанные замены

- **MineColonies** на 1.21.1 нет на Modrinth — взят с CurseForge (сборка 1.1.1445-snapshot) вместе с обязательными Structurize, BlockUI, Domum Ornamentum.
- **FTB Quests / FTB Library** отсутствуют на Modrinth — загружены с официального Maven FTB (`maven.ftb.dev`), FTB Teams — с CurseForge, Architectury — с Modrinth.
- **Ice and Fire, Alex's Mobs, Bosses of Mass Destruction** не имеют сборок под 1.21.1 NeoForge. Замена монстрам: Dragon Mounts Remastered (драконы), L_Ender's Cataclysm и Mowzie's Mobs (боссы), Born in Chaos и The Graveyard (массовка, спавн выключен).
- **Where Winds Blow** требует toucanLib и YACL; дополнительно подключены Farmer's Delight и Regions Unexplored, для которых у мода есть готовые профили ветра.
- **Olaf's Relatively Placed Blocks** существует только под Fabric. Исходников нет, мод объёмный (кастомные модели блоков, блок-энтити, миксины в рендер и взаимодействие), поэтому нативный порт не делался — мод работает через Sinytra Connector + Forgified Fabric API (проверено запуском клиента, см. ниже).
- **Paxi** добавлен потому, что NeoForge 1.21.1 не подхватывает `global_packs/required_data` — датапак спавна лежит в `config/paxi/datapacks/frieren_pack_spawns`.

## Проверка на конфликты

### 1. Статический аудит зависимостей

Скрипт аудита читает `neoforge.mods.toml` / `fabric.mod.json` каждого jar и сверяет обязательные зависимости и диапазоны версий:

```
JARS scanned, mods found: 70   (без frieren — проверялся отдельно)
== duplicate mod ids: 0
== missing / mismatched required dependencies: total problems: 0
MINECRAFT RANGE (soft) mismatch dungeons_arise [1.21,1.21.1)
```

- Дублей mod id нет.
- Все обязательные зависимости удовлетворены (включая JarJar-вложенные библиотеки).
- `dungeons_arise` формально указывает `[1.21,1.21.1)` — верхняя граница не включительная, но мод грузится и работает (проверено запуском сервера и клиента).

### 2. Запуск выделенного сервера (NeoForge 21.1.268, 62 мода)

Fabric-моды и Connector в dev-окружении не запускаются (Connector требует production-клиент), поэтому сервер тестировался без них.

- Сервер стартовал: `Done (1.1s)!`, **0 FATAL**.
- Датапак активен: `There are 7 data pack(s) enabled: … [frieren_pack_spawns (paxi)]`.
- FTB Quests: `Loaded 4 chapter groups, 5 chapters, 36 quests, 0 reward tables`.
- Безобидные ошибки модов (не влияют на игру):
  - `wares:chests/...` — loot-таблицы с устаревшей функцией `set_nbt` (чей-то compat-файл под старую версию);
  - `simplyswords` — compat-рецепты для отсутствующих `eldritch_end` и `mythicmetals`;
  - `dungeons_arise` — два advancement ссылаются на удалённые структуры;
  - тег `c:grass`, предупреждения `RegisterSpawnPlacementsEvent` (allay, camel) и несовпадение категории спавна у `aquamirae:scuttler` и `minecraft:ocelot` в модовых биомах.

### 3. Запуск клиента (реальный инстанс Prism, 73 jar)

- Игра дошла до главного меню: `Sound engine started`, атласы собраны.
- Olaf's Relatively Placed Blocks загружен Connector'ом: `Found mod file "olafsrelativeblocks-2.0.2+mc1.21.1_mapped_moj_1.21.1.jar"`, в логе `[relativeblocks/]: Relatively placed blocks ready`.
- Ресурспак `file/frieren_pack_art` подключён в `ReloadableResourceManager`.
- **Важно:** в `config/connector.json` должно стоять `"enableMixinSafeguard": false`. Предохранитель Connector помечает миксин `ClusterBreakingMixin#relativeblocks$memberSound` как «не применившийся» и блокирует запуск; с отключённой проверкой мод работает, ошибок миксинов в рантайме нет. Файл уже лежит в `pack/config/connector.json` и устанавливается скриптом.
- Косметические предупреждения (не ломают игру): GeckoLib `Unable to parse animation` у части анимаций мобов, пара моделей Born in Chaos, размер спрайта MineColonies, `terralith` в `fzzy_config`, `Realms`/`user properties` при офлайн-запуске.

## Мобы: фильтр по аниме

Подробная таблица — в [`MOBS.md`](MOBS.md). Кратко:

- **Оставлен природный спавн:** драконы (Dragon Mounts Remastered), Foliaath (растение-хищник ≈ цветок хаоса), миник и спутница Фрирен (наш мод).
- **Выключен природный спавн (81 позиция):** Born in Chaos (45 спавн-записей через датапак `neoforge:none`), Cataclysm (9 весов в `[spawning]`), The Graveyard (`structuresOnly: true`, орды выключены), Aquamirae (`biome_spawner_mode = "NONE"` + 7 переключателей), Mowzie's Mobs (6 мобов, `spawn_rate = 0`).
- **Не тронуто:** The Twilight Forest (своё измерение), колонии и мирные моды.
- Ни один моб не удалён: всё доступно яйцами призыва, спавнерами и боссами структур.

## FTB Quests: стартовые главы

Файлы: `config/ftbquests/quests/` (формат FTB Quests 2101.x, `version: 13`), генерируются скриптом [`tools/gen_ftbquests.py`](tools/gen_ftbquests.py).

- **3 группы:** «Путь Фрирен», «Мир и города», «Кузница и бой».
- **5 глав, 36 квестов:**
  1. `01_prologue` «Начало пути» — пробуждение, гримуар, посох, первый зольтраак, свиток полёта.
  2. `02_flower` «Магия цветочного поля» — свиток I → II → III (проверка по компоненту `frieren:flower_field_level`), каст III уровня, чемодан, миник (kill-задача), встреча с Фрирен.
  3. `03_cities` «Города и колонии» — деревня, лагерь снабжения, ратуша/бумага строителя, сканер, мэр, торговля.
  4. `04_dungeons` «Подземелья и драконы» — первое подземелье, погост, босс Cataclysm, дракон (kill-задача), наездник, Сумеречный лес, ледяной лабиринт.
  5. `05_forge` «Кузница и бой» — наковальня, Simply Swords (меч, катана, коса, рунический стол), Epic Knights (щит, клеймор), Spartan Weaponry (сабля, копьё), боевая стойка, мастер клинка.
- Языки: `lang/ru_ru` (основной) и `lang/en_us` (фолбэк). Названия и описания хранятся в lang-файлах по ID квестов, как принято в FTB Quests.
- **Задел под будущую интеграцию:** квесты-заглушки с задачами `checkmark` уже описывают, по каким действиям мода их засчитывать (каст заклинания, наложение поля III уровня, подъём чемодана, убийства по типу оружия, статистика колонии, езда на драконе). Когда в моде появятся счётчики/триггеры, эти `checkmark`-задачи заменяются на `stat`/`observation`/custom task без переделки структуры глав.
- Фоны глав: ресурспак `frieren_pack_art` (`assets/frieren_pack/textures/quest/bg_0*.png`), подключён в `options.txt`.
- Проверка загрузки: сервер пишет `Loaded 4 chapter groups, 5 chapters, 36 quests, 0 reward tables`.

## Концепт-арт

| Файл | Что это |
|---|---|
| `concept/backgrounds/bg_01_flower_field.png` | Фон «Начало пути» и «Магия цветочного поля»: закатное цветочное поле, путник с посохом, город вдали |
| `concept/backgrounds/bg_02_colony_town.png` | Фон «Города и колонии»: утренний фэнтезийный город с ратушей и рынком |
| `concept/backgrounds/bg_03_dungeon_dragon.png` | Фон «Подземелья и драконы»: вход в подземелье с рунами и спящий дракон на вершине |
| `concept/backgrounds/bg_04_forge.png` | Фон «Кузница и бой»: горн, наковальня, стойка с мечами, саблями и щитами |
| `concept/questlines/questline_frieren.png` | Схема ветки «Путь Фрирен» (главы 1–2) с блоком будущей интеграции |
| `concept/questlines/questline_world.png` | Схема ветки «Мир и города» (главы 3–4) |
| `concept/questlines/questline_forge.png` | Схема ветки «Кузница и бой» (глава 5) |
| `concept/raw/` | Исходники фонов, сгенерированные нейросетью (1536×1024) |

Фоны обрезаны до 1280×720 скриптом-конвертером и продублированы в ресурспак. Схемы квестовых линий рисуются скриптом `concept/draw_questlines.py` (Pillow, шрифт Segoe UI) — их легко перестроить при изменении глав.

## Установка

```bash
# 1. Проверить, что уже установлено в инстансе (ничего не меняет)
python pack/install.py --verify

# 2. Установить/докачать в инстанс Prism "Frieren NeoForge 1.21.1"
python pack/install.py

# 3. Другой инстанс / MultiMC
python pack/install.py --mc-dir "D:/Prism/instances/Мой инстанс/.minecraft"
```

Скрипт `install.py`:

1. Сверяет `mods.json`: докачивает отсутствующие jar (Modrinth, CurseForge API, Maven FTB, GitHub Release), проверяет SHA-512 каждого файла.
2. Старые версии `frieren-*.jar` переносит в `<instance>/mods_backup_before_pack/` (не удаляет).
3. Копирует `pack/config/` в `<mc>/config/` (спавн-конфиги, `connector.json`, `paxi/datapacks/frieren_pack_spawns`, `ftbquests/quests`).
4. Копирует ресурспак `frieren_pack_art` в `<mc>/resourcepacks/` и дописывает его в `options.txt`.

Текущее состояние инстанса `Frieren NeoForge 1.21.1`: 73 jar в `mods/`, все 72 позиции манифеста совпадают по SHA-512 (`install.py --verify` → `72 в порядке, 0 проблем`), резервная копия исходных модов — `mods_backup_before_pack_20261215` в папке инстанса.

## Структура папки `pack/`

```
pack/
  README.md                     этот файл
  MOBS.md                       сравнение мобов с аниме и таблица спавнов
  mods.json                     манифест: 72 мода, версии, URL, SHA-512
  install.py                    установка/проверка в инстанс
  config/
    cataclysm-common.toml       веса природного спавна Cataclysm = 0
    mowziesmobs-common.toml     spawn_rate = 0 у 6 мобов, Foliaath оставлен
    graveyard/graveyard.json5   structuresOnly: true, орды выключены
    obscuria/aquamirae-common.toml  biome_spawner_mode = "NONE"
    connector.json              enableMixinSafeguard: false (для Olaf's)
    paxi/datapacks/frieren_pack_spawns/  датапак: 45 спавн-модификаторов Born in Chaos → neoforge:none
    ftbquests/quests/           data.snbt, chapter_groups.snbt, chapters/*.snbt, lang/{ru_ru,en_us}
  resourcepacks/frieren_pack_art/  фоны глав для FTB Quests
  concept/                      фоны, схемы квестовых линий, скрипты
  tools/gen_ftbquests.py        генератор квестов
```

## Заметки и ограничения

- **Существующие миры:** биом-модификаторы (спавн) и рецепты применяются при загрузке мира, поэтому фильтр спавна сработает и в старых сохранениях. Уже сгенерированные чанки не изменятся — новые биомы Terralith/Tectonic/BOP/Regions Unexplored появятся в новых чанках, новые структуры — в новых чанках.
- **Мобы из структур** (Cataclysm, Graveyard, Mowzie's-боссы, Aquamirae) остаются: они заспавнятся при входе в структуру, даже если природный спавн выключен.
- **Квесты FTB** лежат в `config/ftbquests/quests` и общие для всех миров этого инстанса; прогресс хранится в команде/мире.
- **Fabric-моды** (Olaf's) требуют Connector + Forgified Fabric API; при обновлении Connector проверьте, что `enableMixinSafeguard` по-прежнему `false`.
- **GeckoLib-предупреждения** о неразобранных анимациях у части мобов — особенность версий модов, на запуск и спавн не влияет.
