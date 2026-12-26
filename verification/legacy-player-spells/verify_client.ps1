param(
    [string]$Minecraft = "$env:APPDATA\.minecraft",
    [string]$PlayerSkin,
    [string]$CompanionSkin,
    [string]$CompanionAtlas,
    [string]$FreshPlayer,
    [string]$FreshTouch,
    [string]$EntityModelFeatures,
    [string]$EntityTextureFeatures,
    [string]$FreshAnimations,
    [string]$FreshPlayerPack,
    [string]$Iris,
    [string]$Sodium,
    [string]$ShaderPack,
    [string[]]$ExtraMods,
    [string]$BriefcasePack,
    [switch]$Benchmark,
    [switch]$PreviewOnly,
    [switch]$MovementOnly,
    [switch]$AimOnly,
    [switch]$SpellsOnly,
    [switch]$FireLightningOnly,
    [switch]$StaffReviewOnly,
    [switch]$Offline
)
$ErrorActionPreference = 'Stop'
if ([bool]$CompanionSkin -ne [bool]$CompanionAtlas) { throw 'Supply both -CompanionSkin and -CompanionAtlas.' }
if ($Benchmark -and ($AimOnly -or $MovementOnly -or $PreviewOnly -or $ShaderPack)) { throw 'Benchmark requires a separate shader-free run.' }
if (($MovementOnly -and $PreviewOnly) -or ($AimOnly -and ($MovementOnly -or $PreviewOnly))) { throw 'Select only one client scenario.' }
if ($FireLightningOnly -and ($Benchmark -or $PreviewOnly -or $MovementOnly -or $AimOnly -or $SpellsOnly)) {
    throw 'Use -FireLightningOnly as its own client scenario.'
}
if ($StaffReviewOnly -and ($Benchmark -or $PreviewOnly -or $MovementOnly -or $AimOnly -or $SpellsOnly -or $FireLightningOnly)) {
    throw 'Use -StaffReviewOnly as its own pose/material scenario.'
}
if (($Iris -or $Sodium -or $ShaderPack) -and !($Iris -and $Sodium -and $ShaderPack)) {
    throw 'Supply -Iris, -Sodium and -ShaderPack together.'
}
$shaderName = ''
if ($ShaderPack) {
    $shaderName = [IO.Path]::GetFileName($ShaderPack)
    if ($shaderName -notmatch '^[a-zA-Z0-9 ._+()-]+\.zip$') { throw 'Use a shader ZIP with a simple file name.' }
}
$project = Split-Path -Parent $PSScriptRoot
$scratch = Join-Path $env:TEMP 'frieren-verification'
# Reuse only the throwaway world of a successful integrated server probe.
$seed = Get-ChildItem -LiteralPath $scratch -Directory -Filter 'frieren-server-integrations-*' |
    Sort-Object LastWriteTime -Descending | Where-Object {
        $log = Join-Path $_.FullName 'logs\latest.log'
        (Test-Path -LiteralPath (Join-Path $_.FullName 'verification-world\level.dat')) -and
        (Test-Path -LiteralPath $log) -and
        (Select-String -LiteralPath $log -SimpleMatch 'STAFF_RUNTIME_PASS:' -Quiet) -and
        (Select-String -LiteralPath $log -SimpleMatch 'DEFENSE_RUNTIME_PASS:' -Quiet) -and
        (Select-String -LiteralPath $log -SimpleMatch 'All dimensions are saved' -Quiet)
    } | Select-Object -First 1
