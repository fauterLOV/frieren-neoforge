# Frieren The Last Journey

> **[Тестовый профиль Dragons + «Гримуар Севера»](fantasy/grimoire/README.md)** объединяет спутницу и посох Фрирен с 149 записями Spell Engine. Для этого варианта используйте отдельный ZIP или сборщик с параметром --magic-jar. В обычном Dragons осталась прежняя магия.

> **Профиль Dragons:** [установка, настройки драконов и проверка мира](fantasy/README.md). В отдельном экземпляре Prism — 165 JAR, Ice and Fire: Community Edition 2.0, Arboria и Frieren 1.5.0-beta.35.2. Прежние сведения ниже относятся к базовому профилю и истории тестов. Для Dragons используйте его ZIP или сборщик `tools/build_fantasy.py`.

**Провожающая в последний путь Фрирен** — фэнтезийная сборка для NeoForge 1.21.1.

Название сборки не меняет название отдельного мода и пути существующих профилей/сохранений.

> **Повторная проверка 16.12.2026, дополнено 19.12.2026:** [исправления квестов/бестиария, кандидат Arboria и предложения модов](REVIEW-2026-12-16.md). Основной профиль — 103 JAR. Тестовый Arboria-кандидат: **160 модов** (97 без DH + JEI/FTB XMod Compat + 60 JAR атмосферного расширения; Snow! Real Magic! и Kiwi исключены из-за падения запуска) + 2 датапака Arboria; книга квестов, рецепты из карточек и FTB Teams проверены в клиенте. Состав расширения: [`optional/atmosphere/README.md`](optional/atmosphere/README.md). Не финальный релиз; исторические результаты ниже не гарантируют отсутствие ошибок в новом составе.

Сборка вокруг нашего мода **Frieren: The Last Journey** (`frieren-1.5.0-beta.17`): фэнтезийные города и колонии, генерация мира «под аниме», подземелья и боссы, монстры с фильтром по бестиарию аниме, оружие и боевые стойки, FTB Quests с заделом под автоматические квесты, датапак управления спавном, фоны глав из кадров аниме и пакет оптимизации.

