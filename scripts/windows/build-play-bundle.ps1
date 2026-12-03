# Builds the signed App Bundle for Google Play.
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$local = Join-Path $root 'local.properties'
if (-not (Test-Path $local) -or -not (Select-String -Path $local -Pattern '^RELEASE_KEYSTORE=' -Quiet)) {
    throw 'No upload key yet. Run 14-Create-upload-key.cmd first.'
}
Push-Location $root
try {
    & .\gradlew.bat :mobile:androidApp:bundleRelease --console=plain
    if ($LASTEXITCODE) { throw 'Build failed' }
} finally { Pop-Location }
$out = Join-Path $root 'mobile\androidApp\build\outputs\bundle\release\androidApp-release.aab'
Write-Host "App Bundle for Google Play: $out"