if (!$seed) { throw 'First run verify_server.ps1 -WithIntegrations.' }
$run = Join-Path $scratch ('frieren-client-' + (Get-Date -Format 'yyyyMMdd-HHmmss-fff'))
New-Item -ItemType Directory -Path $run | Out-Null
foreach ($sub in 'saves','config\frieren\staff','screenshots','mods','resourcepacks') {
    New-Item -ItemType Directory -Path (Join-Path $run $sub) -Force | Out-Null
}
Copy-Item -LiteralPath (Join-Path $seed.FullName 'verification-world') -Destination (Join-Path $run 'saves') -Recurse
if ($BriefcasePack) {
    New-Item -ItemType Directory -Path "$run\config\frieren\packs" | Out-Null
    Copy-Item -LiteralPath $BriefcasePack -Destination "$run\config\frieren\packs\Briefcase_Bundle_backport.zip"
}
if ($PlayerSkin) {
    Copy-Item -LiteralPath $PlayerSkin -Destination (Join-Path $run 'preview-player.png')
}
foreach ($addon in @($FreshPlayer,$FreshTouch)) {
    if ($addon) { Copy-Item -LiteralPath $addon -Destination (Join-Path $run 'mods') }
}
foreach ($addon in @($EntityModelFeatures,$EntityTextureFeatures,$Iris,$Sodium)) {
    if ($addon) { Copy-Item -LiteralPath $addon -Destination (Join-Path $run 'mods') }
}
foreach ($addon in $ExtraMods) {
    if ([IO.Path]::GetExtension($addon) -ne '.jar') { throw 'Expected a mod JAR' }
    [IO.File]::Copy($addon,(Join-Path "$run\mods" ([IO.Path]::GetFileName($addon))),$false)
}
if ($ShaderPack) {
    $packs = New-Item -ItemType Directory -Path (Join-Path $run 'shaderpacks')
    Copy-Item -LiteralPath $ShaderPack -Destination $packs.FullName
    [IO.File]::WriteAllText((Join-Path $run 'config\iris.properties'), "enableShaders=true`nshaderPack=$shaderName`n", [Text.Encoding]::ASCII)
}
foreach ($pack in @($FreshAnimations,$FreshPlayerPack)) {
    if ($pack) { Copy-Item -LiteralPath $pack -Destination (Join-Path $run 'resourcepacks') }
}
foreach ($name in 'frieren.png','staff_render.json','staff\staff.json','staff\staff.png') {
    $rel = "config\frieren\$name"
    if (Test-Path -LiteralPath (Join-Path $Minecraft $rel)) {
        Copy-Item -LiteralPath (Join-Path $Minecraft $rel) -Destination (Join-Path $run $rel)
    }
}
Get-ChildItem -LiteralPath (Join-Path $seed.FullName 'mods') -Filter '*.jar' |
    Where-Object { $_.Name -match '^(curios-|geckolib-|irons_lib-|irons_spellbooks-|frierenvoid-|player-animation-lib-)' } |
    Copy-Item -Destination (Join-Path $run 'mods')
