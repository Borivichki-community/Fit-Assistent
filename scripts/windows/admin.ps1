# Read-only admin page of the development server: what runs, what fails and what the app reported.
# Opens only on the Tailscale address and asks for a password (user name: admin).
# ASCII only: Windows PowerShell 5.1 reads scripts without a BOM as ANSI.
param(
    [int]$Port = 8090,
    [string]$Address,
    [switch]$ResetPassword,
    [string]$Context = 'kind-fitassistant-cluster',
    [string]$Namespace = 'budget-nutritionist',
    [string]$DataDirectory = (Join-Path $env:LOCALAPPDATA 'FitAssistant')
)
$ErrorActionPreference = 'Stop'
$env:Path += ';' + [Environment]::GetEnvironmentVariable('Path', 'User')
$OutputEncoding = New-Object Text.UTF8Encoding($false)
try { [Console]::OutputEncoding = $OutputEncoding } catch { Write-Verbose 'No console output encoding' }
. "$PSScriptRoot/admin-core.ps1"

$passwordFile = Join-Path $DataDirectory 'admin-password.json'
if ($ResetPassword -or -not (Test-Path -LiteralPath $passwordFile)) {
    Write-Host 'Set the password of the admin page (at least 8 characters). The user name is admin.'
    $secure = Read-Host 'Password' -AsSecureString
    $plain = [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure))
    if ($plain.Length -lt 8) { throw 'The password is shorter than 8 characters.' }
    [void](New-Item -ItemType Directory -Force $DataDirectory)
    New-PasswordRecord $plain | ConvertTo-Json | Set-Content -LiteralPath $passwordFile -Encoding ascii
}
$record = Get-Content -LiteralPath $passwordFile -Raw | ConvertFrom-Json

if (-not $Address) {
    $Address = & "$env:ProgramFiles\Tailscale\tailscale.exe" ip -4 | Select-Object -First 1
    if (-not $Address) { throw 'Connect Tailscale first.' }
}
$listener = New-Object Net.Sockets.TcpListener([Net.IPAddress]::Parse($Address), $Port)
$listener.Start()
Write-Host "Admin page: http://${Address}:$Port  (user name: admin). Close this window to stop it."

$readData = { Get-AdminData $Context $Namespace (Join-Path $DataDirectory 'updates') }
try {
    while ($true) {
        if (-not $listener.Pending()) { Start-Sleep -Milliseconds 200; continue }
        $client = $listener.AcceptTcpClient()
        try {
            $client.ReceiveTimeout = 5000
            $client.SendTimeout = 15000
            $stream = $client.GetStream()
            $reader = New-Object IO.StreamReader($stream, [Text.Encoding]::ASCII)
            $requestLine = $reader.ReadLine()
            if (-not $requestLine) { continue }
            $authorization = ''
            foreach ($number in 1..80) {
                $header = $reader.ReadLine()
                if (-not $header) { break }
                if ($header -like 'Authorization:*') { $authorization = $header.Substring(14).Trim() }
            }
            $answer = Get-AdminResponse $requestLine $authorization $record "$PSScriptRoot/admin.html" $readData
            if ($answer.authenticate -and $authorization) { Start-Sleep -Seconds 1 }
            $head = "HTTP/1.1 $($answer.status)`r`nContent-Type: $($answer.type)`r`nContent-Length: $($answer.body.Length)`r`n" +
                "Cache-Control: no-store`r`nConnection: close`r`nX-Content-Type-Options: nosniff`r`nX-Frame-Options: DENY`r`n" +
                "Content-Security-Policy: default-src 'self'; script-src 'unsafe-inline'; style-src 'unsafe-inline'`r`n"
            if ($answer.authenticate) { $head += "WWW-Authenticate: Basic realm=`"FitAssistant`", charset=`"UTF-8`"`r`n" }
            $bytes = [Text.Encoding]::ASCII.GetBytes("$head`r`n")
            $stream.Write($bytes, 0, $bytes.Length)
            $stream.Write($answer.body, 0, $answer.body.Length)
        } catch {
            Write-Warning "A request failed: $($_.Exception.Message)"
        } finally {
            $client.Close()
        }
    }
} finally {
    $listener.Stop()
}
