@echo off
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\windows\production-yandex-login.ps1"
set "fitExit=%ERRORLEVEL%"
if not "%fitExit%"=="0" echo Operation failed. See the message above.
pause
exit /b %fitExit%