- Версия игры: **Minecraft 1.21.1**, **NeoForge 21.1.268**
- Модов в базовом манифесте: **103**; вложенные библиотеки игра считает отдельно.
- Манифест с хэшами: [`mods.json`](mods.json), ресурспаки и шейдеры: [`extras.json`](extras.json), локальные патчи: [`patches/`](patches/)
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
| Fabric-совместимость | **Sinytra Connector**, Forgified Fabric API | Запуск **Olaf's Relatively Placed Blocks** (Fabric) на NeoForge; в `pack/patches/` лежит исправленный jar (см. «Исправленные конфликты») |
| Оптимизация | **ModernFix**, **EntityCulling**, **ImmediatelyFast**, **Sodium Extra**, **Reese's Sodium Options**, **MoreCulling**, **BadOptimizations**, **Dynamic FPS**, **Noisium**, **Clumps** | FPS, память, загрузка мира и запуск (см. «Оптимизация») |
| Атмосфера и путешествия | **AmbientSounds** (+ CreativeCore), **Sound Physics Remastered**, **Traveler's Titles**, **Waystones** (+ Balm), **Comforts**, **Nature's Compass**, **Explorer's Compass**, **Exposure**, **Immersive Melodies**, **Ambient Environment** | Звуки живой природы и эхо пещер, названия биомов при переходе, телепорт между городами, спальники и гамаки, поиск биомов и структур, фотоаппарат для скриншотов, музыкальные инструменты, частицы-светлячки |
| Деревья и строения | **Dynamic Trees** + Dynamic Trees Plus + адаптеры Terralith / Regions Unexplored / Biomes O' Plenty, **Structory**, **Structory: Towers** | Живые растущие деревья вместо мгновенных саженцев, атмосферные руины и башни в духе странствий Фрирен |
| Дальний рендер и шейдеры | **Distant Horizons**, **Iris Shaders** (+ ресурспаки Better Leaves, Jicklus; шейдеры Complementary Unbound, BSL, Photon в `shaderpacks/`) | LOD-прорисовка дальних городов и гор без просадки FPS, поддержка шейдеров, обновлённые текстуры и листва |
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
JARS scanned, mods found: 102  (финальный набор из 103 модов, без встроенных JarJar-библиотек)
== duplicate mod ids: 0
== missing / mismatched required dependencies: total problems: 0
MINECRAFT RANGE (soft) mismatch: dungeons_arise, explorerscompass, naturescompass, iris, moreculling  [1.21,1.21.1)
```

- Дублей mod id нет.
- Все обязательные зависимости удовлетворены (включая JarJar-вложенные библиотеки).
- Пять модов формально указывают `[1.21,1.21.1)` — верхняя граница не включительная (особенность записи диапазона), но они грузятся и работают (проверено запуском клиента и входом в мир).

### 2. Запуск выделенного сервера (NeoForge 21.1.268, ранний набор 62 мода)

Fabric-моды и Connector в dev-окружении не запускаются (Connector требует production-клиент), поэтому сервер тестировался без них; финальный набор из 103 модов проверен в клиенте со встроенным сервером (вход в мир, см. п. 3).

- Сервер стартовал: `Done (1.1s)!`, **0 FATAL**.
- Датапак активен: `There are 7 data pack(s) enabled: … [frieren_pack_spawns (paxi)]`.
- FTB Quests: `Loaded 4 chapter groups, 5 chapters, 36 quests, 0 reward tables`.
- Безобидные ошибки модов (не влияют на игру): `simplyswords` — compat-рецепты для отсутствующих `eldritch_end` и `mythicmetals`; `dungeons_arise` — два advancement ссылаются на удалённые структуры; предупреждения `RegisterSpawnPlacementsEvent` (allay, camel) и несовпадение категории спавна у `aquamirae:scuttler` и `minecraft:ocelot` в модовых биомах. (`wares` и `c:grass` с тех пор починены датапаком `frieren_pack_fixes`.)

### 3. Запуск клиента (реальный инстанс Prism, 104 jar, вход в мир)

- Игра дошла до главного меню: `Sound engine started`, атласы собраны; затем вход в существующий мир (`joined the game`), **0 FATAL**, крашей нет.
- Olaf's Relatively Placed Blocks загружен Connector'ом: `Found mod file "olafsrelativeblocks-2.0.2+mc1.21.1_mapped_moj_1.21.1.jar"`, `[relativeblocks/]: Relatively placed blocks ready`.
- Датапаки Paxi подхвачены: `Found new data pack frieren_pack_fixes, loading it automatically` (+ `frieren_pack_spawns`).
- Ресурспаки: `vanilla, FreshAnimations, FA+Player, frieren_pack_art, Better-Leaves-9.6, JICKLUS, fabric, generated/…, mod_resources, mod/sodium, …`.
- Distant Horizons 3.4.1 инициализирован (`Distant Horizons client Initialized`, `Iris detected`), AmbientSounds загрузил `AmbientEngine 'basic' … 60 sounds`, Dynamic Trees и Structory: Towers загружены.
- **Важно:** в `config/connector.json` должно стоять `"enableMixinSafeguard": false` — иначе предохранитель Connector блокирует запуск из-за миксина `ClusterBreakingMixin#relativeblocks$memberSound` (сам миксин починен патчем, см. п. 4). Файл лежит в `pack/config/connector.json` и устанавливается скриптом.
- **Совместимость шейдеров:** Where Winds Blow пишет в чат, что рассчитан на игру без Iris/шейдеров — при включённых шейдерах часть анимаций ветра не работает. Это ожидаемо: шейдеры по умолчанию выключены.
- **Distant Horizons** просит не использовать G1GC — JVM переведена на Generational ZGC (`-XX:+UseZGC -XX:+ZGenerational`).
- Остаточные безвредные предупреждения: GeckoLib-ошибок больше нет (починено); остались модель `born_in_chaos_v1:custom/icysweetness`, `dimanim` frame index, звуки/спрайт MineColonies snapshot, 2 advancement Dungeons Arise, 4 compat-рецепта Exposure для Create (Create не установлен), fallback-сообщения Dynamic Trees (`dtru:willow`, `dtru:oak_poplar`, `dtbop:aspen`, семейства `dtru:*bioshroom` — «will use default»), `ModernFix: registerReloadListener at the wrong time`, `fzzy_config terralith`, `paxi` duplicate pack source, `Realms`/`user properties` офлайн.

