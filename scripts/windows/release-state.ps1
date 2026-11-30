# Checks of the development server before a deployment. Dot-sourced by server.ps1.
# ASCII only: Windows PowerShell 5.1 reads scripts without a BOM as ANSI.

# Helm keeps one secret per release revision. A run that was interrupted (closed window, restarted PC)
# leaves a "pending-..." record, and every next upgrade fails with "another operation is in progress".
# Only that record is removed: nothing running in the cluster is changed.
function Remove-StuckHelmRecord([string]$Context, [string]$Namespace, [string]$Release) {
    $json = & kubectl --context $Context -n $Namespace get secret -l "owner=helm,name=$Release" -o json
    if ($LASTEXITCODE) { throw "Cannot read the Helm records of $Release" }
    $records = ($json | Out-String | ConvertFrom-Json).items
    foreach ($record in @($records | Where-Object { $_.metadata.labels.status -like 'pending-*' })) {
        $name = $record.metadata.name
        Write-Host "The previous deployment of $Release was interrupted. Removing its unfinished record $name."
        & kubectl --context $Context -n $Namespace delete secret $name | Write-Host
        if ($LASTEXITCODE) { throw "Cannot remove the unfinished record $name" }
    }
}

# Names the databases whose tables were made by change sets that the new version no longer has.
# Such a database cannot be upgraded: Liquibase would try to create the existing tables again.
function Get-OutdatedDatabases([string]$Context, [string]$Namespace, [string]$Source) {
    $databases = [ordered]@{
        'profile-service'       = 'profile_db'
        'catalog-price-service' = 'catalog_db'
        'diary-service'         = 'diary_db'
        'recipe-ai-service'     = 'recipe_db'
    }
    # XML: <changeSet id="x" ...>; YAML: an indented "id: x" line.
    $pattern = '(?m)<changeSet\s+id="([^"]+)"|^\s+id:\s*["'']?([^\s"'']+)'
    foreach ($app in $databases.Keys) {
        $folder = Join-Path $Source "backend/$app/src/main/resources/db/changelog"
        if (!(Test-Path -LiteralPath $folder)) { continue }
        $known = @(Get-ChildItem -LiteralPath $folder -Recurse -File |
            Where-Object { $_.Extension -in '.xml', '.yaml', '.yml' } |
            ForEach-Object { [regex]::Matches((Get-Content -LiteralPath $_.FullName -Raw), $pattern) } |
            ForEach-Object { if ($_.Groups[1].Success) { $_.Groups[1].Value } else { $_.Groups[2].Value } })
        $previous = $ErrorActionPreference
        $ErrorActionPreference = 'Continue'
        $applied = & kubectl --context $Context -n $Namespace exec statefulset/postgres '--' `
            psql -U postgres -d $databases[$app] -At -c 'SELECT id FROM databasechangelog' 2>$null
        $code = $LASTEXITCODE
        $ErrorActionPreference = $previous
        # No database or no tables yet: the first start creates them.
        if ($code) { continue }
        $unknown = @($applied | Where-Object { $_ -and ($known -notcontains "$_".Trim()) })
        if ($unknown.Count) { $databases[$app] }
    }
}
