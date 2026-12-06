@echo off
setlocal
cd /d "%~dp0game-mod"
if not exist "gradlew.bat" (
  echo Gradle Wrapper was not found in game-mod.
  pause
  exit /b 1
)
where java >nul 2>nul
if errorlevel 1 (
  echo Install JDK 25 or newer to run the Gradle Wrapper.
  pause
  exit /b 1
)
call gradlew.bat build
if errorlevel 1 (
  echo Build failed. Check the Gradle output above.
  pause
  exit /b 1
)
echo Built mod JAR in game-mod\build\libs
pause
