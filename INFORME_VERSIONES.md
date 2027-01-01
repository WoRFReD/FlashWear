# Informe de Versiones — FlashWear

## v1.17 (2027-01-01)
- 🔴 `[CORRECCION]` **Doble giro direccional exacto**: ahora solo despierta la pantalla al completar el giro **de vuelta hacia tu cara (`gx > +umbral`)** tras girar atrás (`gx < -umbral`), evitando que se encienda a mitad del gesto mientras giras hacia atrás.
- 🔵 `[OPTIMIZACION]` Eliminado el modo *Sacudida Manga* y desactivado completamente el acelerómetro (`0,25 mA`) en la ventana de gestos: ahora solo abre el giroscopio (`0,07 mA`) durante 1,6 s (~78% menos consumo en ventana).
- 🟡 `[INTERFAZ]` Tarjeta **Doble giro de muñeca** unificada con interruptor **ON/OFF** + selector de sensibilidad (`Baja / Media / Alta`), igual que No molestar y Alarmas.

## v1.16 (2027-01-01)
- 🔴 `[CORRECCION]` Eliminados los falsos encendidos de **Sacudida Manga** al conducir o girar el volante: sustituida la suma Manhattan (`|ax|+|ay|+|az|`) por norma euclídea real (`sqrt(ax²+ay²+az²) > 20.5 m/s²`, >2G) para que la gravedad inclinada nunca dispare falsos positivos.
- 🔴 `[CORRECCION]` Corregido encendido ocasional a media luz: `fullScreenIntent` ahora se lanza **antes** del `SCREEN_BRIGHT_WAKE_LOCK` (mientras la pantalla sigue apagada) para que One UI lance siempre `WakeScreenActivity` (400 ms) a brillo completo.
- 🟢 `[NUEVA_FUNCION]` Arranque automático de `GestureWakeService` tras actualizar la APK o reiniciar el reloj (`BootAndUpdateReceiver` con `BOOT_COMPLETED` + `MY_PACKAGE_REPLACED`), sin necesidad de abrir la app en el reloj.

## v1.15 (2027-01-01)
- 🔴 `[CORRECCION]` Corregido **Doble Giro**: ahora dispara con 2 alternancias opuestas fuertes en `gx` dentro de la ventana de 1,6 s (porque el primer medio giro ya es el que despierta el sensor `wrist_tilt_gesture`). Antes exigía 3 alternancias y se quedaba en `stage=3` tras `-13.7 → +25.5 rad/s`.
- 🔵 `[OPTIMIZACION]` Mejorado **Sacudida Manga** (detección también por pico de aceleración total + registro de `ACCEL` en el Log en vivo).

## v1.14 (2027-01-01)
- 🔵 `[OPTIMIZACION]` Restaurado muestreo de 50 Hz (`SENSOR_DELAY_GAME`) únicamente dentro de la ventana segura de 1,6 s (cierre garantizado, sin fugas de batería) para no perder picos rápidos de 60 ms en **Doble Giro** ni en **Sacudida Manga**.
- 🔴 `[CORRECCION]` Afinada detección de **Doble Giro** (3 alternancias fuertes en `gx`) y **Sacudida Manga** (`ax < -7.5` o `gz < -3.2` → postura mirando esfera `ay > 2.5, az > 3.5`).

## v1.13 (2027-01-01)
- 🟡 `[INTERFAZ]` Tarjeta **Alarmas en el reloj** unificada con el estilo de No molestar: añadido interruptor **ON/OFF** persistente para activar/desactivar la sincronización de alarmas y eliminado el botón redundante *Detener*, dejando solo **Probar alarma en el reloj**.

## v1.12 (2027-01-01)
- 🟡 `[INTERFAZ]` Rediseño completo de la app móvil con barra de navegación inferior en 3 pestañas: **Inicio** (No molestar, Cámara remota, Alarmas y Gestos), **Ajustes** (OTA GitHub, envío al reloj con barra de progreso y permisos) y **Dev** (pestaña aislada temporal para Log en vivo, capturas x3 y exportación `.txt`).
- 🔵 `[OPTIMIZACION]` `FlashWear_Installer.exe v1.06` ahora lleva embebidas dentro las APKs (`FlashWear.apk` + `FlashWear-wear.apk`) como recurso interno para instalación offline/inmediata, con fallback automático a la última Release de GitHub.

