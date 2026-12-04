# Downloads the latest copy of the production database to this computer. Needs Tailscale and SSH access.
param(
    [string]$Target = 'fitassistant-vps',
    [string]$Destination = (Join-Path $env:USERPROFILE 'FitAssistantBackups'),
    [switch]$ListOnly
)
$ErrorActionPreference = 'Stop'
$options = @('-o', 'HostName=100.92.171.64', '-o', 'HostKeyAlias=5.35.99.154')
$latest = & ssh @options $Target 'ls -1t /var/backups/fitassistant/postgres/postgres-*.sql.gz | head -n 1'
if ($LASTEXITCODE -or -not $latest) { throw 'No backup found on the server' }
$latest = "$latest".Trim()
if ($ListOnly) {
    Write-Host "Latest backup on the server: $latest"
    return
}
New-Item -ItemType Directory -Force $Destination | Out-Null
$local = Join-Path $Destination (Split-Path $latest -Leaf)
& scp @options "${Target}:$latest" $local
if ($LASTEXITCODE -or -not (Test-Path $local)) { throw 'Download failed' }
Write-Host "Saved: $local"
Write-Host 'The file holds personal data of users: keep it private.'
