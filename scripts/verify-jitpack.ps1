#requires -Version 7.0
<# Verify the JitPack binaries against independent downloads and the repackaged application. #>
[CmdletBinding()]
param(
    [Alias('Repository')]
    [string]$GradleUserHome,
    [string]$Report = (Join-Path $PSScriptRoot '../.matrix-results/jitpack'),
    [string]$Boot,
    [string]$Springdoc,
    [string]$Version
)
$ErrorActionPreference = 'Stop'
$props = ConvertFrom-StringData (Get-Content (Join-Path $PSScriptRoot '../gradle.properties') -Raw)
if (!$Boot) { $Boot = $props.bootVersion }
if (!$Springdoc) { $Springdoc = $props.springdocVersion }
$options = @{
    Source = 'JitPack'
    Report = $Report
    GradleUserHome = $GradleUserHome
    Boot = $Boot
    Springdoc = $Springdoc
    Version = $Version
}
& (Join-Path $PSScriptRoot 'verify-matrix.ps1') @options
