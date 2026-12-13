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

Для снимков со своим скином укажи `-PlayerSkin 'C:\Games\skin.png'` при запуске `verify_client.ps1` (PNG 64×64, модель Alex). Файл используется только в тестовом клиенте. В `screenshots` сохраняются ракурсы `cast`, `cast-front`, `cast-side`, `cast-other`, каст в воздухе `cast-air`, а также виды обоих барьеров. Проверка требует, чтобы новый рендер сот действительно сработал.

Логи, тестовые миры и игровые кадры хранятся в `%TEMP%\frieren-verification`. Критерии успеха: `SERVER PASS` для каждого сервера, `FLIGHT_RUNTIME_PASS`, `STAFF_RUNTIME_PASS`, `DEFENSE_RUNTIME_PASS` и `CLIENT_PASS`. Проверка барьера включает расход маны и прочности, внезапный удар, угрозу до начала боя, пробитие и снятие защиты во время отдыха. Классы из `verification` не входят в JAR.
