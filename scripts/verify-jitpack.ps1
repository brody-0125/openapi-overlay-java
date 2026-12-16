#requires -Version 7.0
<#
Resolve the samples outside the library reactor. Never install the project into the consumer cache.
A new repository path forces a first-time download of every dependency.
#>
[CmdletBinding()]
param(
    [string]$Repository = (Join-Path $PSScriptRoot '../.matrix-repository/jitpack'),
    [string]$Report = (Join-Path $PSScriptRoot '../.matrix-results/jitpack'),
    [string]$Boot,
    [string]$Springdoc
)
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$repo = (New-Item -ItemType Directory -Path $Repository -Force).FullName
$reportDir = (New-Item -ItemType Directory -Path $Report -Force).FullName
$project = ([xml](Get-Content (Join-Path $root 'pom.xml') -Raw)).project
$consumer = ([xml](Get-Content (Join-Path $root 'samples/pom.xml') -Raw)).project
$group = ($consumer.profiles.profile | Where-Object id -eq 'jitpack').properties.'overlay.group-id'
$version = $project.version
$groupDir = Join-Path $repo ($group.Replace('.', '/'))
$log = Join-Path $reportDir 'consumer.log'
$options = @('-B','-U','-ntp','-l',$log,"-Dmaven.repo.local=$repo",'-f','samples/pom.xml','-Pjitpack')
if ($Boot) { $options += "-Dboot.version=$Boot" }
if ($Springdoc) { $options += "-Dspringdoc.version=$Springdoc" }
$options += 'clean','verify'

Push-Location $root
try {
    if ($IsWindows) { & .\mvnw.cmd @options } else { & sh ./mvnw @options }
    if ($LASTEXITCODE -ne 0) {
        if (Test-Path $log) { Get-Content $log -Tail 30 | Out-Host }
        throw "Consumer build failed. See $log"
    }
    $jar = [IO.Compression.ZipFile]::OpenRead((Resolve-Path 'samples/petclinic/target/petclinic-overlay.jar').Path)
    try {
        $rows = foreach ($module in $project.modules.module) {
            $folder = Join-Path $groupDir "$module/$version"
            $origins = Get-Content (Join-Path $folder '_remote.repositories')
            foreach ($extension in 'pom','jar') {
                $file = "$module-$version.$extension"
                $path = Join-Path $folder $file
                if ($origins -notcontains "$file>jitpack.io=" -or $origins -contains "$file>=") {
                    throw "$file was not resolved exclusively from JitPack. Select an empty -Repository."
                }
                $digest = (Get-FileHash $path -Algorithm SHA256).Hash
                if ($extension -eq 'jar') {
                    $entry = $jar.GetEntry("BOOT-INF/lib/$file")
                    if (!$entry) { throw "Missing $file in the consumer application" }
                    $stream = $entry.Open()
                    try { $packaged = (Get-FileHash -InputStream $stream -Algorithm SHA256).Hash }
                    finally { $stream.Dispose() }
                    if ($packaged -ne $digest) { throw "Mismatching consumer JAR: $file" }
                } else {
                    $pom = ([xml](Get-Content $path -Raw)).project
                    if ($pom.groupId -ne $group -or $pom.artifactId -ne $module -or $pom.version -ne $version) {
                        throw "Unexpected Maven coordinates in $file"
                    }
                }
                [pscustomobject]@{
                    Module = $module; Version = $version; File = $file; SHA256 = $digest
                    URL = "https://jitpack.io/$($group.Replace('.', '/'))/$module/$version/$file"
                }
            }
        }
    } finally { $jar.Dispose() }
    $rows | Export-Csv (Join-Path $reportDir 'artifacts.csv') -Encoding utf8
    Write-Host "Verified $($rows.Count) JitPack artifacts and the packaged consumer libraries."
    Get-Content $log | Select-String 'PETCLINIC_RUNTIME|PETCLINIC_PATHS|BUILD SUCCESS'
} finally { Pop-Location }
