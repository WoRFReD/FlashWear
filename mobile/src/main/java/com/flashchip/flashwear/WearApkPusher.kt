package com.flashchip.flashwear

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object WearApkPusher {
    private const val ASSET_WEAR_APK = "FlashWear-wear.apk"

    fun hasEmbeddedWearApk(context: Context): Boolean {
        return try {
            context.assets.open(ASSET_WEAR_APK).close()
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun pushEmbeddedApkToWatch(
        context: Context,
        onStatus: (String) -> Unit,
        onProgress: (Float) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val nodes = Wearable.getNodeClient(context).connectedNodes.await()
            if (nodes.isEmpty()) {
                return@withContext Result.failure(Exception("No hay ningún reloj conectado"))
            }
            onStatus("Preparando FlashWear-wear.apk...")
            onProgress(0f)
            val bytes = context.assets.open(ASSET_WEAR_APK).use { it.readBytes() }
            val total = bytes.size.coerceAtLeast(1)
            val totalMb = total / (1024f * 1024f)

            val cc = Wearable.getChannelClient(context)
            for (node in nodes) {
                val channel = cc.openChannel(node.id, FlashWearState.PATH_APK_TRANSFER).await()
                val os = cc.getOutputStream(channel).await()
                os.use { out ->
                    var offset = 0
                    val chunk = 16384
                    var lastPct = -1
                    while (offset < total) {
                        val len = minOf(chunk, total - offset)
                        out.write(bytes, offset, len)
                        offset += len
                        val progress = offset.toFloat() / total.toFloat()
                        val pct = (progress * 100).toInt()
                        if (pct != lastPct) {
                            lastPct = pct
                            val sentMb = offset / (1024f * 1024f)
                            onProgress(progress)
                            onStatus(String.format(java.util.Locale.US, "Enviando al reloj: %d%% (%.1f / %.1f MB)", pct, sentMb, totalMb))
                        }
                    }
                    out.flush()
                }
            }
            onProgress(1f)
            onStatus("✅ Enviada al 100%. Mira tu reloj y pulsa 'Actualizar'.")
            Result.success(Unit)
        } catch (e: Exception) {
            onProgress(-1f)
            Result.failure(e)
        }
    }

    suspend fun saveEmbeddedApkToDownloads(context: Context): Result<String> = withContext(Dispatchers.IO) {
        try {
            val bytes = context.assets.open(ASSET_WEAR_APK).use { it.readBytes() }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val cv = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, ASSET_WEAR_APK)
                    put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv)
                    ?: return@withContext Result.failure(Exception("No se pudo crear archivo en Descargas"))
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                Result.success("Descargas/$ASSET_WEAR_APK")
            } else {
                @Suppress("DEPRECATION")
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val outFile = File(dir, ASSET_WEAR_APK)
                FileOutputStream(outFile).use { it.write(bytes) }
                Result.success(outFile.absolutePath)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun saveDiagnosticTxtToDownloads(context: Context, content: String): Result<Pair<String, android.net.Uri?>> {
        return try {
            val fileName = "FlashWear_diagnostico.txt"
            val bytes = content.toByteArray(Charsets.UTF_8)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val cv = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv)
                    ?: return Result.failure(Exception("No se pudo guardar en Descargas"))
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                Result.success("Descargas/$fileName" to uri)
            } else {
                @Suppress("DEPRECATION")
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val outFile = File(dir, fileName)
                FileOutputStream(outFile).use { it.write(bytes) }
                Result.success(outFile.absolutePath to null)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
