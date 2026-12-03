param(
    [string]$Context = 'kind-fitassistant-cluster',
    [string]$Namespace = 'budget-nutritionist',
    [string]$Realm = 'FitAssistant'
)

# Configures mail (SMTP), e-mail verification, Google and Telegram login in the running Keycloak realm.
# Values are typed here (secrets hidden) and are not stored in the repository or shell history.
# The script text goes to the pod over stdin, so secrets are not visible in the process list.
# ASCII only: Windows PowerShell 5.1 reads scripts without a BOM as ANSI.
$ErrorActionPreference = 'Stop'
$env:Path += ';' + [Environment]::GetEnvironmentVariable('Path', 'User')
# No byte order mark in text piped to native programs: sh reads it as part of the first command.
$OutputEncoding = New-Object Text.UTF8Encoding($false)
try { [Console]::InputEncoding = $OutputEncoding } catch { Write-Verbose "No console input encoding" }

function Read-Value([string]$Prompt, [string]$Pattern = '.+') {
    $value = (Read-Host -Prompt $Prompt).Trim()
    if ($value -notmatch "^(?:$Pattern)$") { throw "Unexpected value for: $Prompt. Nothing was changed." }
    return $value
}

function Read-Secret([string]$Prompt) {
    $secure = Read-Host -Prompt $Prompt -AsSecureString
    $pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    try {
        $value = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer).Trim()
    } finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer)
    }
    if (-not $value) { throw "$Prompt is empty. Nothing was changed." }
    return $value
}

# One shell argument in single quotes: nothing inside it is expanded by sh.
function ConvertTo-ShellArgument([string]$Value) { "'" + $Value.Replace("'", "'\''") + "'" }

function Set-Setting([string]$Name, [string]$Value) { '-s ' + (ConvertTo-ShellArgument "$Name=$Value") }

