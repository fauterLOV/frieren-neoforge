# Игровые проверки

Для обычной сборки достаточно `gradlew.bat build`. Сценарии ниже дополнительно запускают NeoForge на Windows. В `JAVA_HOME` укажи JDK 21. Для сервера нужен уже принятый тобой `eula.txt` ([Minecraft EULA](https://www.minecraft.net/eula)).

Из корня проекта, по очереди:

```powershell
$mc = 'C:\Games\Minecraft\.minecraft'  # профиль с модами из DEPENDENCIES.md
$eula = 'C:\Games\Server\eula.txt'
.\verification\verify_server.ps1 -EulaFile $eula
.\verification\verify_server.ps1 -WithIntegrations -Minecraft $mc -EulaFile $eula
.\verification\verify_client.ps1 -Minecraft $mc
```

Для прогретого кэша Gradle можно добавить `-Offline`. Сервер слушает только `127.0.0.1`, создаёт новый мир и завершает работу сам. Вариант с интеграциями запускает проверки свитка, расхода маны, выбора заклинания, реальных зарядов аддона и отпускания ПКМ. Клиент открывает **копию тестового мира**, автоматически подтверждает предупреждение об экспериментальных настройках только для этой копии, проверяет позы, взлёт, каст и посадку. Не нажимай клавиши до закрытия тестового окна.

Для проверки анимаций после запуска сервера с интеграциями выполни два прогона. В профиле должны быть [обе конфигурации](../DEPENDENCIES.md), по одному файлу каждой версии:

```powershell
$fresh = @{
    Minecraft = $mc
    PreviewOnly = $true
    FreshPlayer = (Get-Item "$mc\mods\fresh-player*.jar").FullName
    FreshTouch = (Get-Item "$mc\mods\fresh-touch*.jar").FullName
}
.\verification\verify_client.ps1 @fresh
$emf = @{
    EntityModelFeatures = (Get-Item "$mc\mods\entity_model*.jar").FullName
    EntityTextureFeatures = (Get-Item "$mc\mods\entity_texture*.jar").FullName
    FreshAnimations = (Get-Item "$mc\resourcepacks\FreshAnimations*.zip").FullName
    FreshPlayerPack = (Get-Item "$mc\resourcepacks\FA+Player*.zip").FullName
}
.\verification\verify_client.ps1 @fresh @emf
```

`-PreviewOnly` завершает тест на вкладке Фрирен после выхода игрока из мимика. В каждом прогоне ищи `WALK_RANGE`, `COMPANION_WORK_PASS`, `MIMIC_PASS` и `CLIENT_PREVIEW_PASS`, во втором — также `Companion Fresh Animations EMF: active`. На 80 кадрах `step-*.png` тест проверяет смену ведущей ноги и независимые отклонения обеих прядей. Затем — сон, пробуждение, расход сырья и топлива, выход печки, открытие меню сундука, сохранность книг и спасение спутницы. Пауза локальных диалогов проверяется на временном конфиге. Полные проверки ниже запускаются без `-PreviewOnly`.

Снимки `work-treasure` и `work-shut` показывают осмотр сундука без генерации добычи. Тест проверяет, что соседний домашний сундук остался нетронутым. `work-trap`, `work-dark`, `work-escape` и `work-timeout` показывают захват, вид от первого лица, выход по Shift и автоматическое освобождение. Проверяются снятие собственной слепоты мимика и сохранение более сильного эффекта, наложенного до захвата.

Для снимков со своим скином укажи `-PlayerSkin 'C:\Games\skin.png'` при запуске `verify_client.ps1` (PNG 64×64, модель Alex). Файл используется только в тестовом клиенте. В `screenshots` сохраняются ракурсы `cast`, `cast-front`, `cast-side`, `cast-other`, каст в воздухе `cast-air`, а также виды обоих барьеров. Проверка требует, чтобы новый рендер сот действительно сработал.

Кадры `cast-up`, `cast-level`, `cast-down` показывают одну и ту же модель сбоку с целями на разной высоте. `cast-air` проверяет наведение вниз в воздухе. На сервере проверяется отслеживание цели после обычного тика контроллера взгляда.

Сервер с дополнениями запускает синхронизацию настроек Iron’s Spells, которая в обычной игре происходит при входе игрока. До неё предел уровня у всех заклинаний равен I. В стандартной конфигурации Frieren Spells 1.11.7 проверяются фактические параметры созданных лучей и барьеров (`COMPANION_SPELL`):

| Уровень | Ситуация для Зольтраака | Сила луча | Входящий удар | Прочность нового щита |
| --- | --- | ---: | ---: | ---: |
| I | У зомби осталось 4 HP | 12 | 4 | 18 |
| II | У зомби 20 HP | 16 | 9 | 24 |
| III | У Фрирен осталось 7 HP | 20 | 17 | 30 |

Проверка телепорта на сервере сохраняет персонажа с зачарованным посохом, загружает его заново, проверяет сохранность компонентов, занятую руку, прерывание и повторный запрос. Клиент удерживает H, проверяет подсказку и возвращает тот же посох после переназначения клавиши в тестовом профиле. Снимки: `teleport-away`, `teleport-stored`, `teleport-return`, `teleport-catch`, `teleport-finished`.

Снимки от первого лица: `fp-draw` — хват, `fp-takeoff` — взлёт, `fp-hover` — парение, `fp-hover-lift` и `fp-hover-cast` — наведение и каст, `fp-landing` — посадка. Клиент проверяет промежуточные положения при взлёте и посадке, затем открывает вкладку Фрирен и сверяет порядок свитков и текстуры с моделью школы Эндера (`SCROLLS_PASS`, снимок `scrolls`).

Логи, тестовые миры и игровые кадры хранятся в `%TEMP%\frieren-verification`. Критерии успеха: `SERVER PASS` для каждого сервера, `FLIGHT_RUNTIME_PASS`, `STAFF_RUNTIME_PASS`, `DEFENSE_RUNTIME_PASS`, `TELEPORT_RUNTIME_PASS`, `TELEPORT_CLIENT_PASS` и `CLIENT_PASS`. Проверка барьера включает расход маны и прочности, внезапный удар, угрозу до начала боя, пробитие и снятие защиты во время отдыха. Классы из `verification` не входят в JAR.
