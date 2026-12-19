# Атмосферное расширение (2026-12-16, проверено 19.12.2026)

Дополнение к сборке **Frieren The Last Journey / Провожающая в последний путь Фрирен** для Minecraft 1.21.1 NeoForge 21.1.268. Запрошено пользователем: ~50 атмосферных и полезных модов в фэнтези-сеттинге, включая Weather Glass, Snow! Real Magic! и Spatial GUI.

## Состав

- `mods.json` — закреплённые версии, URL, SHA-512, зависимости и modId. Всего записей: **65** (50 выбранных верхнеуровневых + рекурсивно добавленные обязательные библиотеки + FTB XMod Compat). Источник метаданных: `_incoming/atmosphere-research.json` (Modrinth / CurseForge API на 16.12.2026).
- Кэш JAR: `D:/Game Repack/_mc-pack/atmosphere-cache-20261216` (вне игры, 86 МБ).
- Установлено в тестовый кандидат `D:/Game Repack/_mc-pack/arboria-candidate-20261216/.minecraft`: **60 новых JAR** поверх прежних 100 → **160 модов**. JEI, MezzConfig и FTB XMod Compat уже были добавлены ранее и повторно не ставились.

Категории: атмосфера и погода (Subtle Effects, Falling Leaves, Particle Rain, Sooty Chimneys, Snow Under Trees, Weather Glass), интерфейс (JEI, Jade + addons, AppleSkin, Mouse Tweaks, Controlling, Crafting Tweaks, TrashSlot, Enchantment Descriptions, Better Advancements, Advancement Plaques, Legendary Tooltips, Chat Heads, Shulker Box Tooltip, Carry On, Visual Workbench, Harvest with Ease, Shoulder Surfing Reloaded, Xaero's Minimap + World Map), декор и мебель (Supplementaries, Amendments, Handcrafted, Another Furniture, Chipped, Beautify, все наборы Macaw's), еда и быт (Brewin' And Chewin', Cultural Delights, Miner's Delight, Corn Delight, Ube's Delight, Farmers For Blockheads, Chalk, Gravestone, Traveler's Backpack, Spatial GUI). Новых генераторов биомов/структур в наборе нет, чтобы не конфликтовать с Arboria и Terralith.

## Исключено после проверки в игре

| Мод | Версия | Причина |
|---|---|---|
| **Snow! Real Magic!** (`snow-real-magic`) | 12.2.8 | Ломает запуск с текущим набором (Fabric Model Loading API / Connector): `VerifyError` в `snownee.snow.util.ClientProxy` при запекании моделей и **повторный** вызов `FMLCommonSetupEvent`, из-за чего падают `minecolonies`, `born_in_chaos_v1`, `architectury`, `creativecore` и Xaero. Воспроизведено в изоляции (3 мода + библиотеки); без него запуск чистый. |
| **Kiwi** (`kiwi`) | 15.8.9 | Нужен только Snow! Real Magic!, поэтому тоже выключен. |

JAR исключённых модов лежат в `.minecraft/mods-excluded-atmosphere/`, записи о них — в `candidate-mods.json → excluded_from_expansion`. Чтобы вернуть, нужно сначала обновить Snow! Real Magic! до версии, совместимой с текущими библиотеками, и проверить запуск.

## Как применять

1. Остановить клиент кандидата (или основной профиль).
2. Скопировать JAR из кэша в `mods/` и добавить записи в манифест (для кандидата это сделал `_incoming/apply_atmosphere.py`, резервная копия манифеста — `atmosphere-backup-20261219-110543-897565`).
3. Для основного профиля Prism **не копировать вслепую**: сначала новый мир/резервная копия, затем проверить запуск и конфликты (см. ниже).

## Что проверено 19.12.2026 (кандидат, 160 модов)

- Клиент запускается, вход в тестовый мир `ArboriaTest` («Новый мир») через quick-play; один проход Common setup, без `FATAL`.
- Квестовая книга (тема `frieren_pack_art`): главы I, II, V отображаются, подписи, легенда, футер «FTB TEAMS / МОЖНО ВМЕСТЕ»; карточка задания с текстом, задачей, наградой и встроенным предметом; клик по встроенному предмету открывает рецепт в JEI (FTB XMod Compat работает).
- `/ftbteams info` отвечает (команда и короткий ID команды).
- Xaero's Minimap отображается в HUD.
- `/reload` проходит; после исправления loot-таблиц Beautify ошибки `LootDataType` исчезают.

## Известные мелкие замечания (не блокируют игру)

- **Beautify 2.0.2**: 11 loot-таблиц (9 trellis, `lamp_jar`, `hanging_pot`) используют ключ `"name"` вместо `"value"` для вложенных `minecraft:loot_table` → блоки не дропались. Исправлено датапаком `frieren_pack_fixes` (переопределение 11 файлов), проверено `/reload`.
- **Brewin' And Chewin' 4.5.0**: рецепт `brewinandchewin:pizza_from_dough` ссылается на несуществующий `farmersdelight:dough` (в Farmers Delight 1.3.4 ингредиент другой) — рецепт не загружается.
- **Supplementaries**: не парсится faucet-interaction `supplementaries:etcetera_rubber_from_logs` (интеграция с отсутствующим модом) — на игру не влияет.
- **Shoulder Surfing Reloaded**: нет класса плагина для Spartan Weaponry Reborn — плагин пропускается, мод работает в обычном режиме.
- **Квестовая книга**: autofocus нестабилен (в одном запуске глава I открылась со смещением вправо-вниз, в другом — по центру); в главе V заголовок секции «02 / ЗАКАЛЁННАЯ БОЕВАЯ СТОЙКА» частично перекрывает подпись узла «Клинок и руны», а подпись «Сталь» перекрыта значком замка. Это косметика макета, не ошибка загрузки.
- **Сборка кандидата** остаётся тестовой: в основной профиль Prism она не переносилась, старые миры не трогались.
