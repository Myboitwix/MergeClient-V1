@echo off
setlocal
if "%~1"=="" (
  echo Usage: BUILD-PVP-ONE.bat 1.21.11
  echo Example: BUILD-PVP-ONE.bat 1.21.10
  exit /b 2
)
node scripts\build-fabric-variants.js --only %*
exit /b %errorlevel%
