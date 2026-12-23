# Builds the APK, pushes the sources and publishes a GitHub release.
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\tools\common.ps1"
$null = Set-BuildEnv
Set-Location $PSScriptRoot
.\gradlew.bat :app:assembleRelease
if ($LASTEXITCODE -ne 0) { throw 'Build failed' }
Copy-Item app\build\outputs\apk\release\app-release.apk Roulette-1.0.apk -Force
git add -A
git diff --cached --quiet
if ($LASTEXITCODE -ne 0) { git commit -m 'Release 1.0: baked rendering, idle power saving' }
git push
if ($LASTEXITCODE -ne 0) { throw 'Push failed' }
gh release create v1.0 Roulette-1.0.apk --title 'Roulette 1.0' --notes 'European roulette for Wear OS. Swipe to spin the wheel, tap to throw the ball. 3D ball physics, haptics. Install: adb install -r Roulette-1.0.apk'
