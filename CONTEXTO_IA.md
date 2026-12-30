# FlashWear (v1.03)
- **Propósito:** Suite puente Móvil + Wear OS (by WoRFReD · FlashChip) para Galaxy Watch en móviles no-Samsung: Alarmas de Reloj de Google, No molestar bidireccional (DND), Cámara Remota en vivo, Gestos de encendido y OTA GitHub con APK única.
- **Ruta:** `C:\APPs_Atigravity\APKs_Galaxy_Wearable\FlashWear` · **GitHub:** `https://github.com/WoRFReD/FlashWear`
- **Stack:** Kotlin 1.9.22, Jetpack Compose (BOM 2024.02.01), Material 3, CameraX `1.3.1`, Play Services Wearable (`18.1.0`), `minSdk = 26`, `compileSdk/targetSdk = 34`, JDK 17, Gradle 8.6.
- **Application ID:** `com.flashchip.flashwear` (compartido y firmado con `flashchip-master.jks` en `:mobile` y `:wear`).
- **Compilar y publicar:** ejecutar `actualizar_y_probar.bat` (compila `:wear`, embebe en `mobile/assets/`, compila `FlashWear.apk`, instala por ADB si hay dispositivos, sube Release OTA a GitHub, respalda en `Z:` y limpia temporales).

## Mapa de archivos clave
- `mobile/.../AlarmNotificationListener.kt`, `WearActionListenerService.kt`, `FlashWearState.kt`: alarmas, DND bidireccional, comandos de cámara y recepción de diagnóstico `.txt`.
- `mobile/.../CameraRemoteActivity.kt`: CameraX (Foto, Vídeo HD, Zoom, Flash, Trasera/Frontal) + preview JPEG.
- `mobile/.../OtaRepository.kt`, `WearApkPusher.kt`: OTA GitHub Releases (`WoRFReD/FlashWear`), envío de `FlashWear-wear.apk` por Bluetooth y guardado de `FlashWear_diagnostico.txt`.
- `mobile/.../MainActivity.kt`: UI Material 3 completa con permisos, gestos, OTA, envío al reloj, log `.txt` y pie FlashChip.
- `wear/.../PhoneAlarmListenerService.kt`, `WatchDndListenerService.kt`, `WearBridgeClient.kt`: puente Wear OS + receptor de APK actualización por `ChannelClient`.
- `wear/.../GestureWakeService.kt`: servicio de gestos (Doble giro / Sacudida+inclinación) para despertar pantalla.
- `wear/.../WatchDiagnostics.kt`: genera informe `.txt` de sensores hardware (wakeUp/mA) y paquetes instalados.
- `wear/.../AlarmRingActivity.kt`, `CameraWatchActivity.kt`, `MainActivity.kt`: UIs circulares del reloj.

## Último cambio y pendiente
- **v1.03:** Publicado en GitHub `WoRFReD/FlashWear` con OTA, APK única (`FlashWear.apk` con Wear embebida), Gestos de encendido y exportación de diagnóstico `.txt`.
- **Pendiente:** Analizar el `FlashWear_diagnostico.txt` del usuario para afinar gestos con sensores wake-up y preparar limpieza segura de batería en el Galaxy Watch4.
