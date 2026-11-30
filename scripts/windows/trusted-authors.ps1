param(
    [string]$Context = 'kind-fitassistant-cluster',
    [string]$Namespace = 'budget-nutritionist'
)

# Lists requests for the trusted profile and approves or rejects one of them.
# ASCII only: Windows PowerShell 5.1 reads scripts without a BOM as ANSI.
$ErrorActionPreference = 'Stop'
$env:Path += ';' + [Environment]::GetEnvironmentVariable('Path', 'User')
$OutputEncoding = New-Object Text.UTF8Encoding($false)
try { [Console]::OutputEncoding = $OutputEncoding } catch { Write-Verbose "No console output encoding" }

$pod = & kubectl --context $Context -n $Namespace get pods -o name | Where-Object { $_ -like '*postgres*' } | Select-Object -First 1
if (-not $pod) { throw 'The database pod is not found. Is the cluster running?' }

function Invoke-RecipeSql([string]$Sql) {
    & kubectl --context $Context -n $Namespace exec $pod -- psql -U postgres -d recipe_db -v ON_ERROR_STOP=1 -c $Sql
    if ($LASTEXITCODE) { throw 'The database query failed.' }
}

Invoke-RecipeSql "select user_id, state, requested_at, message from trusted_authors order by state, requested_at"

$user = (Read-Host -Prompt 'User id to decide on (empty to exit)').Trim()
if (-not $user) { return }
# The id goes into SQL text, so only the characters of real identifiers are accepted.
if ($user -notmatch '^[A-Za-z0-9_-]{1,64}$') { throw 'This is not a user id. Nothing was changed.' }

$answer = (Read-Host -Prompt 'a = approve, r = reject').Trim().ToLowerInvariant()
$state = switch ($answer) { 'a' { 'APPROVED' } 'r' { 'REJECTED' } default { throw 'Nothing was changed.' } }

Invoke-RecipeSql "update trusted_authors set state = '$state', decided_at = now() where user_id = '$user'"
Write-Host "Done: $user -> $state"
