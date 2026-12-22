param([switch]$Rapida)

$ErrorActionPreference = 'Continue'

if (-not $env:GRADLE_USER_HOME) {
    Write-Output "ERROR: falta la variable de entorno GRADLE_USER_HOME (carpeta de cache y configuracion de Gradle)."
    exit 1
}

if (-not $env:ANDROID_HOME -or -not (Test-Path -LiteralPath $env:ANDROID_HOME -PathType Container)) {
    Write-Output "ERROR: falta la variable de entorno ANDROID_HOME o no es una carpeta existente (SDK de Android; actual: '$env:ANDROID_HOME')."
    exit 1
}

$repoRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$buildDir = Join-Path $repoRoot 'build'
if (-not (Test-Path $buildDir)) {
    New-Item -ItemType Directory -Path $buildDir -Force | Out-Null
}
$logPath = Join-Path $buildDir 'verificar.log'

$tareas = if ($Rapida) { 'assembleRelease' } else { 'assembleDebug lintDebug testDebugUnitTest' }

Push-Location $repoRoot
try {
    & cmd.exe /c ".\gradlew.bat $tareas --console=plain --quiet > build\verificar.log 2>&1"
    $exitCode = $LASTEXITCODE
} finally {
    Pop-Location
}

if ($exitCode -eq 0) {
    Write-Output 'OK'
    if ($Rapida) {
        $apk = Get-ChildItem -Path (Join-Path $repoRoot 'app\build\outputs\apk\release') -Filter '*.apk' | Select-Object -First 1
        if ($apk) {
            Write-Output ("{0} ({1:N1} MB)" -f $apk.FullName, ($apk.Length / 1MB))
        }
    }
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
