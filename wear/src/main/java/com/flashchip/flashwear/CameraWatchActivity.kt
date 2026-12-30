package com.flashchip.flashwear

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class CameraWatchActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        WearBridgeClient.clearCamFrame()
        WearBridgeClient.sendToPhone(this, WearBridgeClient.PATH_CAM_OPEN)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                CameraWatchScreen(
                    onShutter = {
                        vibrateShort(45L)
                        WearBridgeClient.sendToPhone(this, WearBridgeClient.PATH_CAM_SHUTTER)
                    },
                    onRecord = {
                        vibrateShort(70L)
                        WearBridgeClient.sendToPhone(this, WearBridgeClient.PATH_CAM_RECORD)
                    },
                    onFlip = { WearBridgeClient.sendToPhone(this, WearBridgeClient.PATH_CAM_FLIP) },
                    onFlash = { WearBridgeClient.sendToPhone(this, WearBridgeClient.PATH_CAM_FLASH) },
                    onZoom = { dir -> WearBridgeClient.sendToPhone(this, WearBridgeClient.PATH_CAM_ZOOM, dir) },
                    onHaptic = { vibrateShort(35L) }
                )
            }
        }
    }

    private fun vibrateShort(ms: Long) {
        try {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            vib.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (_: Exception) {
        }
    }

    override fun onDestroy() {
        WearBridgeClient.sendToPhone(this, WearBridgeClient.PATH_CAM_CLOSE)
        WearBridgeClient.clearCamFrame()
        super.onDestroy()
    }
}

@Composable
private fun CameraWatchScreen(
    onShutter: () -> Unit,
    onRecord: () -> Unit,
    onFlip: () -> Unit,
    onFlash: () -> Unit,
    onZoom: (String) -> Unit,
    onHaptic: () -> Unit
) {
    val frame by WearBridgeClient.camFrame.collectAsState()
    val isRecording by WearBridgeClient.camRecording.collectAsState()
    val flashMode by WearBridgeClient.camFlash.collectAsState()
    val zoomText by WearBridgeClient.camZoom.collectAsState()
    val toastMsg by WearBridgeClient.camToast.collectAsState()

    var timerSec by remember { mutableIntStateOf(0) }
    var countdown by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(toastMsg) {
        if (toastMsg.isNotBlank()) {
            onHaptic()
            delay(2000L)
            WearBridgeClient.setCamToast("")
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (frame != null) {
            Image(
                bitmap = frame!!.asImageBitmap(),
                contentDescription = "Vista previa",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Abriendo cámara\nen el móvil...",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
            }
        }

        // Indicador superior (Zoom / REC)
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 12.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0x99000000))
                .padding(horizontal = 10.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isRecording) {
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFEF4444)))
                Text("REC", color = Color(0xFFF87171), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Text(zoomText, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }

        // Botones laterales izquierda (Zoom + / -)
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SmallOverlayButton(label = "+", onClick = { onZoom("in") })
            SmallOverlayButton(label = "−", onClick = { onZoom("out") })
        }

        // Botones laterales derecha (Flash / Voltear / Temporizador)
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(
                onClick = onFlash,
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color(0x99000000))
            ) {
                val icon = when (flashMode) {
                    "ON" -> Icons.Default.FlashOn
                    "AUTO" -> Icons.Default.FlashAuto
                    else -> Icons.Default.FlashOff
                }
                Icon(icon, contentDescription = "Flash", tint = Color(0xFFFCD34D), modifier = Modifier.size(18.dp))
            }
            IconButton(
                onClick = onFlip,
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color(0x99000000))
            ) {
                Icon(Icons.Default.Cameraswitch, contentDescription = "Cambiar cámara", tint = Color.White, modifier = Modifier.size(18.dp))
            }
            SmallOverlayButton(
                label = "${timerSec}s",
                onClick = {
                    timerSec = when (timerSec) {
                        0 -> 3
                        3 -> 5
                        else -> 0
                    }
                }
            )
        }

        // Cuenta atrás en el centro si hay temporizador activo
        if (countdown > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Color(0xAA000000)),
                contentAlignment = Alignment.Center
            ) {
                Text("$countdown", color = Color(0xFF38BDF8), fontSize = 36.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Toast de confirmación
        if (toastMsg.isNotBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xCC0F172A))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(toastMsg, color = Color(0xFF86EFAC), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        // Controles inferiores (Disparador Foto + Grabar Vídeo)
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Disparador de foto
            Button(
                onClick = {
                    if (countdown > 0) return@Button
                    if (timerSec == 0) {
                        onShutter()
                    } else {
                        scope.launch {
                            for (s in timerSec downTo 1) {
                                countdown = s
                                onHaptic()
                                delay(1000L)
                            }
                            countdown = 0
                            onShutter()
                        }
                    }
                },
                shape = CircleShape,
                contentPadding = PaddingValues(0.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                modifier = Modifier
                    .size(46.dp)
                    .border(2.dp, Color(0xFF38BDF8), CircleShape)
            ) {}

            // Grabar / Parar vídeo
            Button(
                onClick = onRecord,
                shape = CircleShape,
                contentPadding = PaddingValues(0.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isRecording) Color(0xFFEF4444) else Color(0xCC1E293B),
                    contentColor = Color.White
                ),
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    imageVector = if (isRecording) Icons.Default.Stop else Icons.Default.Videocam,
                    contentDescription = "Vídeo",
                    tint = if (isRecording) Color.White else Color(0xFFEF4444),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun SmallOverlayButton(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = CircleShape,
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color(0x99000000), contentColor = Color.White),
        modifier = Modifier.size(32.dp)
    ) {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}
