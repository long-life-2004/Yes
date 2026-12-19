package com.frypan.app.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.frypan.app.FryPanApp
import com.frypan.app.MainActivity
import com.frypan.app.R
import com.frypan.app.data.local.FryPanDatabase
import com.frypan.app.data.model.DownloadStatus
import com.frypan.app.data.model.LocalModelDownload
import com.frypan.app.data.repository.HuggingFaceRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class ModelDownloadService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()
    private val pauseFlags = ConcurrentHashMap<String, Boolean>()
    private val stopFlags = ConcurrentHashMap<String, Boolean>()
    private lateinit var db: FryPanDatabase
    private lateinit var nm: NotificationManager

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    override fun onCreate() {
        super.onCreate()
        db = FryPanDatabase(this)
        nm = getSystemService(NotificationManager::class.java)
        loadInitialFromDb(this)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: return START_NOT_STICKY
        val id = intent.getStringExtra(EXTRA_ID) ?: return START_NOT_STICKY

        when (action) {
            ACTION_START -> {
                val modelId = intent.getStringExtra(EXTRA_MODEL_ID).orEmpty()
                val filename = intent.getStringExtra(EXTRA_FILENAME).orEmpty()
                val url = intent.getStringExtra(EXTRA_URL).orEmpty()
                val totalBytes = intent.getLongExtra(EXTRA_TOTAL_BYTES, 0L)
                val estRam = intent.getDoubleExtra(EXTRA_EST_RAM, 0.0)
                val modelsDir = File(filesDir, "models").apply { mkdirs() }
                val safeFile = "${modelId.replace('/', '_')}_$filename"
                val existing = _downloads.value[id]
                val item = existing ?: LocalModelDownload(
                    id = id,
                    modelId = modelId,
                    filename = filename,
                    downloadUrl = url,
                    localPath = File(modelsDir, safeFile).absolutePath,
                    totalBytes = totalBytes,
                    estimatedRamGb = estRam,
                    status = DownloadStatus.DOWNLOADING
                )
                startOrResumeDownload(item)
            }

            ACTION_RESUME -> {
                val existing = _downloads.value[id] ?: db.getLocalModels().firstOrNull { it.id == id }
                if (existing != null) startOrResumeDownload(existing)
            }

            ACTION_PAUSE -> {
                pauseFlags[id] = true
                jobs[id]?.cancel()
                val cur = _downloads.value[id]
                if (cur != null) {
                    val paused = cur.copy(status = DownloadStatus.PAUSED, errorMessage = null)
                    updateState(paused)
                    nm.notify(notifIdFor(id), buildNotification(paused))
                }
            }

            ACTION_STOP -> {
                stopFlags[id] = true
                pauseFlags[id] = false
                jobs[id]?.cancel()
                val cur = _downloads.value[id] ?: db.getLocalModels().firstOrNull { it.id == id }
                if (cur != null) {
                    // Wipe partial & target files and reset progress strictly to 0%
                    runCatching { File("${cur.localPath}.part").delete() }
                    runCatching { File(cur.localPath).delete() }
                    val reset = cur.copy(
                        downloadedBytes = 0L,
                        progressPercent = 0,
                        status = DownloadStatus.STOPPED,
                        errorMessage = null
                    )
                    updateState(reset)
                }
                nm.cancel(notifIdFor(id))
                maybeStopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun startOrResumeDownload(initial: LocalModelDownload) {
        pauseFlags[initial.id] = false
        stopFlags[initial.id] = false
        jobs[initial.id]?.cancel()

        val starting = initial.copy(status = DownloadStatus.DOWNLOADING, errorMessage = null)
        updateState(starting)

        val notif = buildNotification(starting)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(notifIdFor(initial.id), notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(notifIdFor(initial.id), notif)
        }

        jobs[initial.id] = serviceScope.launch {
            val partFile = File("${starting.localPath}.part")
            val finalFile = File(starting.localPath)
            var downloaded = if (partFile.exists()) partFile.length() else 0L
            var total = starting.totalBytes

            try {
                val reqBuilder = Request.Builder()
                    .url(starting.downloadUrl)
                    .header("User-Agent", "FryPanAndroid/1.0")
                if (downloaded > 0L) {
                    reqBuilder.header("Range", "bytes=$downloaded-")
                }

                client.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful && resp.code != 206) {
                        throw IllegalStateException("Download failed: HTTP ${resp.code}")
                    }
                    val append = resp.code == 206 && downloaded > 0L
                    if (!append) downloaded = 0L

                    val body = resp.body ?: throw IllegalStateException("Empty response body")
                    val contentLen = body.contentLength()
                    if (contentLen > 0L) {
                        total = if (append) downloaded + contentLen else contentLen
                    }

                    body.byteStream().use { input ->
                        FileOutputStream(partFile, append).use { output ->
                            val buf = ByteArray(16 * 1024)
                            var lastUiTick = 0L
                            while (true) {
                                if (stopFlags[starting.id] == true) {
                                    output.flush()
                                    return@launch
                                }
                                if (pauseFlags[starting.id] == true) {
                                    output.flush()
                                    val pct = if (total > 0) ((downloaded * 100) / total).toInt().coerceIn(0, 100) else 0
                                    val pausedState = starting.copy(
                                        downloadedBytes = downloaded,
                                        totalBytes = total,
                                        progressPercent = pct,
                                        status = DownloadStatus.PAUSED
                                    )
                                    updateState(pausedState)
                                    nm.notify(notifIdFor(starting.id), buildNotification(pausedState))
                                    return@launch
                                }
                                val read = input.read(buf)
                                if (read == -1) break
                                output.write(buf, 0, read)
                                downloaded += read

                                val now = System.currentTimeMillis()
                                if (now - lastUiTick > 350L) {
                                    lastUiTick = now
                                    val pct = if (total > 0) ((downloaded * 100) / total).toInt().coerceIn(0, 100) else 0
                                    val prog = starting.copy(
                                        downloadedBytes = downloaded,
                                        totalBytes = total,
                                        progressPercent = pct,
                                        status = DownloadStatus.DOWNLOADING
                                    )
                                    updateState(prog)
                                    nm.notify(notifIdFor(starting.id), buildNotification(prog))
                                }
                            }
                            output.flush()
                        }
                    }
                }

                if (stopFlags[starting.id] == true) {
                    runCatching { partFile.delete() }
                    return@launch
                }
                if (partFile.exists()) {
                    if (finalFile.exists()) finalFile.delete()
                    partFile.renameTo(finalFile)
                }
                val done = starting.copy(
                    downloadedBytes = if (finalFile.exists()) finalFile.length() else downloaded,
                    totalBytes = if (total > 0) total else downloaded,
                    progressPercent = 100,
                    status = DownloadStatus.COMPLETED,
                    errorMessage = null
                )
                updateState(done)
                nm.notify(notifIdFor(starting.id), buildNotification(done))
            } catch (e: Exception) {
                if (stopFlags[starting.id] == true) {
                    runCatching { partFile.delete() }
                    return@launch
                }
                if (pauseFlags[starting.id] == true) return@launch
                val err = starting.copy(
                    downloadedBytes = if (partFile.exists()) partFile.length() else downloaded,
                    totalBytes = total,
                    progressPercent = if (total > 0) ((downloaded * 100) / total).toInt().coerceIn(0, 100) else 0,
                    status = DownloadStatus.ERROR,
                    errorMessage = e.message ?: "Network error"
                )
                updateState(err)
                nm.notify(notifIdFor(starting.id), buildNotification(err))
            } finally {
                jobs.remove(starting.id)
                maybeStopSelf()
            }
        }
    }

    private fun maybeStopSelf() {
        val anyActive = _downloads.value.values.any { it.status == DownloadStatus.DOWNLOADING }
        if (!anyActive) {
            stopForeground(STOP_FOREGROUND_DETACH)
            stopSelf()
        }
    }

    private fun updateState(item: LocalModelDownload) {
        val map = _downloads.value.toMutableMap()
        map[item.id] = item
        _downloads.value = map
        db.saveLocalModel(item)
    }

    private fun buildNotification(item: LocalModelDownload): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val sizeText = "${HuggingFaceRepository.formatBytes(item.downloadedBytes)} / ${HuggingFaceRepository.formatBytes(item.totalBytes)}"
        val title = when (item.status) {
            DownloadStatus.DOWNLOADING -> "Downloading ${item.filename} (${item.progressPercent}%)"
            DownloadStatus.PAUSED -> "Paused ${item.filename} (${item.progressPercent}%)"
            DownloadStatus.COMPLETED -> "Downloaded ${item.filename}"
            DownloadStatus.STOPPED -> "Stopped ${item.filename} (0%)"
            DownloadStatus.ERROR -> "Error: ${item.filename}"
            DownloadStatus.IDLE -> item.filename
        }

        val builder = NotificationCompat.Builder(this, FryPanApp.CHANNEL_MODEL_DOWNLOADS)
            .setSmallIcon(R.drawable.ic_fry_pan_mark)
            .setContentTitle(title)
            .setContentText(if (item.status == DownloadStatus.ERROR) (item.errorMessage ?: sizeText) else "${item.modelId} · $sizeText")
            .setContentIntent(openIntent)
            .setOnlyAlertOnce(true)
            .setColor(0xFF000000.toInt())

        when (item.status) {
            DownloadStatus.DOWNLOADING -> {
                builder.setOngoing(true)
                builder.setProgress(100, item.progressPercent, item.totalBytes <= 0L)
                builder.addAction(android.R.drawable.ic_media_pause, "Pause", actionPendingIntent(ACTION_PAUSE, item.id, 1))
                builder.addAction(android.R.drawable.ic_delete, "Stop", actionPendingIntent(ACTION_STOP, item.id, 2))
            }
            DownloadStatus.PAUSED -> {
                builder.setOngoing(false)
                builder.setProgress(100, item.progressPercent, false)
                builder.addAction(android.R.drawable.ic_media_play, "Resume", actionPendingIntent(ACTION_RESUME, item.id, 3))
                builder.addAction(android.R.drawable.ic_delete, "Stop", actionPendingIntent(ACTION_STOP, item.id, 4))
            }
            DownloadStatus.COMPLETED -> {
                builder.setOngoing(false)
                builder.setProgress(100, 100, false)
                builder.setAutoCancel(true)
            }
            else -> {
                builder.setOngoing(false)
                builder.setProgress(0, 0, false)
            }
        }
        return builder.build()
    }

    private fun actionPendingIntent(action: String, id: String, salt: Int): PendingIntent {
        val intent = Intent(this, ModelDownloadService::class.java).apply {
            this.action = action
            putExtra(EXTRA_ID, id)
        }
        return PendingIntent.getService(
            this,
            (id.hashCode() * 31) + salt,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun notifIdFor(id: String): Int = 4000 + (id.hashCode() and 0x7FFFFFFF) % 1000

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    companion object {
        const val ACTION_START = "com.frypan.app.action.START_DOWNLOAD"
        const val ACTION_PAUSE = "com.frypan.app.action.PAUSE_DOWNLOAD"
        const val ACTION_RESUME = "com.frypan.app.action.RESUME_DOWNLOAD"
        const val ACTION_STOP = "com.frypan.app.action.STOP_DOWNLOAD"

        const val EXTRA_ID = "id"
        const val EXTRA_MODEL_ID = "model_id"
        const val EXTRA_FILENAME = "filename"
        const val EXTRA_URL = "url"
        const val EXTRA_TOTAL_BYTES = "total_bytes"
        const val EXTRA_EST_RAM = "est_ram"

        private val _downloads = MutableStateFlow<Map<String, LocalModelDownload>>(emptyMap())
        val downloads: StateFlow<Map<String, LocalModelDownload>> = _downloads.asStateFlow()

        fun loadInitialFromDb(context: Context) {
            if (_downloads.value.isNotEmpty()) return
            val db = FryPanDatabase(context)
            val saved = db.getLocalModels().associateBy { it.id }
            _downloads.value = saved
        }

        fun start(
            context: Context,
            modelId: String,
            filename: String,
            downloadUrl: String,
            totalBytes: Long,
            estRamGb: Double
        ) {
            val id = "${modelId}__${filename}".replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val intent = Intent(context, ModelDownloadService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_ID, id)
                putExtra(EXTRA_MODEL_ID, modelId)
                putExtra(EXTRA_FILENAME, filename)
                putExtra(EXTRA_URL, downloadUrl)
                putExtra(EXTRA_TOTAL_BYTES, totalBytes)
                putExtra(EXTRA_EST_RAM, estRamGb)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun pause(context: Context, id: String) {
            context.startService(Intent(context, ModelDownloadService::class.java).apply {
                action = ACTION_PAUSE
                putExtra(EXTRA_ID, id)
            })
        }

        fun resume(context: Context, id: String) {
            val intent = Intent(context, ModelDownloadService::class.java).apply {
                action = ACTION_RESUME
                putExtra(EXTRA_ID, id)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context, id: String) {
            context.startService(Intent(context, ModelDownloadService::class.java).apply {
                action = ACTION_STOP
                putExtra(EXTRA_ID, id)
            })
        }

        fun remove(context: Context, model: LocalModelDownload) {
            stop(context, model.id)
            runCatching { File(model.localPath).delete() }
            runCatching { File("${model.localPath}.part").delete() }
            val next = _downloads.value.toMutableMap()
            next.remove(model.id)
            _downloads.value = next
            FryPanDatabase(context).deleteLocalModel(model.id)
        }
    }
}
