@echo off
setlocal EnableExtensions
cd /d "%~dp0"
title MergeClient 1.0.0 - All-in-One Builder

echo ==================================================
echo             MERGECLIENT 1.0.0 BUILDER
echo ==================================================
echo Builds one exact Fabric PvP JAR for every 1.21.1 - 1.21.11 release,
echo then packages the Windows launcher. Version selection is automatic in-game.
echo Minecraft 26.x and 1.8.9 are listed but still need independent code ports.
echo.

where node >nul 2>nul
if errorlevel 1 (
  echo ERROR: Install Node.js 20 or newer: https://nodejs.org/
  goto :fail
)
for /f "delims=" %%n in ('node -p "process.versions.node.split('.')[0]"') do set NODE_MAJOR=%%n
if not defined NODE_MAJOR (
  echo ERROR: Could not detect the Node.js version.
  goto :fail
)
if %NODE_MAJOR% LSS 20 (
  echo ERROR: Node.js 20 or newer is required. Detected %NODE_MAJOR%.
  goto :fail
)
where java >nul 2>nul
if errorlevel 1 (
  echo ERROR: Install JDK 25. It runs the current Fabric Loom build toolchain.
  goto :fail
)
for /f "delims=" %%j in ('powershell -NoProfile -Command "$v=(java --version 2^>^&1 | Out-String); if($v -match '(?m)(?:openjdk|java)\s+(\d+)') {[int]$Matches[1]} else {exit 2}"') do set JAVA_MAJOR=%%j
if not defined JAVA_MAJOR (
  echo ERROR: Could not detect Java version. Install JDK 25 or newer.
  goto :fail
)
if %JAVA_MAJOR% LSS 25 (
  echo ERROR: Fabric Loom 1.18.4 needs Java 25 to run Gradle. Detected Java %JAVA_MAJOR%.
  goto :fail
)
if not exist "game-mod\gradlew.bat" (
  echo ERROR: Gradle Wrapper is missing from game-mod.
  goto :fail
)
echo Detected Java %JAVA_MAJOR%; the Gradle Wrapper pins Gradle 9.8.2.
echo.

echo [1/4] Checking launcher compatibility tests...
call npm test
if errorlevel 1 goto :fail

echo [2/4] Resolving version-matched Fabric metadata and building all 1.21.x PvP variants...
call node scripts\build-fabric-variants.js
if errorlevel 1 (
  echo ERROR: One or more 1.21.x variants failed. See the build output above.
  goto :fail
)

echo [3/4] Installing launcher dependencies...
call npm install
if errorlevel 1 goto :fail

echo [4/4] Packaging the Windows installer...
call npm run dist:win
if errorlevel 1 goto :fail

echo.
echo ==================================================
echo BUILD COMPLETE
echo Windows installer: release\
echo Bundled PvP builds: exact versions 1.21.1 through 1.21.11
echo The launcher installs the matching Fabric Loader and Fabric API automatically.
echo 26.1, 26.2, 26.3 and 1.8.9 remain disabled for PvP until their separate ports are built.
echo ==================================================
if exist release explorer "%~dp0release"
pause
exit /b 0

:fail
echo.
echo BUILD STOPPED. No installer has been marked as complete.
pause
exit /b 1
