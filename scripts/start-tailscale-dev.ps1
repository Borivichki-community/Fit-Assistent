param([switch]$UpdateLocalProperties)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot
$ts = Get-Command tailscale -ErrorAction SilentlyContinue
if (!$ts) { $ts = Get-Item "$env:ProgramFiles\Tailscale\tailscale.exe" -ErrorAction SilentlyContinue }
if (!$ts) { throw 'Install Tailscale for Windows and sign in.' }
$exe = if ($ts.Source) { $ts.Source } else { $ts.FullName }
$status = & $exe status --json | ConvertFrom-Json
if ($status.BackendState -ne 'Running') { throw 'Open Tailscale, sign in and connect first.' }
$ip = (& $exe ip -4 | Select-Object -First 1)
if ($LASTEXITCODE -or ![ipaddress]::TryParse($ip,[ref]([ipaddress]$null))) { throw 'No Tailscale IPv4 address.' }
if ($UpdateLocalProperties) {
    $file = Join-Path $root 'local.properties'
    $content = if (Test-Path $file) { [IO.File]::ReadAllText($file) } else { '' }
    $line = "DEV_BACKEND_HOST=$ip"
    if ($content -match '(?m)^[ \t]*DEV_BACKEND_HOST[ \t]*[:=]') {
        $content = [regex]::Replace($content,'(?m)^[ \t]*DEV_BACKEND_HOST[ \t]*[:=][^\r\n]*',$line)
    } else { $content = $content.TrimEnd() + [Environment]::NewLine + $line + [Environment]::NewLine }
    [IO.File]::WriteAllText($file,$content)
}
# Windows Firewall COM exposes persistent rules to standard users.
$ruleConfigured = $false
try {
    $firewall = New-Object -ComObject HNetCfg.FwPolicy2
    $rule = $firewall.Rules.Item('FitAssistant Tailscale dev')
    $ports = $rule.LocalPorts -split ','
    $ruleConfigured = $rule.Enabled -and $rule.Direction -eq 1 -and $rule.Action -eq 1 -and
        $rule.Protocol -eq 6 -and ($rule.Profiles -band 6) -eq 6 -and
        $ports -contains '8080' -and $ports -contains '9090' -and
        $rule.Interfaces -contains 'Tailscale' -and
        (($rule.LocalAddresses -split ',') -contains $ip -or ($rule.LocalAddresses -split ',') -contains "$ip-$ip")
} catch {
    Write-Verbose $_.Exception.Message
}
if (!$ruleConfigured) {
    Write-Warning 'For phone access, run this once in Administrator PowerShell:'
    Write-Host "New-NetFirewallRule -DisplayName 'FitAssistant Tailscale dev' -Direction Inbound -Action Allow -Protocol TCP -LocalPort 8080,9090 -LocalAddress $ip -InterfaceAlias 'Tailscale' -Profile Private,Public"
}
$context = 'kind-fitassistant-cluster'
$ns = 'budget-nutritionist'
$kubectl = (Get-Command kubectl.exe).Source
$url = "http://${ip}:8080/realms/FitAssistant/.well-known/openid-configuration"
$mutex = New-Object Threading.Mutex($false,'Local\FitAssistantPortForwards')
$ownsMutex = $false
$forwards = @()

function Start-Forward($forward) {
    $listeners = @(Get-NetTCPConnection -State Listen -LocalPort $forward.Port -ErrorAction SilentlyContinue)
    $owner = $listeners | Where-Object { $_.LocalAddress -in '0.0.0.0',$ip } | Select-Object -First 1
    if ($owner) {
        $process = Get-CimInstance Win32_Process -Filter "ProcessId=$($owner.OwningProcess)"
        if ($process.Name -eq 'kubectl.exe' -and $process.CommandLine -like "*$context*" -and $process.CommandLine -like "*svc/$($forward.Service) *") {
            $forward.Process = Get-Process -Id $owner.OwningProcess -ErrorAction SilentlyContinue
            return
        }
        if ($forward.Port -eq 9090 -and $owner.LocalAddress -eq '0.0.0.0') {
            $mapping = & docker port fitassistant-cluster-control-plane 9090/tcp
            if ($LASTEXITCODE -eq 0 -and $mapping -contains '0.0.0.0:9090') { $forward.External = $true; return }
        }
        throw "Port $($forward.Port) for $($forward.Service) is in use by PID $($owner.OwningProcess) ($($process.Name))."
    }
    $address = if ($listeners.LocalAddress -contains '127.0.0.1') { $ip } else { '0.0.0.0' }
    if (!$forward.StdErr) {
        $forward.StdOut = [IO.Path]::GetTempFileName()
        $forward.StdErr = [IO.Path]::GetTempFileName()
    }
    $forward.Process = Start-Process -FilePath $kubectl -ArgumentList @(
        '--context',$context,'-n',$forward.Namespace,'port-forward','--pod-running-timeout=20s',
        '--address',$address,"svc/$($forward.Service)","$($forward.Port):$($forward.Port)"
    ) -RedirectStandardOutput $forward.StdOut -RedirectStandardError $forward.StdErr -PassThru -WindowStyle Hidden
    $forward.OwnsProcess = $true
    # Keep the process handle available for reading its exit code after it exits.
    try { $null = $forward.Process.Handle } catch { Write-Verbose $_.Exception.Message }
}

