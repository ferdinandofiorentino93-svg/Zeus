package it.zeus.app

import android.app.ActivityManager
import android.app.DownloadManager
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import java.io.File

data class AiModel(
    val id: String,
    val name: String,
    val family: String,
    val sizeLabel: String,
    val sizeBytes: Long,
    val fileName: String,
    val url: String,
    val minRamGb: Int,
    val description: String,
    val licence: String = "Apache 2.0"
)

object ModelCatalog {
    val models = listOf(
        AiModel(
            id = "qwen2-05",
            name = "Qwen2 0.5B",
            family = "Compatto",
            sizeLabel = "647 MB",
            sizeBytes = 647L * 1024 * 1024,
            fileName = "Qwen2_0.5B_Instruct.litertlm",
            url = "https://huggingface.co/litert-community/Qwen2-0.5B-Instruct/resolve/main/Qwen2_0.5B_Instruct.litertlm",
            minRamGb = 4,
            description = "Modello leggero per telefoni con memoria limitata. Ideale per domande brevi e tutor di base."
        ),
        AiModel(
            id = "qwen25-15",
            name = "Qwen2.5 1.5B",
            family = "Avanzato",
            sizeLabel = "1,6 GB",
            sizeBytes = 1_600L * 1024 * 1024,
            fileName = "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
            url = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
            minRamGb = 8,
            description = "Più capace per spiegazioni articolate e ragionamento tecnico. Richiede più RAM e spazio."
        )
    )
}

data class DeviceProfile(
    val deviceName: String,
    val manufacturer: String,
    val totalRamGb: Int,
    val availableRamGb: Int,
    val freeStorageGb: Int,
    val androidVersion: String,
    val abi: String,
    val recommendedModelId: String,
    val tier: String,
    val reason: String
) {
    val recommendedModel: AiModel
        get() = ModelCatalog.models.first { it.id == recommendedModelId }
}

object DeviceAdvisor {
    fun inspect(context: Context): DeviceProfile {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memory = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memory)
        val totalGb = (memory.totalMem / 1_073_741_824L).toInt().coerceAtLeast(1)
        val availableGb = (memory.availMem / 1_073_741_824L).toInt().coerceAtLeast(0)
        val storage = StatFs(context.getExternalFilesDir(null)?.absolutePath ?: context.filesDir.absolutePath)
        val freeGb = (storage.availableBytes / 1_073_741_824L).toInt().coerceAtLeast(0)
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "ABI non rilevata"
        val manufacturer = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() }
        val model = Build.MODEL.orEmpty()
        val deviceName = listOf(manufacturer, model).filter { it.isNotBlank() }.distinct().joinToString(" ")
        val recommended = if (totalGb >= 8 && availableGb >= 3 && freeGb >= 3) {
            ModelCatalog.models.last()
        } else {
            ModelCatalog.models.first()
        }
        val tier = when {
            totalGb >= 12 -> "Dispositivo potente"
            totalGb >= 8 -> "Dispositivo equilibrato"
            totalGb >= 6 -> "Dispositivo intermedio"
            else -> "Dispositivo essenziale"
        }
        val reason = if (recommended.id == "qwen25-15") {
            "La RAM e lo spazio rilevati consentono di valutare il modello da 1,5B. Prima di usarlo chiudi le app pesanti."
        } else {
            "Per mantenere margine di memoria durante l'inferenza, Zeus suggerisce il modello compatto da 0,5B."
        }
        return DeviceProfile(
            deviceName = if (deviceName.isBlank()) "Dispositivo Android" else deviceName,
            manufacturer = manufacturer,
            totalRamGb = totalGb,
            availableRamGb = availableGb,
            freeStorageGb = freeGb,
            androidVersion = Build.VERSION.RELEASE ?: "Android",
            abi = abi,
            recommendedModelId = recommended.id,
            tier = tier,
            reason = reason
        )
    }
}

object ModelFiles {
    fun directory(context: Context): File {
        return File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir, "zeus-models")
            .apply { mkdirs() }
    }

    fun file(context: Context, model: AiModel): File = File(directory(context), model.fileName)

    fun isReady(context: Context, model: AiModel): Boolean {
        val file = file(context, model)
        return file.exists() && file.length() > 100L * 1024 * 1024
    }

    fun selectedModelId(context: Context): String? =
        context.getSharedPreferences("zeus", Context.MODE_PRIVATE).getString("selected_model_id", null)

    fun select(context: Context, model: AiModel) {
        context.getSharedPreferences("zeus", Context.MODE_PRIVATE)
            .edit().putString("selected_model_id", model.id).apply()
    }

    fun startDownload(context: Context, model: AiModel): Long {
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val destination = File(directory(context), model.fileName)
        if (destination.exists()) destination.delete()
        val request = DownloadManager.Request(Uri.parse(model.url))
            .setTitle("Zeus · ${model.name}")
            .setDescription("Download del modello AI locale")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)
            .setDestinationUri(Uri.fromFile(destination))
        val id = manager.enqueue(request)
        context.getSharedPreferences("zeus_downloads", Context.MODE_PRIVATE)
            .edit().putLong(model.id, id).apply()
        return id
    }

    data class DownloadState(
        val downloading: Boolean = false,
        val downloaded: Boolean = false,
        val progress: Int = 0,
        val message: String = ""
    )

    fun downloadState(context: Context, model: AiModel): DownloadState {
        if (isReady(context, model)) return DownloadState(downloaded = true, progress = 100, message = "Pronto")
        val id = context.getSharedPreferences("zeus_downloads", Context.MODE_PRIVATE).getLong(model.id, -1L)
        if (id < 0L) return DownloadState()
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val cursor: Cursor? = manager.query(DownloadManager.Query().setFilterById(id))
        cursor?.use {
            if (!it.moveToFirst()) return DownloadState()
            val status = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            val downloaded = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            val total = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
            val progress = if (total > 0) ((downloaded * 100) / total).toInt().coerceIn(0, 100) else 0
            return when (status) {
                DownloadManager.STATUS_RUNNING, DownloadManager.STATUS_PENDING, DownloadManager.STATUS_PAUSED ->
                    DownloadState(downloading = true, progress = progress, message = if (status == DownloadManager.STATUS_PAUSED) "In pausa" else "Download in corso")
                DownloadManager.STATUS_SUCCESSFUL -> {
                    val ok = isReady(context, model)
                    DownloadState(downloaded = ok, progress = if (ok) 100 else 0, message = if (ok) "Pronto" else "File incompleto")
                }
                DownloadManager.STATUS_FAILED -> {
                    val reason = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                    DownloadState(message = "Download non riuscito (codice $reason)")
                }
                else -> DownloadState()
            }
        }
        return DownloadState()
    }
}
