param([switch]$Offline, [switch]$DebugBuild)
$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    $task = ':app:assembleRelease'
    if ($DebugBuild) { $task = ':app:assembleDebug' }
    elseif (-not $env:BIQIYE_SIGNING_FILE -and -not (Test-Path -LiteralPath 'signing.local')) {
        throw 'Set BIQIYE_SIGNING_FILE for signed release, or use -DebugBuild.'
    }
    $buildArgs = @(':app:checkMappingTable', $task)
    if ($Offline) { $buildArgs += '--offline' }
    & .\gradlew.bat @buildArgs
    if ($LASTEXITCODE -ne 0) { throw 'Gradle build failed.' }
    if (!$DebugBuild) {
        $out = 'app/build/outputs/apk/release'
        $apk = (Get-Content "$out/output-metadata.json" -Raw | ConvertFrom-Json).elements[0]
        if ($apk.outputFile -ne 'app-release.apk') { throw 'Signed release required.' }
        New-Item -ItemType Directory -Force -Path release | Out-Null
        $dest = "release/Biqiye-$($apk.versionName).apk"
        Copy-Item -LiteralPath "$out/app-release.apk" -Destination $dest
        Get-FileHash -Algorithm SHA256 -LiteralPath $dest
    }
} finally { Pop-Location }