$options = @'
version:3955
onboardAccessibility:false
pauseOnLostFocus:false
tutorialStep:none
soundCategory_master:0.0
renderDistance:4
simulationDistance:5
maxFps:45
enableVsync:false
guiScale:2
'@
$resourcePacks = @('vanilla')
if ($StaffReviewOnly) { $options += [Environment]::NewLine + 'lang:ru_ru' }
if ($Benchmark) {
    $options = $options.Replace('renderDistance:4','renderDistance:12').Replace('simulationDistance:5','simulationDistance:12').Replace('maxFps:45','maxFps:260')
}
if ($FreshAnimations) { $resourcePacks += 'file/' + [IO.Path]::GetFileName($FreshAnimations) }
if ($FreshPlayerPack) { $resourcePacks += 'file/' + [IO.Path]::GetFileName($FreshPlayerPack) }
if ($resourcePacks.Count -gt 1) {
    $options += "`r`nresourcePacks:" + ($resourcePacks | ConvertTo-Json -Compress) + "`r`nincompatibleResourcePacks:[]"
}
[IO.File]::WriteAllText((Join-Path $run 'options.txt'), $options + "`r`n", [Text.UTF8Encoding]::new($false))
$dir = $run.Replace('\','/').Replace("'", "\'")
$src = $PSScriptRoot.Replace('\','/').Replace("'", "\'")
$atlasReference = (Join-Path (Split-Path -Parent $PSScriptRoot) 'src\main\resources\assets\frieren\textures\entity\frieren_atlas.png').Replace('\','/').Replace("'", "\'")
if ($CompanionSkin) {
    Copy-Item -LiteralPath $CompanionSkin -Destination "$run\config\frieren\frieren.png" -Force
    Copy-Item -LiteralPath $CompanionAtlas -Destination "$run\expected-atlas.png"
    $atlasReference = "$dir/expected-atlas.png"
}
$previewFlag = $PreviewOnly.IsPresent.ToString().ToLowerInvariant()
$movementFlag = $MovementOnly.IsPresent.ToString().ToLowerInvariant()
$aimFlag = $AimOnly.IsPresent.ToString().ToLowerInvariant()
$benchmarkFlag = $Benchmark.IsPresent.ToString().ToLowerInvariant()
$spellsFlag = $SpellsOnly.IsPresent.ToString().ToLowerInvariant()
$fireLightningFlag = $FireLightningOnly.IsPresent.ToString().ToLowerInvariant()
$staffReviewFlag = $StaffReviewOnly.IsPresent.ToString().ToLowerInvariant()
$init = Join-Path $run 'verify.gradle'
$scriptText = @"
allprojects {
    afterEvaluate {
        def smoke = sourceSets.create('clientSmoke') {
            java.srcDir('$src')
            java.include('StaffClientSmoke.java')
            compileClasspath += sourceSets.main.output + sourceSets.main.compileClasspath
            runtimeClasspath += sourceSets.main.output + sourceSets.main.compileClasspath
        }
        neoForge.mods.named('frieren') { sourceSet(smoke) }
        neoForge.runs.named('client') {
            gameDirectory.set(file('$dir'))
            programArguments.addAll '--quickPlaySingleplayer', 'verification-world', '--width', '1120', '--height', '700'
            systemProperty 'frieren.clientSmoke', '$dir'
            systemProperty 'frieren.expectedShader', '$shaderName'
            systemProperty 'frieren.previewOnly', '$previewFlag'
            systemProperty 'frieren.movementOnly', '$movementFlag'
            systemProperty 'frieren.aimOnly', '$aimFlag'
            systemProperty 'frieren.benchmark', '$benchmarkFlag'
            systemProperty 'frieren.spellsOnly', '$spellsFlag'
            systemProperty 'frieren.fireLightningOnly', '$fireLightningFlag'
            systemProperty 'frieren.staffReviewOnly', '$staffReviewFlag'
            systemProperty 'frieren.modelSkinReference', '$dir/config/frieren/frieren.png'
            systemProperty 'frieren.modelAtlasReference', '$atlasReference'
        }
        tasks.named('runClient') {
            gameDirectory.set(file('$dir'))
            maxHeapSize = '2304m'
            timeout = java.time.Duration.ofMinutes(6)
        }
    }
}
"@
[IO.File]::WriteAllText($init, $scriptText, [Text.UTF8Encoding]::new($false))
Write-Output "Isolated client: $run"
$extra = @()
if ($Offline) { $extra += '--offline' }
Push-Location $project
try {
    $ErrorActionPreference = 'Continue'
    & '.\gradlew.bat' runClient @extra --console=plain -I $init 2>&1 |
        Tee-Object -FilePath (Join-Path $run 'gradle-run.log') |
        Select-String 'JUMP_PASS|MOVEMENT_PASS|SHADER_PASS|SHIFT_FRAME|SHIFT_PASS|COMPANION_WORK_PASS|WALK_RANGE|CLIENT_AUTO_CONFIRM|CLIENT_PROBE|CLIENT_PREVIEW_PASS|CLIENT_PASS|CLIENT_FAIL|SCROLLS_PASS|TELEPORT_CLIENT_PASS|FLOWERS_FX_PASS|MIKHEIT_STAFF_PASS|JUDRADJIM_STAFF_PASS|VOLLZANBEL_STAFF_PASS|DETOX_STAFF_PASS|DIAGNOSIS_STAFF_PASS|SORGANEIL_STAFF_PASS|REELSEIDEN_STAFF_PASS|ELF_\w+_PASS|Companion Fresh|Honeycomb ward|error:|^Caused by:|^FAILURE:|^BUILD |^\* What went wrong:|^> (?!Task)|^Execution failed|^Could not|^Exception in thread|/FATAL|[Mm]ixin apply failed'
    $result = $LASTEXITCODE
    $ErrorActionPreference = 'Stop'
} finally { Pop-Location }
if ($StaffReviewOnly) {
    $marker = 'STAFF_REVIEW_PASS:'
} elseif ($FireLightningOnly) {
    $marker = 'FIRE_LIGHTNING_CLIENT_PASS:'
} elseif ($Benchmark) {
    $marker = 'BENCH_PASS:'
} elseif ($AimOnly) {
    $marker = 'RENDER_AIM_PASS: 4 casts'
} elseif ($MovementOnly) {
    $marker = 'MOVEMENT_PASS:'
} elseif ($PreviewOnly) {
    $marker = 'CLIENT_PREVIEW_PASS:'
} else {
    $marker = if ($SpellsOnly) { 'SPELLS_CLIENT_PASS:' } else { ']: CLIENT_PASS:' }
}
if ($result -ne 0 -or !(Select-String -LiteralPath (Join-Path $run 'logs\latest.log') -SimpleMatch $marker -Quiet)) {
    throw "Client probe did not pass. See $run\gradle-run.log"
}
if ($StaffReviewOnly) {
    foreach ($frame in 'companion-nameplate','companion-side','player-fp-idle','player-tp-idle-right','player-tp-idle-left','player-fp-aim','player-tp-aim-right','player-tp-aim-left','companion-aim-side') {
        if (!(Test-Path -LiteralPath "$run\screenshots\staff-review-$frame.png")) { throw "Missing staff review frame $frame" }
    }
    Select-String -LiteralPath "$run\logs\latest.log" -Pattern 'STAFF_REVIEW_FRAME|STAFF_REVIEW_PASS' | ForEach-Object Line
    Write-Output "Staff pose/material frames: $run\screenshots"
    return
}
if ($FireLightningOnly) {
    foreach ($required in 'JUDRADJIM_STAFF_PASS:', 'VOLLZANBEL_STAFF_PASS:') {
        if (!(Select-String -LiteralPath "$run\logs\latest.log" -SimpleMatch $required -Quiet)) {
            throw "Missing focused spell result $required"
        }
    }
    foreach ($frame in 'judradjim-fan', 'judradjim-profile', 'vollzanbel-torrent', 'vollzanbel-cone') {
        if (!(Test-Path -LiteralPath "$run\screenshots\$frame.png")) { throw "Missing spell frame $frame" }
    }
    Select-String -LiteralPath "$run\logs\latest.log" -Pattern 'JUDRADJIM_STAFF_PASS|VOLLZANBEL_STAFF_PASS|FIRE_LIGHTNING_CLIENT_PASS' | ForEach-Object Line
    Write-Output "Fire and lightning frames: $run\screenshots"
    return
}
if ($Benchmark) {
    Select-String -LiteralPath "$run\logs\latest.log" -Pattern 'BENCH_' | ForEach-Object Line
    return
}
if ($AimOnly) {
    Select-String -LiteralPath "$run\logs\latest.log" -Pattern 'RENDER_AIM' | ForEach-Object Line
    Write-Output "Client frames: $run\screenshots"
    return
}
if ($MovementOnly) {
    Write-Output "Movement frames: $run\screenshots"
    return
}
if (!$PreviewOnly -and !$SpellsOnly -and !(Select-String -LiteralPath (Join-Path $run 'logs\latest.log') -SimpleMatch 'Honeycomb ward:' -Quiet)) {
    throw 'The new ward renderer did not run.'
}
if (!$PreviewOnly -and !(Select-String -LiteralPath (Join-Path $run 'logs\latest.log') -SimpleMatch 'SORGANEIL_STAFF_PASS:' -Quiet)) {
    throw 'The Sorganeil staff cast or mob visual check did not run.'
}
if (!$PreviewOnly -and !(Select-String -LiteralPath (Join-Path $run 'logs\latest.log') -SimpleMatch 'REELSEIDEN_STAFF_PASS:' -Quiet)) {
    throw 'The Reelseiden staff cast or cut visual check did not run.'
}
if (!$PreviewOnly -and !(Select-String -LiteralPath (Join-Path $run 'logs\latest.log') -SimpleMatch 'JUDRADJIM_STAFF_PASS:' -Quiet)) {
    throw 'The Judradjim staff cast or lightning visual check did not run.'
}
if (!$PreviewOnly -and !(Select-String -LiteralPath (Join-Path $run 'logs\latest.log') -SimpleMatch 'VOLLZANBEL_STAFF_PASS:' -Quiet)) {
    throw 'The Vollzanbel staff cast, scaled cone or hellfire visual check did not run.'
}
if (!$PreviewOnly -and !(Select-String -LiteralPath (Join-Path $run 'logs\latest.log') -SimpleMatch 'DETOX_STAFF_PASS:' -Quiet)) {
    throw 'The Detoxification staff cast, mint aura or radius check did not run.'
}
if (!$PreviewOnly -and !(Select-String -LiteralPath (Join-Path $run 'logs\latest.log') -SimpleMatch 'DIAGNOSIS_STAFF_PASS:' -Quiet)) {
    throw 'The Diagnosis staff reading, label or orb check did not run.'
}
if (!$PreviewOnly -and !(Select-String -LiteralPath (Join-Path $run 'logs\latest.log') -SimpleMatch 'SHARP_WIRE_STAFF_PASS:' -Quiet)) {
    throw 'The Sharp Wire staff cast, thread or coil check did not run.'
}
if (!$PreviewOnly -and !(Select-String -LiteralPath (Join-Path $run 'logs\latest.log') -SimpleMatch 'IDENTIFY_POISON_STAFF_PASS:' -Quiet)) {
    throw 'The Identify Poison staff cast, glow or droplet check did not run.'
}
if (!$PreviewOnly -and !(Select-String -LiteralPath (Join-Path $run 'logs\latest.log') -SimpleMatch 'THREE_SPEARS_STAFF_PASS:' -Quiet)) {
    throw 'The Three Spears staff cast, spear or burst check did not run.'
}
if (!$PreviewOnly -and !(Select-String -LiteralPath (Join-Path $run 'logs\latest.log') -SimpleMatch 'NEPHTYR_STAFF_PASS:' -Quiet)) {
    throw 'The Nephtyr staff cast, swarm or shatter check did not run.'
}
if (!$PreviewOnly -and !(Select-String -LiteralPath (Join-Path $run 'logs\latest.log') -SimpleMatch 'ZOLTRAAK_STAFF_PASS:' -Quiet)) {
    throw "Own Zoltraak check did not pass; see $log"
}
if (!$PreviewOnly -and !(Select-String -LiteralPath (Join-Path $run 'logs\latest.log') -SimpleMatch 'DEFENSE_STAFF_PASS:' -Quiet)) {
    throw "Own defensive magic check did not pass; see $log"
}
if (!$PreviewOnly -and !(Select-String -LiteralPath (Join-Path $run 'logs\latest.log') -SimpleMatch 'MANA_HUD_PASS:' -Quiet)) {
    throw "Own mana HUD check did not pass; see $log"
}
if (!$PreviewOnly -and !(Select-String -LiteralPath (Join-Path $run 'logs\latest.log') -SimpleMatch 'CATASTRAVIA_STAFF_PASS:' -Quiet)) {
    throw 'The Catastravia staff cast, star ring or burst check did not run.'
}
if (!$PreviewOnly -and !(Select-String -LiteralPath (Join-Path $run 'logs\latest.log') -SimpleMatch 'MIKHEIT_STAFF_PASS:' -Quiet)) {
    throw 'The Mikheit staff cast or seal visual check did not run.'
}
if (!$PreviewOnly -and !$SpellsOnly -and !(Select-String -LiteralPath (Join-Path $run 'logs\latest.log') -SimpleMatch 'FLOWERS_FX_PASS:' -Quiet)) {
    throw 'The flower field wave and petal visual check did not run.'
}
if (!$PreviewOnly -and !$SpellsOnly -and !(Select-String -LiteralPath (Join-Path $run 'logs\latest.log') -SimpleMatch 'TELEPORT_CLIENT_PASS:' -Quiet)) {
    throw 'The teleport seal visual check did not run.'
}
Write-Output "Client frames: $run\screenshots"
if (!$SpellsOnly -and !(Select-String -LiteralPath "$run\logs\latest.log" -SimpleMatch 'COMPANION_WORK_PASS:' -Quiet)) { throw 'Missing chest and rescue verification' }
if (!(Select-String -LiteralPath "$run\logs\latest.log" -SimpleMatch 'MIMIC_PASS:' -Quiet)) { throw 'Missing mimic, player escape and creative tab verification' }
if ($PreviewOnly -and !(Test-Path -LiteralPath (Join-Path $run 'screenshots\stand.png'))) { throw 'Missing Minecraft stand render.' }
if ($FreshPlayer -and !(Select-String -LiteralPath "$run\logs\latest.log" -SimpleMatch 'Companion Fresh Player Port: active' -Quiet)) { throw 'Missing companion Fresh layer' }
if ($FreshTouch -and !(Select-String -LiteralPath "$run\logs\latest.log" -SimpleMatch 'Companion Fresh Touch: foot grounding active' -Quiet)) { throw 'Missing foot grounding' }
if ($BriefcasePack -and !(Select-String -LiteralPath "$run\logs\latest.log" -SimpleMatch 'SUITCASE_CLIENT_PASS:' -Quiet)) { throw 'Missing briefcase integration' }
if ($BriefcasePack -and !(Select-String -LiteralPath "$run\logs\latest.log" -SimpleMatch 'SUITCASE_CAST_PASS:' -Quiet)) { throw 'Missing offhand cast verification' }
if ($FreshAnimations -and $FreshPlayerPack -and $EntityModelFeatures -and $EntityTextureFeatures -and
    !(Select-String -LiteralPath "$run\logs\latest.log" -SimpleMatch 'Companion Fresh Animations EMF: active' -Quiet)) {
    throw 'Fresh Animations EMF did not animate the companion model.'
}