## v1.11 (2027-01-01)
- 🔵 `[OPTIMIZACION]` Corregida fuga de sensores en `GestureWakeService` (que mantenía acelerómetro y giroscopio abiertos a 50 Hz): ahora usa `SENSOR_DELAY_UI` (~16 Hz), ventana corta de 1,6 s con cierre garantizado por `WakeLock` de 2,4 s y cierre instantáneo al recibir `ACTION_SCREEN_ON`.
- 🔴 `[CORRECCION]` Mejorado detector **Sacudida Manga** para disparar también con el giro hacia la esfera (`gz < -3.5`) tras el despertar de `wrist_tilt_gesture`.

## v1.10 (2026-12-31)
- 🔴 `[CORRECCION]` Eliminado el retraso de 3–4 segundos al despertar la pantalla tras detectar el gesto: ahora `GestureWakeService` adquiere el `FULL_WAKE_LOCK` **antes** de cerrar la ventana de sensores y dispara `WakeScreenActivity` vía notificación silenciosa `fullScreenIntent` (`CATEGORY_ALARM`), logrando encendido instantáneo (<300 ms) y a brillo completo sin bloqueo BAL de Android 16.
- 🔵 `[OPTIMIZACION]` Extensión automática de la ventana de sensores (+1,5 s) cuando el usuario está a mitad de un gesto (`stage >= 1` o impulso de manga) para no cortarlo nunca antes de terminar.

## v1.09 (2026-12-31)
- 🟢 `[NUEVA_FUNCION]` **Log en vivo (Iniciar / Parar y Guardar .txt)** (`LiveGestureLogger`): graba con precisión de milisegundos `SCREEN_ON`/`SCREEN_OFF`, estado del display (`OFF`/`DOZE`/`ON`), disparos de `wrist_tilt_gesture` (`type=26`), apertura/cierre de ventana, picos reales de giroscopio/acelerómetro y eventos `TRIGGER_WAKE` hasta que el usuario pulsa Parar.

## v1.08 (2026-12-31)
- 🟡 `[INTERFAZ]` Barra de progreso en tiempo real (**0% → 100%** + MB enviados) al pulsar **Enviar al reloj** en el móvil, bloqueando doble pulsación durante la transferencia Bluetooth.
- 🔴 `[CORRECCION]` Envío por bloques de 16 KB con confirmación de recepción del reloj (`/flashwear/apk_status`) y despertar de pantalla automático + notificación `fullScreenIntent` en el Galaxy Watch para abrir el instalador al instante con 1 solo toque.

## v1.07 (2026-12-31)
- 🔴 `[CORRECCION]` Solucionado que los gestos no respondieran tras suspenderse la CPU del reloj: ahora `GestureWakeService` usa el sensor hardware **`wrist_tilt_gesture` (`type=26`, `wakeUp=true`, `0.01 mA`)** para dormir la CPU en reposo y abrir una ventana de análisis de 2,8 s con `PARTIAL_WAKE_LOCK` al mover la muñeca.
- 🔴 `[CORRECCION]` Solucionado definitivamente el encendido a "media luz" (Ambient/Dim) en One UI 8 Watch mediante `WakeScreenActivity` transparente instantánea (250 ms, `turnScreenOn=true`) que fuerza el brillo completo interactivo.

## v1.06 (2026-12-31)
- 🔵 `[OPTIMIZACION]` Calibración quirúrgica de **Doble Giro** (máquina de estados de 4 alternancias en `gx`: `- → + → - → +` con picos reales `-7.5 / +11.5 rad/s` en <500ms entre fases) y **Sacudida Manga** (tirón `ax < -9.5` + `gx > 7` + `gz > 4.2` seguido de posición mirando esfera `ay > 3.5, az > 4.5`) basada en las capturas reales del reloj del usuario.
- 🟢 `[NUEVA_FUNCION]` Grabador de gestos multi-repetición **x3** (`GestureRecorder`): 1 vibración = hacer gesto, 2 vibraciones = parar + pausa 1s, repetido 3 veces en el mismo log `.txt`.

