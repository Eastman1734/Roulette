function Invoke-Native {
    param([string]$Exe, [string[]]$Arguments = @())
    $old = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        $out  = & $Exe @Arguments 2>&1 | ForEach-Object { $_.ToString() }
        $code = $LASTEXITCODE
    } finally { $ErrorActionPreference = $old }
    [pscustomobject]@{ Output = @($out); ExitCode = $code }
}

function Get-JavaMajor {
    param([string]$JavaExe)
    $r = Invoke-Native $JavaExe @('-version')
    $line = $r.Output | Where-Object { $_ -match 'version "' } | Select-Object -First 1
    if ($line -and $line -match 'version "(\d+)(?:\.(\d+))?') {
        $major = [int]$Matches[1]
        if ($major -eq 1 -and $Matches[2]) { $major = [int]$Matches[2] }
        return $major
    }
    return 0
}

function Find-Jdk {
    $cands = New-Object System.Collections.Generic.List[string]
    if ($env:JAVA_HOME) { $cands.Add($env:JAVA_HOME) }
    $bases = @($env:ProgramFiles, ${env:ProgramFiles(x86)})
    if ($env:LOCALAPPDATA) { $bases += (Join-Path $env:LOCALAPPDATA 'Programs') }
    foreach ($b in $bases) {
        if (-not $b) { continue }
        foreach ($rel in @('Android\Android Studio\jbr', 'Android Studio\jbr', 'Android\Android Studio\jre')) { $cands.Add((Join-Path $b $rel)) }
    }
    if ($env:LOCALAPPDATA) {
        $tb = Join-Path $env:LOCALAPPDATA 'JetBrains\Toolbox\apps'
        if (Test-Path $tb) {
            Get-ChildItem $tb -Recurse -Directory -Filter 'jbr' -Depth 5 -ErrorAction SilentlyContinue | ForEach-Object { $cands.Add($_.FullName) }
        }
    }
    $jc = Get-Command java -ErrorAction SilentlyContinue
    if ($jc -and $jc.Source) { $cands.Add((Split-Path -Parent (Split-Path -Parent $jc.Source))) }

    foreach ($c in $cands) {
        $exe = Join-Path $c 'bin\java.exe'
        if (-not (Test-Path $exe)) { $exe = Join-Path $c 'bin/java' }
        if (Test-Path $exe) {
            $v = Get-JavaMajor $exe
            if ($v -ge 17) { return [pscustomobject]@{ Home = $c; Exe = $exe; Major = $v } }
        }
    }
    return $null
}

function Find-AndroidSdk {
    $c = @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT)
    if ($env:LOCALAPPDATA) { $c += (Join-Path $env:LOCALAPPDATA 'Android\Sdk') }
    foreach ($p in $c) {
        if ($p -and (Test-Path $p) -and ((Test-Path (Join-Path $p 'platform-tools')) -or (Test-Path (Join-Path $p 'platforms')))) { return $p }
    }
    return $null
}

function Find-Adb {
    param([string]$Sdk)
    if ($Sdk) {
        foreach ($rel in @('platform-tools\adb.exe', 'platform-tools/adb')) {
            $a = Join-Path $Sdk $rel
            if (Test-Path $a) { return $a }
        }
    }
    $cmd = Get-Command adb -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    return $null
}

function Set-BuildEnv {
    $jdk = Find-Jdk; if (-not $jdk) { throw 'JDK 17+ not found' }
    $sdk = Find-AndroidSdk; if (-not $sdk) { throw 'Android SDK not found' }
    $env:JAVA_HOME = $jdk.Home; $env:ANDROID_HOME = $sdk; $env:ANDROID_SDK_ROOT = $sdk
    return $sdk
}
