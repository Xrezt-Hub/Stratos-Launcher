package com.stratos.launcher.downloader

import com.stratos.launcher.core.util.Sha1Verifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

data class DownloadTask(
    val url: String,
    val destination: File,
    val sha1: String? = null,
    val expectedSize: Long = 0L
)

@Singleton
class ParallelFileDownloader @Inject constructor(
    private val httpClient: OkHttpClient
) {
    suspend fun downloadAll(
        tasks: List<DownloadTask>,
        concurrency: Int = 8,
        onProgress: (completedFiles: Int, totalFiles: Int, bytesDownloaded: Long, totalBytes: Long) -> Unit
    ) = coroutineScope {
        if (tasks.isEmpty()) {
            onProgress(0, 0, 0L, 0L)
            return@coroutineScope
        }

        val totalFiles = tasks.size
        val totalBytes = tasks.sumOf { it.expectedSize.coerceAtLeast(0L) }
        val completedFiles = AtomicInteger(0)
        val downloadedBytes = AtomicLong(0L)
        val semaphore = Semaphore(concurrency.coerceIn(1, 16))

        tasks.map { task ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    downloadSingleWithResume(task) { delta ->
                        val bytesNow = downloadedBytes.addAndGet(delta)
                        onProgress(completedFiles.get(), totalFiles, bytesNow, totalBytes)
                    }
                    val done = completedFiles.incrementAndGet()
                    onProgress(done, totalFiles, downloadedBytes.get(), totalBytes)
                }
            }
        }.awaitAll()
    }

    suspend fun downloadSingleWithResume(
        task: DownloadTask,
        maxAttempts: Int = 3,
        onBytes: (Long) -> Unit = {}
    ) = withContext(Dispatchers.IO) {
        if (Sha1Verifier.matches(task.destination, task.sha1)) {
            if (task.expectedSize > 0L) onBytes(task.expectedSize)
            return@withContext
        }

        task.destination.parentFile?.mkdirs()
        val tempFile = File(task.destination.parentFile, "${task.destination.name}.part")

        var lastError: Throwable? = null
        for (attempt in 1..maxAttempts) {
            try {
                val existingBytes = if (tempFile.exists()) tempFile.length() else 0L
                val requestBuilder = Request.Builder().url(task.url)
                if (existingBytes > 0L) {
                    requestBuilder.header("Range", "bytes=$existingBytes-")
                }

                httpClient.newCall(requestBuilder.build()).execute().use { response ->
                    if (!response.isSuccessful && response.code != 206) {
                        if (response.code == 416) {
                            tempFile.delete()
                            throw IOException("Range not satisfiable; restarting ${task.url}")
                        }
                        throw IOException("HTTP ${response.code} downloading ${task.url}")
                    }

                    val isResume = response.code == 206 && existingBytes > 0L
                    if (isResume) {
                        onBytes(existingBytes)
                    } else if (tempFile.exists()) {
                        tempFile.delete()
                    }

                    val body = response.body ?: throw IOException("Empty response body for ${task.url}")
                    body.byteStream().use { input ->
                        FileOutputStream(tempFile, isResume).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                output.write(buffer, 0, read)
                                onBytes(read.toLong())
                            }
                            output.flush()
                        }
                    }
                }

                if (!Sha1Verifier.matches(tempFile, task.sha1)) {
                    tempFile.delete()
                    throw IOException("SHA-1 verification failed for ${task.destination.name}")
                }

                if (task.destination.exists()) {
                    task.destination.delete()
                }
                if (!tempFile.renameTo(task.destination)) {
                    tempFile.copyTo(task.destination, overwrite = true)
                    tempFile.delete()
                }
                return@withContext
            } catch (t: Throwable) {
                lastError = t
                if (attempt < maxAttempts) {
                    delay(500L * attempt)
                }
            }
        }
        throw lastError ?: IOException("Failed to download ${task.url}")
    }
}
