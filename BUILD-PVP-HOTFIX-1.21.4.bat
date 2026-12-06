@echo off
setlocal
cd /d "%~dp0"
title MergeClient 1.1.10 - PvP Hotfix Builder

echo.
echo ================================================
echo   MergeClient 1.1.10 - PvP 1.21.4 Hotfix
echo ================================================
echo.

where node >nul 2>nul
if errorlevel 1 (
  echo ERROR: Node.js is not installed or not on PATH.
  echo Install Node.js LTS, then run this file again.
  pause
  exit /b 1
)
where java >nul 2>nul
if errorlevel 1 (
  echo ERROR: Java is not installed or not on PATH.
  echo Install a Java 21 JDK, then run this file again.
  pause
  exit /b 1
)

if not exist "node_modules\electron-builder" (
  echo Installing launcher build dependencies...
  call npm ci
  if errorlevel 1 goto :failed
)

echo.
echo [1/3] Rebuilding the exact Minecraft 1.21.4 PvP mod JAR...
call npm run build:pvp-version -- 1.21.4
if errorlevel 1 goto :failed

echo.
echo [2/3] Running the MergeClient test suite...
call npm test
if errorlevel 1 goto :failed

echo.
echo [3/3] Building the Windows installer...
call npm run dist:win
if errorlevel 1 goto :failed

echo.
echo SUCCESS: release\MergeClient-Setup-1.1.10.exe
echo Install that build, then test PvP mode in a 1.21.4 world/server.
pause
exit /b 0

:failed
echo.
echo BUILD FAILED. Copy the error output above and send it back.
pause
exit /b 1