### 4. Исправленные конфликты

Всё, что удалось починить, лежит в `pack/patches/` и применяется `install.py`:

| Конфликт | Причина | Исправление |
|---|---|---|
| **Краш при входе в мир** (`MixinTransformerError`, `Critical injection failure: Redirector relativeblocks$memberSound`, `Scanned 0 target(s)`) | Olaf's Relative Blocks (Fabric, 2.0.2) делает `@Redirect` на `BlockState.getSoundGroup()` в `updateBlockBreakingProgress`. В NeoForge 1.21.1 метод переименован в `continueDestroyBlock`, а вызов заменён на 3-аргументный `getSoundType(LevelReader, BlockPos, Entity)` — инъекция не находит цель, и Connector (с `enableMixinSafeguard:false`) пропускает падение до загрузки класса | `patches/olafsrelativeblocks-2.0.2+mc1.21.1.jar`: аннотации переписаны на Mojmap-имена (`destroyBlock`, `continueDestroyBlock`, 3-арг. `getSoundType`), обработчик `relativeblocks$memberSound` пересобран под сигнатуру `(BlockState, LevelReader, BlockPos, Entity)` с пересчётом StackMapTable. Проверено входом в мир: краша нет |
| **GeckoLib `Unable to parse animation`** (14 ошибок: `idle`, `attack`, `tail_turn`, `supernova`, `attack_single`) | В анимациях модов невалидные molang-выражения: `"-"` (Born in Chaos, 4 файла), `tail_y*25`/`tail_x*25` (Dragon Mounts Remastered), `NaN` (Mowzie's Mobs: elokosa, umvuthi). Новый GeckoLib 4.9.6 (нужен Graveyard/Iron's) их не парсит | `patches/animfix.json`: `install.py` заменяет битые выражения прямо в jar (`"-"`→`"0"`, `tail_*25`→`0`, `NaN`→`0`). Ресурспак для этого не подходит: паки модов в NeoForge имеют приоритет выше пользовательских. После патча ошибок GeckoLib в логе нет |
| **`wares:chests/village/*_warehouse`** (7 loot-таблиц: `Unknown registry element set_nbt`) | ChoiceTheorem's Overhauled Village содержит compat-таблицы для мода Wares со старой функцией 1.20 | Датапак `frieren_pack_fixes` (Paxi): пустые валидные loot-таблицы вместо битых (мод Wares не установлен) |
| **Тег `c:grass`** (2 ошибки загрузки) | Spartan Weaponry Reborn ссылается на `minecraft:grass`, переименованный в 1.21 в `minecraft:short_grass` | Датапак `frieren_pack_fixes`: теги `c:grass` (block и item) переопределены с актуальными id |
| **`Structory_Towers_26.2_v1.0.17.jar is not a valid mod file`** (FATAL при запуске) | Modrinth отдаёт под 1.21.1 сборку 1.0.17 для новых NeoForge (26.x) без атрибута `modLoader` в `neoforge.mods.toml` | Взят предыдущий билд `Structory_Towers_1.21.x_v1.0.15.jar` с `modLoader="lowcodefml"` |
| **`Skipping bad option: `** ×2 | Пустая строка в `options.txt` | `install.py` вычищает пустые строки при установке |
| **F1 не скрывает HUD** | FTB Quests по умолчанию вешает на F1 «расширенную подсказку» (`key_key.ftbquests.gui.extended_info:key.keyboard.f1`) и перехватывает клавишу | `install.py` снимает привязку (`key.keyboard.unknown`), F1 снова скрывает интерфейс для чистых скриншотов |
| **Модовые предупреждения** (не чинятся, безвредны): модель `born_in_chaos_v1:custom/icysweetness`, `dimanim` frame index, звуки/спрайт MineColonies snapshot, 2 advancement Dungeons Arise, `ModernFix: registerReloadListener at the wrong time`, `fzzy_config terralith`, `paxi` duplicate pack source | внутри jar модов | оставлены как есть, на игру не влияют |

## Оптимизация

