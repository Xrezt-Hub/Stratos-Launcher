package com.stratos.launcher.downloader.mods

import com.stratos.launcher.core.logging.LogBuffer
import com.stratos.launcher.core.model.InstanceProfile
import com.stratos.launcher.core.model.LogLevel
import com.stratos.launcher.core.model.ModLoaderType
import com.stratos.launcher.core.settings.SettingsRepository
import com.stratos.launcher.core.storage.LauncherPaths
import com.stratos.launcher.core.util.Sha1Verifier
import com.stratos.launcher.downloader.DownloadTask
import com.stratos.launcher.downloader.ParallelFileDownloader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

enum class ContentProvider(val displayName: String) {
    MODRINTH("Modrinth"),
    CURSEFORGE("CurseForge")
}

enum class ContentCategory(val displayName: String, val modrinthType: String, val curseClassId: Int) {
    MOD("Mods", "mod", 6),
    RESOURCE_PACK("Resource Packs", "resourcepack", 12),
    SHADER("Shaders", "shader", 6552)
}

data class RemoteContentItem(
    val id: String,
    val provider: ContentProvider,
    val category: ContentCategory,
    val title: String,
    val description: String,
    val author: String,
    val downloads: Long,
    val iconUrl: String?
)

data class InstalledContentItem(
    val file: File,
    val displayName: String,
    val enabled: Boolean,
    val sizeBytes: Long,
    val category: ContentCategory,
    val sha1: String
)

@Serializable
private data class ModrinthSearchResponse(
    val hits: List<ModrinthHit> = emptyList()
)

@Serializable
private data class ModrinthHit(
    @SerialName("project_id") val projectId: String,
    val title: String,
    val description: String = "",
    val author: String = "",
    val downloads: Long = 0L,
    @SerialName("icon_url") val iconUrl: String? = null
)

@Serializable
private data class ModrinthVersion(
    val id: String,
    @SerialName("project_id") val projectId: String,
    @SerialName("version_number") val versionNumber: String = "",
    val files: List<ModrinthFile> = emptyList(),
    val dependencies: List<ModrinthDependency> = emptyList()
)

@Serializable
private data class ModrinthFile(
    val url: String,
    val filename: String,
    val primary: Boolean = true,
    val size: Long = 0L,
    val hashes: Map<String, String> = emptyMap()
)

@Serializable
private data class ModrinthDependency(
    @SerialName("project_id") val projectId: String? = null,
    @SerialName("version_id") val versionId: String? = null,
    @SerialName("dependency_type") val dependencyType: String = "optional"
)

@Serializable
private data class CurseSearchResponse(
    val data: List<CurseMod> = emptyList()
)

@Serializable
private data class CurseMod(
    val id: Int,
    val name: String,
    val summary: String = "",
    val downloadCount: Long = 0L,
    val logo: CurseLogo? = null,
    val authors: List<CurseAuthor> = emptyList()
)

@Serializable
private data class CurseLogo(
    val thumbnailUrl: String? = null
)

@Serializable
private data class CurseAuthor(
    val name: String = ""
)

@Serializable
private data class CurseFilesResponse(
    val data: List<CurseFile> = emptyList()
)

@Serializable
private data class CurseFile(
    val id: Int,
    val fileName: String,
    val downloadUrl: String? = null,
    val fileLength: Long = 0L,
    val dependencies: List<CurseDependency> = emptyList()
)

@Serializable
private data class CurseDependency(
    val modId: Int,
    val relationType: Int
)