## v1.05 (2026-12-31)
- 🔴 `[CORRECCION]` Corregido el encendido a "media luz" al detectar un gesto: `GestureWakeService` ahora usa `FULL_WAKE_LOCK | ACQUIRE_CAUSES_WAKEUP | ON_AFTER_RELEASE` (3s) para despertar siempre la pantalla a brillo completo y respetar el tiempo de apagado normal del reloj.
- 🟢 `[NUEVA_FUNCION]` Grabador de gestos personalizado (`GestureRecorder`): botones **Capturar 2x Giro** y **Capturar Manga** en el móvil que vibran el reloj (1 vibración = empieza, 2 = fin), graban 3,2 s de acelerómetro y giroscopio (25 Hz) y guardan automáticamente `FlashWear_diagnostico.txt` en Descargas.

## v1.04 (2026-12-30)
- 🔵 `[OPTIMIZACION]` Transferencia Bluetooth de `FlashWear-wear.apk` (Móvil → Reloj) migrada a `ChannelClient.sendFile()` + `receiveFile()` + `onInputClosed()` para evitar cierres prematuros del canal al enviar APKs grandes (~11 MB).
- 🟢 `[NUEVA_FUNCION]` Instalador inicial local para Windows (`installer-win/FlashWear_Installer.exe`) para emparejar e instalar la primera vez en móvil y reloj sin comandos.

## v1.03 (2026-12-30)
- 🟢 `[NUEVA_FUNCION]` Actualizador **OTA desde GitHub Releases** (`WoRFReD/FlashWear`) con descarga con barra de progreso e instalación vía `FileProvider`.
- 🟢 `[NUEVA_FUNCION]` **APK única (`FlashWear.apk`)** con `FlashWear-wear.apk` embebida en `assets/`, envío al reloj por Bluetooth (`ChannelClient`) para actualizar sin PC y botón para extraer la APK del reloj a Descargas.
- 🟢 `[NUEVA_FUNCION]` **Gestos de encendido de pantalla** en el reloj (`GestureWakeService`): *Doble giro* y *Sacudida + inclinación (sacar de manga)* con sensibilidad Baja/Media/Alta configurable desde el móvil.
- 🟢 `[NUEVA_FUNCION]` **Botón Guardar log (`.txt`)** (`WatchDiagnostics`): recoge sensores hardware (`wakeUp`, consumo mA) y paquetes instalados del reloj y guarda `Descargas/FlashWear_diagnostico.txt` con botón Compartir.

## v1.02 (2026-12-29)
- 🟢 `[NUEVA_FUNCION]` Control remoto de cámara con **CameraX** en el móvil (`CameraRemoteActivity`) y visor en vivo en el reloj (`CameraWatchActivity`).
- 🟢 `[NUEVA_FUNCION]` Vista previa en directo JPEG (~4-5 fps) adaptada a la pantalla circular del Galaxy Watch, disparador de foto con temporizador (`0s/3s/5s` con cuenta atrás), grabación de vídeo HD, cambio de cámara trasera/frontal, flash (`OFF/AUTO/ON`), zoom (`+/-`) y apertura remota automática de la cámara del móvil.
- 🟡 `[INTERFAZ]` Acceso directo **Cámara** en la pantalla principal del reloj y botón **Abrir cámara remota** en el móvil.

## v1.01 (2026-12-29)
- 🟢 `[NUEVA_FUNCION]` Sincronización bidireccional de **No molestar (DND)** entre el teléfono Motorola y el Galaxy Watch mediante `NotificationListenerService` (`onInterruptionFilterChanged`) + `NotificationManager.setInterruptionFilter` con protección anti-bucle de 3 segundos.
- 🟡 `[INTERFAZ]` Renombrado completo de la suite a **FlashWear** (`com.flashchip.flashwear`), nuevo icono con rayo FlashChip, interruptor de sincronización DND y pie de página oficial **FlashChip** (`by WoRFReD • youtube.com/@flashchiped`).
- 🔵 `[OPTIMIZACION]` Unificación de alarmas y No molestar en una sola conexión Wear OS Data Layer para minimizar consumo de batería.

## v1.00 (2026-12-29)
- 🟢 `[NUEVA_FUNCION]` Lanzamiento inicial (*ClockBitG*): detección de alarmas de Reloj de Google en el móvil y pantalla circular de alarma con vibración continua y botones Posponer/Parar en Galaxy Watch.
