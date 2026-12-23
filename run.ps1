param([string]$Pair, [string]$Code, [Parameter(Mandatory)][string]$Connect)
. "$PSScriptRoot\tools\common.ps1"
$adb = Find-Adb (Set-BuildEnv)
Set-Location $PSScriptRoot
.\gradlew.bat :app:assembleDebug
if ($LASTEXITCODE -ne 0) { throw 'Build failed' }
if ($Pair) { & $adb pair $Pair $Code }
& $adb connect $Connect
& $adb -s $Connect install -r app\build\outputs\apk\debug\app-debug.apk
& $adb -s $Connect shell am start -n dev.roulette.watch/.MainActivity
