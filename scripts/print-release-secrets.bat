@echo off
setlocal
rem Prints the GitHub Actions secrets the release workflow needs, for pasting into
rem https://github.com/xeropresence/WellbeingShim/settings/secrets/actions
rem Usage: print-release-secrets.bat [path\to\keystore.jks]   (default: %USERPROFILE%\wellbeing-shim-release.jks)
rem The password is read from <keystore>.password.txt. Never creates a keystore: an APK signed with a new key
rem can't update installed copies.

set "KEYSTORE=%~1"
if "%KEYSTORE%"=="" set "KEYSTORE=%USERPROFILE%\wellbeing-shim-release.jks"
set "PASSFILE=%KEYSTORE%.password.txt"
set "ALIAS=shim"

if not exist "%KEYSTORE%" (
    echo %KEYSTORE% not found. Restore it from your backup.
    exit /b 1
)
if exist "%PASSFILE%" set /p PASSWORD=<"%PASSFILE%"

echo ==== RELEASE_KEYSTORE_BASE64 (also copied to the clipboard) ====
powershell -NoProfile -Command "$b = [Convert]::ToBase64String([IO.File]::ReadAllBytes($env:KEYSTORE)); Set-Clipboard -Value $b; $b" || exit /b 1
echo.
echo ==== RELEASE_KEY_ALIAS ====
echo %ALIAS%
echo.
echo ==== RELEASE_KEYSTORE_PASSWORD and RELEASE_KEY_PASSWORD (same value) ====
if defined PASSWORD (echo %PASSWORD%) else (echo The password you chose for %KEYSTORE%)
echo.
echo Add each as a new repository secret at:
echo https://github.com/xeropresence/WellbeingShim/settings/secrets/actions/new
pause