- **Моды (10):** ModernFix (запуск, память, динамические ресурсы), EntityCulling и MoreCulling (отсечение невидимых сущностей/граней), ImmediatelyFast (буферы интерфейса и сущностей), Sodium Extra + Reese's Sodium Options (настройки графики Sodium), BadOptimizations (микропрофилирование клиента), Dynamic FPS (снижение нагрузки в фоне), Noisium (ускорение генерации мира), Clumps (объединение сфер опыта).
- **JVM (Prism `instance.cfg`, проверено 16.12.2026):** Java 21, `OverrideJavaArgs=true`, `MaxMemAlloc=4096`, `MinMemAlloc=1024`, `-XX:+UseZGC -XX:+ZGenerational -XX:+UnlockExperimentalVMOptions -XX:+DisableExplicitGC -XX:+AlwaysPreTouch -XX:+PerfDisableSharedMem -XX:SoftMaxHeapSize=3G`. Старый набор G1GC больше не соответствует профилю; не смешивайте флаги двух сборщиков мусора.
- **Графика (`options.txt`):** `renderDistance:12`, `simulationDistance:8`, `particles:1`, `maxFps:120`, `fullscreen:true`.
- **Distant Horizons + Iris:** дальние чанки рисуются LOD-ами DH, шейдеры включаются в Настройки → Параметры шейдеров (Iris); по умолчанию шейдер не выбран, чтобы не терять FPS на ноутбуке. DH совместим с Sodium и Iris 1.8.x.
- **Спавн:** фильтр из `MOBS.md` (81 позиция выключена) снижает лишнюю нагрузку на сущности.
- **Voxy** не добавлен: сборок под NeoForge 1.21.1 нет (только Fabric), а мод глубоко встраивается в рендер OpenGL — через Connector не работает. Выбран Distant Horizons.

## Мобы: фильтр по аниме

Подробная таблица — в [`MOBS.md`](MOBS.md). Кратко:

- **Оставлен природный спавн:** драконы (Dragon Mounts Remastered), Foliaath (растение-хищник ≈ цветок хаоса), миник и спутница Фрирен (наш мод).
- **Выключен природный спавн (81 позиция):** Born in Chaos (45 спавн-записей через датапак `neoforge:none`), Cataclysm (9 весов в `[spawning]`), The Graveyard (`structuresOnly: true`, орды выключены), Aquamirae (`biome_spawner_mode = "NONE"` + 7 переключателей), Mowzie's Mobs (6 мобов, `spawn_rate = 0`).
- **Не тронуто:** The Twilight Forest (своё измерение), колонии и мирные моды.
- Ни один моб не удалён: всё доступно яйцами призыва, спавнерами и боссами структур.

## FTB Quests: стартовые главы

Файлы: `config/ftbquests/quests/` (формат FTB Quests 2101.x, `version: 13`), генерируются скриптом [`tools/gen_ftbquests.py`](tools/gen_ftbquests.py). Полные тексты, цели, оглавление и награды: **[QUEST-BOOK.md](QUEST-BOOK.md)**. Редактируемый источник RU/EN: `tools/quest_content.json`.

- **3 группы:** «Путь Фрирен», «Мир и города», «Кузница и бой».
- **5 глав, 36 квестов:**
  1. `01_prologue` «Начало пути» — пробуждение, гримуар, посох, первый зольтраак, свиток полёта.
  2. `02_flower` «Магия цветочного поля» — свиток I → II → III (проверка по компоненту `frieren:flower_field_level`), каст III уровня, чемодан, миник (kill-задача), встреча с Фрирен.
   3. `03_cities` «Города и колонии» — деревня, лагерь снабжения, clipboard и заказы, анализатор схем, мэр, торговля.
   4. `04_dungeons` «Подземелья и драконы» — экспедиция, погост, босс Cataclysm, ручное наблюдение за взрослым драконом, необязательный наездник, Сумеречный лес, ледяной лабиринт.
   5. `05_forge` «Кузница и бой» — рабочее место, Simply Swords (меч, катана, коса, руническая табличка), Epic Knights (щит, клеймор), Spartan Weaponry (сабля, копьё), боевая стойка, мастер клинка.
