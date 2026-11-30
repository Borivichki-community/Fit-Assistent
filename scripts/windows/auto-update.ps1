param(
    # Register or remove the scheduled task that runs this script every few minutes.
    [switch]$Install,
    [switch]$Uninstall,
    [ValidateRange(2, 120)][int]$IntervalMinutes = 5,
    # Return to the previous Helm revision when the checks after an update fail.
    [switch]$RollbackOnFailure,
    # Folder for the state file, logs and the optional telegram.json.
    [string]$DataDirectory = (Join-Path $env:LOCALAPPDATA 'FitAssistant\updates'),
    [string]$Context = 'kind-fitassistant-cluster',
    [string]$Namespace = 'budget-nutritionist',
    [string]$Release = 'fitassistant-dev'
)

# Deploys origin/develop to this server when it gets a new commit, checks the result and reports it.
# Run it from the clean "develop" working copy on the server (Server-develop).
# A commit that failed to deploy is not retried until develop moves again.
# ASCII only: Windows PowerShell 5.1 reads scripts without a BOM as ANSI.
$ErrorActionPreference = 'Stop'
$env:Path += ';' + [Environment]::GetEnvironmentVariable('Path', 'User')
$taskName = 'FitAssistant auto update'
$root = (Resolve-Path "$PSScriptRoot/../..").Path

if ($Uninstall) {
    Unregister-ScheduledTask -TaskName $taskName -Confirm:$false
    Write-Host 'Automatic updates are off.'
    return
}
if ($Install) {
    $arguments = "-NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File `"$PSCommandPath`" -IntervalMinutes $IntervalMinutes"
    if ($RollbackOnFailure) { $arguments += ' -RollbackOnFailure' }
    $action = New-ScheduledTaskAction -Execute 'powershell.exe' -Argument $arguments
    $trigger = New-ScheduledTaskTrigger -Once -At (Get-Date).AddMinutes(1) `
        -RepetitionInterval (New-TimeSpan -Minutes $IntervalMinutes)
    $settings = New-ScheduledTaskSettingsSet -MultipleInstances IgnoreNew -ExecutionTimeLimit (New-TimeSpan -Hours 2) `
        -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries
    Register-ScheduledTask -TaskName $taskName -Action $action -Trigger $trigger -Settings $settings -Force | Out-Null
    Write-Host "Automatic updates are on: every $IntervalMinutes minutes while you are signed in to Windows."
    Write-Host "Reports: $DataDirectory"
    return
}

[void](New-Item -ItemType Directory -Force $DataDirectory)
$stateFile = Join-Path $DataDirectory 'state.json'
$statusFile = Join-Path $DataDirectory 'last-status.txt'
$state = @{ deployed = ''; failed = '' }
if (Test-Path -LiteralPath $stateFile) {
    $saved = Get-Content -LiteralPath $stateFile -Raw | ConvertFrom-Json
    $state = @{ deployed = [string]$saved.deployed; failed = [string]$saved.failed }
}

function Send-Report([string]$text) {
    Set-Content -LiteralPath $statusFile -Value $text -Encoding UTF8
    Write-Host $text
    # Optional: {"token": "<bot token>", "chatId": "<chat id>"} in telegram.json, created by the server owner.
    $telegram = Join-Path $DataDirectory 'telegram.json'
    if (!(Test-Path -LiteralPath $telegram)) { return }
    try {
        $config = Get-Content -LiteralPath $telegram -Raw | ConvertFrom-Json
        $body = @{ chat_id = $config.chatId; text = $text } | ConvertTo-Json
        [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
        Invoke-RestMethod -Method Post -Uri "https://api.telegram.org/bot$($config.token)/sendMessage" `
            -ContentType 'application/json; charset=utf-8' -Body ([Text.Encoding]::UTF8.GetBytes($body)) -TimeoutSec 20 | Out-Null
    } catch {
        # The exception text may contain the request address with the token, so it is not printed.
        Write-Warning 'The Telegram message was not sent.'
    }
}

