param([string[]]$Tasks = @('assembleDebug', 'testDebugUnitTest', 'lintDebug'))
$ErrorActionPreference = 'Stop'
$configPath = Join-Path $PSScriptRoot '.gradle/config.properties'
if (Test-Path -LiteralPath $configPath) {
    $javaSetting = Get-Content -LiteralPath $configPath | Where-Object { $_ -match '^java\.home=' } | Select-Object -First 1
    if ($javaSetting) { $env:JAVA_HOME = $javaSetting.Substring('java.home='.Length) }
}
if (-not $env:JAVA_HOME -or -not (Test-Path -LiteralPath (Join-Path $env:JAVA_HOME 'bin/java.exe'))) {
    throw 'Configure JAVA_HOME con JDK 17 o seleccione JDK 17 en Android Studio.'
}
& (Join-Path $PSScriptRoot 'gradlew.bat') -p $PSScriptRoot --no-daemon @Tasks
exit $LASTEXITCODE
