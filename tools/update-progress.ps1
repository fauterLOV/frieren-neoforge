$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$file = Join-Path $root 'README.md'
$plan = [IO.File]::ReadAllText((Join-Path $root 'ROADMAP.md'))
$readme = [IO.File]::ReadAllText($file)
foreach ($scope in 'mod', 'pack') {
    $section = [regex]::Matches($plan, "(?s)<!-- scope:$scope -->(.*?)<!-- /scope -->")
    $pattern = "(?<=<!-- progress:$scope -->).*?(?=<!-- /progress -->)"
    if ($section.Count -ne 1 -or [regex]::Matches($readme, $pattern).Count -ne 1) {
        throw "Missing or duplicate markers: $scope"
    }
    $tasks = [regex]::Matches($section[0].Groups[1].Value, '(?m)^[ \t]*- \[([ xX])\] ')
    if (!$tasks.Count) { throw "Empty section: $scope" }
    $done = @($tasks | Where-Object { $_.Groups[1].Value -eq 'x' }).Count
    $percent = [math]::Round(100.0 * $done / $tasks.Count, [MidpointRounding]::AwayFromZero)
    $status = "**$percent%** ($done/$($tasks.Count))"
    $readme = [regex]::Replace($readme, $pattern, $status)
    Write-Output "${scope}: $status"
}
[IO.File]::WriteAllText($file, $readme, [Text.UTF8Encoding]::new($false))
