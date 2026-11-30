param(
    [string]$Context = 'kind-fitassistant-cluster',
    [string]$Namespace = 'budget-nutritionist',
    [int]$Last = 20
)

# Shows the latest problems reported by the application; can print one of them with its stack trace.
# ASCII only: Windows PowerShell 5.1 reads scripts without a BOM as ANSI.
$ErrorActionPreference = 'Stop'
$env:Path += ';' + [Environment]::GetEnvironmentVariable('Path', 'User')
$OutputEncoding = New-Object Text.UTF8Encoding($false)
try { [Console]::OutputEncoding = $OutputEncoding } catch { Write-Verbose "No console output encoding" }

$pod = & kubectl --context $Context -n $Namespace get pods -o name | Where-Object { $_ -like '*postgres*' } | Select-Object -First 1
if (-not $pod) { throw 'The database pod is not found. Is the cluster running?' }

function Invoke-ProfileSql([string]$Sql) {
    & kubectl --context $Context -n $Namespace exec $pod -- psql -U postgres -d profile_db -v ON_ERROR_STOP=1 -x -c $Sql
    if ($LASTEXITCODE) { throw 'The database query failed.' }
}

Invoke-ProfileSql "select report_id, kind, received_at, app_version, device_model, subject, left(coalesce(comment, message), 200) as text from client_error_reports order by received_at desc limit $Last"

$id = (Read-Host -Prompt 'Report id to open (empty to exit)').Trim()
if (-not $id) { return }
# The id goes into SQL text, so only the characters of real identifiers are accepted.
if ($id -notmatch '^[A-Za-z0-9-]{8,64}$') { throw 'This is not a report id.' }
Invoke-ProfileSql "select * from client_error_reports where report_id = '$id'"