# Runs a script in a child PowerShell, appends its output to the log and returns the exit code.
function Invoke-Logged([string]$script, [string[]]$arguments, [string]$log) {
    $previous = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    & powershell.exe -NoProfile -ExecutionPolicy Bypass -File $script @arguments *>&1 |
        ForEach-Object { "$_" } | Out-File -LiteralPath $log -Append -Encoding utf8
    $code = $LASTEXITCODE
    $ErrorActionPreference = $previous
    return $code
}

$previous = $ErrorActionPreference
$ErrorActionPreference = 'Continue'
& git -C $root fetch --quiet origin develop 2>$null
$fetched = $LASTEXITCODE -eq 0
$latest = & git -C $root rev-parse --short=12 origin/develop 2>$null
$ErrorActionPreference = $previous
if (!$fetched -or !$latest) {
    Write-Warning 'Cannot read origin/develop. The next run tries again.'
    return
}
if ($latest -eq $state.deployed -or $latest -eq $state.failed) { return }

$log = Join-Path $DataDirectory ("{0:yyyyMMdd-HHmmss}-{1}.log" -f (Get-Date), $latest)
$subject = & git -C $root log -1 --format=%s origin/develop
Write-Host "Deploying $latest ..."
$code = Invoke-Logged "$PSScriptRoot/server.ps1" @('Update', '-NoForward') $log
if ($code -ne 0) {
    if (Select-String -LiteralPath $log -SimpleMatch 'Another server operation is in progress' -Quiet) {
        Write-Host 'Another server window is working. The next run tries again.'
        return
    }
    $state.failed = $latest
    $state | ConvertTo-Json | Set-Content -LiteralPath $stateFile -Encoding UTF8
    $tail = (Get-Content -LiteralPath $log -Tail 8) -join "`n"
    Send-Report "FitAssistant: deploy of $latest FAILED`n$subject`n$tail`nLog: $log"
    exit 1
}

# New pods need a moment, and the port forwards reconnect to them.
Start-Sleep -Seconds 45
$checkLog = "$log.check"
$check = Invoke-Logged "$PSScriptRoot/smoke-test.ps1" @() $checkLog
$problems = (Get-Content -LiteralPath $checkLog | Where-Object { $_ -match '^\[(FAIL|WARN)' } | Select-Object -First 12) -join "`n"

$state.deployed = $latest
$state.failed = ''
if ($check -eq 0) {
    $report = "FitAssistant: $latest deployed, all checks passed`n$subject"
} elseif ($check -eq 2) {
    $report = "FitAssistant: $latest deployed, the services work, AI does not answer`n$subject`n$problems"
} elseif ($check -eq 3) {
    $report = "FitAssistant: $latest deployed, NOT checked: ports 8080/9090 do not answer. Open 01-Start.cmd`n$subject"
} else {
    $report = "FitAssistant: $latest deployed, checks FAILED`n$subject`n$problems`nLog: $checkLog"
    if ($RollbackOnFailure) {
        $previous = $ErrorActionPreference
        $ErrorActionPreference = 'Continue'
        & helm --kube-context $Context -n $Namespace rollback $Release --wait --timeout 15m 2>&1 |
            ForEach-Object { "$_" } | Out-File -LiteralPath $checkLog -Append -Encoding utf8
        $rolledBack = $LASTEXITCODE -eq 0
        $ErrorActionPreference = $previous
        if ($rolledBack) {
            $state.deployed = ''
            $state.failed = $latest
            $report += "`nRolled back to the previous revision."
        } else {
            $report += "`nRollback FAILED, look at the log."
        }
    }
}
$state | ConvertTo-Json | Set-Content -LiteralPath $stateFile -Encoding UTF8
Send-Report $report
if ($check -ne 0 -and $check -ne 2) { exit 1 }
