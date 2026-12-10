@echo off
setlocal
cd /d "%~dp0"
start "SmartPrint Vite" cmd /k "npm run dev"
for /l %%i in (1,1,30) do (
    powershell -NoProfile -Command "try { $response = Invoke-WebRequest -UseBasicParsing -Uri 'http://127.0.0.1:5173' -TimeoutSec 1; if ($response.StatusCode -eq 200) { exit 0 } else { exit 1 } } catch { exit 1 }" >nul 2>nul
    if not errorlevel 1 goto openEdge
    timeout /t 1 /nobreak >nul
)
echo SmartPrint did not start at http://127.0.0.1:5173. Check the Vite terminal for errors.
exit /b 1
:openEdge
start "" "microsoft-edge:http://127.0.0.1:5173"
endlocal
