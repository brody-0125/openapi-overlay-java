#requires -Version 7.0
<#
Test four consumers against local publications or the binaries delivered by JitPack.
Use -Boot and -Springdoc for one pair, or -Suite for a pinned set of releases.
#>
[CmdletBinding()]
param(
    [ValidateSet('Latest','Boundaries','Patches','Full')]
    [string]$Suite = 'Latest',
    [ValidateSet('Local','JitPack')]
    [string]$Source = 'Local',
    [string]$Boot,
    [string]$Springdoc,
    [string]$Repository = (Join-Path $PSScriptRoot '../.matrix-repository'),
    [string]$Report = (Join-Path $PSScriptRoot '../.matrix-results'),
    [string]$GradleUserHome,
    [switch]$UseExistingPublication,
    [hashtable]$BuildChecksums,
    [string]$Version
)
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$results = (New-Item -ItemType Directory -Path $Report -Force).FullName
$props = ConvertFrom-StringData (Get-Content (Join-Path $root 'gradle.properties') -Raw)
$group = $props.overlayGroup
if (!$Version) { $Version = $props.overlayVersion }
if ($Version -notmatch '^[A-Za-z0-9][A-Za-z0-9._-]*$') { throw 'Invalid release version' }
$modules = @(Get-ChildItem -LiteralPath $root -Directory -Filter 'overlay-*' |
    Where-Object { Test-Path (Join-Path $_.FullName 'build.gradle.kts') } |
    Sort-Object Name | Select-Object -ExpandProperty Name)
if ($modules.Count -ne 7) { throw 'Expected seven library projects' }
$gradleArgs = @('--console=plain', "-PoverlayVersion=$Version")
if ($GradleUserHome) {
    $homeDir = (New-Item -ItemType Directory -Path $GradleUserHome -Force).FullName
    $gradleArgs += '--gradle-user-home', $homeDir
}
if ($Source -eq 'Local') {
    $repo = (New-Item -ItemType Directory -Path $Repository -Force).FullName
    $gradleArgs += "-PverificationRepo=$repo"
} elseif ($UseExistingPublication) {
    throw '-UseExistingPublication requires -Source Local'
}
$versions = [ordered]@{
    '4.0' = @{ Last = 10; Springdoc = '3.0.0','3.0.1','3.0.2','3.0.3' }
    '4.1' = @{ Last = 3;  Springdoc = '3.1.0','3.1.1','3.2.0','3.2.1' }
    '4.2' = @{ Last = 0;  Springdoc = '3.2.1','3.3.0' }
}

function Invoke-OverlayGradle([string]$name, [string[]]$tasks) {
    $log = Join-Path $results "$name.log"
    if ($IsWindows) { & .\gradlew.bat @gradleArgs @tasks *> $log }
    else { & ./gradlew @gradleArgs @tasks *> $log }
    if ($LASTEXITCODE -ne 0) {
        Get-Content $log -Tail 35 | Out-Host
        throw "Gradle failed. See $log"
    }
}

function Read-OverlayTests([string]$module) {
    $files = @(Get-ChildItem "$module/build/test-results/test/TEST-*.xml")
    $count = 0
    foreach ($file in $files) {
        $test = ([xml](Get-Content $file.FullName -Raw)).testsuite
        if ([int]$test.errors + [int]$test.failures + [int]$test.skipped -ne 0) {
            throw "Incomplete results for $($file.Name)"
        }
        $count += [int]$test.tests
    }
    if (!$count) { throw "No test results for $module" }
    return $count
}

function Get-OverlayArtifacts {
    $groupPath = $group.Replace('.', '/')
    $downloads = (New-Item -ItemType Directory -Path (Join-Path $results 'artifacts') -Force).FullName
    foreach ($id in $modules) {
        foreach ($suffix in '.jar','-sources.jar','.pom') {
            $file = "$id-$Version$suffix"
            $relative = "$groupPath/$id/$Version/$file"
            if ($Source -eq 'JitPack') {
                $path = Join-Path $downloads $file
                $uri = "https://jitpack.io/$relative"
                Invoke-WebRequest -Uri $uri -OutFile $path -MaximumRetryCount 2 -RetryIntervalSec 5 -TimeoutSec 600
            } else {
                $path = Join-Path $repo $relative
                $uri = $relative
            }
            $digest = (Get-FileHash -LiteralPath $path -Algorithm SHA256).Hash
            if ($BuildChecksums -and $suffix -like '*.jar' -and $BuildChecksums[$file] -ne $digest) {
                throw "Build checksum mismatch for $file"
            }
            if ($suffix -eq '.pom') {
                $pom = ([xml](Get-Content $path -Raw)).project
                if ($pom.groupId -ne $group -or $pom.artifactId -ne $id -or $pom.version -ne $Version) {
                    throw "Invalid coordinates for $file"
                }
            } else {
                $jar = [IO.Compression.ZipFile]::OpenRead($path)
                try {
                    if (!$jar.GetEntry('META-INF/LICENSE')) { throw "Missing license in $file" }
                } finally { $jar.Dispose() }
            }
            [pscustomobject]@{ Module=$id; Version=$Version; File=$file; SHA256=$digest; URL=$uri }
        }
    }
}

