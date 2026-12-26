param(
    [switch]$WithIntegrations,
    [switch]$AiAudit,
    [switch]$Seasons,
    [switch]$SpellsOnly,
    [string]$Minecraft = "$env:APPDATA\.minecraft",
    [string]$EulaFile = (Join-Path $PSScriptRoot '..\run\eula.txt'),
    [switch]$Offline
)
$ErrorActionPreference = 'Stop'
if ($AiAudit -and !$WithIntegrations) { throw 'Use -AiAudit with -WithIntegrations.' }
if ($SpellsOnly -and !$WithIntegrations) { throw 'Use -SpellsOnly with -WithIntegrations.' }
$spellsFlag = $SpellsOnly.IsPresent.ToString().ToLowerInvariant()
if ($Seasons -and !$WithIntegrations) { throw 'Use -Seasons with -WithIntegrations.' }
$seasonCommands = ''
$auditFlag = $AiAudit.IsPresent.ToString().ToLowerInvariant()
$project = Split-Path -Parent $PSScriptRoot
$mode = if ($WithIntegrations) { 'integrations' } else { 'standalone' }
if (!(Test-Path -LiteralPath $EulaFile) -or !(Select-String -LiteralPath $EulaFile -Pattern '^eula=true\s*$' -Quiet)) {
    throw 'Provide your existing accepted Minecraft server eula.txt with -EulaFile.'
}
$run = Join-Path $env:TEMP ("frieren-verification\frieren-server-$mode-" + (Get-Date -Format 'yyyyMMdd-HHmmss-fff'))
New-Item -ItemType Directory -Path (Join-Path $run 'mods') -Force | Out-Null
# Reuse the acceptance already present in the project, not a new EULA decision.
Copy-Item -LiteralPath $EulaFile -Destination (Join-Path $run 'eula.txt')
@'
server-ip=127.0.0.1
server-port=0
online-mode=true
enable-query=false
enable-rcon=false
view-distance=2
simulation-distance=2
spawn-protection=0
level-name=verification-world
'@ | Set-Content -LiteralPath (Join-Path $run 'server.properties') -Encoding ASCII
if ($WithIntegrations) {
    $addons = Get-ChildItem -LiteralPath (Join-Path $Minecraft 'mods') -Filter '*.jar' |
        Where-Object { $_.Name -match '^(curios-|geckolib-|irons_lib-|irons_spellbooks-|frierenvoid-|player-animation-lib-)' }
    foreach ($addon in $addons) { Copy-Item -LiteralPath $addon.FullName -Destination (Join-Path $run 'mods') }
    if ($Seasons) {
        foreach ($mod in 'GlitchCore','SereneSeasons') {
            $jar = @(Get-ChildItem -LiteralPath (Join-Path $Minecraft 'mods') -Filter "$mod-neoforge-*.jar")
            if ($jar.Count -ne 1) { throw "Expected one $mod jar" }
            Copy-Item -LiteralPath $jar[0].FullName -Destination (Join-Path $run 'mods')
        }
        $cycle = 'winter','spring','summer','autumn','winter'
        $seasonCommands = ($cycle | ForEach-Object { "season set mid_$_\nseason get\n" }) -join ''
    }
}
$runGradle = $run.Replace('\', '/').Replace("'", "\'")
$smokeSources = $PSScriptRoot.Replace('\', '/').Replace("'", "\'")
$init = @"
allprojects {
    afterEvaluate {
        if ('$mode' != 'standalone') {
            def smoke = sourceSets.create('serverSmoke') {
                java.srcDir('$smokeSources')
                java.include('StaffServerSmoke.java')
                java.include('AiBehaviorProbe.java')
                compileClasspath += sourceSets.main.output + sourceSets.main.compileClasspath
                runtimeClasspath += sourceSets.main.output + sourceSets.main.compileClasspath
            }
            neoForge.mods.named('frieren') { sourceSet(smoke) }
        }
        neoForge.runs.named('server') {
            systemProperty 'frieren.aiAudit', '$auditFlag'
            systemProperty 'frieren.spellsOnly', '$spellsFlag'
            gameDirectory.set(file('$runGradle'))
        }
        tasks.matching { it.name == 'runServer' }.configureEach {
            gameDirectory.set(file('$runGradle'))
            maxHeapSize = '768m'
            timeout = java.time.Duration.ofMinutes(4)
            def commands = ('frieren pose\n$seasonCommands' +
                'execute in minecraft:overworld positioned 0 100 0 summon frieren:frieren run say FRIEREN_ENTITY_OK\n' +
                'stop\n').getBytes('UTF-8')
            // Feeding stdin before world creation caches a console source with
            // a null level. Send the checks only on the server's ready message.
            def input = new PipedInputStream()
            def writer = new PipedOutputStream(input)
            def sink = System.out
            standardInput = input
            standardOutput = new OutputStream() {
                StringBuilder line = new StringBuilder()
                boolean sent = false
                @Override
                void write(int b) {
                    sink.write(b)
                    if (b == 10) {
                        if (!sent && line.toString().contains('Done (')) {
                            sent = true
                            writer.write(commands)
                            writer.flush()
                            writer.close()
                        }
                        line.setLength(0)
                    } else { line.append((char)b) }
                }
                @Override
                void flush() { sink.flush() }
            }
        }
    }
}
"@
$initPath = Join-Path $run 'verify.gradle'
[IO.File]::WriteAllText($initPath, $init, [Text.UTF8Encoding]::new($false))
$extra = @()
if ($Offline) { $extra += '--offline' }
$output = Join-Path $run 'gradle-run.log'
Push-Location $project
try {
    # Windows PowerShell treats native stderr (including javac warnings) as
    # NativeCommandError with Stop. Only the process exit code is authoritative.
    $ErrorActionPreference = 'Continue'
    & '.\gradlew.bat' runServer @extra --console=plain -I $initPath 2>&1 |
        Tee-Object -FilePath $output | Select-String 'BUILD |PASS:|AI_CASE:|AI_AUDIT:|MOB_REGISTRY:|MOB_TOTAL:|FLIGHT_REFERENCE:|COMPANION_SPELL:|error:|/ERROR|/FATAL|FAIL|AssertionError'
    $exitCode = $LASTEXITCODE
    $ErrorActionPreference = 'Stop'
    if ($exitCode -ne 0) { throw "Server verification failed; see $output" }
} finally { Pop-Location }
$log = Get-Content -LiteralPath (Join-Path $run 'logs\latest.log') -Raw -Encoding UTF8
if ($log -notmatch 'Done \(' -or $log -notmatch 'FRIEREN_ENTITY_OK') {
    throw "Server started without completing the entity smoke test; see $output"
}
if ($log -match '/(?:ERROR|FATAL)\]') { throw "Server logged errors; see $output" }
if ($Seasons) {
    $observed = [regex]::Matches($log, 'Current season is Mid (\w+), day 1/') | ForEach-Object { $_.Groups[1].Value }
    if (($observed -join ',') -ne ($cycle -join ',')) { throw "Season cycle failed; see $output" }
    Write-Output 'SEASONS PASS: winter -> spring -> summer -> autumn -> winter'
}
if ($AiAudit -and $log -notmatch 'AI_AUDIT: complete') { throw "Incomplete AI probe; see $output" }
if ($WithIntegrations -and !$SpellsOnly -and $log -notmatch 'SUITCASE_PASS:') { throw "Suitcase verification failed; see $output" }
if ($WithIntegrations -and $log -notmatch 'irons_spellbooks') {
    throw "Optional mods were not loaded; see $output"
}
if ($WithIntegrations -and !$SpellsOnly -and $log -notmatch 'STAFF_RUNTIME_PASS:') {
    throw "Staff runtime checks did not pass; see $output"
}
if ($WithIntegrations -and !$SpellsOnly -and $log -notmatch 'FLIGHT_RUNTIME_PASS:') {
    throw "Flight scroll/mana runtime checks did not pass; see $output"
}
if ($WithIntegrations -and !$SpellsOnly -and $log -notmatch 'DEFENSE_RUNTIME_PASS:') {
    throw "Defense runtime checks did not pass; see $output"
}
if ($WithIntegrations -and !$SpellsOnly -and $log -notmatch 'TELEPORT_RUNTIME_PASS:') {
    throw "Staff teleport checks did not pass; see $output"
}
if ($WithIntegrations -and $log -notmatch 'MIKHEIT_PASS:') {
    throw "Mikheit checks did not pass; see $output"
}
if ($WithIntegrations -and $log -notmatch 'SORGANEIL_PASS:') {
    throw "Sorganeil checks did not pass; see $output"
}
if ($WithIntegrations -and $log -notmatch 'REELSEIDEN_PASS:') {
    throw "Reelseiden checks did not pass; see $output"
}
if ($WithIntegrations -and $log -notmatch 'JUDRADJIM_PASS:') {
    throw "Judradjim checks did not pass; see $output"
}
if ($WithIntegrations -and $log -notmatch 'VOLLZANBEL_PASS:') {
    throw "Vollzanbel checks did not pass; see $output"
}
if ($WithIntegrations -and $log -notmatch 'DETOX_PASS:') {
    throw "Detoxification checks did not pass; see $output"
}
if ($WithIntegrations -and $log -notmatch 'DIAGNOSIS_PASS:') {
    throw "Diagnosis checks did not pass; see $output"
}
if ($WithIntegrations -and $log -notmatch 'SHARP_WIRE_PASS:') {
    throw "Sharp Wire checks did not pass; see $output"
}
if ($WithIntegrations -and $log -notmatch 'IDENTIFY_POISON_PASS:') {
    throw "Identify Poison checks did not pass; see $output"
}
if ($WithIntegrations -and $log -notmatch 'THREE_SPEARS_PASS:') {
    throw "Three Spears checks did not pass; see $output"
}
if ($WithIntegrations -and $log -notmatch 'NEPHTYR_PASS:') {
    throw "Nephtyr checks did not pass; see $output"
}
if ($WithIntegrations -and $log -notmatch 'CATASTRAVIA_PASS:') {
    throw "Catastravia checks did not pass; see $output"
}
if ($WithIntegrations -and $log -notmatch 'SPELL_LEARNING_PASS:') {
    throw "Spell learning checks did not pass; see $output"
}
if ($WithIntegrations -and $log -notmatch 'MANA_PASS:') {
    throw "Own mana checks did not pass; see $output"
}
if ($WithIntegrations -and $log -notmatch 'OWN_DEFENSE_PASS:') {
    throw "Own defensive magic checks did not pass; see $output"
}
if ($WithIntegrations -and $log -notmatch 'OWN_ZOLTRAAK_PASS:') {
    throw "Own Zoltraak checks did not pass; see $output"
}
if ($SpellsOnly -and $log -notmatch 'SPELLS_SERVER_PASS:') {
    throw "Spells-only run did not reach SPELLS_SERVER_PASS; see $output"
}
if ($WithIntegrations -and !$SpellsOnly -and ($log -notmatch 'MOB_AIM_PASS: [1-9]\d* cases' -or $log -notmatch 'MOB_CAST_PASS: [1-9]\d* stationary')) {
    throw "Aim or cast matrix failed; see $output"
}
Write-Output "SERVER PASS: $mode; registered commands, loaded fresh world, summoned Frieren, clean shutdown."
Write-Output "Isolated log: $output"
