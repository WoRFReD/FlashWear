package com.flashchip.flashwear

import android.Manifest
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class CameraRemoteActivity : ComponentActivity() {

    private lateinit var cameraExecutor: ExecutorService
    private var previewView: PreviewView? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var activeRecording: Recording? = null

    private var lensFacing = CameraSelector.LENS_FACING_BACK
    private var flashMode = ImageCapture.FLASH_MODE_AUTO
    private var isVideoMode = false
    private var currentZoomRatio = 1.0f
    private var lastFrameSentAt = 0L

    private val statusText = mutableStateOf("Cámara remota activa")
    private val recordingState = mutableStateOf(false)

    private val cmdReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val cmd = intent?.getStringExtra(FlashWearState.EXTRA_CAM_CMD) ?: return
            val arg = intent.getStringExtra(FlashWearState.EXTRA_CAM_ARG).orEmpty()
            runOnUiThread {
                when (cmd) {
                    FlashWearState.PATH_CAM_CLOSE -> finish()
                    FlashWearState.PATH_CAM_SHUTTER -> takePhoto()
                    FlashWearState.PATH_CAM_RECORD -> toggleVideoRecording()
                    FlashWearState.PATH_CAM_FLIP -> flipCamera()
                    FlashWearState.PATH_CAM_FLASH -> cycleFlash()
                    FlashWearState.PATH_CAM_ZOOM -> adjustZoom(arg)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(2002)

        cameraExecutor = Executors.newSingleThreadExecutor()

        val filter = IntentFilter(FlashWearState.ACTION_CAM_COMMAND)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(cmdReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(cmdReceiver, filter)
        }

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                    AndroidView(
                        factory = { ctx ->
                            PreviewView(ctx).apply {
                                previewView = this
                                startCamera()
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .background(Color(0x88000000))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("FlashWear Cámara Remota", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(statusText.value, color = if (recordingState.value) Color(0xFFF87171) else Color(0xFF94A3B8), fontSize = 12.sp)
                        }
                        Button(
                            onClick = { finish() },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                        ) {
                            Text("Cerrar", color = Color.White)
                        }
                    }
                }
            }
        }
    }

    private fun startCamera() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            statusText.value = "Falta permiso de Cámara"
            FlashWearState.sendToWatch(this, FlashWearState.PATH_CAM_SAVED, "Falta permiso Cámara")
            return
        }

        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            cameraProvider = future.get()
            bindUseCases()
        }, ContextCompat.getMainExecutor(this))
    }

    private fun bindUseCases() {
        val provider = cameraProvider ?: return
        val pv = previewView ?: return

        provider.unbindAll()

        val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
        val preview = Preview.Builder().build().also {
            it.setSurfaceProvider(pv.surfaceProvider)
        }

        val analysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build().also {
                it.setAnalyzer(cameraExecutor) { image ->
                    processPreviewFrame(image)
                }
            }

        try {
            if (isVideoMode) {
                val recorder = Recorder.Builder()
                    .setQualitySelector(QualitySelector.from(Quality.HD))
                    .build()
                videoCapture = VideoCapture.withOutput(recorder)
                imageCapture = null
                camera = provider.bindToLifecycle(this, selector, preview, videoCapture, analysis)
            } else {
                imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setFlashMode(flashMode)
                    .build()
                videoCapture = null
                camera = provider.bindToLifecycle(this, selector, preview, imageCapture, analysis)
            }
            currentZoomRatio = 1.0f
            camera?.cameraControl?.setZoomRatio(1.0f)
            publishCameraState()
        } catch (e: Exception) {
            statusText.value = "Error cámara: ${e.message}"
        }
    }

    private fun processPreviewFrame(image: ImageProxy) {
        val now = System.currentTimeMillis()
        if (now - lastFrameSentAt < 220L) {
            image.close()
            return
        }
        lastFrameSentAt = now

        try {
            val jpegBytes = imageProxyToSmallSquareJpeg(image, 200, 42)
            if (jpegBytes != null && jpegBytes.size < 45_000) {
                FlashWearState.sendBytesToWatch(this, FlashWearState.PATH_CAM_FRAME, jpegBytes)
            }
        } catch (_: Exception) {
        } finally {
            image.close()
        }
    }

    private fun imageProxyToSmallSquareJpeg(image: ImageProxy, size: Int, quality: Int): ByteArray? {
        if (image.format != ImageFormat.YUV_420_888) return null
        val yBuffer = image.planes[0].buffer
        val uBuffer = image.planes[1].buffer
        val vBuffer = image.planes[2].buffer

        val ySize = yBuffer.remaining()
        val uSize = uBuffer.remaining()
        val vSize = vBuffer.remaining()

        val nv21 = ByteArray(ySize + uSize + vSize)
        yBuffer.get(nv21, 0, ySize)
        vBuffer.get(nv21, ySize, vSize)
        uBuffer.get(nv21, ySize + vSize, uSize)

        val yuvImage = YuvImage(nv21, ImageFormat.NV21, image.width, image.height, null)
        val out = ByteArrayOutputStream()
        yuvImage.compressToJpeg(Rect(0, 0, image.width, image.height), 55, out)
        val rawJpeg = out.toByteArray()

        val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
        val decoded = BitmapFactory.decodeByteArray(rawJpeg, 0, rawJpeg.size, opts) ?: return null

        val matrix = Matrix()
        matrix.postRotate(image.imageInfo.rotationDegrees.toFloat())
        if (lensFacing == CameraSelector.LENS_FACING_FRONT) {
            matrix.postScale(-1f, 1f)
        }
        val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        decoded.recycle()

        val minDim = minOf(rotated.width, rotated.height)
        val xOff = (rotated.width - minDim) / 2
        val yOff = (rotated.height - minDim) / 2
        val cropped = Bitmap.createBitmap(rotated, xOff, yOff, minDim, minDim)
        rotated.recycle()

        val scaled = Bitmap.createScaledBitmap(cropped, size, size, true)
        cropped.recycle()

        val finalOut = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, finalOut)
        scaled.recycle()
        return finalOut.toByteArray()
    }

    private fun takePhoto() {
        if (activeRecording != null) {
            FlashWearState.sendToWatch(this, FlashWearState.PATH_CAM_SAVED, "Para el vídeo primero")
            return
        }
        if (isVideoMode) {
            isVideoMode = false
            bindUseCases()
        }
        val capture = imageCapture ?: return
        capture.flashMode = flashMode

        val name = "FlashWear_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.jpg"
        val cv = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/FlashWear")
            }
        }
        val outputOptions = ImageCapture.OutputFileOptions.Builder(
            contentResolver,
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            cv
        ).build()

        statusText.value = "Capturando foto..."
        capture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    statusText.value = "Foto guardada: $name"
                    FlashWearState.logEvent("Foto guardada desde el reloj")
                    FlashWearState.sendToWatch(this@CameraRemoteActivity, FlashWearState.PATH_CAM_SAVED, "Foto guardada")
                }

                override fun onError(exception: ImageCaptureException) {
                    statusText.value = "Error foto: ${exception.message}"
                    FlashWearState.sendToWatch(this@CameraRemoteActivity, FlashWearState.PATH_CAM_SAVED, "Error al guardar")
                }
            }
        )
    }

    private fun toggleVideoRecording() {
        val currentRec = activeRecording
        if (currentRec != null) {
            currentRec.stop()
            activeRecording = null
            recordingState.value = false
            statusText.value = "Guardando vídeo..."
            publishCameraState()
            return
        }

        if (!isVideoMode) {
            isVideoMode = true
            bindUseCases()
        }
        val vc = videoCapture ?: return

        val name = "FlashWear_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.mp4"
        val cv = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "DCIM/FlashWear")
            }
        }
        val outputOptions = MediaStoreOutputOptions.Builder(
            contentResolver,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        ).setContentValues(cv).build()

        var pending = vc.output.prepareRecording(this, outputOptions)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            pending = pending.withAudioEnabled()
        }

        activeRecording = pending.start(ContextCompat.getMainExecutor(this)) { event ->
            when (event) {
                is VideoRecordEvent.Start -> {
                    recordingState.value = true
                    statusText.value = "Grabando vídeo..."
                    publishCameraState()
                }
                is VideoRecordEvent.Finalize -> {
                    recordingState.value = false
                    activeRecording = null
                    isVideoMode = false
                    bindUseCases()
                    if (!event.hasError()) {
                        statusText.value = "Vídeo guardado: $name"
                        FlashWearState.logEvent("Vídeo guardado desde el reloj")
                        FlashWearState.sendToWatch(this@CameraRemoteActivity, FlashWearState.PATH_CAM_SAVED, "Vídeo guardado")
                    } else {
                        statusText.value = "Error vídeo (${event.error})"
                        FlashWearState.sendToWatch(this@CameraRemoteActivity, FlashWearState.PATH_CAM_SAVED, "Error vídeo")
                    }
                }
            }
        }
    }

    private fun flipCamera() {
        if (activeRecording != null) return
        lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
            CameraSelector.LENS_FACING_FRONT
        } else {
            CameraSelector.LENS_FACING_BACK
        }
        bindUseCases()
    }

    private fun cycleFlash() {
        flashMode = when (flashMode) {
            ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_AUTO
            ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
            else -> ImageCapture.FLASH_MODE_OFF
        }
        imageCapture?.flashMode = flashMode
        publishCameraState()
    }

    private fun adjustZoom(arg: String) {
        val cam = camera ?: return
        val zoomState = cam.cameraInfo.zoomState.value ?: return
        val step = if (arg == "in") 0.5f else -0.5f
        val target = (currentZoomRatio + step).coerceIn(zoomState.minZoomRatio, minOf(zoomState.maxZoomRatio, 8.0f))
        currentZoomRatio = target
        cam.cameraControl.setZoomRatio(target)
        publishCameraState()
    }

    private fun publishCameraState() {
        val rec = if (recordingState.value) "1" else "0"
        val facing = if (lensFacing == CameraSelector.LENS_FACING_BACK) "Trasera" else "Frontal"
        val flash = when (flashMode) {
            ImageCapture.FLASH_MODE_ON -> "ON"
            ImageCapture.FLASH_MODE_AUTO -> "AUTO"
            else -> "OFF"
        }
        val zoomStr = String.format(Locale.US, "%.1fx", currentZoomRatio)
        FlashWearState.sendToWatch(this, FlashWearState.PATH_CAM_STATE, "$rec|$facing|$flash|$zoomStr")
    }

    override fun onDestroy() {
        try {
            activeRecording?.stop()
        } catch (_: Exception) {
        }
        try {
            unregisterReceiver(cmdReceiver)
        } catch (_: Exception) {
        }
        cameraExecutor.shutdown()
        super.onDestroy()
    }
}
