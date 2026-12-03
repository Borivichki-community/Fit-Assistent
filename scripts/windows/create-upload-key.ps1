# Creates the Google Play upload key and records it in local.properties (not in git).
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$keytool = @("$env:JAVA_HOME\bin\keytool.exe", "$env:ProgramFiles\Android\Android Studio\jbr\bin\keytool.exe", "D:\Android\Android Studio\jbr\bin\keytool.exe") |
    Where-Object { $_ -and (Test-Path $_) } | Select-Object -First 1
if (-not $keytool) { throw 'keytool not found. Install Android Studio or set JAVA_HOME.' }
$store = Join-Path $env:USERPROFILE 'fitassistant-upload.jks'
if (Test-Path $store) { throw "$store already exists. Keep it: losing the key blocks app updates." }
$secure = Read-Host 'Password for the new upload key (at least 8 characters)' -AsSecureString
$password = [Runtime.InteropServices.Marshal]::PtrToStringBSTR([Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure))
if ($password.Length -lt 8) { throw 'The password is too short.' }
$env:FIT_KEY_PASSWORD = $password
try {
    & $keytool -genkeypair -keystore $store -alias fitassistant -keyalg RSA -keysize 4096 -validity 10000 `
        -storepass:env FIT_KEY_PASSWORD -keypass:env FIT_KEY_PASSWORD -dname 'CN=FitAssistant'
    if ($LASTEXITCODE) { throw 'keytool failed' }
} finally { Remove-Item Env:FIT_KEY_PASSWORD }
$escaped = $store.Replace('\', '/')
$lines = @("RELEASE_KEYSTORE=$escaped", "RELEASE_STORE_PASSWORD=$password", "RELEASE_KEY_ALIAS=fitassistant", "RELEASE_KEY_PASSWORD=$password")
Add-Content -Path (Join-Path $root 'local.properties') -Value $lines -Encoding ASCII
Write-Host "Created $store. Make a backup copy outside this computer and remember the password."
