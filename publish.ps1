param([string]$Repo = 'Eastman1734/Roulette', [ValidateSet('public', 'private')][string]$Visibility = 'public')
. "$PSScriptRoot\tools\common.ps1"
Set-Location $PSScriptRoot
$null = Set-BuildEnv
.\gradlew.bat :app:assembleDebug
if ($LASTEXITCODE -ne 0) { throw 'Build failed, nothing was pushed' }
if (-not (Test-Path .git)) { git init -b main }
git add -A
git update-index --chmod=+x gradlew
git diff --cached --quiet
if ($LASTEXITCODE -ne 0) {
    git commit -m "Roulette for Wear OS: visual and performance probe"
    if ($LASTEXITCODE -ne 0) { throw 'git commit failed' }
}
if (Get-Command gh -ErrorAction SilentlyContinue) {
    gh repo create $Repo "--$Visibility" --source . --remote origin --push
} else {
    Read-Host "Create an EMPTY repository $Repo at https://github.com/new, then press Enter"
    git remote add origin "https://github.com/$Repo.git"
    git push -u origin main
}
if ($LASTEXITCODE -ne 0) { throw 'Push failed' }
