# FlashWear

Suite puente **Móvil + Wear OS** de **FlashChip** (`by WoRFReD • https://youtube.com/@flashchiped`) para recuperar en teléfonos Android no-Samsung (como Motorola) las funciones perdidas de tu **Samsung Galaxy Watch**:

- **Alarmas de Reloj de Google en el Galaxy Watch:** pantalla completa con vibración continua y botones reales de **Posponer** y **Parar** sincronizados con el móvil.
- **No molestar (DND) bidireccional:** activar o desactivar *No molestar* en el móvil lo aplica al instante en el reloj, y viceversa, con protección anti-bucle.
- **Control remoto de cámara en vivo:** vista previa en directo en la pantalla circular del reloj, foto con temporizador (`0s / 3s / 5s`), grabación de vídeo HD, cambio de cámara trasera/frontal, control de flash (`OFF/AUTO/ON`) y zoom (`+/-`), guardando en `DCIM/FlashWear`.
- **Gestos de encendido de pantalla:** *Doble giro de muñeca* y *Sacudida + inclinación (sacar de la manga)* con sensibilidad ajustable (Baja/Media/Alta) desde el móvil.
- **APK única + OTA GitHub:** `FlashWear.apk` lleva incrustada `FlashWear-wear.apk` para actualizar el reloj por Bluetooth sin PC, y actualiza automáticamente desde GitHub Releases (`WoRFReD/FlashWear`).
- **Exportador de diagnóstico (`.txt`):** guarda sensores hardware y apps del reloj en `Descargas/FlashWear_diagnostico.txt`.

## Entregables
- `FlashWear.apk` — APK única para el teléfono Android (incluye `FlashWear-wear.apk` embebida).
- `FlashWear-wear.apk` — APK independiente para el Samsung Galaxy Watch (Wear OS).

## Changelog

| Versión | Fecha | Cambios |
| :--- | :--- | :--- |
| **1.17** | 2027-01-01 | 🔴 **Doble giro direccional** (solo enciende al volver hacia tu cara `gx > +umbral`, nunca al girar atrás), 🔵 eliminado *Sacudida Manga* y acelerómetro en ventana (-78% consumo sensor) y 🟡 interruptor **ON/OFF** unificado. |
| **1.16** | 2027-01-01 | 🔴 Eliminados falsos encendidos de **Sacudida Manga** al conducir (norma euclídea >2G), 🔴 corregido orden de `fullScreenIntent` para evitar media luz y 🟢 añadido arranque automático tras actualizar/reiniciar el reloj (`BootAndUpdateReceiver`). |
| **1.15** | 2027-01-01 | 🔴 Corregido **Doble Giro** (2 alternancias opuestas en ventana tras `wrist_tilt`, eliminando el bloqueo en `stage=3`) y 🔵 mejorado **Sacudida Manga** + log de acelerómetro. |
| **1.14** | 2027-01-01 | 🔵 Muestreo 50 Hz solo dentro de la ventana segura de 1,6 s + 🔴 afinado fino de **Doble Giro** (3 alternancias) y **Sacudida Manga**. |
| **1.13** | 2027-01-01 | 🟡 Añadido interruptor **ON/OFF** en la tarjeta de Alarmas (igual que No molestar) y eliminado el botón redundante *Detener*. |
| **1.12** | 2027-01-01 | 🟡 Rediseño visual móvil con 3 pestañas (**Inicio**, **Ajustes**, **Dev** temporal) y `FlashWear_Installer.exe v1.06` con APKs embebidas internamente. |
| **1.11** | 2027-01-01 | 🔵 Corregido consumo de batería en `GestureWakeService` (16 Hz, ventana 1,6 s con cierre garantizado + `ACTION_SCREEN_ON`) y 🔴 mejorado el gesto **Sacudida Manga**. |
| **1.10** | 2026-12-31 | 🔴 Eliminado retraso de 3–4 s al despertar la pantalla (`fullScreenIntent` silencioso + orden correcto de `WakeLock`) y 🔵 extensión automática de ventana si el gesto está a medias. |
| **1.09** | 2026-12-31 | 🟢 Botón **Iniciar / Parar Log en vivo** en el móvil para registrar en el reloj pantalla (`ON`/`OFF`/`DOZE`), `wrist_tilt_gesture`, picos de sensores y disparos de encendido hasta pulsar Parar. |
| **1.08** | 2026-12-31 | 🟡 Barra de progreso real (0–100% + MB) al enviar la APK al reloj por Bluetooth y despertar automático del instalador en el reloj con 1 solo toque. |
| **1.07** | 2026-12-31 | 🔴 Gestos ahora funcionan con la CPU suspendida gracias al sensor hardware `wrist_tilt_gesture` (`wakeUp=true`, `0.01 mA`) + ventana de 2,8 s, y brillo completo real con `WakeScreenActivity` (adiós media luz en One UI 8 Watch). |
| **1.06** | 2026-12-31 | 🔵 Gestos **Doble Giro** y **Sacudida Manga** calibrados exactamente con la firma real de ejes X/Y/Z del Galaxy Watch4 + 🟢 grabador multi-repetición **x3** en el mismo log `.txt`. |
| **1.05** | 2026-12-31 | 🔴 Corregido encendido a "media luz" (`ON_AFTER_RELEASE` brillo completo) y 🟢 añadidos botones **Capturar 2x Giro** / **Capturar Manga** (3s de acelerómetro+giroscopio) con exportación automática a `.txt`. |
| **1.04** | 2026-12-30 | 🔵 Transferencia Bluetooth Móvil → Reloj blindada con `ChannelClient.sendFile/receiveFile` para actualizaciones OTA fiables sin cortes. |
| **1.03** | 2026-12-30 | 🟢 Actualizador **OTA desde GitHub Releases** (`WoRFReD/FlashWear`), **APK única** con `FlashWear-wear.apk` embebida y envío al reloj por Bluetooth (`ChannelClient`), **Gestos de encendido** (Doble giro / Sacudida+inclinación) y **botón Guardar log `.txt`** con sensores y apps del reloj. |
| **1.02** | 2026-12-29 | 🟢 Control remoto de cámara completo con **CameraX**: vista previa en vivo en el reloj, disparador de foto con temporizador (`0s/3s/5s`), vídeo HD, cambio de cámara, flash y zoom `+/-`. |
| **1.01** | 2026-12-29 | 🟢 Renombrado a **FlashWear** (`com.flashchip.flashwear`), añadida sincronización bidireccional de **No molestar (DND)** Móvil ↔ Reloj con protección anti-bucle y pie de página **FlashChip**. |
| **1.00** | 2026-12-29 | 🟢 Lanzamiento inicial (*ClockBitG*): módulos `:mobile` y `:wear`, puente de alarmas de Reloj de Google hacia Galaxy Watch con botones Parar/Posponer. |
