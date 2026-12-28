@echo off
setlocal
cd /d "%~dp0"
call gradlew.bat :app:testDebugUnitTest :app:assembleDebug --console=plain
if errorlevel 1 (
  echo Build failed. Check the first error above.
  pause
  exit /b 1
)
explorer "%~dp0app\build\outputs\apk\debug"
