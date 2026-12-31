package com.flashchip.flashwear

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FlashWearState.initPrefs(this)
        FlashWearState.refreshConnectedNodes(this)

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF38BDF8),
                    secondary = Color(0xFFF59E0B),
                    background = Color(0xFF0F172A),
                    surface = Color(0xFF1E293B)
                )
            ) {
                FlashWearMobileScreen(
                    context = this,
                    onOpenNotificationSettings = {
                        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    },
                    onOpenDndSettings = {
                        startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                    },
                    onOpenBatterySettings = {
                        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                            data = Uri.parse("package:$packageName")
                        }
                        startActivity(intent)
                    },
                    onOpenFlashChip = {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://youtube.com/@flashchiped")))
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        FlashWearState.refreshLocalDndState(this)
        FlashWearState.refreshConnectedNodes(this)
    }
}

private fun isNotificationListenerEnabled(context: Context): Boolean {
    val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
    val cn = ComponentName(context, AlarmNotificationListener::class.java).flattenToString()
    return flat.contains(cn)
}

private fun isDndPolicyGranted(context: Context): Boolean {
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    return nm.isNotificationPolicyAccessGranted
}

private fun isIgnoringBatteryOptimizations(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    return pm.isIgnoringBatteryOptimizations(context.packageName)
}

