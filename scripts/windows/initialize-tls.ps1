param(
    [string]$Context = 'kind-fitassistant-cluster',
    [string]$Namespace = 'budget-nutritionist'
)

$ErrorActionPreference = 'Stop'
$openssl = Get-Command openssl.exe -ErrorAction SilentlyContinue
if ($openssl) {
    $opensslPath = $openssl.Source
} else {
    $git = Get-Command git.exe
    $gitHome = Split-Path (Split-Path $git.Source)
    $opensslPath = Join-Path $gitHome 'usr/bin/openssl.exe'
}
if (!(Test-Path -LiteralPath $opensslPath)) {
    throw 'OpenSSL was not found. Git for Windows supplies it in usr/bin.'
}

$secrets = @(
    @{Namespace=$Namespace; Name='recipe-server-tls'},
    @{Namespace=$Namespace; Name='recipe-diary-client-tls'},
    @{Namespace='envoy-gateway-system'; Name='recipe-envoy-client-tls'}
)
foreach ($entry in $secrets) {
    $raw = & kubectl --context $Context -n $entry.Namespace get secret $entry.Name -o json
    if ($LASTEXITCODE) { throw "Cannot read the local TLS secret $($entry.Name)." }
    $secret = $raw | ConvertFrom-Json
    $key = [Text.Encoding]::ASCII.GetString([Convert]::FromBase64String($secret.data.'tls.key'))
    if ($key.StartsWith('-----BEGIN PRIVATE KEY-----')) { continue }

    $pkcs8 = $key | & $opensslPath pkcs8 -topk8 -nocrypt
    if ($LASTEXITCODE -or !$pkcs8 -or $pkcs8[0] -ne '-----BEGIN PRIVATE KEY-----') {
        throw "Cannot convert the local TLS key for $($entry.Name)."
    }
    $secret.data.'tls.key' = [Convert]::ToBase64String([Text.Encoding]::ASCII.GetBytes(($pkcs8 -join "`n") + "`n"))
    $secret | ConvertTo-Json -Depth 35 -Compress | & kubectl --context $Context -n $entry.Namespace replace -f -
    if ($LASTEXITCODE) { throw "Cannot save the local TLS secret $($entry.Name)." }
}
