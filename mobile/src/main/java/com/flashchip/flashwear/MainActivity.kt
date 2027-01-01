package com.flashchip.flashwear

import android.Manifest
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch

private const val APP_VERSION = "1.14"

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
                    background = Color(0xFF0B1120),
                    surface = Color(0xFF1E293B)
                )
            ) {
                FlashWearAppScaffold(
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
                    onOpenAppSettings = {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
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

private fun isCameraGranted(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

@Composable
private fun FlashWearAppScaffold(
    context: Context,
    onOpenNotificationSettings: () -> Unit,
    onOpenDndSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenFlashChip: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val nodes by FlashWearState.connectedNodes.collectAsState()
    val lastEvent by FlashWearState.lastEvent.collectAsState()
    val dndSyncEnabled by FlashWearState.dndSyncEnabled.collectAsState()
    val alarmSyncEnabled by FlashWearState.alarmSyncEnabled.collectAsState()
    val isPhoneDndOn by FlashWearState.isPhoneDndOn.collectAsState()
    val gestureMode by FlashWearState.gestureMode.collectAsState()
    val gestureSens by FlashWearState.gestureSens.collectAsState()
    val lastDiagUri by FlashWearState.lastDiagUri.collectAsState()

    val scope = rememberCoroutineScope()
    var otaStatus by remember { mutableStateOf("Versión instalada: v$APP_VERSION") }
    var otaProgress by remember { mutableFloatStateOf(-1f) }
    var wearPushStatus by remember { mutableStateOf("") }
    var wearPushProgress by remember { mutableFloatStateOf(-1f) }
    var isPushingWear by remember { mutableStateOf(false) }
    var isLiveLogging by remember { mutableStateOf(false) }

    var notifEnabled by remember { mutableStateOf(isNotificationListenerEnabled(context)) }
    var dndGranted by remember { mutableStateOf(isDndPolicyGranted(context)) }
    var batteryOk by remember { mutableStateOf(isIgnoringBatteryOptimizations(context)) }
    var cameraOk by remember { mutableStateOf(isCameraGranted(context)) }

    Scaffold(
        containerColor = Color(0xFF0B1120),
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0F172A))
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1E293B)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Bolt, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(24.dp))
                    }
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("FlashWear", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = "v$APP_VERSION",
                                color = Color(0xFF38BDF8),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFF1E293B))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (nodes.isNotEmpty()) Color(0xFF22C55E) else Color(0xFFF59E0B))
                            )
                            Text(
                                text = if (nodes.isNotEmpty()) nodes.first() else "Sin reloj detectado",
                                color = if (nodes.isNotEmpty()) Color(0xFF86EFAC) else Color(0xFFFCD34D),
                                fontSize = 12.sp
                            )
                        }
                    }
                }
                IconButton(onClick = {
                    notifEnabled = isNotificationListenerEnabled(context)
                    dndGranted = isDndPolicyGranted(context)
                    batteryOk = isIgnoringBatteryOptimizations(context)
                    cameraOk = isCameraGranted(context)
                    FlashWearState.refreshLocalDndState(context)
                    FlashWearState.refreshConnectedNodes(context)
                }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Actualizar", tint = Color(0xFF38BDF8))
                }
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = Color(0xFF0F172A),
                tonalElevation = 0.dp
            ) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Home, contentDescription = "Inicio") },
                    label = { Text("Inicio") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color(0xFF0F172A),
                        selectedTextColor = Color(0xFF38BDF8),
                        indicatorColor = Color(0xFF38BDF8),
                        unselectedIconColor = Color(0xFF94A3B8),
                        unselectedTextColor = Color(0xFF94A3B8)
                    )
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Settings, contentDescription = "Ajustes") },
                    label = { Text("Ajustes") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color(0xFF0F172A),
                        selectedTextColor = Color(0xFF38BDF8),
                        indicatorColor = Color(0xFF38BDF8),
                        unselectedIconColor = Color(0xFF94A3B8),
                        unselectedTextColor = Color(0xFF94A3B8)
                    )
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.BugReport, contentDescription = "Dev") },
                    label = { Text("Dev") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color(0xFF0F172A),
                        selectedTextColor = Color(0xFFF59E0B),
                        indicatorColor = Color(0xFFF59E0B),
                        unselectedIconColor = Color(0xFF94A3B8),
                        unselectedTextColor = Color(0xFF94A3B8)
                    )
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (selectedTab) {
                0 -> HomeTabContent(
                    context = context,
                    dndSyncEnabled = dndSyncEnabled,
                    alarmSyncEnabled = alarmSyncEnabled,
                    isPhoneDndOn = isPhoneDndOn,
                    gestureMode = gestureMode,
                    gestureSens = gestureSens,
                    onOpenFlashChip = onOpenFlashChip
                )
                1 -> SettingsTabContent(
                    context = context,
                    notifEnabled = notifEnabled,
                    dndGranted = dndGranted,
                    batteryOk = batteryOk,
                    cameraOk = cameraOk,
                    otaStatus = otaStatus,
                    otaProgress = otaProgress,
                    wearPushStatus = wearPushStatus,
                    wearPushProgress = wearPushProgress,
                    isPushingWear = isPushingWear,
                    onOpenNotificationSettings = onOpenNotificationSettings,
                    onOpenDndSettings = onOpenDndSettings,
                    onOpenBatterySettings = onOpenBatterySettings,
                    onOpenAppSettings = onOpenAppSettings,
                    onCheckOta = {
                        scope.launch {
                            otaStatus = "Consultando GitHub Releases..."
                            val res = OtaRepository.checkLatestRelease(APP_VERSION)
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
                    onPushWear = {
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
                    onExtractWear = {
                        scope.launch {
                            val res = WearApkPusher.saveEmbeddedApkToDownloads(context)
                            wearPushStatus = res.fold(
                                onSuccess = { "Guardada en $it" },
                                onFailure = { "Error: ${it.message}" }
                            )
                        }
                    },
                    onOpenFlashChip = onOpenFlashChip
                )
                2 -> DevTabContent(
                    context = context,
                    isLiveLogging = isLiveLogging,
                    onToggleLiveLog = {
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
                    lastDiagUri = lastDiagUri,
                    lastEvent = lastEvent
                )
            }
        }
    }
}

@Composable
private fun HomeTabContent(
    context: Context,
    dndSyncEnabled: Boolean,
    alarmSyncEnabled: Boolean,
    isPhoneDndOn: Boolean,
    gestureMode: String,
    gestureSens: Int,
    onOpenFlashChip: () -> Unit
) {
    // 1. No molestar bidireccional
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
        shape = RoundedCornerShape(18.dp),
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
                IconBadge(
                    icon = Icons.Default.DoNotDisturbOn,
                    tint = if (isPhoneDndOn) Color(0xFFC084FC) else Color(0xFF94A3B8)
                )
                Column {
                    Text("No molestar (DND)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(
                        text = if (dndSyncEnabled) "Sincronización bidireccional · ${if (isPhoneDndOn) "ACTIVADO" else "Desactivado"}" else "Sincronización pausada",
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

    // 2. Cámara remota en vivo
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconBadge(icon = Icons.Default.CameraAlt, tint = Color(0xFF38BDF8))
                Column {
                    Text("Cámara remota", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("Vista previa en vivo, foto con temporizador, vídeo, flash y zoom", color = Color(0xFF94A3B8), fontSize = 12.sp)
                }
            }
            Button(
                onClick = { context.startActivity(Intent(context, CameraRemoteActivity::class.java)) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8), contentColor = Color(0xFF0F172A))
            ) {
                Text("Abrir cámara remota", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }

    // 3. Alarmas sincronizadas (Switch ON/OFF + botón Probar)
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    IconBadge(
                        icon = Icons.Default.Alarm,
                        tint = if (alarmSyncEnabled) Color(0xFFF59E0B) else Color(0xFF94A3B8)
                    )
                    Column {
                        Text("Alarmas en el reloj", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            text = if (alarmSyncEnabled) "Reloj de Google → pantalla completa con Parar/Posponer" else "Sincronización de alarmas pausada",
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp
                        )
                    }
                }
                Switch(
                    checked = alarmSyncEnabled,
                    onCheckedChange = { FlashWearState.setAlarmSyncEnabled(context, it) }
                )
            }
            if (alarmSyncEnabled) {
                Button(
                    onClick = {
                        FlashWearState.sendToWatch(context, FlashWearState.PATH_ALARM_START, "Alarma de prueba|Pulsa Parar o Posponer")
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F172A), contentColor = Color(0xFFF59E0B))
                ) {
                    Text("Probar alarma en el reloj", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }
        }
    }

    // 4. Gestos de encendido en el reloj
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconBadge(icon = Icons.Default.Vibration, tint = Color(0xFF22C55E))
                Column {
                    Text("Gesto de encendido", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("Despierta el reloj sin encenderlo trabajando con las manos", color = Color(0xFF94A3B8), fontSize = 12.sp)
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("OFF" to "Off", "DOUBLE_TWIST" to "2x Giro", "SHAKE_TILT" to "Manga", "BOTH" to "Ambos").forEach { (key, label) ->
                    val selected = gestureMode == key
                    Button(
                        onClick = { FlashWearState.setGestureConfig(context, key, gestureSens) },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (selected) Color(0xFF38BDF8) else Color(0xFF0F172A),
                            contentColor = if (selected) Color(0xFF0F172A) else Color.White
                        ),
                        modifier = Modifier.weight(1f).height(36.dp)
                    ) {
                        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (gestureMode != "OFF") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Sensibilidad:", color = Color(0xFF94A3B8), fontSize = 12.sp)
                    listOf(0 to "Baja", 1 to "Media", 2 to "Alta").forEach { (lvl, lbl) ->
                        val sel = gestureSens == lvl
                        OutlinedButton(
                            onClick = { FlashWearState.setGestureConfig(context, gestureMode, lvl) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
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
    }

    FlashChipFooter(onOpenFlashChip)
}

@Composable
private fun SettingsTabContent(
    context: Context,
    notifEnabled: Boolean,
    dndGranted: Boolean,
    batteryOk: Boolean,
    cameraOk: Boolean,
    otaStatus: String,
    otaProgress: Float,
    wearPushStatus: String,
    wearPushProgress: Float,
    isPushingWear: Boolean,
    onOpenNotificationSettings: () -> Unit,
    onOpenDndSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onCheckOta: () -> Unit,
    onPushWear: () -> Unit,
    onExtractWear: () -> Unit,
    onOpenFlashChip: () -> Unit
) {
    Text("Actualizaciones (OTA y Reloj)", color = Color(0xFF94A3B8), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                IconBadge(icon = Icons.Default.SystemUpdate, tint = Color(0xFF38BDF8))
                Column {
                    Text("FlashWear v$APP_VERSION", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(otaStatus, color = Color(0xFF94A3B8), fontSize = 12.sp)
                }
            }
            if (otaProgress >= 0f) {
                LinearProgressIndicator(
                    progress = { otaProgress },
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0xFF38BDF8),
                    trackColor = Color(0xFF0F172A)
                )
            }
            Button(
                onClick = onCheckOta,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8), contentColor = Color(0xFF0F172A))
            ) {
                Text("Buscar actualizaciones (GitHub OTA)", fontWeight = FontWeight.Bold)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = !isPushingWear,
                    onClick = onPushWear,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9), contentColor = Color.White)
                ) {
                    Text(if (isPushingWear) "Enviando..." else "Enviar al reloj", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    enabled = !isPushingWear,
                    onClick = onExtractWear,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Extraer APK reloj", fontSize = 12.sp, color = Color(0xFFE2E8F0))
                }
            }
            if (wearPushProgress >= 0f) {
                LinearProgressIndicator(
                    progress = { wearPushProgress },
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

    Text("Permisos del teléfono", color = Color(0xFF94A3B8), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)

    StatusCard(
        title = "Acceso a notificaciones",
        subtitle = if (notifEnabled) "Activo: alarmas y No molestar" else "Necesario para detectar alarmas y DND",
        ok = notifEnabled,
        actionLabel = if (notifEnabled) null else "Activar",
        onAction = onOpenNotificationSettings
    )
    StatusCard(
        title = "Permiso No molestar (DND)",
        subtitle = if (dndGranted) "Activo: control bidireccional" else "Necesario para recibir DND del reloj",
        ok = dndGranted,
        actionLabel = if (dndGranted) null else "Activar",
        onAction = onOpenDndSettings
    )
    StatusCard(
        title = "Batería sin restricciones",
        subtitle = if (batteryOk) "Activo: estable en segundo plano" else "Recomendado para respuesta instantánea",
        ok = batteryOk,
        actionLabel = if (batteryOk) null else "Permitir",
        onAction = onOpenBatterySettings
    )
    StatusCard(
        title = "Permiso de Cámara",
        subtitle = if (cameraOk) "Activo: cámara remota lista" else "Necesario para la cámara remota",
        ok = cameraOk,
        actionLabel = if (cameraOk) null else "Ajustes",
        onAction = onOpenAppSettings
    )

    FlashChipFooter(onOpenFlashChip)
}

@Composable
private fun DevTabContent(
    context: Context,
    isLiveLogging: Boolean,
    onToggleLiveLog: () -> Unit,
    lastDiagUri: Uri?,
    lastEvent: String
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF2E1A0F)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "🛠️ Modo Desarrollador (temporal): estas herramientas solo sirven para calibrar y diagnosticar durante el desarrollo y se eliminarán en la versión final.",
            color = Color(0xFFFCD34D),
            fontSize = 12.sp,
            modifier = Modifier.padding(14.dp)
        )
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Diagnóstico y captura de gestos", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text("Exporta sensores, estado de pantalla y trazas a Descargas/FlashWear_diagnostico.txt", color = Color(0xFF94A3B8), fontSize = 12.sp)

            Button(
                onClick = onToggleLiveLog,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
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
                    shape = RoundedCornerShape(12.dp),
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
                    shape = RoundedCornerShape(12.dp),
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
                    shape = RoundedCornerShape(12.dp),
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
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Compartir .txt", fontSize = 12.sp, color = Color(0xFF38BDF8))
                    }
                }
            }
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text("Último evento", color = Color(0xFF94A3B8), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(lastEvent, color = Color(0xFFE2E8F0), fontSize = 13.sp)
        }
    }
}

@Composable
private fun IconBadge(icon: ImageVector, tint: Color) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0F172A)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun FlashChipFooter(onOpenFlashChip: () -> Unit) {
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
