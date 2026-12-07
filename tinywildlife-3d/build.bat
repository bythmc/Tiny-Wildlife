@echo off
setlocal
cd /d "%~dp0"
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0build.ps1"
set RESULT=%ERRORLEVEL%
echo.
if %RESULT% neq 0 (
    echo Fallo la compilacion. Mira errores.txt
) else (
    echo Listo. El jar quedo en build\libs
)
pause
exit /b %RESULT%
