@echo off
setlocal
cd /d "%~dp0"
echo ======================================
echo       MergeClient Windows Builder
echo ======================================
where node >nul 2>nul
if errorlevel 1 (
  echo ERROR: Node.js was not found. Install Node.js 20 or newer from https://nodejs.org/
  goto :fail
)
where npm >nul 2>nul
if errorlevel 1 (
  echo ERROR: npm was not found. Install Node.js with its bundled npm.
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

echo Checking the fourteen prebuilt, exact-version PvP artifacts...
for %%V in (1.21.1 1.21.2 1.21.3 1.21.4 1.21.5 1.21.6 1.21.7 1.21.8 1.21.9 1.21.10 1.21.11) do (
  if not exist "pvp-mod\variants\fabric-%%V.jar" (
    echo ERROR: Missing pvp-mod\variants\fabric-%%V.jar. No JAR will be rebuilt or substituted.
    goto :fail
  )
)
for %%V in (26.1 26.2 26.3) do (
  if not exist "pvp-mod\variants\fabric-%%V.jar" (
    echo ERROR: Missing pvp-mod\variants\fabric-%%V.jar. No JAR will be rebuilt or substituted.
    goto :fail
  )
)

if not exist "package-lock.json" (
  echo ERROR: The project package-lock.json is missing. Restore the project lockfile before a clean build.
  goto :fail
)
echo Installing the locked launcher dependencies...
call npm ci
if errorlevel 1 (
  echo Dependency installation failed. Check your internet connection and try again.
  goto :fail
)

echo Running launcher and artifact-discovery tests...
call npm test
if errorlevel 1 goto :fail

echo Building the Windows installer...
call npm run dist:win
if errorlevel 1 (
  echo Build failed. See the error above.
  goto :fail
)
for /f "delims=" %%v in ('node -p "require('./package.json').version"') do set APP_VERSION=%%v
if not defined APP_VERSION (
  echo ERROR: Could not determine the launcher version.
  goto :fail
)
set "INSTALLER=release\MergeClient-Setup-%APP_VERSION%.exe"
if not exist "%INSTALLER%" (
  echo ERROR: Electron Builder returned success but the expected NSIS installer is missing.
  goto :fail
)
for %%V in (1.21.1 1.21.2 1.21.3 1.21.4 1.21.5 1.21.6 1.21.7 1.21.8 1.21.9 1.21.10 1.21.11) do (
  if not exist "release\win-unpacked\resources\pvp-mod\variants\fabric-%%V.jar" (
    echo ERROR: The packaged application is missing fabric-%%V.jar.
    goto :fail
  )
)
for %%V in (26.1 26.2 26.3) do (
  if not exist "release\win-unpacked\resources\pvp-mod\variants\fabric-%%V.jar" (
    echo ERROR: The packaged application is missing fabric-%%V.jar.
    goto :fail
  )
)
echo.
echo BUILD COMPLETE: %INSTALLER%
echo Unpacked verification copy: release\win-unpacked
exit /b 0

:fail
echo.
echo BUILD STOPPED. No incomplete output should be treated as an installer.
exit /b 1
