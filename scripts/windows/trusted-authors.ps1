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

# The product catalog learns about trust from the role in the login token, so the role follows the decision.
$verb = if ($state -eq 'APPROVED') { 'add-roles' } else { 'remove-roles' }
$command = 'set -eu; c=$(mktemp); trap "rm -f $c" EXIT; base="http://localhost:8080${KC_HTTP_RELATIVE_PATH:-}"; ' +
    'k() { /opt/keycloak/bin/kcadm.sh "$@" --config "$c"; }; ' +
    'k config credentials --server "${base%/}" --realm master --user "$KEYCLOAK_ADMIN" --password "$KEYCLOAK_ADMIN_PASSWORD" >/dev/null; ' +
    'k create roles -r FitAssistant -s name=ROLE_TRUSTED_AUTHOR >/dev/null 2>&1 || true; ' +
    'k "$1" -r FitAssistant --uid "$2" --rolename ROLE_TRUSTED_AUTHOR #'
# Windows PowerShell mangles quotes in native arguments, so the script goes through standard input.
# The trailing comment sign swallows the carriage return added by the pipe.
$command | & kubectl --context $Context -n $Namespace exec -i deploy/keycloak -- sh -s -- $verb $user
if ($LASTEXITCODE) { Write-Warning 'The decision is saved, but the login role was not changed: the product limit stays as it was.' }
Write-Host "Done: $user -> $state"