- Языки: **`lang/ru_ru.snbt` и `lang/en_us.snbt`**. FTB 2101.1.41 читает плоские файлы; старые папки `lang/ru_ru/` и `lang/en_us/` — устаревшие генерированные остатки, игрой не загружаются. Не редактируйте их. В клиенте подтверждена синхронизация по 80 переводов на язык.
- `checkmark` — честно обозначенные ручные цели: магия, посещения, статистика колонии, практика оружия и езда. Предметные задачи не подтверждают размещение здания или применение предмета. Для свитков II/III явно включён `match_components: "fuzzy"`; без этого FTB игнорирует уровень.
- Посох доступен в выживании через добавленный рецепт датапака `frieren_pack_fixes`, не через выдачу предметов командами.
- Генератор теперь ограничивает ID положительным Java long. **Перед переносом книги в старый мир нужна отдельная миграция прогресса:** прежние ID выше диапазона FTB заменял случайными. Таблица `quest-id-migration.json` — справка, не автоматический конвертер сохранений. Не перезаписывайте рабочие квесты без копии.
- Оформление: [QUEST-STYLE.md](QUEST-STYLE.md), настоящая FTB-тема и страницы дневника `assets/frieren_pack/textures/quest/journal/`. Старые полноэкранные фоны оставлены как исторические материалы.
- Проверка загрузки: сервер пишет `Loaded 4 chapter groups, 5 chapters, 36 quests, 0 reward tables`.

## Концепт-арт

| Файл | Что это |
|---|---|
| `concept/backgrounds/bg_01_flower_field.png` | Фон «Начало пути» и «Магия цветочного поля»: Фрирен, Ферн и Хайтер идут по цветочному полю у руин (кадр из аниме, эп. 2) |
| `concept/backgrounds/bg_02_colony_town.png` | Фон «Города и колонии»: Святой город Штраль, собор и черепичные крыши (кадр из аниме, эп. 2) |
| `concept/backgrounds/bg_03_dungeon_dragon.png` | Фон «Подземелья и драконы»: Штарк перед красным драконом в разрушенном городе (кадр из аниме, эп. 5) |
| `concept/backgrounds/bg_04_forge.png` | Фон «Кузница и бой»: Меч Героя в скале (кадр из аниме, эп. 12) |
| `concept/questlines/questline_frieren.png` | Схема ветки «Путь Фрирен» (главы 1–2) с блоком будущей интеграции |
| `concept/questlines/questline_world.png` | Схема ветки «Мир и города» (главы 3–4) |
| `concept/questlines/questline_forge.png` | Схема ветки «Кузница и бой» (глава 5) |
| `concept/raw/` | Исходные кадры из сети (1920×1080, PNG), скачаны с вики Frieren (frieren.fandom.com) |

Фоны — кадры из аниме «葬送のフリーレン» (Sousou no Frieren), найденные в сети и обрезанные до 1280×720; продублированы в ресурспак `frieren_pack_art`. Схемы квестовых линий рисуются скриптом `concept/draw_questlines.py` (Pillow, шрифт Segoe UI) — их легко перестроить при изменении глав.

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

