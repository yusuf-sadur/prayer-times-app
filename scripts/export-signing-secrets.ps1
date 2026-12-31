param(
    [ValidateSet("RELEASE_KEYSTORE_BASE64", "RELEASE_STORE_PASSWORD", "RELEASE_KEY_ALIAS", "RELEASE_KEY_PASSWORD")]
    [string]$Copy,
    [switch]$ShowValues
)

$ErrorActionPreference = "Stop"

$RepoRoot = Split-Path -Parent $PSScriptRoot
$KeystorePropsPath = Join-Path $RepoRoot "keystore.properties"

if (-not (Test-Path -LiteralPath $KeystorePropsPath)) {
    throw "Missing keystore.properties at $KeystorePropsPath"
}

$Props = @{}
foreach ($Line in Get-Content -LiteralPath $KeystorePropsPath) {
    $Trimmed = $Line.Trim()
    if (-not $Trimmed -or $Trimmed.StartsWith("#") -or $Trimmed.StartsWith("!")) {
        continue
    }
    $Idx = $Trimmed.IndexOf("=")
    if ($Idx -lt 1) {
        continue
    }
    $Key = $Trimmed.Substring(0, $Idx).Trim()
    $RawVal = $Trimmed.Substring($Idx + 1)
    # Unescape basic Java .properties escapes (\\, \=, \:, \ )
    $Val = $RawVal -replace '\\([\\=:\s])', '$1'
    $Props[$Key] = $Val
}

foreach ($Required in @("storeFile", "storePassword", "keyAlias", "keyPassword")) {
    if (-not $Props.ContainsKey($Required) -or [string]::IsNullOrEmpty($Props[$Required])) {
        throw "keystore.properties is missing required key '$Required'"
    }
}

$StorePath = if ([System.IO.Path]::IsPathRooted($Props["storeFile"])) {
    $Props["storeFile"]
} else {
    Join-Path $RepoRoot $Props["storeFile"]
}

if (-not (Test-Path -LiteralPath $StorePath)) {
    throw "Missing keystore file at $StorePath"
}

$KeystoreBytes = [System.IO.File]::ReadAllBytes($StorePath)
$Secrets = [ordered]@{
    "RELEASE_KEYSTORE_BASE64" = [Convert]::ToBase64String($KeystoreBytes)
    "RELEASE_STORE_PASSWORD"  = $Props["storePassword"]
    "RELEASE_KEY_ALIAS"       = $Props["keyAlias"]
    "RELEASE_KEY_PASSWORD"    = $Props["keyPassword"]
}

if ($Copy) {
    Set-Clipboard -Value $Secrets[$Copy]
    Write-Host "Copied $Copy to clipboard ($($Secrets[$Copy].Length) chars)."
    return
}

if ($ShowValues) {
    foreach ($Entry in $Secrets.GetEnumerator()) {
        Write-Output "$($Entry.Key)=$($Entry.Value)"
    }
    return
}

Write-Host "Local signing files verified:"
Write-Host "  keystore.properties : OK"
Write-Host "  storeFile           : OK ($($KeystoreBytes.Length) bytes)"
Write-Host ""
Write-Host "Secrets to configure in your cloud workspace (values redacted):"
foreach ($Entry in $Secrets.GetEnumerator()) {
    Write-Host ("  {0,-24} ({1} chars)" -f $Entry.Key, $Entry.Value.Length)
}
Write-Host ""
Write-Host "Copy each secret straight to clipboard without printing it:"
foreach ($Name in $Secrets.Keys) {
    Write-Host "  .\scripts\export-signing-secrets.ps1 -Copy $Name"
}
