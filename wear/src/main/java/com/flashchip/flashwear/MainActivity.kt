package com.flashchip.flashwear

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 100)
            }
        }

        WearBridgeClient.refreshConnection(this)
        GestureWakeService.syncServiceState(this)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                WearHomeScreen(
                    onOpenCamera = {
                        startActivity(Intent(this, CameraWatchActivity::class.java))
                    },
                    onPing = { WearBridgeClient.sendToPhone(this, WearBridgeClient.PATH_PING, "hi") },
                    onTestAlarm = {
                        startActivity(
                            Intent(this, AlarmRingActivity::class.java).apply {
                                putExtra(AlarmRingActivity.EXTRA_TITLE, "Prueba local")
                                putExtra(AlarmRingActivity.EXTRA_SUBTITLE, "FlashWear v1.10")
                            }
                        )
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        WearBridgeClient.refreshConnection(this)
        GestureWakeService.syncServiceState(this)
    }
}

@Composable
private fun WearHomeScreen(
    onOpenCamera: () -> Unit,
    onPing: () -> Unit,
    onTestAlarm: () -> Unit
) {
    val status by WearBridgeClient.status.collectAsState()
    val connected by WearBridgeClient.phoneConnected.collectAsState()
    val isDndOn by WearBridgeClient.isWatchDndOn.collectAsState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text("FlashWear", color = Color(0xFF38BDF8), fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(
                text = status,
                color = if (connected) Color(0xFF86EFAC) else Color(0xFFFCD34D),
                fontSize = 10.sp,
                textAlign = TextAlign.Center
            )
            Text(
                text = "DND: ${if (isDndOn) "ON" else "OFF"}",
                color = if (isDndOn) Color(0xFFC084FC) else Color(0xFF94A3B8),
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium
            )
            Button(
                onClick = onOpenCamera,
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8), contentColor = Color.Black),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 4.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Text("Cámara", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = onPing,
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B), contentColor = Color.White),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text("Ping", fontSize = 10.sp)
                }
                Button(
                    onClick = onTestAlarm,
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B), contentColor = Color(0xFFFCD34D)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text("Alarma", fontSize = 10.sp)
                }
            }
            Text("FlashChip · v1.10", color = Color(0xFF64748B), fontSize = 9.sp)
        }
    }
}
