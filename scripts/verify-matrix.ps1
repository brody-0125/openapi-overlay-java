#requires -Version 7.0
<#
Build the library once, then resolve it as a binary from each independent Boot consumer.
Use an isolated repository by default. Set -Repository to reuse the same Maven cache across runs.
#>
[CmdletBinding()]
param(
    [ValidateSet('Latest','Boundaries','Patches','Full')]
    [string]$Suite = 'Latest',
    [string]$Repository = (Join-Path $PSScriptRoot '../.matrix-repository'),
    [string]$Report = (Join-Path $PSScriptRoot '../.matrix-results')
)
$ErrorActionPreference = 'Stop'
$repo = (New-Item -ItemType Directory -Path $Repository -Force).FullName
$results = (New-Item -ItemType Directory -Path $Report -Force).FullName
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$wrapper = Join-Path $root 'mvnw.cmd'
$modules = ([xml](Get-Content (Join-Path $root 'pom.xml') -Raw)).project.modules.module
$version = ([xml](Get-Content (Join-Path $root 'pom.xml') -Raw)).project.version
$versions = [ordered]@{
    '4.0' = @{ Last = 10; Springdoc = '3.0.0','3.0.1','3.0.2','3.0.3' }
    '4.1' = @{ Last = 3;  Springdoc = '3.1.0','3.1.1','3.2.0','3.2.1' }
    '4.2' = @{ Last = 0;  Springdoc = '3.2.1','3.3.0' }
}

function Invoke-OverlayMaven([string]$name, [string[]]$goals) {
    $log = Join-Path $results "$name.log"
    $options = @('-B','-ntp','-l',$log,"-Dmaven.repo.local=$repo") + $goals
    if ($IsWindows) { & $wrapper @options } else { & sh ./mvnw @options }
    if ($LASTEXITCODE -ne 0) {
        if (Test-Path $log) { Get-Content $log -Tail 24 | Out-Host }
        throw "Maven failed. See $log"
    }
}

function Test-OverlayArchive([string]$path, [hashtable]$hashes) {
    $archive = [System.IO.Compression.ZipFile]::OpenRead($path)
    try {
        foreach ($name in $hashes.Keys) {
            $entry = $archive.GetEntry("BOOT-INF/lib/$name")
            if (!$entry) { throw "Missing $name in $path" }
            $stream = $entry.Open()
            try { $actual = (Get-FileHash -InputStream $stream -Algorithm SHA256).Hash }
            finally { $stream.Dispose() }
            if ($actual -ne $hashes[$name]) { throw "Different library bytes for $name" }
        }
    } finally { $archive.Dispose() }
}

function Read-OverlayTests([string]$module) {
    $reports = @(Get-ChildItem "$module/target/surefire-reports/TEST-*.xml")
    if (!$reports.Count) { throw "No test results for $module" }
    $count = 0
    foreach ($file in $reports) {
        $suiteResult = ([xml](Get-Content $file.FullName -Raw)).testsuite
        if ([int]$suiteResult.errors + [int]$suiteResult.failures + [int]$suiteResult.skipped -ne 0) {
            throw "Incomplete results for $($file.Name)"
        }
        $count += [int]$suiteResult.tests
    }
    return $count
}

Push-Location $root
try {
    Write-Host "Building Overlay $version once"
    Invoke-OverlayMaven 'library' @('clean','install')
    $hashes = @{}
    foreach ($id in $modules) {
        $jarName = "$id-$version.jar"
        $hashes[$jarName] = (Get-FileHash "$id/target/$jarName" -Algorithm SHA256).Hash
    }
    $hashes.Keys | Sort-Object | ForEach-Object { "$($hashes[$_])  $_" } |
        Set-Content (Join-Path $results 'sha256.txt') -Encoding utf8
    $libraryTests = 0
    foreach ($id in 'overlay-core','overlay-api-catalog','overlay-spring-boot','overlay-springdoc') {
        $libraryTests += Read-OverlayTests $id
    }
    $pairs = [ordered]@{}
    foreach ($line in $versions.Keys) {
        $series = $versions[$line]
        $last = $series.Last
        $releases = $series.Springdoc
        $pairs["$line.$last-$($releases[-1])"] = $true
        if ($Suite -ne 'Latest') {
            $pairs["$line.0-$($releases[0])"] = $true
            foreach ($s in $releases) { $pairs["$line.$last-$s"] = $true }
        }
        if ($Suite -in 'Patches','Full') {
            foreach ($p in 0..$last) {
                $pairs["$line.$p-$($releases[-1])"] = $true
                if ($Suite -eq 'Full') {
                    foreach ($s in $releases) { $pairs["$line.$p-$s"] = $true }
                }
            }
        }
    }

    $rows = @()
    foreach ($pair in $pairs.Keys) {
        $boot,$doc = $pair.Split('-')
        Write-Host "[$($rows.Count + 1)/$($pairs.Count)] Boot $boot / Springdoc $doc"
        Invoke-OverlayMaven $pair @('-f','samples/pom.xml',"-Dboot.version=$boot","-Dspringdoc.version=$doc",'clean','verify')
        $jar = (Resolve-Path 'samples/petclinic/target/petclinic-overlay.jar').Path
        Test-OverlayArchive $jar $hashes
        $log = Get-Content (Join-Path $results "$pair.log") -Raw
        if ($log -notmatch 'PETCLINIC_RUNTIME boot=(\S+) springdoc=(\S+) mapper=(\S+) java=(\S+)') {
            throw "Missing runtime report for $pair"
        }
        if ($Matches[1] -ne $boot -or $Matches[2] -ne $doc) { throw "Version mismatch for $pair" }
        $mapper = $Matches[3]
        $java = $Matches[4]
        if ($log -notmatch 'PETCLINIC_PATHS original=(\d+) catalog=(\d+)') { throw "No document comparison for $pair" }
        $rows += [pscustomobject]@{
            Boot = $boot; Springdoc = $doc; Java = $java; Mapper = $mapper
            OriginalPaths = $Matches[1]; CatalogPaths = $Matches[2]
            PetClinic = Read-OverlayTests 'samples/petclinic'
            WebFlux = Read-OverlayTests 'samples/webflux'
            Standalone = Read-OverlayTests 'samples/standalone'
            CatalogHttps = Read-OverlayTests 'samples/catalog'
            IdenticalJars = $hashes.Count; Status = 'PASS'
        }
        $rows | Export-Csv (Join-Path $results 'compatibility.csv') -Encoding utf8
    }
    Write-Host "Verified $libraryTests library tests and $($rows.Count) consumer combinations."
    Write-Host "Results in $results"
} finally {
    Pop-Location
}
