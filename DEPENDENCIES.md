# Зависимости

## Базовая установка

Minecraft **Java Edition 1.21.1**, **Java 21**, [NeoForge](https://neoforged.net/) **21.1.268**. Установи оба мода и [библиотеки для Spell Engine](#магия-на-spell-engine). В [тестовом профиле Dragons + «Гримуар Севера»](pack/fantasy/grimoire/README.md) используется отдельный комплект с более ранними версиями модов.

- **Frieren: The Last Journey 1.5.0-beta.37** (`frieren`) — спутница, посох и интеграция с магией. Зависит от «Гримуара Севера».
- **Гримуар Севера 1.0.1** (`frieren_magic`) — отдельный мод заклинаний на Spell Engine.

Оригинальный `frieren-magic-neoforge-1.21.1-1.0.0.jar` использует идентификатор `frieren` и конфликтует с основным модом. Для игры нужен именно вариант с идентификатором `frieren_magic`. Одного переименования файла недостаточно.

## Сезонная одежда

Установи [Serene Seasons 10.1.0.9](https://modrinth.com/mod/serene-seasons/version/pHEgQQUE) и [GlitchCore 2.1.0.2](https://modrinth.com/mod/glitchcore/version/S2TfWrZR). Смена по сезону включена по умолчанию и действует в Верхнем мире. Ручной выбор сохраняется до команды `/frieren outfit auto`.

## Чемодан Фрирен

Рецепт на верстаке: сверху кожа, нить, кожа; посередине золотой слиток, сундук, золотой слиток; снизу три кожи. У стоящего на земле кейса видны открытая крышка и подкладка, пока кто-то смотрит содержимое. Текстуры открытого кейса входят в JAR.

Модель и текстура: [Bundles To Briefcases 0.5 — Schmonda](https://modrinth.com/resourcepack/bundles-to-briefcases/version/NAghVezN), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Оригинальный ZIP оставь в `config/frieren/packs/Briefcase_Bundle_backport.zip` на клиенте. Из архива загружается геометрия. В мод включена копия `brown_briefcase.png` (32×32), изменена только палитра. Ванильные мешки остаются прежними. Без архива используется запасная модель.

`/give @s frieren:suitcase` · 40 ячеек. ПКМ в воздухе открывает чемодан, по поверхности — ставит. Для другой руки нажми клавишу обмена предметами (F по умолчанию). Когда основной предмет занимает ПКМ, выбери пустой слот основной руки. При добыче блока содержимое сохраняется в предмете.

В дополнительной руке чемодан виден со стороны, а от первого лица остаётся только значок слота. С занятым чемоданом слотом игрок и спутница держат посох одной рукой. При посадке на землю спутница ставит чемодан рядом визуально. Для проверки на ближайшей спутнице с пустой второй рукой: `/execute as @e[type=frieren:frieren,sort=nearest,limit=1,distance=..6] unless items entity @s weapon.offhand * run item replace entity @s weapon.offhand with frieren:suitcase`.

## Магия на Spell Engine

Установи версии для **NeoForge 1.21.1** на клиенте и сервере. Приведены версии, закреплённые для этой сборки.

| Мод | Версия | Назначение |
| --- | --- | --- |
| [Spell Engine](https://modrinth.com/mod/spell-engine/version/IYoY9AHA) | 1.10.9 | Применение заклинаний и привязка к посоху |
| [Spell Power Attributes](https://modrinth.com/mod/spell-power/version/RFCD8Aio) | 1.6.0 | Атрибуты магии |
| [Cloth Config](https://modrinth.com/mod/cloth-config/version/hKRoaPL6) | 15.0.166 | Настройки Spell Engine |
| [Player Animator](https://modrinth.com/mod/playeranimator/version/HJZB6bmA) | 2.0.4+1.21.1 | Анимации заклинаний и спутницы |
| [Curios API](https://modrinth.com/mod/curios/version/8lywiRts) | 9.6.1 | Совместимость экипировки, требуется для Cataclysm |

Все пять файлов из локального комплекта FrierenMagic-1.21.1-1.0.0-mods.zip совпадают по SHA-512 с закреплёнными библиотеками профиля. У Curios различаются имена файлов, достаточно одной копии. В метаданных Spell Engine 1.10.9 для NeoForge Curios указан как необязательный. В Dragons он нужен Cataclysm. Для этой версии Curios требуется NeoForge 21.1.265 или новее.

Tiny Config 3.1.0 встроен в обе библиотеки магии. Отдельный JAR не нужен. [GeckoLib 4.9.6](https://modrinth.com/mod/geckolib/version/k7D9pAsm) остаётся для Dragon Mounts Remastered, Aquamirae, The Graveyard и Mowzie’s Mobs. Для загрузки потерянных страниц, звуков и пещерного мимика дополнительные библиотеки не нужны.

Из нового профиля исключены Frieren Spells (frierenvoid), Iron’s Spells ’n Spellbooks (irons_spellbooks) и Iron’s Lib (irons_lib). При проверке обязательных зависимостей остальных модов и их вложенных библиотек ссылок на исключённую тройку не найдено. Для старых миров с предметами этих модов сохрани прежний экземпляр.

## Анимации спутницы в 1.5.0-beta.3

Физика прядей встроена в мод. Для анимаций из [сравнения](docs/gameplay/walk-beta3-comparison.gif) проверены две конфигурации клиента:

1. **Fresh Player Port:** Player Animator 2.0.4+1.21.1, Fresh Player Port 0.1.1-full и Fresh Touch 1.0.5-fpp.3 для постановки ног.
2. **FA+Player:** к первой конфигурации добавь Entity Model Features 3.3.12 и Entity Texture Features 7.2.7. Включи ресурспаки Fresh Animations 1.11.2 и FA+Player 1.1. В списке активных паков поставь FA+Player выше Fresh Animations.

При доступной анимации модели игрока через EMF она получает приоритет. В остальных случаях мод использует Fresh Player Port, если он установлен вместе с Player Animator.

## Для разработчиков

Gradle Wrapper 8.14, NeoForge ModDev 2.0.107, JDK 21. Список зависимостей компиляции см. в [build.gradle](build.gradle), требования загрузчика — в [neoforge.mods.toml](src/main/resources/META-INF/neoforge.mods.toml). Зависимости `compileOnly` не добавляются автоматически в игровой профиль. Для `runClient` устанавливай в `run/mods/` только те библиотеки из таблицы, которых нет в конфигурации запуска. Сам проект загружается из исходников.