1. Сверяет `mods.json`: докачивает отсутствующие jar (Modrinth, CurseForge API, Maven FTB, GitHub Release), проверяет SHA-512 каждого файла; для Olaf's Relative Blocks берёт исправленный jar из `pack/patches/`.
2. Патчит анимации GeckoLib по `pack/patches/animfix.json` (Born in Chaos, Dragon Mounts Remastered, Mowzie's Mobs).
3. Старые версии `frieren-*.jar` переносит в `<instance>/mods_backup_before_pack/` (не удаляет).
4. Докачивает ресурспаки и шейдеры из `extras.json` (Better Leaves, Jicklus → `resourcepacks/` и `options.txt`; Complementary Unbound, BSL, Photon → `shaderpacks/`).
5. Копирует `pack/config/` в `<mc>/config/` (спавн-конфиги, `connector.json`, `paxi/datapacks/frieren_pack_spawns`, `paxi/datapacks/frieren_pack_fixes`, `ftbquests/quests`).
6. Копирует ресурспак `frieren_pack_art` в `<mc>/resourcepacks/`, дописывает его в `options.txt` и убирает пустые строки из `options.txt`.

Текущее состояние инстанса `Frieren NeoForge 1.21.1`: 104 jar в `mods/`, все 103 позиции манифеста совпадают по SHA-512 (`install.py --verify` → `103 в порядке, 0 проблем`), 2 ресурспака и 3 шейдерпака установлены, резервная копия исходных модов — `mods_backup_before_pack_20261215` в папке инстанса. JVM-аргументы и память прописаны в `instance.cfg` (`OverrideJavaArgs=true`, `MaxMemAlloc=4096`, Generational ZGC).

## Структура папки `pack/`

```
pack/
  README.md                     этот файл
  MOBS.md                       сравнение мобов с аниме и таблица спавнов
  mods.json                     манифест: 103 мода, версии, URL, SHA-512 (+ пометка patch у Olaf's)
  extras.json                   ресурспаки и шейдеры: Better Leaves, Jicklus, Complementary Unbound, BSL, Photon
  install.py                    установка/проверка в инстанс (моды, патчи, extras, конфиги, ресурспак)
  patches/
    olafsrelativeblocks-2.0.2+mc1.21.1.jar  исправленный миксин под NeoForge 1.21.1
    animfix.json                замены битых выражений GeckoLib в 3 jar
  config/
    cataclysm-common.toml       веса природного спавна Cataclysm = 0
    mowziesmobs-common.toml     spawn_rate = 0 у 6 мобов, Foliaath оставлен
    graveyard/graveyard.json5   structuresOnly: true, орды выключены
    obscuria/aquamirae-common.toml  biome_spawner_mode = "NONE"
    connector.json              enableMixinSafeguard: false (для Olaf's)
    paxi/datapacks/frieren_pack_spawns/  датапак: 45 спавн-модификаторов Born in Chaos → neoforge:none
    paxi/datapacks/frieren_pack_fixes/   датапак: 7 loot-таблиц wares + теги c:grass (block/item)
    ftbquests/quests/           data.snbt, chapter_groups.snbt, chapters/*.snbt, lang/{ru_ru,en_us}
  resourcepacks/frieren_pack_art/  фоны глав для FTB Quests (кадры аниме)
  concept/                      фоны, исходники, схемы квестовых линий, скрипты
  tools/gen_ftbquests.py        генератор квестов
```

## Заметки и ограничения

- **Существующие миры:** биом-модификаторы (спавн), рецепты и loot-таблицы применяются при загрузке мира, поэтому фильтр спавна и фиксы работают и в старых сохранениях. Уже сгенерированные чанки не изменятся — новые биомы Terralith/Tectonic/BOP/Regions Unexplored появятся в новых чанках, новые структуры (Structory, Structory: Towers) — в новых чанках. Dynamic Trees заменяет деревья только в новых чанках.
- **Мобы из структур** (Cataclysm, Graveyard, Mowzie's-боссы, Aquamirae) остаются: они заспавнятся при входе в структуру, даже если природный спавн выключен.
- **Квесты FTB** лежат в `config/ftbquests/quests` и общие для всех миров этого инстанса; прогресс хранится в команде/мире.
- **Fabric-моды** (Olaf's) требуют Connector + Forgified Fabric API и исправленного jar из `pack/patches/`; при обновлении мода патч нужно перепроверить (миксин `ClusterBreakingMixin` должен целиться в `continueDestroyBlock` и 3-аргументный `getSoundType`).
- **Where Winds Blow и шейдеры:** мод предупреждает, что рассчитан на игру без Iris — при включённых шейдерах часть эффектов ветра не работает. Шейдеры по умолчанию выключены (включаются в Настройках → Параметры шейдеров).
- **Distant Horizons:** для комфортной игры рекомендуется Generational ZGC (уже прописан в `instance.cfg`); при первом входе DH строит LOD-данные в фоне, возможны просадки первые минуты.
- **Dynamic Trees:** адаптеры Terralith / Regions Unexplored / Biomes O' Plenty работают, но часть видов (`dtru:willow`, `dtru:oak_poplar`, `dtbop:aspen`, `dtru:*bioshroom`) падает в fallback «will use default» — деревья этих видов растут как обычные динамические. На запуск и генерацию не влияет.
- **Exposure:** 4 compat-рецепта Create не загружаются (Create в сборке нет) — на фотоаппарат не влияет.
