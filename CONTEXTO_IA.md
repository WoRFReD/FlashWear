# FlashWear (v1.11)
- **Propósito:** Suite puente Móvil + Wear OS (by WoRFReD · FlashChip) para Galaxy Watch en móviles no-Samsung: Alarmas de Reloj de Google, No molestar bidireccional (DND), Cámara Remota en vivo, Gestos de encendido y OTA GitHub con APK única.
- **Ruta:** `C:\APPs_Atigravity\APKs_Galaxy_Wearable\FlashWear` · **GitHub:** `https://github.com/WoRFReD/FlashWear`
- **Stack:** Kotlin 1.9.22, Jetpack Compose (BOM 2024.02.01), Material 3, CameraX `1.3.1`, Play Services Wearable (`18.1.0`), `minSdk = 26`, `compileSdk/targetSdk = 34`, JDK 17, Gradle 8.6. Instalador inicial Windows: C# WPF .NET 8 (`installer-win/FlashWear_Installer.exe`, local, fuera de GitHub).
- **Application ID:** `com.flashchip.flashwear` (compartido y firmado con `flashchip-master.jks` en `:mobile` y `:wear`).
- **Compilar y publicar:** ejecutar `actualizar_y_probar.bat`.

## Mapa de archivos clave
- `mobile/.../AlarmNotificationListener.kt`, `WearActionListenerService.kt`, `FlashWearState.kt`: alarmas, DND bidireccional, comandos de cámara y recepción de diagnóstico `.txt`.
- `mobile/.../CameraRemoteActivity.kt`: CameraX (Foto, Vídeo HD, Zoom, Flash, Trasera/Frontal) + preview JPEG.
- `mobile/.../OtaRepository.kt`, `WearApkPusher.kt`: OTA GitHub Releases (`WoRFReD/FlashWear`), envío de `FlashWear-wear.apk` por Bluetooth (`ChannelClient.sendFile`) y guardado de `FlashWear_diagnostico.txt`.
- `mobile/.../MainActivity.kt`: UI Material 3 con permisos, gestos, OTA, envío al reloj, log `.txt` y pie FlashChip.
- `wear/.../PhoneAlarmListenerService.kt`, `WatchDndListenerService.kt`, `WearBridgeClient.kt`: puente Wear OS + receptor de APK (`ChannelClient.receiveFile` + `onInputClosed`).
- `wear/.../GestureWakeService.kt` y `WatchDiagnostics.kt`: gestos de encendido y diagnóstico `.txt` de sensores/paquetes.
- `installer-win/FlashWear_Installer.exe`: instalador Windows 1-clic (solo 1ª vez) por ADB Wi-Fi/USB que descarga la última Release de GitHub, instala en móvil+reloj y concede permisos.

## Último cambio y pendiente
- **v1.11:** Corregida fuga de sensores en `GestureWakeService` (`SENSOR_DELAY_UI`, ventana 1,6 s con cierre garantizado + `ACTION_SCREEN_ON`), mejorado gesto **Sacudida Manga** y deshabilitados por ADB en el Watch4 los 9 paquetes innecesarios (Samsung Health, Health Services, Bixby, Samsung Pay, Google Wallet y Cámara Samsung).
- **Pendiente:** Añadir casillas de limpieza opcional de batería en `FlashWear_Installer.exe` para el hermano si el usuario lo confirma.
