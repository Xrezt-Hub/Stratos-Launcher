package com.stratos.launcher.downloader.mojang

import com.stratos.launcher.core.logging.LogBuffer
import com.stratos.launcher.core.model.DownloadProgress
import com.stratos.launcher.core.model.InstanceProfile
import com.stratos.launcher.core.model.LogLevel
import com.stratos.launcher.core.model.ModLoaderType
import com.stratos.launcher.core.storage.LauncherPaths
import com.stratos.launcher.downloader.DownloadTask
import com.stratos.launcher.downloader.ParallelFileDownloader
import com.stratos.launcher.downloader.modloader.ModLoaderInstaller
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MojangInstaller @Inject constructor(
    private val httpClient: OkHttpClient,
    private val json: Json,
    private val paths: LauncherPaths,
    private val downloader: ParallelFileDownloader,
    private val modLoaderInstaller: ModLoaderInstaller,
    private val logBuffer: LogBuffer
) {
    private val _progress = MutableStateFlow<DownloadProgress?>(null)
    val progress: StateFlow<DownloadProgress?> = _progress.asStateFlow()

    suspend fun fetchVersionManifest(): VersionManifestV2 = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json")
            .get()
            .build()
        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("Failed to fetch Mojang manifest (${response.code})")
            }
            json.decodeFromString<VersionManifestV2>(body)
        }
    }

    suspend fun fetchNews(): List<MinecraftNewsEntry> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url("https://launchercontent.mojang.com/v2/javaPatchNotes.json")
                .get()
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList()
                val body = response.body?.string().orEmpty()
                json.decodeFromString<MinecraftNewsResponse>(body).entries.take(8)
            }
        }.getOrDefault(emptyList())
    }

    suspend fun installInstance(profile: InstanceProfile) = withContext(Dispatchers.IO) {
        try {
            emitProgress(profile.id, "Fetching version manifest...", 0, 1, 0L, 0L)
            val manifest = fetchVersionManifest()
            val summary = manifest.versions.firstOrNull { it.id == profile.minecraftVersion }
                ?: throw IOException("Minecraft version ${profile.minecraftVersion} not found in Mojang manifest.")

            val versionDir = paths.versionDir(profile.minecraftVersion)
            val versionJsonFile = File(versionDir, "${profile.minecraftVersion}.json")
            downloader.downloadSingleWithResume(
                DownloadTask(
                    url = summary.url,
                    destination = versionJsonFile,
                    sha1 = summary.sha1.ifBlank { null }
                )
            )
            val vanillaMeta = json.decodeFromString<VersionMetadata>(versionJsonFile.readText())

            // Download Client JAR + Vanilla Libraries
            val coreTasks = mutableListOf<DownloadTask>()
            vanillaMeta.downloads?.client?.let { client ->
                coreTasks += DownloadTask(
                    url = client.url,
                    destination = File(versionDir, "${profile.minecraftVersion}.jar"),
                    sha1 = client.sha1,
                    expectedSize = client.size
                )
            }

            vanillaMeta.libraries.forEach { lib ->
                if (isLibraryAllowedOnAndroidLinux(lib)) {
                    resolveLibraryTask(lib)?.let { coreTasks += it }
                }
            }

            // Mod Loader overlay resolution (Fabric, Quilt, Forge, NeoForge)
            if (profile.modLoader != ModLoaderType.VANILLA) {
                emitProgress(profile.id, "Resolving ${profile.modLoader.displayName} loader...", 0, 1, 0L, 0L)
                val loaderMeta = modLoaderInstaller.installModLoaderProfile(
                    minecraftVersion = profile.minecraftVersion,
                    loaderType = profile.modLoader,
                    requestedLoaderVersion = profile.modLoaderVersion
                )
                loaderMeta.libraries.forEach { lib ->
                    resolveLibraryTask(lib)?.let { coreTasks += it }
                }
            }

            logBuffer.append(LogLevel.INFO, "Installer", "Downloading ${coreTasks.size} client/library artifacts for ${profile.name}")
            downloader.downloadAll(coreTasks, concurrency = 6) { done, total, bytes, totalBytes ->
                emitProgress(profile.id, "Downloading client & libraries", done, total, bytes, totalBytes)
            }

            // Download Asset Index & Assets
            val assetIndexInfo = vanillaMeta.assetIndex
            if (assetIndexInfo != null) {
                val indexFile = File(paths.assetIndexesDir, "${assetIndexInfo.id}.json")
                downloader.downloadSingleWithResume(
                    DownloadTask(
                        url = assetIndexInfo.url,
                        destination = indexFile,
                        sha1 = assetIndexInfo.sha1,
                        expectedSize = assetIndexInfo.size
                    )
                )
                val assetIndex = json.decodeFromString<AssetIndexFile>(indexFile.readText())
                val assetTasks = assetIndex.objects.values.distinctBy { it.hash }.map { obj ->
                    val prefix = obj.hash.substring(0, 2)
                    DownloadTask(
                        url = "https://resources.download.minecraft.net/$prefix/${obj.hash}",
                        destination = File(paths.assetObjectsDir, "$prefix/${obj.hash}"),
                        sha1 = obj.hash,
                        expectedSize = obj.size
                    )
                }
                logBuffer.append(LogLevel.INFO, "Installer", "Verifying/downloading ${assetTasks.size} game assets")
                downloader.downloadAll(assetTasks, concurrency = 10) { done, total, bytes, totalBytes ->
                    emitProgress(profile.id, "Downloading game assets", done, total, bytes, totalBytes)
                }
            }

            // Prepare isolated instance directory
            paths.instanceDir(profile.gameDirName).mkdirs()
            paths.instanceModsDir(profile.gameDirName).mkdirs()
            paths.instanceResourcePacksDir(profile.gameDirName).mkdirs()
            paths.instanceShaderPacksDir(profile.gameDirName).mkdirs()

            emitProgress(profile.id, "Installation complete", 1, 1, 1L, 1L, isFinished = true)
            logBuffer.append(LogLevel.INFO, "Installer", "Installed instance ${profile.name} (${profile.minecraftVersion} ${profile.modLoader.displayName})")
        } catch (t: Throwable) {
            logBuffer.append(LogLevel.ERROR, "Installer", "Install failed for ${profile.name}: ${t.message}")
            _progress.value = DownloadProgress(
                instanceId = profile.id,
                phase = "Failed",
                completedFiles = 0,
                totalFiles = 1,
                bytesDownloaded = 0L,
                totalBytes = 0L,
                isFinished = false,
                errorMessage = t.message ?: "Unknown installation error"
            )
            throw t
        }
    }

    fun isLibraryAllowedOnAndroidLinux(library: LibraryEntry): Boolean {
        if (library.rules.isEmpty()) return true
        var allowed = false
        for (rule in library.rules) {
            val osName = rule.os?.name
            val matches = osName == null || osName.equals("linux", ignoreCase = true)
            if (matches) {
                allowed = rule.action.equals("allow", ignoreCase = true)
            }
        }
        return allowed
    }

    fun resolveLibraryTask(library: LibraryEntry): DownloadTask? {
        val artifact = library.downloads?.artifact
        if (artifact != null && artifact.url.isNotBlank()) {
            val relativePath = artifact.path ?: mavenNameToPath(library.name)
            return DownloadTask(
                url = artifact.url,
                destination = File(paths.librariesDir, relativePath),
                sha1 = artifact.sha1,
                expectedSize = artifact.size
            )
        }
        val relativePath = mavenNameToPath(library.name)
        val baseUrl = (library.url ?: "https://libraries.minecraft.net/").trimEnd('/')
        return DownloadTask(
            url = "$baseUrl/$relativePath",
            destination = File(paths.librariesDir, relativePath),
            sha1 = null,
            expectedSize = 0L
        )
    }

    fun mavenNameToPath(coordinate: String): String {
        val parts = coordinate.split(":")
        require(parts.size >= 3) { "Invalid Maven coordinate: $coordinate" }
        val groupPath = parts[0].replace('.', '/')
        val artifactId = parts[1]
        val version = parts[2]
        val classifier = if (parts.size >= 4) "-${parts[3]}" else ""
        return "$groupPath/$artifactId/$version/$artifactId-$version$classifier.jar"
    }

    private fun emitProgress(
        instanceId: String,
        phase: String,
        completed: Int,
        total: Int,
        bytes: Long,
        totalBytes: Long,
        isFinished: Boolean = false
    ) {
        _progress.value = DownloadProgress(
            instanceId = instanceId,
            phase = phase,
            completedFiles = completed,
            totalFiles = total,
            bytesDownloaded = bytes,
            totalBytes = totalBytes,
            isFinished = isFinished
        )
    }
}
