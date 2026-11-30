param(
    [string]$Context = 'kind-fitassistant-cluster',
    [string]$Namespace = 'budget-nutritionist'
)

# Stores the Gemini key in the cluster secret "recipe-llm" and restarts the recipe service.
# The key is typed hidden and never reaches the repository, shell history or process list.
# ASCII only: Windows PowerShell 5.1 reads scripts without a BOM as ANSI.
$ErrorActionPreference = 'Stop'
$env:Path += ';' + [Environment]::GetEnvironmentVariable('Path', 'User')
# No byte order mark in text piped to native programs: kubectl cannot parse a manifest that starts with it.
$OutputEncoding = New-Object Text.UTF8Encoding($false)
try { [Console]::InputEncoding = $OutputEncoding } catch { Write-Verbose "No console input encoding" }

$secure = Read-Host -Prompt 'Gemini API key' -AsSecureString
$pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
try {
    $key = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer).Trim()
} finally {
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer)
}
if ($key.Length -lt 20) { throw 'The key looks too short. Nothing was changed.' }

$manifest = @{
    apiVersion = 'v1'
    kind       = 'Secret'
    metadata   = @{ name = 'recipe-llm'; namespace = $Namespace }
    type       = 'Opaque'
    data       = @{ 'api-key' = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($key)) }
} | ConvertTo-Json -Depth 5 -Compress

$manifest | & kubectl --context $Context apply -f -
if ($LASTEXITCODE) { throw 'Cannot save the secret. Is the cluster running?' }

& kubectl --context $Context -n $Namespace rollout restart deployment/recipe-ai-service
if ($LASTEXITCODE) { throw 'The key is saved, but recipe-ai-service was not restarted.' }
& kubectl --context $Context -n $Namespace rollout status deployment/recipe-ai-service --timeout=5m
if ($LASTEXITCODE) { throw 'recipe-ai-service did not become ready.' }
Write-Host 'Done. Generate a dish in the app and check the result.'
