@echo off
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\windows\smoke-test.ps1" %*
set "fitExit=%ERRORLEVEL%"
if not "%fitExit%"=="0" echo Some checks failed. See the list above.
pause
exit /b %fitExit%
