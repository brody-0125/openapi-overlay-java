#requires -Version 7.0
<# Verify a public release using the tag from this checkout, including annotated tags. #>
[CmdletBinding()]
param(
    [Parameter(Mandatory)]
    [ValidatePattern('^[A-Za-z0-9][A-Za-z0-9._-]*$')]
    [string]$Tag,
    [string]$Report = (Join-Path $PSScriptRoot '../.matrix-results/release')
)
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
$root = (Resolve-Path "$PSScriptRoot/..").Path
$commit = git -C $root rev-parse --verify "refs/tags/$Tag^{commit}"
if ($LASTEXITCODE -ne 0) { throw "Fetch tag $Tag before verifying the release." }
if ($env:GITHUB_EVENT_NAME -eq 'push' -and (git -C $root rev-parse HEAD) -cne $commit) {
    throw "The checked-out commit differs from tag $Tag"
}

$results = (New-Item -ItemType Directory -Force -Path $Report).FullName
$base = 'https://jitpack.io/com/github/brody-0125/openapi-overlay-java'
$api = "https://jitpack.io/api/builds/com.github.brody-0125/openapi-overlay-java/$Tag"
$pom = "$base/overlay-core/$Tag/overlay-core-$Tag.pom"
$log = Join-Path $results 'build.log'

# A request for an artifact starts the JitPack build. Tag discovery can temporarily return 404.
$deadline = [DateTime]::UtcNow.AddMinutes(15)
do {
    $state = $null
    try {
        $null = Invoke-WebRequest $pom -TimeoutSec 90 -SkipHttpErrorCheck
        $state = Invoke-RestMethod $api -TimeoutSec 30
    } catch {
        Write-Warning "Waiting for JitPack on $Tag. $($_.Exception.Message)"
    }
    if ($state) {
        $state | ConvertTo-Json -Depth 8 | Set-Content "$results/build.json" -Encoding utf8
        Write-Host "JitPack $Tag status=$($state.status) commit=$($state.commit)"
        if ($state.status -eq 'ok') { break }
        if ($state.status -in 'error','failed') { throw "JitPack failed. See $base/$Tag/build.log" }
    }
    if ([DateTime]::UtcNow -ge $deadline) { throw "Timed out waiting for $api" }
    Start-Sleep -Seconds 15
} while ($true)

if (!$state.isTag -or $state.private -or $state.version -cne $Tag -or $state.commit -cne $commit) {
    throw "Expected public tag $Tag at $commit. Check $api"
}
Invoke-WebRequest "$base/$Tag/build.log" -OutFile $log -TimeoutSec 90 -MaximumRetryCount 3 -RetryIntervalSec 10
$hashes = @{}
foreach ($line in Get-Content -LiteralPath $log) {
    if ($line -match '^([0-9a-f]{64})\s+overlay-[^/]+/build/libs/([^/]+\.jar)$') {
        $hashes[$Matches[2]] = $Matches[1]
    }
}
if ($hashes.Count -ne 14) { throw "Expected 14 JAR checksums in $base/$Tag/build.log" }

$modules = @($hashes.Keys | Where-Object { $_.EndsWith("-$Tag.jar") } |
    ForEach-Object { $_.Substring(0, $_.Length - "-$Tag.jar".Length) })
if (!$state.modules -or (Compare-Object $modules $state.modules -CaseSensitive)) {
    throw "JitPack did not publish the expected modules for $Tag"
}
& "$PSScriptRoot/verify-matrix.ps1" -Source JitPack -Suite Latest -Version $Tag -Report $results -BuildChecksums $hashes
Write-Host "Verified 7 modules, 14 JAR checksums and 7 POMs at $commit."
if ($env:GITHUB_STEP_SUMMARY) {
    "Verified 7 modules for **$Tag** at $commit. [JitPack build log]($base/$Tag/build.log)" |
        Add-Content -LiteralPath $env:GITHUB_STEP_SUMMARY
}
