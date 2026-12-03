param(
    # Address the phone uses. Defaults to the Tailscale IPv4 of this PC.
    [string]$HostName,
    [string]$User = 'testuser',
    [string]$UserPassword,
    [string]$Coach = 'coach',
    [string]$CoachPassword,
    # Skip the request that spends one model call.
    [switch]$SkipAi,
    [string]$Context = 'kind-fitassistant-cluster',
    [string]$Namespace = 'budget-nutritionist'
)

# Smoke test of a deployed server: sign-in, one call to every service, coach access, AI, recent errors.
# Test account passwords default to the ones in infrastructure/k8s/infra/03-keycloak.yaml.
# ASCII only: Windows PowerShell 5.1 reads scripts without a BOM as ANSI.
$ErrorActionPreference = 'Stop'
$env:Path += ';' + [Environment]::GetEnvironmentVariable('Path', 'User')
# No byte order mark in text piped to native programs: grpcurl cannot parse a request that starts with it.
$OutputEncoding = New-Object Text.UTF8Encoding($false)
try { [Console]::InputEncoding = $OutputEncoding } catch { Write-Verbose "No console input encoding" }
$root = (Resolve-Path "$PSScriptRoot/../..").Path
$proto = Join-Path $root 'proto'
$grpcurlImage = 'fullstorydev/grpcurl:v1.9.1'
$failures = New-Object System.Collections.Generic.List[string]

function Write-Check([string]$state, [string]$name, [string]$detail) {
    $color = @{ OK = 'Green'; FAIL = 'Red'; WARN = 'Yellow'; SKIP = 'DarkGray' }[$state]
    Write-Host ("[{0,-4}] {1} {2}" -f $state, $name, $detail) -ForegroundColor $color
    if ($state -eq 'FAIL') { $failures.Add("$name $detail") }
}

if (!$HostName) {
    $tailscale = "$env:ProgramFiles\Tailscale\tailscale.exe"
    if (Test-Path -LiteralPath $tailscale) { $HostName = (& $tailscale ip -4 | Select-Object -First 1) }
    if (!$HostName) { $HostName = '127.0.0.1' }
}
$realm = "http://${HostName}:8080/realms/FitAssistant"
Write-Host "Server: $HostName"

function Test-Port([int]$port) {
    $client = New-Object Net.Sockets.TcpClient
    try { return $client.ConnectAsync($HostName, $port).Wait(3000) -and $client.Connected }
    catch { return $false }
    finally { $client.Dispose() }
}
if (!(Test-Port 8080) -and !(Test-Port 9090)) {
    Write-Check FAIL 'Ports 8080 and 9090' 'do not answer: open the forwarding window (01-Start.cmd)'
    exit 3
}

