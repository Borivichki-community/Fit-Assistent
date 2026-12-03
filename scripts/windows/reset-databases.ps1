param(
    [string]$Context = 'kind-fitassistant-cluster',
    [string]$Namespace = 'budget-nutritionist'
)

# Deletes the application databases of the development server and deploys develop again.
# Needed when the database schema was rewritten instead of migrated (the app is an MVP).
# Login accounts (keycloak_db) are not touched.
# ASCII only: Windows PowerShell 5.1 reads scripts without a BOM as ANSI.
$ErrorActionPreference = 'Stop'
$env:Path += ';' + [Environment]::GetEnvironmentVariable('Path', 'User')

$databases = [ordered]@{
    'profile-service'       = 'profile_db'
    'catalog-price-service' = 'catalog_db'
    'diary-service'         = 'diary_db'
    'recipe-ai-service'     = 'recipe_db'
}

function Invoke-ResetKubectl {
    $output = & kubectl --context $Context -n $Namespace @args
    if ($LASTEXITCODE) { throw "kubectl failed: $($args -join ' ')" }
    return $output
}

$pod = Invoke-ResetKubectl get pods -o name | Where-Object { $_ -like '*postgres*' } | Select-Object -First 1
if (-not $pod) { throw 'The database pod is not found. Start the server first (01-Start.cmd).' }

Write-Host 'This DELETES ALL application data on this server and cannot be undone:'
Write-Host '  profiles, diaries, products, recipes, meal plans, coach links, photos, error reports.'
Write-Host 'Login accounts stay. People fill in their profile again.'
$answer = (Read-Host -Prompt 'Type RESET to continue').Trim()
if ($answer -cne 'RESET') {
    Write-Host 'Nothing was changed.'
    return
}

$replicas = @{}
foreach ($app in $databases.Keys) {
    $count = [string](Invoke-ResetKubectl get "deployment/$app" -o 'jsonpath={.spec.replicas}')
    $replicas[$app] = if ($count -match '^[1-9]\d*$') { [int]$count } else { 1 }
}

$isDeployed = $false
try {
    foreach ($app in $databases.Keys) {
        Invoke-ResetKubectl scale "deployment/$app" --replicas=0 | Write-Host
    }
    foreach ($database in $databases.Values) {
        # FORCE closes the connections of pods that are still stopping.
        foreach ($statement in "DROP DATABASE IF EXISTS $database WITH (FORCE)", "CREATE DATABASE $database") {
            Invoke-ResetKubectl exec $pod '--' psql -U postgres -d postgres -v ON_ERROR_STOP=1 -c $statement | Write-Host
        }
    }
    Write-Host 'Databases are empty. Deploying develop...'
    & "$PSScriptRoot/server.ps1" -Action Update -NoForward
    $isDeployed = $true
} finally {
    # Helm may keep the zero set above, so the previous number of pods is restored here. After a failed
    # deployment the pods stay stopped: an old version would create its old tables in the empty databases.
    foreach ($app in $databases.Keys) {
        $count = if ($isDeployed) { $replicas[$app] } else { 0 }
        & kubectl --context $Context -n $Namespace scale "deployment/$app" "--replicas=$count" | Write-Host
    }
    if (-not $isDeployed) {
        Write-Host 'The deployment failed, the services are left stopped.'
        Write-Host 'Fix the error above and run 12-Reset-databases.cmd again.'
    }
}

foreach ($app in $databases.Keys) {
    Invoke-ResetKubectl rollout status "deployment/$app" --timeout=5m | Write-Host
}
Write-Host 'Done. Check the server with 07-Check-server.cmd.'
