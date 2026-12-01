# Functions of the admin page: password, data of the server and HTTP answers. Dot-sourced by admin.ps1.
# ASCII only: Windows PowerShell 5.1 reads scripts without a BOM as ANSI. Texts are in admin.html.

function New-PasswordRecord([string]$Password) {
    $salt = New-Object byte[] 16
    [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($salt)
    $kdf = New-Object Security.Cryptography.Rfc2898DeriveBytes($Password, $salt, 100000)
    return @{ salt = [Convert]::ToBase64String($salt); hash = [Convert]::ToBase64String($kdf.GetBytes(32)) }
}

# Checks an "Authorization: Basic ..." header; the user name is always "admin".
function Test-AdminAccess($Record, [string]$Header) {
    if (-not $Header -or -not $Header.StartsWith('Basic ')) { return $false }
    try { $text = [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($Header.Substring(6).Trim())) } catch { return $false }
    $name, $password = $text -split ':', 2
    if ($name -cne 'admin' -or $null -eq $password) { return $false }
    $kdf = New-Object Security.Cryptography.Rfc2898DeriveBytes($password, [Convert]::FromBase64String($Record.salt), 100000)
    $actual = $kdf.GetBytes(32)
    $expected = [Convert]::FromBase64String($Record.hash)
    $difference = 0
    for ($i = 0; $i -lt 32; $i++) { $difference = $difference -bor ($actual[$i] -bxor $expected[$i]) }
    return $difference -eq 0
}

# Runs a read-only command; its error text never stops the page.
function Invoke-AdminCommand($Program, [string[]]$Arguments) {
    $ErrorActionPreference = 'Continue'
    $PSNativeCommandUseErrorActionPreference = $false
    $output = & $Program @Arguments 2>$null
    if ($LASTEXITCODE) { throw "$Program $($Arguments -join ' ') failed" }
    return $output
}

function ConvertFrom-JsonLines($Lines) { return ($Lines | Out-String | ConvertFrom-Json) }

function Get-AdminPods($Items) {
    foreach ($pod in $Items) {
        $containers = @($pod.status.containerStatuses | Where-Object { $_ })
        $waiting = @($containers | ForEach-Object { $_.state.waiting.reason } | Where-Object { $_ })
        $stopped = @($containers | ForEach-Object { $_.lastState.terminated.reason } | Where-Object { $_ })
        [ordered]@{
            name      = $pod.metadata.name
            phase     = $pod.status.phase
            ready     = @($containers | Where-Object { $_.ready }).Count
            total     = $containers.Count
            restarts  = [int](($containers | Measure-Object -Property restartCount -Sum).Sum)
            reason    = (@($waiting) + @($stopped) | Select-Object -Unique) -join ', '
            startedAt = $pod.status.startTime
        }
    }
}

# Errors and warnings of one service log, newest last.
function Get-LogProblems($Lines) {
    $errors = 0
    $warnings = 0
    $found = New-Object Collections.ArrayList
    foreach ($line in @($Lines)) {
        if ($line -notmatch '"level"\s*:\s*"(ERROR|WARN)"|\s(ERROR|WARN)\s|Exception[:\s]') { continue }
        $entry = $null
        if ($line.StartsWith('{')) { try { $entry = $line | ConvertFrom-Json } catch { $entry = $null } }
        if ($entry) {
            $level = "$($entry.level)"
            $text = "$($entry.message)"
            if ($entry.stack_trace) { $text += "`n$($entry.stack_trace)" }
            $time = "$($entry.timestamp)$($entry.'@timestamp')"
        } else {
            $level = if ($line -match '\sWARN\s') { 'WARN' } else { 'ERROR' }
            $text = $line
            $time = ''
        }
        if ($level -eq 'WARN') { $warnings++ } else { $errors++ }
        if ($text.Length -gt 3000) { $text = $text.Substring(0, 3000) }
        [void]$found.Add([ordered]@{ time = $time; level = $level; text = $text })
    }
    return [ordered]@{ errors = $errors; warnings = $warnings; entries = @($found | Select-Object -Last 20) }
}

function Get-AdminData([string]$Context, [string]$Namespace, [string]$UpdateDirectory) {
    $data = [ordered]@{
        generatedAt = (Get-Date).ToString('o'); problems = @(); containers = @(); pods = @(); logs = @()
        events = @(); releases = @(); version = ''; reports = @(); update = $null
    }
    $kube = @('--context', $Context, '-n', $Namespace)
    # Every part is read separately: a stopped cluster still shows what can be read.
    $parts = [ordered]@{
        docker   = {
            $data.containers = @(Invoke-AdminCommand docker @('ps', '-a', '--filter', 'label=io.x-k8s.kind.cluster', '--format', '{{.Names}}: {{.Status}}'))
        }
        services = { $data.pods = @(Get-AdminPods (ConvertFrom-JsonLines (Invoke-AdminCommand kubectl ($kube + @('get', 'pods', '-o', 'json')))).items) }
        logs     = {
            $names = @(Invoke-AdminCommand kubectl ($kube + @('get', 'deployments', '-o', 'name')))
            $data.logs = @(foreach ($name in $names) {
                    $lines = Invoke-AdminCommand kubectl ($kube + @('logs', $name, '--all-containers=true', '--since=1h', '--tail=3000'))
                    $result = Get-LogProblems $lines
                    $result.Insert(0, 'service', ($name -replace '^.*/', ''))
                    $result
                })
        }
        events   = {
            $items = (ConvertFrom-JsonLines (Invoke-AdminCommand kubectl ($kube + @('get', 'events', '--field-selector', 'type=Warning', '-o', 'json')))).items
            $data.events = @($items | Sort-Object { "$($_.lastTimestamp)$($_.eventTime)" } -Descending | Select-Object -First 20 | ForEach-Object {
                    [ordered]@{ time = "$($_.lastTimestamp)$($_.eventTime)"; object = $_.involvedObject.name; reason = $_.reason; message = $_.message; count = $_.count }
                })
        }
        releases = {
            $helm = @('--kube-context', $Context, '-n', $Namespace)
            $history = ConvertFrom-JsonLines (Invoke-AdminCommand helm ($helm + @('history', 'fitassistant-dev', '-o', 'json', '--max', '8')))
            $data.releases = @($history | ForEach-Object { $_ } | Sort-Object revision -Descending)
            $data.version = "$((ConvertFrom-JsonLines (Invoke-AdminCommand helm ($helm + @('get', 'values', 'fitassistant-dev', '-o', 'json')))).revision)"
        }
        reports  = {
            $sql = "select coalesce(json_agg(r), '[]') from (select report_id, kind, received_at, app_version, android_version, device_model, subject, comment, message, left(stack_trace, 6000) as stack_trace from client_error_reports order by received_at desc limit 40) r"
            $json = Invoke-AdminCommand kubectl ($kube + @('exec', 'statefulset/postgres', '--', 'psql', '-U', 'postgres', '-d', 'profile_db', '-At', '-c', $sql))
            $data.reports = @(ConvertFrom-JsonLines $json | ForEach-Object { $_ })
        }
    }
    foreach ($part in $parts.Keys) {
        try { . $parts[$part] } catch { $data.problems = @($data.problems) + "${part}: $($_.Exception.Message)" }
    }
    if ($UpdateDirectory -and (Test-Path -LiteralPath $UpdateDirectory)) {
        $log = Get-ChildItem -LiteralPath $UpdateDirectory -Filter '*.log' | Sort-Object LastWriteTime -Descending | Select-Object -First 1
        $status = Join-Path $UpdateDirectory 'last-status.txt'
        $data.update = [ordered]@{
            status = if (Test-Path -LiteralPath $status) { "$(Get-Content -LiteralPath $status -Raw -Encoding UTF8)" } else { '' }
            log    = if ($log) { $log.Name } else { '' }
            tail   = if ($log) { @(Get-Content -LiteralPath $log.FullName -Tail 40 -Encoding UTF8 | ForEach-Object { "$_" }) } else { @() }
        }
    }
    return $data
}

# Answers one request; $ReadData is called only for an authorised request of the data.
function Get-AdminResponse([string]$RequestLine, [string]$Authorization, $Record, [string]$PagePath, [scriptblock]$ReadData) {
    if (-not (Test-AdminAccess $Record $Authorization)) {
        return @{ status = '401 Unauthorized'; type = 'text/plain'; body = [byte[]]@(); authenticate = $true }
    }
    $method, $path = ($RequestLine -split ' ')[0, 1]
    if ($method -ne 'GET') { return @{ status = '405 Method Not Allowed'; type = 'text/plain'; body = [byte[]]@() } }
    if ($path -eq '/') { return @{ status = '200 OK'; type = 'text/html; charset=utf-8'; body = [IO.File]::ReadAllBytes($PagePath) } }
    if ($path -eq '/data') {
        $json = (& $ReadData) | ConvertTo-Json -Depth 8 -Compress
        return @{ status = '200 OK'; type = 'application/json; charset=utf-8'; body = [Text.Encoding]::UTF8.GetBytes($json) }
    }
    return @{ status = '404 Not Found'; type = 'text/plain'; body = [byte[]]@() }
}