function Test-ForwardEndpoints {
    try {
        $doc = Invoke-RestMethod $url -TimeoutSec 3
        if ($doc.authorization_endpoint -ne "http://${ip}:8080/realms/FitAssistant/protocol/openid-connect/auth") { return $false }
        $client = New-Object Net.Sockets.TcpClient
        try {
            $connection = $client.ConnectAsync([ipaddress]$ip,9090)
            return $connection.Wait(1500) -and $client.Connected
        } finally {
            $client.Dispose()
        }
    } catch { return $false }
}

try {
    try { $ownsMutex = $mutex.WaitOne(0) } catch [Threading.AbandonedMutexException] { $ownsMutex = $true }
    if (!$ownsMutex) {
        if (Test-ForwardEndpoints) { Write-Host 'Keycloak discovery OK / Envoy TCP OK.' }
        Write-Host 'Another FitAssistant window manages ports 8080 and 9090. Keep that window open.'
        return
    }
    $svcs = & $kubectl --context $context -n envoy-gateway-system get svc -l gateway.envoyproxy.io/owning-gateway-name=main-gateway -o json
    if ($LASTEXITCODE) { throw 'Cannot reach kind-fitassistant-cluster.' }
    $envoys = @(($svcs | ConvertFrom-Json).items | Where-Object { $_.spec.ports.port -contains 9090 })
    if ($envoys.Count -ne 1) { throw 'Expected one Envoy service for main-gateway with port 9090.' }
    $selector = ($envoys[0].spec.selector.psobject.Properties | ForEach-Object { "$($_.Name)=$($_.Value)" }) -join ','
    if (!$selector) { throw 'Envoy service has no pod selector.' }
    & $kubectl --context $context -n envoy-gateway-system wait pod -l $selector --for=condition=Ready --timeout=10m
    if ($LASTEXITCODE) { throw 'Envoy is not ready; check its pods before retrying.' }
    $forwards = @(
        [pscustomobject]@{Namespace=$ns; Service='keycloak'; Port=8080; Process=$null; OwnsProcess=$false; External=$false; Attempts=0; NextTry=$null; StdOut=$null; StdErr=$null}
        [pscustomobject]@{Namespace='envoy-gateway-system'; Service=$envoys[0].metadata.name; Port=9090; Process=$null; OwnsProcess=$false; External=$false; Attempts=0; NextTry=$null; StdOut=$null; StdErr=$null}
    )
    foreach ($forward in $forwards) { Start-Forward $forward }

    Write-Host "Open on phone: $url"
    $readySince = $null
    $everReady = $false
    $deadline = (Get-Date).AddSeconds(180)
    while ($true) {
        foreach ($forward in $forwards) {
            if ($forward.External -or ($forward.Process -and !$forward.Process.HasExited)) { continue }
            if ($forward.Process) {
                $forward.Process.WaitForExit()
                if ($readySince -and ((Get-Date) - $readySince).TotalSeconds -ge 30) {
                    foreach ($entry in $forwards) { $entry.Attempts = 0; $entry.NextTry = $null }
                }
                $detail = if ($forward.StdErr) { (Get-Content -LiteralPath $forward.StdErr -Tail 12) -join ' ' }
                $why = "$($forward.Service) on port $($forward.Port) stopped"
                if ($null -ne $forward.Process.ExitCode) { $why += " (exit code $($forward.Process.ExitCode))" }
                $why += '.'
                if ($detail) { $why += " $detail" }
                Write-Warning $why
                $forward.Process.Dispose()
                $forward.Process = $null
                $forward.OwnsProcess = $false
            }
            $readySince = $null
            # An update replaces pods, so a forward can fail for minutes. It is retried until the window is closed.
            if ($forward.NextTry -and (Get-Date) -lt $forward.NextTry) { continue }
            $forward.Attempts++
            $forward.NextTry = (Get-Date).AddSeconds([Math]::Min(30, 2 * $forward.Attempts))
            Write-Host "Reconnecting $($forward.Service) on port $($forward.Port), attempt $($forward.Attempts)."
            try { Start-Forward $forward } catch { Write-Warning $_.Exception.Message }
        }
        if (!$readySince -and (Test-ForwardEndpoints)) {
            $readySince = Get-Date
            $everReady = $true
            Write-Host 'Keycloak discovery OK / Envoy TCP OK. Keep this window open. Ctrl+C closes these forwards.'
        }
        if (!$everReady -and (Get-Date) -gt $deadline) {
            foreach ($forward in $forwards) {
                if ($forward.StdErr) { Get-Content -LiteralPath $forward.StdErr -Tail 12 | Write-Host }
            }
            throw "The port forwards did not pass both checks (Keycloak on 8080 and Envoy on 9090)."
        }
        Start-Sleep 2
    }
} finally {
    foreach ($forward in $forwards) {
        if ($forward.Process) {
            if ($forward.OwnsProcess -and !$forward.Process.HasExited) {
                $forward.Process.Kill()
                $forward.Process.WaitForExit()
            }
            $forward.Process.Dispose()
        }
        if ($forward.StdOut) { Remove-Item -LiteralPath $forward.StdOut -ErrorAction SilentlyContinue }
        if ($forward.StdErr) { Remove-Item -LiteralPath $forward.StdErr -ErrorAction SilentlyContinue }
    }
    if ($ownsMutex) { $mutex.ReleaseMutex() }
    $mutex.Dispose()
}
