param(
    [string]$Context = 'kind-fitassistant-cluster',
    [string]$Namespace = 'budget-nutritionist',
    [string]$Realm = 'FitAssistant'
)

# Applies the login lifetimes from infrastructure/k8s/infra/03-keycloak.yaml to the running realm.
# Keycloak imports that file only when the realm does not exist yet, so an existing realm needs this.
# The admin password comes from the pod environment, or is asked when it was changed in the console.
# ASCII only: Windows PowerShell 5.1 reads scripts without a BOM as ANSI.
$ErrorActionPreference = 'Stop'
$env:Path += ';' + [Environment]::GetEnvironmentVariable('Path', 'User')
# No byte order mark in text piped to native programs: sh reads it as part of the first command.
$OutputEncoding = New-Object Text.UTF8Encoding($false)
try { [Console]::InputEncoding = $OutputEncoding } catch { Write-Verbose "No console input encoding" }

$manifest = Get-Content -LiteralPath "$PSScriptRoot/../../infrastructure/k8s/infra/03-keycloak.yaml" -Raw
$settings = foreach ($name in 'accessTokenLifespan', 'ssoSessionIdleTimeout', 'ssoSessionMaxLifespan') {
    $match = [regex]::Match($manifest, "`"$name`"\s*:\s*(\d+)")
    if (!$match.Success) { throw "Cannot find $name in the realm file." }
    "-s $name=$($match.Groups[1].Value)"
}

function Invoke-RealmUpdate([string]$userArgument, [string]$passwordArgument) {
    # The script goes to the pod over stdin, so the password is not visible in the process list of this PC.
    $kcadm = '/opt/keycloak/bin/kcadm.sh'
    $script = @(
        'set -e'
        'config=$(mktemp)'
        "trap 'rm -f `$config' EXIT"
        "$kcadm config credentials --config `$config --server http://localhost:8080 --realm master --user $userArgument --password $passwordArgument >/dev/null"
        "$kcadm update realms/$Realm --config `$config $($settings -join ' ')"
        "$kcadm get realms/$Realm --config `$config --fields accessTokenLifespan,ssoSessionIdleTimeout,ssoSessionMaxLifespan"
    ) -join '; '
    $PreviousPreference = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    # Out-Host keeps the printed realm values out of the return value of this function.
    "$script #" | & kubectl --context $Context -n $Namespace exec -i deploy/keycloak -- sh -s | Out-Host
    $ok = $LASTEXITCODE -eq 0
    $ErrorActionPreference = $PreviousPreference
    return $ok
}

$done = Invoke-RealmUpdate '"$KEYCLOAK_ADMIN"' '"$KEYCLOAK_ADMIN_PASSWORD"'
if (!$done) {
    Write-Host 'The password from the cluster secret did not work.'
    $secure = Read-Host -Prompt 'Keycloak admin password' -AsSecureString
    $pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    try {
        $password = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
    } finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer)
    }
    $quoted = "'" + $password.Replace("'", "'\''") + "'"
    $done = Invoke-RealmUpdate '"$KEYCLOAK_ADMIN"' $quoted
}
if (!$done) { throw 'The realm was not updated.' }
Write-Host 'Login settings applied.'
