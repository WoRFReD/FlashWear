@echo off
setlocal EnableDelayedExpansion

echo ====================================================
echo   COMPILANDO Y PUBLICANDO: FlashWear (APK Unica + OTA)
echo   by WoRFReD - Canal: FlashChip
echo ====================================================

set "SHARED_TOOLS=C:\APPs_Atigravity\SDK_Gradle"
set "GRADLE_USER_HOME=%SHARED_TOOLS%\.gradle"
set "ANDROID_HOME=%SHARED_TOOLS%\Sdk"
set "PATH=%SHARED_TOOLS%\.gh_bin\bin;%PATH%"

set "DETECTED_JDK="
for /d %%D in ("C:\Program Files\Eclipse Adoptium\jdk-17*") do set "DETECTED_JDK=%%D"
if not defined DETECTED_JDK (
    echo [ERROR] No se encontro JDK 17.
    pause
    exit /b 1
)
set "JAVA_HOME=%DETECTED_JDK%"
set "PATH=%JAVA_HOME%\bin;%ANDROID_HOME%\platform-tools;%PATH%"

echo sdk.dir=C\:/APPs_Atigravity/SDK_Gradle/Sdk> "%~dp0local.properties"

set "APP_VERSION="
for /f "tokens=2 delims==" %%V in ('findstr /i "versionName" "%~dp0mobile\build.gradle.kts"') do (
    set "RAW_VER=%%~V"
    set "APP_VERSION=!RAW_VER:"=!"
    set "APP_VERSION=!APP_VERSION: =!"
)
if not defined APP_VERSION set "APP_VERSION=1.03"
set "TAG=v!APP_VERSION!"

echo.
echo [1/5] Compilando :wear Release y embebiendo en :mobile/assets...
call "%~dp0gradlew.bat" :wear:assembleRelease --no-daemon
if %errorlevel% neq 0 ( pause & exit /b %errorlevel% )
if not exist "%~dp0mobile\src\main\assets" mkdir "%~dp0mobile\src\main\assets"
copy /y "%~dp0wear\build\outputs\apk\release\wear-release.apk" "%~dp0mobile\src\main\assets\FlashWear-wear.apk" >nul
copy /y "%~dp0wear\build\outputs\apk\release\wear-release.apk" "%~dp0FlashWear-wear.apk" >nul

echo.
echo [2/5] Compilando :mobile Release (APK unica FlashWear.apk)...
call "%~dp0gradlew.bat" :mobile:assembleRelease --no-daemon
if %errorlevel% neq 0 ( pause & exit /b %errorlevel% )
copy /y "%~dp0mobile\build\outputs\apk\release\mobile-release.apk" "%~dp0FlashWear.apk" >nul
copy /y "%~dp0mobile\build\outputs\apk\release\mobile-release.apk" "%~dp0FlashWear-mobile.apk" >nul

echo.
echo [3/5] Instalando por ADB Wi-Fi (si hay dispositivos detectados)...
set "ADB=%ANDROID_HOME%\platform-tools\adb.exe"
"%ADB%" start-server >nul 2>&1
timeout /t 2 >nul
for /f "tokens=1,3" %%A in ('"%ADB%" mdns services ^| findstr "_adb-tls-connect._tcp"') do (
    "%ADB%" connect %%B >nul 2>&1
)
for /f "skip=1 tokens=1,2" %%D in ('"%ADB%" devices') do (
    if "%%E"=="device" (
        "%ADB%" -s %%D shell getprop ro.build.characteristics | findstr /i "watch" >nul 2>&1
        if !errorlevel! equ 0 (
            "%ADB%" -s %%D install -r "%~dp0FlashWear-wear.apk"
        ) else (
            "%ADB%" -s %%D install -r "%~dp0FlashWear.apk"
        )
    )
)

echo.
echo [4/5] Subiendo a GitHub y publicando Release !TAG!...
git add .
git commit -m "FlashWear !TAG! by WoRFReD (FlashChip)" >nul 2>&1
git push -u origin main >nul 2>&1
where gh >nul 2>&1
if %errorlevel% equ 0 (
    gh release view !TAG! >nul 2>&1
    if !errorlevel! equ 0 (
        gh release upload !TAG! "%~dp0FlashWear.apk" "%~dp0FlashWear-wear.apk" --clobber
    ) else (
        gh release create !TAG! "%~dp0FlashWear.apk" "%~dp0FlashWear-wear.apk" --title "FlashWear !TAG!" --notes "Release oficial FlashWear !TAG! by WoRFReD (FlashChip). FlashWear.apk incluye FlashWear-wear.apk embebida."
    )
)

echo.
echo [5/5] Respaldo limpio en Z: y limpieza de temporales...
if exist "Z:\" (
    set "DEST_Z=Z:\DIGIstorage\APPs_Atigravity\APKs_Galaxy_Wearable\FlashWear"
    if not exist "!DEST_Z!" mkdir "!DEST_Z!" 2>nul
    robocopy "%~dp0." "!DEST_Z!" /E /COPY:D /NODCOPY /MT:16 /FFT /XO /R:0 /W:0 /NP /XD .gradle build mobile\build wear\build .idea .cxx captures /XF local.properties *.iml >nul 2>&1
)
if exist "%~dp0mobile\build" rmdir /s /q "%~dp0mobile\build" >nul 2>&1
if exist "%~dp0wear\build" rmdir /s /q "%~dp0wear\build" >nul 2>&1
if exist "%~dp0build" rmdir /s /q "%~dp0build" >nul 2>&1
if exist "%~dp0.gradle" rmdir /s /q "%~dp0.gradle" >nul 2>&1
echo [OK] FlashWear !TAG! completado.
pause