function Get-OverlayPairs {
    if ($Boot -or $Springdoc) {
        if (!$Boot) { $Boot = $props.bootVersion }
        if (!$Springdoc) { $Springdoc = $props.springdocVersion }
        if ($Boot -notmatch '^4\.\d+\.\d+$' -or $Springdoc -notmatch '^3\.\d+\.\d+$') {
            throw 'Expected a Spring Boot 4.x.y and Springdoc 3.x.y version'
        }
        return "$Boot-$Springdoc"
    }
    $pairs = [ordered]@{}
    foreach ($line in $versions.Keys) {
        $last = $versions[$line].Last
        $docs = $versions[$line].Springdoc
        $pairs["$line.$last-$($docs[-1])"] = $true
        if ($Suite -ne 'Latest') {
            $pairs["$line.0-$($docs[0])"] = $true
            foreach ($doc in $docs) { $pairs["$line.$last-$doc"] = $true }
        }
        if ($Suite -in 'Patches','Full') {
            foreach ($patch in 0..$last) {
                $pairs["$line.$patch-$($docs[-1])"] = $true
                if ($Suite -eq 'Full') {
                    foreach ($doc in $docs) { $pairs["$line.$patch-$doc"] = $true }
                }
            }
        }
    }
    return $pairs.Keys
}

Push-Location $root
try {
    $pairs = @(Get-OverlayPairs)
    if ($Source -eq 'Local' -and !$UseExistingPublication) {
        Invoke-OverlayGradle 'library' @('-PlibrariesOnly','clean','build','publishAllPublicationsToVerificationRepository')
        $libraryTests = 0
        foreach ($id in $modules) {
            if (Test-Path "$id/src/test/java") { $libraryTests += Read-OverlayTests $id }
        }
        Write-Host "Published $($modules.Count) libraries after $libraryTests tests."
    }
    $artifacts = @(Get-OverlayArtifacts)
    $artifacts | Export-Csv (Join-Path $results 'artifacts.csv') -Encoding utf8
    $expected = @($artifacts | Where-Object File -Like '*.jar' |
        ForEach-Object { "$($_.SHA256)  $($_.File)" })
    if ($expected.Count -ne 2 * $modules.Count) { throw 'Missing binary or source artifacts' }

    $rows = @()
    foreach ($pair in $pairs) {
        $bootVersion,$docVersion = $pair.Split('-')
        Write-Host "[$($rows.Count + 1)/$($pairs.Count)] $Source $Version, Boot $bootVersion, Springdoc $docVersion"
        $tasks = @("-PoverlaySource=$($Source.ToLowerInvariant())",
            "-PbootVersion=$bootVersion", "-PspringdocVersion=$docVersion")
        foreach ($sample in 'catalog','standalone','petclinic','webflux') {
            $tasks += ":samples:$($sample):test", '--rerun'
        }
        Invoke-OverlayGradle $pair ($tasks + ':samples:check')
        $resolved = @(Get-Content 'samples/petclinic/build/reports/overlay.sha256')
        if (Compare-Object $expected $resolved) { throw "Mismatched packaged or source JARs for $pair" }

        $xml = Get-Content 'samples/petclinic/build/test-results/test/TEST-*PetClinicOverlayTest.xml' -Raw
        if ($xml -notmatch 'PETCLINIC_RUNTIME boot=(\S+) springdoc=(\S+) mapper=(\S+) java=(\S+)') {
            throw "Missing runtime report for $pair"
        }
        if ($Matches[1] -ne $bootVersion -or $Matches[2] -ne $docVersion) { throw "Version mismatch for $pair" }
        $mapper = $Matches[3]
        $java = $Matches[4]
        if ($xml -notmatch 'PETCLINIC_PATHS original=19 catalog=15') { throw "Wrong document paths for $pair" }
        $rows += [pscustomobject]@{
            Boot = $bootVersion; Springdoc = $docVersion; Java = $java; Mapper = $mapper
            OriginalPaths = 19; CatalogPaths = 15
            PetClinic = Read-OverlayTests 'samples/petclinic'
            WebFlux = Read-OverlayTests 'samples/webflux'
            Standalone = Read-OverlayTests 'samples/standalone'
            CatalogHttps = Read-OverlayTests 'samples/catalog'
            IdenticalJars = @($resolved -like "*-$Version.jar").Count
            IdenticalSources = @($resolved -like "*-$Version-sources.jar").Count
            Source = "$Source $Version"; Status = 'PASS'
        }
        $rows | Export-Csv (Join-Path $results 'compatibility.csv') -Encoding utf8
        if ($env:GITHUB_STEP_SUMMARY) {
            if ($rows.Count -eq 1) {
                @(
                    "### $Source $Version on Java $java"
                    '| Boot | Springdoc | Runtime mapper | Tests | Binary JARs | Source JARs |'
                    '| --- | --- | --- | ---: | ---: | ---: |'
                ) | Add-Content -LiteralPath $env:GITHUB_STEP_SUMMARY
            }
            $row = $rows[-1]
            $total = $row.PetClinic + $row.WebFlux + $row.Standalone + $row.CatalogHttps
            "| $bootVersion | $docVersion | $mapper | $total | $($row.IdenticalJars) | $($row.IdenticalSources) |" |
                Add-Content -LiteralPath $env:GITHUB_STEP_SUMMARY
        }
    }
    Write-Host "Verified $($rows.Count) combinations. Results in $results"
} finally {
    Pop-Location
}
