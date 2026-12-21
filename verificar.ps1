$ErrorActionPreference = 'Continue'

if (-not $env:GRADLE_USER_HOME -or ($env:GRADLE_USER_HOME -notmatch '^[Ee]:\\')) {
    Write-Output "ERROR: GRADLE_USER_HOME debe apuntar a E:\ (actual: '$env:GRADLE_USER_HOME')"
    exit 1
}

if (-not $env:ANDROID_HOME -or ($env:ANDROID_HOME -notmatch '^[Ee]:\\')) {
    Write-Output "ERROR: ANDROID_HOME debe apuntar a E:\ (actual: '$env:ANDROID_HOME')"
    exit 1
}

$repoRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$buildDir = Join-Path $repoRoot 'build'
if (-not (Test-Path $buildDir)) {
    New-Item -ItemType Directory -Path $buildDir -Force | Out-Null
}
$logPath = Join-Path $buildDir 'verificar.log'

Push-Location $repoRoot
try {
    & cmd.exe /c '.\gradlew.bat assembleDebug lintDebug testDebugUnitTest --console=plain --quiet > build\verificar.log 2>&1'
    $exitCode = $LASTEXITCODE
} finally {
    Pop-Location
}

if ($exitCode -eq 0) {
    Write-Output 'OK'
    exit 0
}

Write-Output 'FALLO'
if (Test-Path $logPath) {
    $pattern = '(?i)(\be:|error|\bFAILED\b|What went wrong|\.kt:|\.xml:)'
    $relevant = Get-Content -Path $logPath | Where-Object { $_ -match $pattern } | Select-Object -First 30
    if ($relevant) {
        $relevant | ForEach-Object { Write-Output $_ }
    } else {
        Get-Content -Path $logPath | Select-Object -Last 30 | ForEach-Object { Write-Output $_ }
    }
}
Write-Output "Log completo: $logPath"
exit 1