$realmFile = Get-Content -LiteralPath "$root/infrastructure/k8s/infra/03-keycloak.yaml" -Raw
function Get-SeedPassword([string]$name) {
    $match = [regex]::Match($realmFile, "(?s)`"username`":\s*`"$name`".*?`"value`":\s*`"([^`"]+)`"")
    if ($match.Success) { return $match.Groups[1].Value }
    return $null
}
if (!$UserPassword) { $UserPassword = Get-SeedPassword $User }
if (!$CoachPassword) { $CoachPassword = Get-SeedPassword $Coach }

try {
    $discovery = Invoke-RestMethod -Uri "$realm/.well-known/openid-configuration" -TimeoutSec 20
    if ($discovery.issuer -eq $realm) { Write-Check OK 'Keycloak' 'discovery answers' }
    else { Write-Check FAIL 'Keycloak' "unexpected issuer $($discovery.issuer)" }
} catch {
    Write-Check FAIL 'Keycloak' "not reachable: $($_.Exception.Message)"
}

function Get-Session([string]$name, [string]$password) {
    if (!$password) { Write-Check FAIL "Sign-in $name" 'no password known'; return $null }
    try {
        $token = (Invoke-RestMethod -Uri "$realm/protocol/openid-connect/token" -Method Post -TimeoutSec 20 -Body @{
            grant_type = 'password'; client_id = 'fitassistant-mobile'; scope = 'openid'
            username = $name; password = $password
        }).access_token
        $payload = $token.Split('.')[1].Replace('-', '+').Replace('_', '/')
        $payload = $payload.PadRight($payload.Length + (4 - $payload.Length % 4) % 4, '=')
        $claims = [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($payload)) | ConvertFrom-Json
        Write-Check OK "Sign-in $name" ''
        return @{ Token = $token; Id = $claims.sub }
    } catch {
        Write-Check FAIL "Sign-in $name" $_.Exception.Message
        return $null
    }
}

$useLocalGrpcurl = [bool](Get-Command grpcurl -ErrorAction SilentlyContinue)
function Invoke-Grpc([string]$file, [string]$method, [hashtable]$body, [string]$token) {
    $request = $body | ConvertTo-Json -Depth 5 -Compress
    $importPath = '/proto'
    if ($useLocalGrpcurl) { $importPath = $proto }
    $arguments = @('-plaintext', '-max-time', '60', '-import-path', $importPath, '-proto', $file)
    if ($token) { $arguments += @('-H', "authorization: Bearer $token") }
    $arguments += @('-d', '@', "${HostName}:9090", $method)
    $previous = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    if ($useLocalGrpcurl) {
        $output = $request | & grpcurl @arguments 2>&1 | ForEach-Object { "$_" } | Out-String
    } else {
        $output = $request | & docker run -i --rm -v "${proto}:/proto:ro" $grpcurlImage @arguments 2>&1 | ForEach-Object { "$_" } | Out-String
    }
    $exit = $LASTEXITCODE
    $ErrorActionPreference = $previous
    $code = 'OK'
    if ($exit -ne 0) {
        $match = [regex]::Match($output, 'Code:\s*(\w+)')
        $code = 'NoConnection'
        if ($match.Success) { $code = $match.Groups[1].Value }
    }
    return @{ Code = $code; Text = $output.Trim() }
}

function Test-Call([string]$name, $result, [string[]]$expected) {
    if ($expected -contains $result.Code) { Write-Check OK $name $result.Code; return $true }
    $firstLines = ($result.Text -split "`r?`n" | Where-Object { $_ } | Select-Object -First 3) -join ' | '
    Write-Check FAIL $name "$($result.Code): $firstLines"
    return $false
}

$userSession = Get-Session $User $UserPassword
$coachSession = Get-Session $Coach $CoachPassword

if ($userSession) {
    $token = $userSession.Token
    $today = (Get-Date).ToString('yyyy-MM-dd')
    $profileFile = 'nutritionist/profile/v1/profile.proto'
    $catalogFile = 'nutritionist/catalog/v1/catalog.proto'
    $diaryFile = 'nutritionist/diary/v1/diary.proto'
    $recipeFile = 'nutritionist/recipe/v1/recipe.proto'

    [void](Test-Call 'Gateway rejects a call without a token' `
        (Invoke-Grpc $profileFile 'com.budgetntr.profile.v1.ProfileService/GetProfile' @{ userId = $userSession.Id } $null) `
        @('Unauthenticated'))
    [void](Test-Call 'Profile service' `
        (Invoke-Grpc $profileFile 'com.budgetntr.profile.v1.ProfileService/GetProfile' @{ userId = $userSession.Id } $token) `
        @('OK', 'NotFound'))

    $products = Invoke-Grpc $catalogFile 'nutritionist.catalog.v1.CatalogService/SearchProducts' @{ pageSize = 1 } $token
    if ((Test-Call 'Catalog service' $products @('OK')) -and $products.Text -notmatch '"products"') {
        Write-Check FAIL 'Catalog data' 'search returned no products'
    }

    [void](Test-Call 'Diary service' `
        (Invoke-Grpc $diaryFile 'com.budgetntr.diary.v1.DiaryService/GetDailyEntries' @{ date = $today; timeZone = 'Europe/Moscow' } $token) `
        @('OK'))
    [void](Test-Call 'Recipe service' `
        (Invoke-Grpc $recipeFile 'com.budgetntr.recipe.v1.RecipeAiService/ListCoachLinks' @{} $token) `
        @('OK'))

    if ($coachSession) {
        # PermissionDenied is fine when the two accounts are not linked: the diary service still got an answer
        # from the recipe service. Unavailable means the services cannot talk to each other.
        [void](Test-Call 'Coach access check (diary to recipe)' `
            (Invoke-Grpc $diaryFile 'com.budgetntr.diary.v1.DiaryService/GetDailyEntries' `
                @{ date = $today; timeZone = 'Europe/Moscow'; targetUserId = $userSession.Id } $coachSession.Token) `
            @('OK', 'PermissionDenied'))
    }

    if ($SkipAi) {
        Write-Check SKIP 'AI generation' ''
    } else {
        $plan = Invoke-Grpc $recipeFile 'com.budgetntr.recipe.v1.RecipeAiService/GenerateMealPlan' @{
            period = 'TARGET_PERIOD_BREAKFAST'; targetNutrition = @{ calories = 400 }
            maxBudgetMinor = 50000; currency = 'RUB'; userNote = "smoke $(Get-Date -Format o)"
        } $token
        if (Test-Call 'AI generation call' $plan @('OK')) {
            if ($plan.Text -match 'MENU_SOURCE_(GENERATED|CACHE)') { Write-Check OK 'AI answer' 'generated by the model' }
            else { Write-Check FAIL 'AI answer' 'template instead of the model: set the key (05-Set-AI-key.cmd) and read recipe-ai-service log' }
        }
    }
}

$previous = $ErrorActionPreference
$ErrorActionPreference = 'Continue'
foreach ($service in 'profile-service', 'catalog-price-service', 'diary-service', 'recipe-ai-service') {
    $log = & kubectl --context $Context -n $Namespace logs "deploy/$service" --since=10m --request-timeout=15s 2>$null
    if ($LASTEXITCODE) { Write-Check SKIP "Log $service" 'cluster is not reachable from here'; continue }
    $errors = @($log | Where-Object { $_ -match '"level":"ERROR"' })
    if ($errors.Count) {
        $message = [regex]::Match($errors[-1], '"message":"([^"]{0,160})').Groups[1].Value
        Write-Check WARN "Log $service" "$($errors.Count) errors in 10 minutes, last: $message"
    } else {
        Write-Check OK "Log $service" 'no errors in 10 minutes'
    }
}
$ErrorActionPreference = $previous

if ($failures.Count) {
    Write-Host "`nFAILED: $($failures.Count)" -ForegroundColor Red
    $failures | ForEach-Object { Write-Host " - $_" }
    # Exit code 2: only the model does not answer. The automatic update does not roll that back.
    if (@($failures | Where-Object { $_ -notlike 'AI *' }).Count) { exit 1 }
    exit 2
}
Write-Host "`nAll checks passed." -ForegroundColor Green
exit 0