@Composable
private fun FlashWearMobileScreen(
    context: Context,
    onOpenNotificationSettings: () -> Unit,
    onOpenDndSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenFlashChip: () -> Unit
) {
    val nodes by FlashWearState.connectedNodes.collectAsState()
    val lastEvent by FlashWearState.lastEvent.collectAsState()
    val dndSyncEnabled by FlashWearState.dndSyncEnabled.collectAsState()
    val isPhoneDndOn by FlashWearState.isPhoneDndOn.collectAsState()
    val gestureMode by FlashWearState.gestureMode.collectAsState()
    val gestureSens by FlashWearState.gestureSens.collectAsState()
    val lastDiagUri by FlashWearState.lastDiagUri.collectAsState()

    val scope = rememberCoroutineScope()
    var otaStatus by remember { mutableStateOf("Versión instalada: v1.09") }
    var otaProgress by remember { mutableFloatStateOf(-1f) }
    var wearPushStatus by remember { mutableStateOf("") }
    var wearPushProgress by remember { mutableFloatStateOf(-1f) }
    var isPushingWear by remember { mutableStateOf(false) }
    var isLiveLogging by remember { mutableStateOf(false) }

    var notifEnabled by remember { mutableStateOf(isNotificationListenerEnabled(context)) }
    var dndGranted by remember { mutableStateOf(isDndPolicyGranted(context)) }
    var batteryOk by remember { mutableStateOf(isIgnoringBatteryOptimizations(context)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F172A))
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Default.Bolt, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(32.dp))
                Column {
                    Text("FlashWear", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text("Alarmas + DND + Cámara + Gestos · v1.09", color = Color(0xFF94A3B8), fontSize = 12.sp)
                }
            }
            IconButton(onClick = {
                notifEnabled = isNotificationListenerEnabled(context)
                dndGranted = isDndPolicyGranted(context)
                batteryOk = isIgnoringBatteryOptimizations(context)
                FlashWearState.refreshLocalDndState(context)
                FlashWearState.refreshConnectedNodes(context)
            }) {
                Icon(Icons.Default.Refresh, contentDescription = "Actualizar", tint = Color(0xFF38BDF8))
            }
        }

        StatusCard(
            title = "Acceso a notificaciones",
            subtitle = if (notifEnabled) "Activo: escuchando alarmas y No molestar" else "Necesario para alarmas y DND",
            ok = notifEnabled,
            actionLabel = if (notifEnabled) null else "Activar",
            onAction = onOpenNotificationSettings
        )

        StatusCard(
            title = "Permiso No molestar (DND)",
            subtitle = if (dndGranted) "Activo: el reloj puede activar/desactivar DND" else "Necesario para recibir DND desde el reloj",
            ok = dndGranted,
            actionLabel = if (dndGranted) null else "Activar",
            onAction = onOpenDndSettings
        )

        StatusCard(
            title = "Batería sin restricciones",
            subtitle = if (batteryOk) "Activo: servicio estable en segundo plano" else "Recomendado para respuesta instantánea",
            ok = batteryOk,
            actionLabel = if (batteryOk) null else "Permitir",
            onAction = onOpenBatterySettings
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        Icons.Default.DoNotDisturbOn,
                        contentDescription = null,
                        tint = if (isPhoneDndOn) Color(0xFFC084FC) else Color(0xFF94A3B8)
                    )
                    Column {
                        Text("Sincronizar No molestar", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text(
                            text = "Estado móvil: ${if (isPhoneDndOn) "ACTIVADO" else "DESACTIVADO"} (bidireccional)",
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp
                        )
                    }
                }
                Switch(
                    checked = dndSyncEnabled,
                    onCheckedChange = { FlashWearState.setDndSyncEnabled(context, it) }
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Watch, contentDescription = null, tint = if (nodes.isNotEmpty()) Color(0xFF22C55E) else Color(0xFFF59E0B))
                    Text(
                        text = if (nodes.isNotEmpty()) "Reloj conectado" else "Sin reloj detectado",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp
                    )
                }
                if (nodes.isEmpty()) {
                    Text("Asegúrate de tener FlashWear instalado en tu Galaxy Watch.", color = Color(0xFF94A3B8), fontSize = 13.sp)
                } else {
                    nodes.forEach { n ->
                        Text("• $n", color = Color(0xFF86EFAC), fontSize = 14.sp)
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = {
                    FlashWearState.sendToWatch(context, FlashWearState.PATH_ALARM_START, "Alarma de prueba|Pulsa Parar o Posponer")
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8), contentColor = Color(0xFF0F172A))
            ) {
                Text("Probar alarma", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = {
                    FlashWearState.sendToWatch(context, FlashWearState.PATH_ALARM_STOP, "")
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("Detener prueba", color = Color(0xFFF87171))
            }
        }

        Button(
            onClick = {
                context.startActivity(Intent(context, CameraRemoteActivity::class.java))
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B), contentColor = Color(0xFF38BDF8))
        ) {
            Text("Abrir cámara remota (vista en reloj)", fontWeight = FontWeight.SemiBold)
        }

        // Tarjeta Gestos de encendido del reloj
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Gesto de encendido en el reloj", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("OFF" to "Off", "DOUBLE_TWIST" to "2x Giro", "SHAKE_TILT" to "Manga", "BOTH" to "Ambos").forEach { (key, label) ->
                        val selected = gestureMode == key
                        Button(
                            onClick = { FlashWearState.setGestureConfig(context, key, gestureSens) },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (selected) Color(0xFF38BDF8) else Color(0xFF0F172A),
                                contentColor = if (selected) Color(0xFF0F172A) else Color.White
                            ),
                            modifier = Modifier.weight(1f).height(34.dp)
                        ) {
                            Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Sensibilidad:", color = Color(0xFF94A3B8), fontSize = 12.sp)
                    listOf(0 to "Baja", 1 to "Media", 2 to "Alta").forEach { (lvl, lbl) ->
                        val sel = gestureSens == lvl
                        OutlinedButton(
                            onClick = { FlashWearState.setGestureConfig(context, gestureMode, lvl) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (sel) Color(0xFF334155) else Color.Transparent,
                                contentColor = if (sel) Color(0xFF38BDF8) else Color(0xFF94A3B8)
                            ),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text(lbl, fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        // Tarjeta Actualizaciones OTA y APK única para el reloj
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Actualizaciones y APK del reloj", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text(otaStatus, color = Color(0xFF94A3B8), fontSize = 12.sp)
                if (otaProgress >= 0f) {
                    LinearProgressIndicator(progress = otaProgress, modifier = Modifier.fillMaxWidth())
                }
                Button(
                    onClick = {
                        scope.launch {
                            otaStatus = "Consultando GitHub Releases..."
                            val res = OtaRepository.checkLatestRelease("1.09")
                            res.onSuccess { rel ->
                                if (rel.isNewer) {
                                    otaStatus = "Nueva versión v${rel.versionTag} encontrada. Descargando..."
                                    otaProgress = 0f
                                    val dl = OtaRepository.downloadAndInstall(context, rel.downloadUrl) { otaProgress = it }
                                    otaProgress = -1f
                                    otaStatus = if (dl.isSuccess) "Instalador abierto para v${rel.versionTag}" else "Error descarga: ${dl.exceptionOrNull()?.message}"
                                } else {
                                    otaStatus = "Ya tienes la última versión (v${rel.versionTag})"
                                }
                            }.onFailure {
                                otaStatus = "Error OTA: ${it.message}"
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Buscar actualizaciones (GitHub OTA)")
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = !isPushingWear,
                        onClick = {
                            scope.launch {
                                isPushingWear = true
                                wearPushProgress = 0f
                                val res = WearApkPusher.pushEmbeddedApkToWatch(
                                    context = context,
                                    onStatus = { wearPushStatus = it },
                                    onProgress = { wearPushProgress = it }
                                )
                                res.onFailure { wearPushStatus = "Error: ${it.message}" }
                                isPushingWear = false
                            }
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9), contentColor = Color.White)
                    ) {
                        Text(if (isPushingWear) "Enviando..." else "Enviar al reloj", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        enabled = !isPushingWear,
                        onClick = {
                            scope.launch {
                                val res = WearApkPusher.saveEmbeddedApkToDownloads(context)
                                wearPushStatus = res.fold(
                                    onSuccess = { "Guardada en $it" },
                                    onFailure = { "Error: ${it.message}" }
                                )
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Extraer APK reloj", fontSize = 12.sp, color = Color(0xFFE2E8F0))
                    }
                }
                if (wearPushProgress >= 0f) {
                    LinearProgressIndicator(
                        progress = wearPushProgress,
                        modifier = Modifier.fillMaxWidth(),
                        color = Color(0xFF22C55E),
                        trackColor = Color(0xFF0F172A)
                    )
                }
                if (wearPushStatus.isNotBlank()) {
                    Text(wearPushStatus, color = Color(0xFF86EFAC), fontSize = 12.sp)
                }
            }
        }

        // Tarjeta Diagnóstico (.txt)
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Diagnóstico del reloj (Desarrollo)", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text("Guarda sensores hardware y apps del reloj en Descargas/FlashWear_diagnostico.txt", color = Color(0xFF94A3B8), fontSize = 12.sp)
                Button(
                    onClick = {
                        if (!isLiveLogging) {
                            isLiveLogging = true
                            FlashWearState.logEvent("🔴 Log en vivo INICIADO: apaga pantalla, haz gestos y pulsa Parar")
                            FlashWearState.sendToWatch(context, FlashWearState.PATH_LIVE_LOG, "START")
                        } else {
                            isLiveLogging = false
                            FlashWearState.logEvent("⏹️ Parando log en vivo y guardando .txt...")
                            FlashWearState.sendToWatch(context, FlashWearState.PATH_LIVE_LOG, "STOP")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isLiveLogging) Color(0xFFEF4444) else Color(0xFF22C55E),
                        contentColor = if (isLiveLogging) Color.White else Color(0xFF052E16)
                    )
                ) {
                    Text(
                        text = if (isLiveLogging) "⏹️ Parar Log en vivo y Guardar .txt" else "🔴 Iniciar Log en vivo (pantalla + gestos)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            FlashWearState.logEvent("Capturando 'Doble Giro' x3 (1 vib=hazlo, 2 vib=para, pausa 1s)...")
                            FlashWearState.sendToWatch(context, FlashWearState.PATH_GESTURE_RECORD, "Doble Giro")
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B5CF6), contentColor = Color.White)
                    ) {
                        Text("Capturar 2x Giro", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                    Button(
                        onClick = {
                            FlashWearState.logEvent("Capturando 'Manga' x3 (1 vib=hazlo, 2 vib=para, pausa 1s)...")
                            FlashWearState.sendToWatch(context, FlashWearState.PATH_GESTURE_RECORD, "Sacudida Manga")
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEC4899), contentColor = Color.White)
                    ) {
                        Text("Capturar Manga", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            FlashWearState.logEvent("Solicitando diagnóstico al reloj...")
                            FlashWearState.sendToWatch(context, FlashWearState.PATH_DIAG_REQUEST, "1")
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B), contentColor = Color.Black)
                    ) {
                        Text("Guardar log (.txt)", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    if (lastDiagUri != null) {
                        OutlinedButton(
                            onClick = {
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_STREAM, lastDiagUri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(share, "Compartir diagnóstico"))
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Compartir .txt", fontSize = 12.sp, color = Color(0xFF38BDF8))
                        }
                    }
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("Último evento", color = Color(0xFF94A3B8), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(lastEvent, color = Color(0xFFE2E8F0), fontSize = 13.sp)
            }
        }

        Spacer(Modifier.height(4.dp))
        Text(
            text = "by WoRFReD • FlashChip (youtube.com/@flashchiped)",
            color = Color(0xFF64748B),
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenFlashChip() }
                .padding(vertical = 8.dp)
        )
    }
}

@Composable
private fun StatusCard(
    title: String,
    subtitle: String,
    ok: Boolean,
    actionLabel: String?,
    onAction: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.Warning,
                    contentDescription = null,
                    tint = if (ok) Color(0xFF22C55E) else Color(0xFFF59E0B)
                )
                Column {
                    Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(subtitle, color = Color(0xFF94A3B8), fontSize = 12.sp)
                }
            }
            if (actionLabel != null) {
                Spacer(Modifier.width(8.dp))
                Button(onClick = onAction) {
                    Text(actionLabel)
                }
            }
        }
    }
}
