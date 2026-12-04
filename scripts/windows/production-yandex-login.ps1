# Adds or updates "Yandex ID" login in the Keycloak of the production server. Needs Tailscale and SSH access.
# The client secret is typed here (hidden), goes to the server over stdin and is not stored in the repository
# or shell history. ASCII only: Windows PowerShell 5.1 reads scripts without a BOM as ANSI.
param(
    [string]$Target = 'fitassistant-vps',
    [string]$Realm = 'FitAssistant',
    # Prints the script for the server without asking for keys and without connecting.
    [switch]$Preview
)
$ErrorActionPreference = 'Stop'
# No byte order mark in text piped to native programs: bash reads it as part of the first command.
$OutputEncoding = New-Object Text.UTF8Encoding($false)
try { [Console]::InputEncoding = $OutputEncoding } catch { Write-Verbose "No console input encoding" }

$redirect = "https://auth.fit-assistent.ru/realms/$Realm/broker/yandex/endpoint"

if ($Preview) {
    $clientId = 'preview-client-id'
    $secret = 'preview-secret'
} else {
    Write-Host 'Register the application at https://oauth.yandex.ru/client/new/id/ with this Redirect URI:'
    Write-Host "  $redirect"
    $clientId = (Read-Host -Prompt 'Yandex ClientID').Trim()
    if ($clientId -notmatch '^[A-Za-z0-9]{16,64}$') { throw 'This does not look like a ClientID. Nothing was changed.' }
    $secure = Read-Host -Prompt 'Yandex Client secret' -AsSecureString
    $pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    try {
        $secret = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer).Trim()
    } finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer)
    }
    if ($secret -notmatch '^[A-Za-z0-9_-]{16,128}$') { throw 'This does not look like a client secret. Nothing was changed.' }
}

# "Yandex ID" in Russian, written by code points to keep this file ASCII.
$title = (-join [char[]](0x42F, 0x43D, 0x434, 0x435, 0x43A, 0x441)) + ' ID'

# Addresses: https://yandex.ru/dev/id/doc/ru/codes/code-url and .../user-information.
$provider = [ordered]@{
    alias       = 'yandex'
    displayName = $title
    providerId  = 'oauth2'
    enabled     = $true
    trustEmail  = $true
    config      = [ordered]@{
        clientId         = $clientId
        clientSecret     = $secret
        clientAuthMethod = 'client_secret_post'
        authorizationUrl = 'https://oauth.yandex.ru/authorize'
        tokenUrl         = 'https://oauth.yandex.ru/token'
        userInfoUrl      = 'https://login.yandex.ru/info?format=json'
        defaultScope     = 'login:info login:email'
        pkceEnabled      = 'true'
        pkceMethod       = 'S256'
        userIDClaim      = 'id'
        userNameClaim    = 'login'
        emailClaim       = 'default_email'
        givenNameClaim   = 'first_name'
        familyNameClaim  = 'last_name'
    }
}
$json = $provider | ConvertTo-Json -Depth 4

$script = @'
set -euo pipefail
cd /root/fitassistant-current/infrastructure/k8s/production
json=$(mktemp)
trap 'rm -f "$json"' EXIT
cat > "$json" <<'PROVIDER'
__PROVIDER__
PROVIDER
kc() { bash admin.sh keycloak "$@" 2>/dev/null; }
if kc get identity-provider/instances/yandex -r __REALM__ </dev/null >/dev/null; then
    bash admin.sh keycloak update identity-provider/instances/yandex -r __REALM__ -f /dev/stdin < "$json"
else
    bash admin.sh keycloak create identity-provider/instances -r __REALM__ -f /dev/stdin < "$json"
fi
# On the first login the person confirms the profile and may choose another user name.
step=$(kc get 'authentication/flows/first%20broker%20login/executions' -r __REALM__ \
    --fields providerId,authenticationConfig --format csv --noquotes </dev/null | grep '^idp-review-profile,' | cut -d, -f2)
kc update "authentication/config/$step" -r __REALM__ -s 'config."update.profile.on.first.login"=on' </dev/null
echo "providers: $(kc get identity-provider/instances -r __REALM__ --fields alias,enabled </dev/null | tr -d ' \n')"
'@
$script = $script.Replace('__PROVIDER__', $json).Replace('__REALM__', $Realm).Replace("`r`n", "`n")

if ($Preview) {
    Write-Output $script
    return
}

$options = @('-o', 'HostName=100.92.171.64', '-o', 'HostKeyAlias=5.35.99.154')
$previousPreference = $ErrorActionPreference
$ErrorActionPreference = 'Continue'
# The first comment line absorbs a byte order mark, the last one the carriage return added by the pipe.
("#`n" + $script + "`n#") | & ssh @options $Target 'bash -s' | Out-Host
$ok = $LASTEXITCODE -eq 0
$ErrorActionPreference = $previousPreference
if (-not $ok) { throw 'The server was not changed completely. Is Tailscale on? Send the message above (it has no secrets).' }
Write-Host 'Yandex ID login is on. Check it with the button in the application.'
