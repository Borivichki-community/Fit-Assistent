@echo off
rem Turns on automatic deployment of develop. "08-Auto-update.cmd -Uninstall" turns it off.
if "%~1"=="" (
  powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\windows\auto-update.ps1" -Install
) else (
  powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\windows\auto-update.ps1" %*
)
set "fitExit=%ERRORLEVEL%"
if not "%fitExit%"=="0" echo Operation failed. See the message above.
pause
exit /b %fitExit%
