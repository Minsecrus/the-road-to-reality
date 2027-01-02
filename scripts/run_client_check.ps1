<#
.SYNOPSIS
Runs the automated client check (docs/032) invisibly and writes run/client-check/report.md.

.DESCRIPTION
1. Gradle compiles the classes and writes the launch files of the `clientCheck` run (no client is started by
   Gradle; the `runClientCheck` task itself is blocked in build.gradle).
2. The hidden-desktop launcher proves itself with its self-test.
3. The client is started with java directly, on the hidden desktop, under the cursor watchdog and a hard timeout.
4. Afterwards: no client process may be left; the log is turned into a report.

Nothing here ever creates a window on the interactive desktop. If the hidden desktop does not work the script
stops; there is no fallback to a visible window.
#>
param(
    [int]$TimeoutSeconds = 600,
    [switch]$SkipBuild,
    # Instead of the block / item / screen sheets: build the exhibition world (docs/035) and fly down its street,
    # one overview and one gallery shot per hall and a close-up of every rig.
    [switch]$Showcase,
    # Only the turning shafts and the slipping belt (docs/018): four pictures.
    [switch]$Turning,
    # Only the yards, the single line, a collision and the repair board (docs/018), and the town: its board, a fire, the works board (docs/021): fourteen pictures.
    [switch]$Yards,
    # Only what wants mending (docs/018): the repair board green and red, a fitter at work, oilers, flanges. Five pictures.
    [switch]$Care,
    # Only steel and glaze (docs/012, docs/014): the strand caster, the drop hammers, jars and tanks, sparks, and the sheet of small pieces.
    [switch]$Steel,
    # Only the water works (docs/058): treatment, gates, a lock, pumped storage, a weir asking for its wall, a flood.
    [switch]$Water,
    # Only steam and heat (docs/059): a flooded main, radiators, the accumulator, kilns, heating rods, the cooling tower.
    [switch]$Heat,
    # Only the cut-open screens of the furnaces, the boiler, the cells, the rectifying column and the reactor, and the dials of the control room.
    [switch]$Screens,
    # Instead: put that recipe viewer on the classpath and photograph every category of the mod in it.
    [ValidateSet('', 'jei', 'emi')][string]$Viewer = ''
)

$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
$gameDir = Join-Path $repo 'run\client-check'
$launcher = Join-Path $PSScriptRoot 'run_client_hidden.ps1'
$shell = (Get-Process -Id $PID).Path

function Get-ClientProcesses {
    @(Get-CimInstance Win32_Process -Filter "Name = 'java.exe' OR Name = 'javaw.exe'" |
        Where-Object { $_.CommandLine -and $_.CommandLine.Contains('clientCheckRunVmArgs') -and $_.CommandLine.Contains($repo) })
}

if (-not $SkipBuild) {
    Push-Location $repo
    try {
        & (Join-Path $repo 'gradlew.bat') createClientCheckLaunchScript "-Ptrtr.viewerRuntime=$Viewer" --console=plain -q
        if ($LASTEXITCODE -ne 0) { throw "gradle failed with exit code $LASTEXITCODE" }
    } finally { Pop-Location }
}

$script = Join-Path $repo 'build\moddev\runClientCheck.cmd'
$line = Get-Content -LiteralPath $script | Where-Object { $_ -match 'java(\.exe)?"?\s+@' } | Select-Object -First 1
if (-not $line) { throw "no java command found in $script" }
# The .cmd escapes a literal %% as %%%%.
$commandLine = $line.Trim().Replace('%%%%', '%%')

if (Get-ClientProcesses) { throw 'a client check of this worktree is already running' }

Write-Host '== launcher self-test'
$selfTest = & $shell -NoProfile -File $launcher -SelfTest
$selfTest | Write-Host
if ($LASTEXITCODE -ne 0) { throw 'the hidden-desktop self-test failed: not starting the client' }

New-Item -ItemType Directory -Force $gameDir | Out-Null
foreach ($stale in 'screenshots', 'client-check-manifest.json', 'console.log', 'report.md', 'launcher.json', 'logs\latest.log') {
    $path = Join-Path $gameDir $stale
    if (Test-Path -LiteralPath $path) { Remove-Item -LiteralPath $path -Recurse -Force -Confirm:$false }
}

# The client reads its mode from the environment, which the launcher and the client inherit.
$env:TRTR_CLIENT_CHECK_MODE = if ($Showcase) { 'showcase' } elseif ($Turning) { 'turning' } elseif ($Yards) { 'yards' } elseif ($Care) { 'care' } elseif ($Steel) { 'steel' } elseif ($Water) { 'water' } elseif ($Heat) { 'heat' } elseif ($Screens) { 'screens' } else { $Viewer }
Write-Host "== client on a hidden desktop (timeout $TimeoutSeconds s)"
$summary = & $shell -NoProfile -File $launcher -CommandLine $commandLine -WorkingDirectory $gameDir `
    -TimeoutSeconds $TimeoutSeconds -OutputFile (Join-Path $gameDir 'console.log')
$exit = $LASTEXITCODE
$summary | Set-Content -LiteralPath (Join-Path $gameDir 'launcher.json') -Encoding utf8
$summary | Write-Host

$left = Get-ClientProcesses
if ($left) {
    Write-Host "!! $($left.Count) client process(es) left; killing"
    $left | ForEach-Object { Stop-Process -Id $_.ProcessId -Force -Confirm:$false -ErrorAction SilentlyContinue }
    Start-Sleep -Seconds 2
    if (Get-ClientProcesses) { Write-Host '!! a client process survived' } else { Write-Host 'killed' }
} else {
    Write-Host 'no client process left'
}

Write-Host '== report'
& python (Join-Path $PSScriptRoot 'client_check_report.py') --launcher-exit $exit
$reportExit = $LASTEXITCODE
Write-Host "client exit code: $exit; report exit code: $reportExit"
if ($exit -ne 0) { exit $exit }
exit $reportExit
