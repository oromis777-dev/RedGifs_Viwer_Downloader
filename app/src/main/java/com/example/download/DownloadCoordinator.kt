package com.example.download

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.example.data.local.BookmarkDao
import com.example.data.local.DownloadDao
import com.example.data.local.DownloadEntity
import com.example.data.local.DownloadQuality
import com.example.data.local.DownloadStatus
import com.example.data.local.DownloadedHistoryEntity
import com.example.data.local.UserPreferencesRepository
import com.example.data.model.MediaItem
import com.example.data.network.RedGifsAuthManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

enum class EnqueueOutcome {
    ENQUEUED,
    ALREADY_EXISTS,
    NO_URL
}

/**
 * Центральний координатор менеджера завантажень:
 * - динамічний ліміт одночасних завантажень (1..5)
 * - реальна пауза та HTTP Range відновлення з негайним скасуванням мережевого виклику
 * - ізольовані реактивні потоки активних і завершених завантажень
 * - автоматичне очищення сирітських .part-файлів та синхронізація з MediaStore
 */
class DownloadCoordinator(
    private val context: Context,
    private val downloadDao: DownloadDao,
    private val bookmarkDao: BookmarkDao,
    private val preferencesRepository: UserPreferencesRepository,
    private val okHttpClient: OkHttpClient,
    private val exporter: MediaStoreExporter
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val schedulerMutex = Mutex()
    private val activeJobs = ConcurrentHashMap<String, Job>()

    @Volatile
    private var maxConcurrent: Int = 2

    val allDownloads: Flow<List<DownloadEntity>> = downloadDao.observeAllDownloads()
    val activeDownloads: Flow<List<DownloadEntity>> = downloadDao.observeActiveDownloads()
    val activeCountFlow: Flow<Int> = downloadDao.observeRunningOrQueuedCount()

    val activeDownloadsByGifId: Flow<Map<String, DownloadEntity>> = activeDownloads
        .map { list ->
            list.sortedByDescending { it.updatedAt }.associateBy { it.gifId }
        }
        .flowOn(Dispatchers.Default)

    val completedGifIds: Flow<Set<String>> = downloadDao.observeCompletedGifIds()
        .map { it.toHashSet() }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)

    private val partialDir: File by lazy {
        File(context.cacheDir, "redflow_partial_downloads").apply { mkdirs() }
    }

    init {
        scope.launch {
            recoverInterruptedDownloads()
            cleanupOrphanPartFiles()
            preferencesRepository.preferencesFlow.collectLatest { prefs ->
                maxConcurrent = prefs.maxConcurrentDownloads.coerceIn(1, 5)
                scheduleNext()
            }
        }
    }

    private suspend fun recoverInterruptedDownloads() {
        val stale = downloadDao.getInProgressDownloads()
        stale.forEach { entity ->
            downloadDao.updateStatus(entity.id, DownloadStatus.PAUSED)
        }
    }

    private suspend fun cleanupOrphanPartFiles() {
        val validIds = runCatching { downloadDao.getAllIds().toHashSet() }.getOrNull() ?: return
        val files = partialDir.listFiles() ?: return
        for (file in files) {
            if (file.isFile && file.name.endsWith(".part")) {
                val id = file.name.removeSuffix(".part")
                if (id !in validIds) {
                    runCatching { file.delete() }
                }
            }
        }
    }

    suspend fun enqueue(
        item: MediaItem,
        quality: DownloadQuality
    ): EnqueueOutcome {
        val url = when (quality) {
            DownloadQuality.HD -> item.bestDownloadHdUrl
            DownloadQuality.SD -> item.bestDownloadSdUrl
        } ?: return EnqueueOutcome.NO_URL

        val taskId = "${item.id}_${quality.name}"
        val existing = downloadDao.getById(taskId)
        if (existing != null && existing.status in listOf(
                DownloadStatus.QUEUED,
                DownloadStatus.DOWNLOADING,
                DownloadStatus.COMPLETED
            )
        ) {
            return EnqueueOutcome.ALREADY_EXISTS
        }

        val urlPath = Uri.parse(url).path.orEmpty()
        val isImage = item.isImage ||
            urlPath.endsWith(".jpg", ignoreCase = true) ||
            urlPath.endsWith(".jpeg", ignoreCase = true) ||
            urlPath.endsWith(".png", ignoreCase = true) ||
            urlPath.endsWith(".webp", ignoreCase = true)
        val ext = if (isImage) "jpg" else "mp4"
        val mime = if (isImage) "image/jpeg" else "video/mp4"
        val safeAuthor = item.authorUsername.replace(Regex("[^a-zA-Z0-9_-]"), "").take(24)
            .ifBlank { "redgifs" }
        val fileName = "RedFlow_${safeAuthor}_${item.id}_${quality.name}.$ext"
        val partialFile = File(partialDir, "$taskId.part")

        val entity = DownloadEntity(
            id = taskId,
            gifId = item.id,
            title = item.displayTitle,
            author = item.authorDisplayName,
            quality = quality,
            sourceUrl = url,
            posterUrl = item.bestPreviewUrl,
            fileName = fileName,
            mimeType = mime,
            status = DownloadStatus.QUEUED,
            downloadedBytes = if (partialFile.exists()) partialFile.length() else 0L,
            totalBytes = -1L,
            speedBytesPerSec = 0L,
            partialFilePath = partialFile.absolutePath,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        downloadDao.upsert(entity)
        ensureForegroundServiceRunning()
        scheduleNext()
        return EnqueueOutcome.ENQUEUED
    }

    fun pause(id: String) {
        scope.launch {
            activeJobs.remove(id)?.cancelAndJoin()
            val entity = downloadDao.getById(id) ?: return@launch
            if (entity.status == DownloadStatus.DOWNLOADING || entity.status == DownloadStatus.QUEUED) {
                downloadDao.updateStatus(id, DownloadStatus.PAUSED)
                val partFile = File(entity.partialFilePath)
                if (partFile.exists()) {
                    downloadDao.updateDownloadedBytesOnly(id, partFile.length())
                }
            }
            scheduleNext()
        }
    }

    fun resume(id: String) {
        scope.launch {
            val entity = downloadDao.getById(id) ?: return@launch
            if (entity.status == DownloadStatus.PAUSED || entity.status == DownloadStatus.FAILED) {
                downloadDao.updateStatus(id, DownloadStatus.QUEUED, errorMessage = null)
                ensureForegroundServiceRunning()
                scheduleNext()
            }
        }
    }

    fun retry(id: String) {
        scope.launch {
            val entity = downloadDao.getById(id) ?: return@launch
            downloadDao.updateStatus(id, DownloadStatus.QUEUED, errorMessage = null)
            ensureForegroundServiceRunning()
            scheduleNext()
        }
    }

    fun cancel(id: String) {
        scope.launch {
            activeJobs.remove(id)?.cancelAndJoin()
            val entity = downloadDao.getById(id)
            if (entity != null) {
                runCatching { File(entity.partialFilePath).delete() }
                downloadDao.deleteById(id)
            }
            scheduleNext()
        }
    }

    fun pauseAll() {
        scope.launch {
            val snapshotIds = activeJobs.keys.toList()
            val runningJobs = snapshotIds.mapNotNull { activeJobs.remove(it) }
            runningJobs.forEach { it.cancel() }
            runningJobs.forEach { it.join() }

            val inProgress = downloadDao.getInProgressDownloads()
            val queued = downloadDao.getQueuedDownloads()
            (inProgress + queued).forEach { entity ->
                downloadDao.updateStatus(entity.id, DownloadStatus.PAUSED)
                val partFile = File(entity.partialFilePath)
                if (partFile.exists()) {
                    downloadDao.updateDownloadedBytesOnly(entity.id, partFile.length())
                }
            }
        }
    }

    fun resumeAll() {
        scope.launch {
            val paused = downloadDao.getPausedDownloads()
            paused.forEach { entity ->
                downloadDao.updateStatus(entity.id, DownloadStatus.QUEUED, errorMessage = null)
            }
            if (paused.isNotEmpty()) {
                ensureForegroundServiceRunning()
                scheduleNext()
            }
        }
    }

    fun cancelAllActive() {
        scope.launch {
            val snapshotIds = activeJobs.keys.toList()
            val runningJobs = snapshotIds.mapNotNull { activeJobs.remove(it) }
            runningJobs.forEach { it.cancel() }
            runningJobs.forEach { it.join() }

            val inProgress = downloadDao.getInProgressDownloads()
            val queued = downloadDao.getQueuedDownloads()
            (inProgress + queued).forEach { entity ->
                runCatching { File(entity.partialFilePath).delete() }
                downloadDao.deleteById(entity.id)
            }
        }
    }

    fun deleteEntry(entity: DownloadEntity, deleteFileFromGallery: Boolean) {
        scope.launch {
            activeJobs.remove(entity.id)?.cancelAndJoin()
            runCatching { File(entity.partialFilePath).delete() }
            if (deleteFileFromGallery) {
                exporter.deleteFromGallery(entity.mediaStoreUri)
                bookmarkDao.removeDownloadedHistory(entity.gifId)
            }
            downloadDao.deleteById(entity.id)
            scheduleNext()
        }
    }

    fun clearCompleted() {
        scope.launch {
            downloadDao.clearCompleted()
        }
    }

    private suspend fun scheduleNext() {
        schedulerMutex.withLock {
            val finishedKeys = activeJobs.filterValues { !it.isActive }.keys
            finishedKeys.forEach { activeJobs.remove(it) }

            val availableSlots = (maxConcurrent - activeJobs.size).coerceAtLeast(0)
            if (availableSlots == 0) return

            val queued = downloadDao.getQueuedDownloads()
            val toStart = queued.filter { !activeJobs.containsKey(it.id) }.take(availableSlots)
            for (task in toStart) {
                downloadDao.updateStatus(task.id, DownloadStatus.DOWNLOADING, errorMessage = null)
                val job = scope.launch {
                    executeDownload(task.id)
                }
                activeJobs[task.id] = job
            }
        }
    }

    private suspend fun executeDownload(taskId: String) {
        var partFileRef: File? = null
        var activeCall: okhttp3.Call? = null
        try {
            val entity = downloadDao.getById(taskId) ?: return
            val partFile = File(entity.partialFilePath)
            partFileRef = partFile
            partFile.parentFile?.mkdirs()

            val existingBytes = if (partFile.exists()) partFile.length() else 0L
            val requestBuilder = Request.Builder()
                .url(entity.sourceUrl)
                .header("User-Agent", RedGifsAuthManager.USER_AGENT)
                .header("Referer", "https://www.redgifs.com/")

            if (existingBytes > 0L) {
                requestBuilder.header("Range", "bytes=$existingBytes-")
            }

            val call = okHttpClient.newCall(requestBuilder.build())
            activeCall = call
            val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
                if (cause != null) {
                    call.cancel()
                }
            }

            try {
                call.execute().use { response ->
                    currentCoroutineContext().ensureActive()

                    if (response.code == 416 && existingBytes > 0L) {
                        finalizeToGallery(entity, partFile, existingBytes)
                        return
                    }

                    if (!response.isSuccessful) {
                        throw IOException("HTTP ${response.code}: ${response.message}")
                    }

                    val isPartial = response.code == 206
                    val contentLength = response.body?.contentLength() ?: -1L
                    val startOffset = if (isPartial) existingBytes else 0L
                    val totalBytes = when {
                        contentLength > 0L -> startOffset + contentLength
                        entity.totalBytes > 0L -> entity.totalBytes
                        else -> -1L
                    }

                    val inputStream = response.body?.byteStream()
                        ?: throw IOException("Порожнє тіло відповіді сервера")

                    var downloaded = startOffset
                    var windowBytes = 0L
                    var lastReportTime = System.currentTimeMillis()

                    FileOutputStream(partFile, isPartial).use { outputStream ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = inputStream.read(buffer)
                            if (read == -1) break
                            currentCoroutineContext().ensureActive()
                            outputStream.write(buffer, 0, read)
                            downloaded += read
                            windowBytes += read

                            val now = System.currentTimeMillis()
                            val elapsed = now - lastReportTime
                            if (elapsed >= 650L) {
                                val speed = (windowBytes * 1000L) / elapsed.coerceAtLeast(1L)
                                downloadDao.updateProgress(
                                    id = taskId,
                                    downloadedBytes = downloaded,
                                    totalBytes = totalBytes,
                                    speedBytesPerSec = speed
                                )
                                windowBytes = 0L
                                lastReportTime = now
                            }
                        }
                        outputStream.flush()
                    }

                    currentCoroutineContext().ensureActive()
                    val latestEntity = downloadDao.getById(taskId)
                    if (latestEntity == null || latestEntity.status == DownloadStatus.CANCELED) {
                        runCatching { partFile.delete() }
                        return
                    }
                    finalizeToGallery(latestEntity, partFile, downloaded)
                }
            } finally {
                cancelHandle?.dispose()
            }
        } catch (ce: CancellationException) {
            syncPartialBytesIfStillPresent(taskId, partFileRef)
            throw ce
        } catch (e: Exception) {
            if (!currentCoroutineContext().isActive || activeCall?.isCanceled() == true) {
                syncPartialBytesIfStillPresent(taskId, partFileRef)
                throw CancellationException("Завантаження призупинено або скасовано", e)
            }
            val message = e.localizedMessage ?: "Помилка мережі під час завантаження"
            downloadDao.updateStatus(
                id = taskId,
                status = DownloadStatus.FAILED,
                errorMessage = message
            )
        } finally {
            withContext(NonCancellable) {
                activeJobs.remove(taskId)
                scheduleNext()
            }
        }
    }

    private suspend fun syncPartialBytesIfStillPresent(taskId: String, partFile: File?) {
        if (partFile == null) return
        withContext(NonCancellable) {
            runCatching {
                val current = downloadDao.getById(taskId)
                if (current != null && partFile.exists() &&
                    (current.status == DownloadStatus.PAUSED || current.status == DownloadStatus.DOWNLOADING)
                ) {
                    downloadDao.updateDownloadedBytesOnly(taskId, partFile.length())
                }
            }
        }
    }

    private suspend fun finalizeToGallery(
        entity: DownloadEntity,
        partFile: File,
        finalSize: Long
    ) {
        val galleryUri = exporter.exportToGallery(
            sourceFile = partFile,
            displayName = entity.fileName,
            mimeType = entity.mimeType
        )
        runCatching { partFile.delete() }
        downloadDao.markCompleted(
            id = entity.id,
            finalBytes = finalSize.coerceAtLeast(1L),
            mediaStoreUri = galleryUri.toString()
        )
        bookmarkDao.recordDownloadedHistory(
            DownloadedHistoryEntity(
                gifId = entity.gifId,
                lastQuality = entity.quality.name,
                downloadedAt = System.currentTimeMillis()
            )
        )
    }

    private fun ensureForegroundServiceRunning() {
        val intent = Intent(context, DownloadForegroundService::class.java).apply {
            action = DownloadForegroundService.ACTION_START_MONITOR
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