@Singleton
class ModContentRepository @Inject constructor(
    private val httpClient: OkHttpClient,
    private val json: Json,
    private val paths: LauncherPaths,
    private val downloader: ParallelFileDownloader,
    private val settingsRepository: SettingsRepository,
    private val logBuffer: LogBuffer
) {
    suspend fun search(
        query: String,
        provider: ContentProvider,
        category: ContentCategory,
        mcVersion: String,
        loader: ModLoaderType
    ): Result<List<RemoteContentItem>> = withContext(Dispatchers.IO) {
        runCatching {
            when (provider) {
                ContentProvider.MODRINTH -> searchModrinth(query, category, mcVersion, loader)
                ContentProvider.CURSEFORGE -> searchCurseForge(query, category, mcVersion, loader)
            }
        }
    }

    suspend fun installWithDependencies(
        item: RemoteContentItem,
        instance: InstanceProfile
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val installedNames = mutableListOf<String>()
            val visited = mutableSetOf<String>()
            when (item.provider) {
                ContentProvider.MODRINTH -> installModrinthProject(
                    projectId = item.id,
                    category = item.category,
                    instance = instance,
                    visited = visited,
                    installedOut = installedNames
                )
                ContentProvider.CURSEFORGE -> installCurseForgeMod(
                    modId = item.id.toInt(),
                    category = item.category,
                    instance = instance,
                    visited = visited,
                    installedOut = installedNames
                )
            }
            installedNames
        }
    }

    suspend fun listInstalled(instance: InstanceProfile, category: ContentCategory): List<InstalledContentItem> =
        withContext(Dispatchers.IO) {
            val dir = targetDirectory(instance, category)
            dir.listFiles().orEmpty()
                .filter { it.isFile && !it.name.endsWith(".part") }
                .sortedBy { it.name.lowercase() }
                .map { file ->
                    val enabled = !file.name.endsWith(".disabled")
                    InstalledContentItem(
                        file = file,
                        displayName = file.name.removeSuffix(".disabled"),
                        enabled = enabled,
                        sizeBytes = file.length(),
                        category = category,
                        sha1 = runCatching { Sha1Verifier.computeSha1(file) }.getOrDefault("")
                    )
                }
        }

    suspend fun toggleEnabled(item: InstalledContentItem): Boolean = withContext(Dispatchers.IO) {
        val target = if (item.enabled) {
            File(item.file.parentFile, "${item.file.name}.disabled")
        } else {
            File(item.file.parentFile, item.file.name.removeSuffix(".disabled"))
        }
        item.file.renameTo(target)
    }

    suspend fun deleteInstalled(item: InstalledContentItem): Boolean = withContext(Dispatchers.IO) {
        item.file.delete()
    }

    suspend fun updateAllModrinthMods(instance: InstanceProfile): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val mods = listInstalled(instance, ContentCategory.MOD).filter { it.enabled && it.sha1.isNotBlank() }
            if (mods.isEmpty()) return@runCatching 0

            val payload = buildJsonObject {
                put("hashes", buildJsonArray {
                    mods.forEach { add(kotlinx.serialization.json.JsonPrimitive(it.sha1)) }
                })
                put("algorithm", "sha1")
                put("loaders", buildJsonArray {
                    val slug = instance.modLoader.modrinthSlug
                    if (slug != null) add(kotlinx.serialization.json.JsonPrimitive(slug))
                })
                put("game_versions", buildJsonArray {
                    add(kotlinx.serialization.json.JsonPrimitive(instance.minecraftVersion))
                })
            }.toString()

            val request = Request.Builder()
                .url("https://api.modrinth.com/v2/version_files/update")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            val updatesMap: Map<String, ModrinthVersion> = httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("Modrinth update check failed (${response.code})")
                json.decodeFromString(response.body?.string().orEmpty())
            }

            var updatedCount = 0
            val modsDir = targetDirectory(instance, ContentCategory.MOD)
            for (mod in mods) {
                val latest = updatesMap[mod.sha1] ?: continue
                val primaryFile = latest.files.firstOrNull { it.primary } ?: latest.files.firstOrNull() ?: continue
                val newHash = primaryFile.hashes["sha1"]
                if (newHash != null && newHash.equals(mod.sha1, ignoreCase = true)) continue

                val destination = File(modsDir, primaryFile.filename)
                downloader.downloadSingleWithResume(
                    DownloadTask(
                        url = primaryFile.url,
                        destination = destination,
                        sha1 = newHash,
                        expectedSize = primaryFile.size
                    )
                )
                if (mod.file.absolutePath != destination.absolutePath) {
                    mod.file.delete()
                }
                updatedCount++
            }
            updatedCount
        }
    }

    private fun searchModrinth(
        query: String,
        category: ContentCategory,
        mcVersion: String,
        loader: ModLoaderType
    ): List<RemoteContentItem> {
        val facetsList = mutableListOf(
            "[\"project_type:${category.modrinthType}\"]",
            "[\"versions:$mcVersion\"]"
        )
        if (category == ContentCategory.MOD && loader.modrinthSlug != null) {
            facetsList += "[\"categories:${loader.modrinthSlug}\"]"
        }
        val facetsParam = "[${facetsList.joinToString(",")}]"

        val url = "https://api.modrinth.com/v2/search".toHttpUrl().newBuilder()
            .addQueryParameter("query", query)
            .addQueryParameter("facets", facetsParam)
            .addQueryParameter("limit", "25")
            .build()

        val request = Request.Builder().url(url).get().build()
        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException("Modrinth search failed (${response.code})")
            val parsed = json.decodeFromString<ModrinthSearchResponse>(body)
            return parsed.hits.map { hit ->
                RemoteContentItem(
                    id = hit.projectId,
                    provider = ContentProvider.MODRINTH,
                    category = category,
                    title = hit.title,
                    description = hit.description,
                    author = hit.author,
                    downloads = hit.downloads,
                    iconUrl = hit.iconUrl
                )
            }
        }
    }

    private suspend fun installModrinthProject(
        projectId: String,
        category: ContentCategory,
        instance: InstanceProfile,
        visited: MutableSet<String>,
        installedOut: MutableList<String>
    ) {
        if (!visited.add("mr:$projectId")) return

        val urlBuilder = "https://api.modrinth.com/v2/project/$projectId/version".toHttpUrl().newBuilder()
            .addQueryParameter("game_versions", "[\"${instance.minecraftVersion}\"]")
        if (category == ContentCategory.MOD && instance.modLoader.modrinthSlug != null) {
            urlBuilder.addQueryParameter("loaders", "[\"${instance.modLoader.modrinthSlug}\"]")
        }

        val request = Request.Builder().url(urlBuilder.build()).get().build()
        val versions = httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException("Modrinth version lookup failed (${response.code})")
            json.decodeFromString<List<ModrinthVersion>>(body)
        }

        val version = versions.firstOrNull()
            ?: throw IOException("No compatible Modrinth release for MC ${instance.minecraftVersion} (${instance.modLoader.displayName})")
        val file = version.files.firstOrNull { it.primary } ?: version.files.firstOrNull()
            ?: throw IOException("No downloadable artifact for $projectId")

        val destDir = targetDirectory(instance, category)
        val destFile = File(destDir, file.filename)
        downloader.downloadSingleWithResume(
            DownloadTask(
                url = file.url,
                destination = destFile,
                sha1 = file.hashes["sha1"],
                expectedSize = file.size
            )
        )
        installedOut += file.filename
        logBuffer.append(LogLevel.INFO, "Mods", "Installed ${file.filename} from Modrinth")

        for (dep in version.dependencies) {
            if (dep.dependencyType.equals("required", ignoreCase = true) && !dep.projectId.isNullOrBlank()) {
                installModrinthProject(dep.projectId, category, instance, visited, installedOut)
            }
        }
    }

    private suspend fun searchCurseForge(
        query: String,
        category: ContentCategory,
        mcVersion: String,
        loader: ModLoaderType
    ): List<RemoteContentItem> {
        val apiKey = settingsRepository.currentSettings().curseForgeApiKey.trim()
        if (apiKey.isBlank()) {
            throw IOException("Add your CurseForge API key in Settings to browse CurseForge, or switch to Modrinth.")
        }

        val urlBuilder = "https://api.curseforge.com/v1/mods/search".toHttpUrl().newBuilder()
            .addQueryParameter("gameId", "432")
            .addQueryParameter("classId", category.curseClassId.toString())
            .addQueryParameter("gameVersion", mcVersion)
            .addQueryParameter("searchFilter", query)
            .addQueryParameter("sortField", "2")
            .addQueryParameter("sortOrder", "desc")
            .addQueryParameter("pageSize", "25")

        if (category == ContentCategory.MOD) {
            curseModLoaderId(loader)?.let { urlBuilder.addQueryParameter("modLoaderType", it.toString()) }
        }

        val request = Request.Builder()
            .url(urlBuilder.build())
            .header("x-api-key", apiKey)
            .header("Accept", "application/json")
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException("CurseForge search failed (${response.code})")
            val parsed = json.decodeFromString<CurseSearchResponse>(body)
            return parsed.data.map { mod ->
                RemoteContentItem(
                    id = mod.id.toString(),
                    provider = ContentProvider.CURSEFORGE,
                    category = category,
                    title = mod.name,
                    description = mod.summary,
                    author = mod.authors.firstOrNull()?.name ?: "Unknown",
                    downloads = mod.downloadCount,
                    iconUrl = mod.logo?.thumbnailUrl
                )
            }
        }
    }

    private suspend fun installCurseForgeMod(
        modId: Int,
        category: ContentCategory,
        instance: InstanceProfile,
        visited: MutableSet<String>,
        installedOut: MutableList<String>
    ) {
        if (!visited.add("cf:$modId")) return
        val apiKey = settingsRepository.currentSettings().curseForgeApiKey.trim()
        if (apiKey.isBlank()) throw IOException("CurseForge API key is required.")

        val urlBuilder = "https://api.curseforge.com/v1/mods/$modId/files".toHttpUrl().newBuilder()
            .addQueryParameter("gameVersion", instance.minecraftVersion)
        if (category == ContentCategory.MOD) {
            curseModLoaderId(instance.modLoader)?.let { urlBuilder.addQueryParameter("modLoaderType", it.toString()) }
        }

        val request = Request.Builder()
            .url(urlBuilder.build())
            .header("x-api-key", apiKey)
            .header("Accept", "application/json")
            .get()
            .build()

        val files = httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IOException("CurseForge files lookup failed (${response.code})")
            json.decodeFromString<CurseFilesResponse>(body).data
        }

        val targetFile = files.firstOrNull { !it.downloadUrl.isNullOrBlank() }
            ?: throw IOException("No downloadable CurseForge file for mod #$modId on MC ${instance.minecraftVersion}")

        val destDir = targetDirectory(instance, category)
        val destFile = File(destDir, targetFile.fileName)
        downloader.downloadSingleWithResume(
            DownloadTask(
                url = targetFile.downloadUrl!!,
                destination = destFile,
                expectedSize = targetFile.fileLength
            )
        )
        installedOut += targetFile.fileName
        logBuffer.append(LogLevel.INFO, "Mods", "Installed ${targetFile.fileName} from CurseForge")

        // CurseForge relationType 3 = RequiredDependency
        for (dep in targetFile.dependencies) {
            if (dep.relationType == 3) {
                installCurseForgeMod(dep.modId, category, instance, visited, installedOut)
            }
        }
    }

    private fun curseModLoaderId(loader: ModLoaderType): Int? = when (loader) {
        ModLoaderType.FORGE -> 1
        ModLoaderType.FABRIC -> 4
        ModLoaderType.QUILT -> 5
        ModLoaderType.NEOFORGE -> 6
        ModLoaderType.VANILLA -> null
    }

    private fun targetDirectory(instance: InstanceProfile, category: ContentCategory): File = when (category) {
        ContentCategory.MOD -> paths.instanceModsDir(instance.gameDirName)
        ContentCategory.RESOURCE_PACK -> paths.instanceResourcePacksDir(instance.gameDirName)
        ContentCategory.SHADER -> paths.instanceShaderPacksDir(instance.gameDirName)
    }
}
