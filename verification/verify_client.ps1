param(
    [string]$Minecraft = "$env:APPDATA\.minecraft",
    [string]$PlayerSkin,
    [string]$FreshPlayer,
    [string]$FreshTouch,
    [string]$EntityModelFeatures,
    [string]$EntityTextureFeatures,
    [string]$FreshAnimations,
    [string]$FreshPlayerPack,
    [switch]$PreviewOnly,
    [switch]$Offline
)
$ErrorActionPreference = 'Stop'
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
if ($PlayerSkin) {
    Copy-Item -LiteralPath $PlayerSkin -Destination (Join-Path $run 'preview-player.png')
}
foreach ($addon in @($FreshPlayer,$FreshTouch)) {
    if ($addon) { Copy-Item -LiteralPath $addon -Destination (Join-Path $run 'mods') }
}
foreach ($addon in @($EntityModelFeatures,$EntityTextureFeatures)) {
    if ($addon) { Copy-Item -LiteralPath $addon -Destination (Join-Path $run 'mods') }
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
if ($FreshAnimations) { $resourcePacks += 'file/' + [IO.Path]::GetFileName($FreshAnimations) }
if ($FreshPlayerPack) { $resourcePacks += 'file/' + [IO.Path]::GetFileName($FreshPlayerPack) }
if ($resourcePacks.Count -gt 1) {
    $options += "`r`nresourcePacks:" + ($resourcePacks | ConvertTo-Json -Compress) + "`r`nincompatibleResourcePacks:[]"
}
[IO.File]::WriteAllText((Join-Path $run 'options.txt'), $options + "`r`n", [Text.UTF8Encoding]::new($false))
$dir = $run.Replace('\','/').Replace("'", "\'")
$src = $PSScriptRoot.Replace('\','/').Replace("'", "\'")
$atlasReference = (Join-Path (Split-Path -Parent $PSScriptRoot) 'src\main\resources\assets\frieren\textures\entity\frieren_atlas.png').Replace('\','/').Replace("'", "\'")
$previewFlag = $PreviewOnly.IsPresent.ToString().ToLowerInvariant()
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
            systemProperty 'frieren.previewOnly', '$previewFlag'
            systemProperty 'frieren.modelSkinReference', '$dir/config/frieren/frieren.png'
            systemProperty 'frieren.modelAtlasReference', '$atlasReference'
        }
        tasks.named('runClient') {
            gameDirectory.set(file('$dir'))
            maxHeapSize = '2304m'
            timeout = java.time.Duration.ofMinutes(4)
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
        Select-String 'COMPANION_WORK_PASS|WALK_RANGE|CLIENT_AUTO_CONFIRM|CLIENT_PROBE|CLIENT_PREVIEW_PASS|CLIENT_PASS|CLIENT_FAIL|SCROLLS_PASS|ELF_\w+_PASS|Companion Fresh|Honeycomb ward|error:|^Caused by:|^FAILURE:|^BUILD |^\* What went wrong:|^> (?!Task)|^Execution failed|^Could not|^Exception in thread|/FATAL|[Mm]ixin apply failed'
    $result = $LASTEXITCODE
    $ErrorActionPreference = 'Stop'
} finally { Pop-Location }
if ($PreviewOnly) {
    $marker = 'CLIENT_PREVIEW_PASS:'
} else {
    $marker = 'CLIENT_PASS:'
}
if ($result -ne 0 -or !(Select-String -LiteralPath (Join-Path $run 'logs\latest.log') -SimpleMatch $marker -Quiet)) {
    throw "Client probe did not pass. See $run\gradle-run.log"
}
if (!$PreviewOnly -and !(Select-String -LiteralPath (Join-Path $run 'logs\latest.log') -SimpleMatch 'Honeycomb ward:' -Quiet)) {
    throw 'The new ward renderer did not run.'
}
Write-Output "Client frames: $run\screenshots"
if (!(Select-String -LiteralPath "$run\logs\latest.log" -SimpleMatch 'COMPANION_WORK_PASS:' -Quiet)) { throw 'Missing chest, furnace and rescue verification' }
if (!(Select-String -LiteralPath "$run\logs\latest.log" -SimpleMatch 'MIMIC_PASS:' -Quiet)) { throw 'Missing mimic, player escape and creative tab verification' }
if ($PreviewOnly -and !(Test-Path -LiteralPath (Join-Path $run 'screenshots\stand.png'))) { throw 'Missing Minecraft stand render.' }
if ($FreshPlayer -and !(Select-String -LiteralPath "$run\logs\latest.log" -SimpleMatch 'Companion Fresh Player Port: active' -Quiet)) { throw 'Missing companion Fresh layer' }
if ($FreshTouch -and !(Select-String -LiteralPath "$run\logs\latest.log" -SimpleMatch 'Companion Fresh Touch: foot grounding active' -Quiet)) { throw 'Missing foot grounding' }
if ($FreshAnimations -and $FreshPlayerPack -and $EntityModelFeatures -and $EntityTextureFeatures -and
    !(Select-String -LiteralPath "$run\logs\latest.log" -SimpleMatch 'Companion Fresh Animations EMF: active' -Quiet)) {
    throw 'Fresh Animations EMF did not animate the companion model.'
}
