param([ValidateSet('Start','Stop','Update','Status','Render')][string]$Action='Start',[switch]$NoForward)
$ErrorActionPreference = 'Stop'
$env:Path += ';' + [Environment]::GetEnvironmentVariable('Path','User')
$root = (Resolve-Path "$PSScriptRoot/../..").Path
$source = (Resolve-Path "$root/../Server-develop").Path
$cluster = 'fitassistant-cluster'
$ctx = "kind-$cluster"
$ns = 'budget-nutritionist'
$node = "$cluster-control-plane"
$release = 'fitassistant-dev'
function Run($program,[string[]]$arguments) {
    & $program @arguments
    if ($LASTEXITCODE) { throw "$program failed (exit $LASTEXITCODE): $($arguments -join ' ')" }
}
function Test-DevCommand($program,[string[]]$arguments,[string]$expectedOutput) {
    # Windows PowerShell can turn redirected native stderr into a terminating error.
    $ErrorActionPreference = 'Continue'
    $PSNativeCommandUseErrorActionPreference = $false
    $output = & $program @arguments 2>$null
    if ($LASTEXITCODE -ne 0) { return $false }
    return !$expectedOutput -or (($output -join "`n").Trim() -eq $expectedOutput)
}
function Invoke-DevKubectl { Run kubectl (@('--context',$ctx) + $args) }
function Invoke-DevHelm { Run helm (@('--kube-context',$ctx) + $args) }
function PrepareChart($stage,$commit,$ip) {
    $chart = Join-Path $stage 'chart'
    Copy-Item "$PSScriptRoot/chart" $chart -Recurse
    $res = New-Item "$chart/resources" -ItemType Directory
    $apps = @(Get-ChildItem infrastructure/k8s/apps -Directory | Where-Object { Test-Path "$($_.FullName)/deployment.yaml" })
    Copy-Item infrastructure/k8s/recipe/envoy-client-tls.patch.yaml "$chart/envoy-client-tls.patch.yaml"
    $images = @{}
    foreach ($app in $apps) {
        $images[$app.Name] = "$($app.Name):dev-$commit"
        $dir = New-Item "$res/$($app.Name)" -ItemType Directory
        Copy-Item "$($app.FullName)/*.yaml" $dir
    }
    foreach ($group in 'gateway','infra') {
        $dir = New-Item "$res/$group" -ItemType Directory
        Copy-Item "infrastructure/k8s/$group/*.yaml" $dir
    }
    $compose = (Run docker @('compose','-f','infrastructure/docker-compose.local.yml','config','--format','json') | Out-String | ConvertFrom-Json)
    $events = @{kafka=$compose.services.kafka; 'schema-registry'=$compose.services.'schema-registry'}
    $values = @{images=$images; events=$events; phoneHost=$ip; revision=$commit; chartFingerprint=$chartFingerprint}
    [IO.File]::WriteAllText("$stage/values.json",($values | ConvertTo-Json -Depth 12))
    return $images
}
Set-Location $source
$stage = Join-Path ([IO.Path]::GetTempPath()) ("fitassistant-"+[guid]::NewGuid())
$lock = New-Object Threading.Mutex($false,'Local\FitAssistantDevServer')
$locked = $false
try {
    if ($Action -notin 'Render','Status') {
        try { $locked = $lock.WaitOne(0) } catch [Threading.AbandonedMutexException] { $locked = $true }
        if (!$locked) { throw 'Another server operation is in progress.' }
    }
    $dockerProbe = @('info','--format','{{.ServerVersion}}')
    $dockerReady = Test-DevCommand docker $dockerProbe
    if (!$dockerReady) {
        if ($Action -in 'Stop','Status') { Write-Host 'Docker Desktop is stopped or unavailable.'; return }
        $desktop = "$env:ProgramFiles\Docker\Docker\Docker Desktop.exe"
        if (!(Test-Path $desktop)) { throw 'Install Docker Desktop for Windows.' }
        Start-Process $desktop -WindowStyle Hidden
        foreach ($attempt in 1..60) {
            Start-Sleep 2
            $dockerReady = Test-DevCommand docker $dockerProbe
            if ($dockerReady) { break }
        }
        if (!$dockerReady) { throw 'Open Docker Desktop and check its Linux engine.' }
    }
    if ($Action -eq 'Status') {
        Run git @('status','--short','--branch')
        Run docker @('ps','-a','--filter',"label=io.x-k8s.kind.cluster=$cluster",'--format','{{.Names}} {{.Status}}')
        $running = @(Run docker @('ps','--filter',"label=io.x-k8s.kind.cluster=$cluster",'-q'))
        if (!$running.Count) { Write-Host 'FitAssistant cluster is stopped or has not been created yet.'; return }
        Invoke-DevKubectl -n $ns get 'pods,deployments,pvc'
        Invoke-DevHelm list -A
        $releases = @(Invoke-DevHelm list -n $ns --short)
        if ($releases -contains $release) {
            $installed = Invoke-DevHelm get values $release -n $ns -o json | Out-String | ConvertFrom-Json
            if ($installed.revision -eq 'bootstrap') {
                Write-Host 'Infrastructure is installed. Application images are still pending.'
            } else {
                Write-Host "Deployed develop commit: $($installed.revision)"
            }
        }
        return
    }
    if ($Action -eq 'Stop') {
        $nodes = @(Run docker @('ps','--filter',"label=io.x-k8s.kind.cluster=$cluster",'-q'))
        if ($nodes.Count) { Run docker (@('stop') + $nodes) }
        Write-Host 'FitAssistant stopped.'
        return
    }
    if ((Run git @('branch','--show-current')) -ne 'develop' -or (Run git @('status','--porcelain'))) { throw 'Server-develop must be a clean develop worktree.' }
    if ($Action -eq 'Update') { Run git @('pull','--ff-only','origin','develop') }
    $commit = Run git @('rev-parse','--short=12','HEAD')
    $ts = "$env:ProgramFiles\Tailscale\tailscale.exe"
    $ip = Run $ts @('ip','-4')
    if (!$ip) { throw 'Connect Tailscale first.' }
    [void](New-Item $stage -ItemType Directory)
    $chartFingerprint = (Get-ChildItem "$PSScriptRoot/chart" -Recurse -File | Sort-Object FullName | ForEach-Object {
        (Get-FileHash -LiteralPath $_.FullName).Hash
    }) -join '-'
    $images = PrepareChart $stage $commit $ip
    $chartArgs = @($release,"$stage/chart",'-n',$ns,'-f',"$stage/values.json")
    if ($Action -eq 'Render') {
        Run helm (@('lint',"$stage/chart",'-f',"$stage/values.json"))
        $rendered = (Run helm (@('template') + $chartArgs)) -join "`n"
        foreach ($svc in $images.Keys) {
            if (!$rendered.Contains($images[$svc])) { throw "Missing image in Helm output: $svc" }
        }
        foreach ($required in 'claimName: fitassistant-dev-postgres','name: keycloak-phone','kind: GRPCRoute','kind: StatefulSet','kind: GatewayClass','kind: BackendTLSPolicy') {
            if (!$rendered.Contains($required)) { throw "Missing from Helm output: $required" }
        }
        Write-Host "Helm render OK: $commit"
        return
    }
    Run docker @('info','--format','Docker {{.ServerVersion}}')
    $nodes = @(Run docker @('ps','-a','--filter',"label=io.x-k8s.kind.cluster=$cluster",'--format','{{.Names}}'))
    if (!$nodes.Count) { Run kind @('create','cluster','--name',$cluster,'--image','kindest/node:v1.31.4','--wait','3m') }
    else {
        $stopped = @(Run docker @('ps','-a','--filter',"label=io.x-k8s.kind.cluster=$cluster",'--filter','status=exited','--format','{{.Names}}'))
        if ($stopped.Count) { Run docker (@('start') + $stopped) }
        Run kind @('export','kubeconfig','--name',$cluster)
    }
    Write-Host "Waiting for Kubernetes API ($ctx)..."
    $apiProbe = @('--context',$ctx,'--request-timeout=3s','get','--raw=/readyz')
    $ready = $false
    foreach ($attempt in 1..45) {
        $ready = Test-DevCommand kubectl $apiProbe 'ok'
        if ($ready) { break }
        Start-Sleep 2
    }
    if (!$ready) { throw 'Kubernetes API did not become ready.' }
    . "$PSScriptRoot/release-state.ps1"
    Remove-StuckHelmRecord $ctx 'envoy-gateway-system' 'envoy-gateway'
    Remove-StuckHelmRecord $ctx $ns $release
    $deployed = @(Invoke-DevHelm list -n $ns --deployed --short)
    $old = if ($deployed -contains $release) { Invoke-DevHelm get values $release -n $ns -o json | Out-String | ConvertFrom-Json }
    $changed = $old.revision -ne $commit -or $old.phoneHost -ne $ip -or $old.chartFingerprint -ne $chartFingerprint
    $outdated = @()
    if ($changed -and $old -and $old.revision -ne 'bootstrap') {
        # Checked before the long build: such a deployment would only end in crashing pods.
        Invoke-DevKubectl -n $ns rollout status statefulset/postgres --timeout=10m
        $outdated = @(Get-OutdatedDatabases $ctx $ns $source)
    }
    if ($outdated.Count) {
        $advice = "The tables in $($outdated -join ', ') were made by an older version and cannot be upgraded. " +
            'Run 12-Reset-databases.cmd: it deletes the application data, login accounts stay.'
        if ($Action -eq 'Update') { throw $advice }
        Write-Warning "$advice Nothing new was deployed."
    } elseif ($changed) {
        $helmfile = Get-Content infrastructure/k8s/charts/helmfile.yaml -Raw
        $gateway = [regex]::Match($helmfile,'(?ms)^  - name: envoy-gateway\r?\n    namespace:.*?(?=^  - name:|\z)').Value
        $version = [regex]::Match($gateway,'(?m)^    version: "(v[\d.]+)"').Groups[1].Value
        if (!$version) { throw 'Cannot read Envoy Gateway version from helmfile.' }
        $valuesText = (($gateway -split '(?m)^    values:\s*\r?\n',2)[1] -split '\r?\n' | Where-Object { $_ -match '^      \S|^        ' }) -replace '^      - ',''
        $valuesText = $valuesText -replace '^        ',''
        [IO.File]::WriteAllLines("$stage/gateway.yaml",[string[]]$valuesText)
        Invoke-DevHelm upgrade --install envoy-gateway oci://docker.io/envoyproxy/gateway-helm --version $version -n envoy-gateway-system --create-namespace -f "$stage/gateway.yaml" --wait --timeout 20m
        if (!$old) {
            $bootstrap = @('upgrade','--install') + $chartArgs + @('--create-namespace','--set','bootstrap=true','--set-string','revision=bootstrap','--wait=hookOnly')
            Invoke-DevHelm @bootstrap
        }
        foreach ($svc in $images.Keys) {
            Write-Host "Building and loading $svc at $commit"
            if (!(Test-DevCommand docker @('image','inspect',$images[$svc]))) {
                Run docker @('build','-f','infrastructure/docker/Dockerfile.service','--build-arg',"SERVICE_NAME=$svc",'-t',$images[$svc],'.')
            }
            Run kind @('load','docker-image',$images[$svc],'--name',$cluster)
        }
        if (!$old -or $old.revision -eq 'bootstrap') {
            Invoke-DevKubectl -n $ns rollout status statefulset/postgres --timeout=20m
            Invoke-DevKubectl -n $ns rollout status deployment/kafka --timeout=10m
        }
        & "$PSScriptRoot/initialize-tls.ps1" -Context $ctx -Namespace $ns
        $upgrade = @('upgrade','--install') + $chartArgs + @('--create-namespace','--set','bootstrap=false','--wait','--timeout','20m')
        if ($old) { $upgrade += '--rollback-on-failure' }
        Invoke-DevHelm @upgrade

    }
    # With outdated tables some pods cannot start, and the forwarding below must still work.
    if (!$outdated.Count) { Invoke-DevKubectl -n $ns rollout status deployment --timeout=5m }
} finally {
    if (Test-Path -LiteralPath $stage) {
        $resolved=(Resolve-Path -LiteralPath $stage).Path
        if ([IO.Path]::GetDirectoryName($resolved).TrimEnd('\') -eq [IO.Path]::GetTempPath().TrimEnd('\') -and [IO.Path]::GetFileName($resolved) -match '^fitassistant-[a-f0-9-]{36}$') { Remove-Item -LiteralPath $resolved -Recurse -Force }
    }
    if ($locked) { $lock.ReleaseMutex() }
    $lock.Dispose()
}
# The forwarding loop never returns, so an unattended update leaves it to the window that is already open.
if (!$NoForward) { & "$root/scripts/start-tailscale-dev.ps1" }
