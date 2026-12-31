@echo off
setlocal
set "GRADLE_VERSION=8.7"
where gradle >nul 2>nul
if %errorlevel%==0 (
  gradle --no-daemon build
  exit /b %errorlevel%
)
set "GRADLE_HOME=%USERPROFILE%\.gradle\ultracull-gradle-%GRADLE_VERSION%"
set "GRADLE_EXE=%GRADLE_HOME%\gradle-%GRADLE_VERSION%\bin\gradle.bat"
if exist "%GRADLE_EXE%" goto build
set "ZIP=%TEMP%\gradle-%GRADLE_VERSION%-bin.zip"
echo Downloading Gradle %GRADLE_VERSION%...
powershell -NoProfile -ExecutionPolicy Bypass -Command "$ProgressPreference='SilentlyContinue'; Invoke-WebRequest 'https://services.gradle.org/distributions/gradle-%GRADLE_VERSION%-bin.zip' -OutFile '%ZIP%'"
if errorlevel 1 (
  echo Gradle download failed. Install Gradle %GRADLE_VERSION% manually and rerun.
  exit /b 1
)
if not exist "%GRADLE_HOME%" mkdir "%GRADLE_HOME%"
powershell -NoProfile -ExecutionPolicy Bypass -Command "Expand-Archive -Force '%ZIP%' '%GRADLE_HOME%'"
if errorlevel 1 exit /b 1
:build
call "%GRADLE_EXE%" --no-daemon build
if errorlevel 1 exit /b %errorlevel%
echo.
echo Build complete. Check build\libs\ for the mod jar.
endlocal
