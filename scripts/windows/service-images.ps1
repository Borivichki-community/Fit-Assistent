# Images of the development server. Dot-sourced by server.ps1, which provides Run and Test-DevCommand.
# ASCII only: Windows PowerShell 5.1 reads scripts without a BOM as ANSI.

# An image is tagged with what it is built from, not with the commit: a service whose sources and
# shared parts did not change keeps its image, so nothing is built, loaded or restarted for it.
function Get-ServiceImages([string[]]$Services) {
    $common = @('gradlew', 'settings.gradle.kts', 'build.gradle.kts', 'gradle.properties', 'gradle', 'proto',
        'shared/contracts', '.dockerignore', 'infrastructure/docker/Dockerfile.services')
    # Every other module under backend is a library that services may depend on.
    $modules = & git ls-tree -d --name-only HEAD backend/
    if ($LASTEXITCODE) { throw 'Cannot list the backend modules' }
    $libraries = @($modules | Where-Object { $Services -notcontains ($_ -replace '^backend/', '') } | Sort-Object)
    $sha = [Security.Cryptography.SHA256]::Create()
    $images = @{}
    foreach ($service in $Services) {
        $specs = @(@($common) + $libraries + "backend/$service" | ForEach-Object { "HEAD:$_" })
        $ids = & git rev-parse $specs
        if ($LASTEXITCODE) { throw "Cannot read the sources of $service" }
        $bytes = [Text.Encoding]::UTF8.GetBytes(($ids -join ' '))
        $hash = [BitConverter]::ToString($sha.ComputeHash($bytes)).Replace('-', '').ToLower()
        $images[$service] = "${service}:dev-$($hash.Substring(0, 12))"
    }
    return $images
}

# Builds the images that do not exist yet, all of them in one Gradle run, and copies into the cluster
# only the images it does not have.
function Publish-ServiceImages($Images, [string]$Cluster, [string]$Node) {
    $names = @($Images.Keys | Sort-Object)
    $missing = @($names | Where-Object { !(Test-DevCommand docker @('image', 'inspect', $Images[$_])) })
    if ($missing.Count) {
        $list = $missing -join ' '
        Write-Host "Building in one Gradle run: $($missing -join ', ')"
        foreach ($service in $missing) {
            # The first call compiles every listed service, the next ones reuse that layer.
            Run docker @('build', '-f', 'infrastructure/docker/Dockerfile.services', '--build-arg', "SERVICES=$list",
                '--build-arg', "SERVICE_NAME=$service", '-t', $Images[$service], '.')
        }
    } else {
        Write-Host 'Service sources did not change: nothing to build.'
    }
    foreach ($service in $names) {
        $inCluster = Test-DevCommand docker @('exec', $Node, 'crictl', 'inspecti', "docker.io/library/$($Images[$service])")
        if (!$inCluster) { Run kind @('load', 'docker-image', $Images[$service], '--name', $Cluster) }
    }
}
