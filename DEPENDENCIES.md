# Зависимости

## Базовая установка

Minecraft **Java Edition 1.21.1**, **Java 21**, [NeoForge](https://neoforged.net/) **21.1.268**. В метаданных мода указан минимум 21.1.248, но Curios из таблицы требует как минимум 21.1.265. Для полной сборки рекомендуется 21.1.268.

«Телепорт посоха», «Цветочное поле» и ручной выбор наряда доступны в базовой установке. Для полёта, Зольтраака и барьера нужны моды ниже.

## Сезонная одежда

Установи [Serene Seasons 10.1.0.9](https://modrinth.com/mod/serene-seasons/version/pHEgQQUE) и [GlitchCore 2.1.0.2](https://modrinth.com/mod/glitchcore/version/S2TfWrZR). Смена по сезону включена по умолчанию и действует в Верхнем мире. Ручной выбор сохраняется до команды `/frieren outfit auto`.

## Чемодан Фрирен

Рецепт на верстаке: сверху кожа, нить, кожа; посередине золотой слиток, сундук, золотой слиток; снизу три кожи. У стоящего на земле кейса видны открытая крышка и подкладка, пока кто-то смотрит содержимое. Текстуры открытого кейса входят в JAR.

Модель и текстура: [Bundles To Briefcases 0.5 — Schmonda](https://modrinth.com/resourcepack/bundles-to-briefcases/version/NAghVezN), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Оригинальный ZIP оставь в `config/frieren/packs/Briefcase_Bundle_backport.zip` на клиенте. Из архива загружается геометрия. В мод включена копия `brown_briefcase.png` (32×32), изменена только палитра. Ванильные мешки остаются прежними. Без архива используется запасная модель.

`/give @s frieren:suitcase` · 40 ячеек. ПКМ в воздухе открывает чемодан, по поверхности — ставит. Для другой руки нажми клавишу обмена предметами (F по умолчанию). Когда основной предмет занимает ПКМ, выбери пустой слот основной руки. При добыче блока содержимое сохраняется в предмете.

В дополнительной руке чемодан виден со стороны, а от первого лица остаётся только значок слота. С занятым чемоданом слотом игрок и спутница держат посох одной рукой. При посадке на землю спутница ставит чемодан рядом визуально. Для проверки на ближайшей спутнице с пустой второй рукой: `/execute as @e[type=frieren:frieren,sort=nearest,limit=1,distance=..6] unless items entity @s weapon.offhand * run item replace entity @s weapon.offhand with frieren:suitcase`.

## Полный набор для магии

Выбирай файлы для **1.21.1 / NeoForge**. На сервере и клиентах используй одинаковые версии. Библиотеки из таблицы устанавливаются отдельно.

| Мод | Версия | Зачем нужен |
| --- | --- | --- |
| [Iron’s Spells ’n Spellbooks](https://modrinth.com/mod/irons-spells-n-spellbooks/version/Gzh2DpBL) | 3.16.4 | Мана и магия посоха |
| Frieren Spells — Iron’s Spells Addon (`frierenvoid`) | 1.11.7 | Зольтраак и защитная магия |
| [Curios API](https://modrinth.com/mod/curios/version/8lywiRts) | 9.6.1 | Требуется Iron’s Spells |
| [GeckoLib](https://modrinth.com/mod/geckolib/version/k7D9pAsm) | 4.9.6 | Требуется Iron’s Spells и Iron’s Lib |
| [Iron’s Lib](https://modrinth.com/mod/irons-lib/version/26w23ufT) (`irons_lib`) | 2.4.0 | Требуется Iron’s Spells |
| [Player Animator](https://modrinth.com/mod/playeranimator/version/HJZB6bmA) | 2.0.4+1.21.1 | Требуется Iron’s Spells и клиенту Frieren Spells |

Файлы аддона и библиотеки: `frierenvoid-1.21.1-neoforge-1.11.7.jar`, `irons_lib-1.21.1-2.4.0.jar`. Аддон 1.11.7 рассчитан на Iron’s Spells от 3.16.3 до 3.17 **не включительно**.

## Анимации спутницы в 1.5.0-beta.3

Физика прядей встроена в мод. Для анимаций из [сравнения](docs/gameplay/walk-beta3-comparison.gif) проверены две конфигурации клиента:

1. **Fresh Player Port:** Player Animator 2.0.4+1.21.1, Fresh Player Port 0.1.1-full и Fresh Touch 1.0.5-fpp.3 для постановки ног.
2. **FA+Player:** к первой конфигурации добавь Entity Model Features 3.3.12 и Entity Texture Features 7.2.7. Включи ресурспаки Fresh Animations 1.11.2 и FA+Player 1.1. В списке активных паков поставь FA+Player выше Fresh Animations.

При доступной анимации модели игрока через EMF она получает приоритет. В остальных случаях мод использует Fresh Player Port, если он установлен вместе с Player Animator.

## Для разработчиков

Gradle Wrapper 8.14, NeoForge ModDev 2.0.107, JDK 21. Для компиляции Gradle получает Player Animator и Iron’s Spells через Modrinth Maven. Если сеть недоступна, можно положить в `libs/` точные локальные копии:

```text
irons_spellbooks-1.21.1-3.16.4.jar
player-animation-lib-forge-2.0.4+1.21.1.jar
```

`compileOnly` не устанавливает библиотеки в игру. Для `runClient` с магией положи полный набор в `run/mods/`. Сам проект загружается из исходников, второй экземпляр `frieren-*.jar` в `run/mods/` не нужен.