# Creates the provider or updates it. On the first login through any provider Keycloak shows the profile
# page, where the person chooses a username and gives an address if the provider has none.
function Save-IdentityProvider([string]$Alias, [string[]]$Settings) {
    $joined = $Settings -join ' '
    $review = "k get 'authentication/flows/first%20broker%20login/executions' -r $Realm --fields providerId,authenticationConfig --format csv --noquotes"
    Invoke-Kcadm @(
        "if k get identity-provider/instances/$Alias -r $Realm >/dev/null 2>&1; then k update identity-provider/instances/$Alias -r $Realm $joined; else k create identity-provider/instances -r $Realm $joined; fi"
        "id=`$($review | grep '^idp-review-profile,' | cut -d, -f2)"
        "if [ -n `"`$id`" ]; then k update `"authentication/config/`$id`" -r $Realm -s 'config.`"update.profile.on.first.login`"=on'; else echo 'Review profile step was not found'; fi"
    )
}

function Invoke-Kcadm([string[]]$Commands) {
    $kcadm = '/opt/keycloak/bin/kcadm.sh'
    $script = @(
        'set -e'
        'c=$(mktemp)'
        'trap ''rm -f "$c"'' EXIT'
        'base="http://localhost:8080${KC_HTTP_RELATIVE_PATH:-}"'
        "$kcadm config credentials --config `"`$c`" --server `"`${base%/}`" --realm master --user `"`$KEYCLOAK_ADMIN`" --password `"`$KEYCLOAK_ADMIN_PASSWORD`" >/dev/null"
        'k() { /opt/keycloak/bin/kcadm.sh "$@" --config "$c"; }'
    ) + $Commands
    $PreviousPreference = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    # The trailing comment sign swallows the carriage return added by the pipe.
    (($script -join '; ') + ' #') | & kubectl --context $Context -n $Namespace exec -i deploy/keycloak -- sh -s | Out-Host
    $ok = $LASTEXITCODE -eq 0
    $ErrorActionPreference = $PreviousPreference
    if (-not $ok) { throw 'Keycloak was not changed. Is the cluster running and the admin password the one from the cluster secret?' }
}

Write-Host 'm = mail server (SMTP)'
Write-Host 'v = require e-mail confirmation (after the mail server works)'
Write-Host 'g = Google login'
Write-Host 't = Telegram login'
$choice = (Read-Host -Prompt 'What to configure (empty to exit)').Trim().ToLowerInvariant()

switch ($choice) {
    '' { return }
    'm' {
        $server = Read-Value 'SMTP host, for example smtp.example.com' '[A-Za-z0-9.-]+'
        $port = Read-Value 'SMTP port (587 for STARTTLS, 465 for SSL)' '\d{2,5}'
        $from = Read-Value 'Sender address' '[^@\s]+@[^@\s]+'
        $user = Read-Value 'SMTP user'
        $password = Read-Secret 'SMTP password'
        $ssl = if ($port -eq '465') { 'true' } else { 'false' }
        $startTls = if ($port -eq '465') { 'false' } else { 'true' }
        $settings = @(
            (Set-Setting 'smtpServer.host' $server)
            (Set-Setting 'smtpServer.port' $port)
            (Set-Setting 'smtpServer.from' $from)
            (Set-Setting 'smtpServer.fromDisplayName' 'FitApp')
            (Set-Setting 'smtpServer.auth' 'true')
            (Set-Setting 'smtpServer.user' $user)
            (Set-Setting 'smtpServer.password' $password)
            (Set-Setting 'smtpServer.ssl' $ssl)
            (Set-Setting 'smtpServer.starttls' $startTls)
            (Set-Setting 'resetPasswordAllowed' 'true')
        )
        Invoke-Kcadm @("k update realms/$Realm $($settings -join ' ')")
        Write-Host 'Mail is saved. Check it: Keycloak console, Realm settings, Email, Test connection. Then run this again and choose v.'
    }
    'v' {
        $answer = Read-Value 'Require confirmation of the address? y or n' '[yn]'
        $enabled = if ($answer -eq 'y') { 'true' } else { 'false' }
        Invoke-Kcadm @("k update realms/$Realm $(Set-Setting 'verifyEmail' $enabled)")
        Write-Host "E-mail confirmation: $enabled"
    }
    'g' {
        $clientId = Read-Value 'Google OAuth client id' '[A-Za-z0-9._-]+'
        $secret = Read-Secret 'Google OAuth client secret'
        $settings = @(
            (Set-Setting 'alias' 'google')
            (Set-Setting 'providerId' 'google')
            (Set-Setting 'enabled' 'true')
            (Set-Setting 'trustEmail' 'true')
            (Set-Setting 'config.clientId' $clientId)
            (Set-Setting 'config.clientSecret' $secret)
        )
        Save-IdentityProvider 'google' $settings
        Write-Host 'Google login is saved. In Google Cloud Console add this redirect address to the same client:'
        Write-Host "  https://<your keycloak address>/realms/$Realm/broker/google/endpoint"
        Write-Host 'Google accepts only https addresses with a domain name (and http://localhost for tests).'
    }
    't' {
        $clientId = Read-Value 'Telegram client id (BotFather, Login Widget)' '[A-Za-z0-9._-]+'
        $secret = Read-Secret 'Telegram client secret'
        # Addresses from https://oauth.telegram.org/.well-known/openid-configuration.
        # Telegram has no user info address and gives no e-mail: the person types it on the profile page.
        $telegram = 'https://oauth.telegram.org'
        $settings = @(
            (Set-Setting 'alias' 'telegram')
            (Set-Setting 'providerId' 'oidc')
            (Set-Setting 'displayName' 'Telegram')
            (Set-Setting 'enabled' 'true')
            (Set-Setting 'trustEmail' 'false')
            (Set-Setting 'config.clientId' $clientId)
            (Set-Setting 'config.clientSecret' $secret)
            (Set-Setting 'config.clientAuthMethod' 'client_secret_basic')
            (Set-Setting 'config.issuer' $telegram)
            (Set-Setting 'config.authorizationUrl' "$telegram/auth")
            (Set-Setting 'config.tokenUrl' "$telegram/token")
            (Set-Setting 'config.jwksUrl' "$telegram/.well-known/jwks.json")
            (Set-Setting 'config.useJwksUrl' 'true')
            (Set-Setting 'config.validateSignature' 'true')
            (Set-Setting 'config.defaultScope' 'openid profile')
            (Set-Setting 'config.disableUserInfo' 'true')
            (Set-Setting 'config.pkceEnabled' 'true')
            (Set-Setting 'config.pkceMethod' 'S256')
        )
        Save-IdentityProvider 'telegram' $settings
        Write-Host 'Telegram login is saved. In BotFather add this address to the Allowed URLs of the bot:'
        Write-Host "  https://<your keycloak address>/realms/$Realm/broker/telegram/endpoint"
    }
    default { throw 'Unknown choice. Nothing was changed.' }
}
