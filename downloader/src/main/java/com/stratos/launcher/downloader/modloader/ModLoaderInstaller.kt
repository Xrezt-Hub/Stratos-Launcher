package com.stratos.launcher.downloader.modloader

import com.stratos.launcher.core.logging.LogBuffer
import com.stratos.launcher.core.model.LogLevel
import com.stratos.launcher.core.model.ModLoaderType
import com.stratos.launcher.core.storage.LauncherPaths
import com.stratos.launcher.downloader.DownloadTask
import com.stratos.launcher.downloader.ParallelFileDownloader
import com.stratos.launcher.downloader.mojang.VersionMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class FabricLoaderWrapper(
    val loader: FabricLoaderInfo
)

@Serializable
private data class FabricLoaderInfo(
    val version: String,
    val stable: Boolean = true
)

@Serializable
private data class NeoForgeVersionsResponse(
    val versions: List<String> = emptyList()
)

@Singleton
class ModLoaderInstaller @Inject constructor(
    private val httpClient: OkHttpClient,
    private val json: Json,
    private val paths: LauncherPaths,
    private val downloader: ParallelFileDownloader,
    private val logBuffer: LogBuffer
) {
    suspend fun listLoaderVersions(mcVersion: String, loaderType: ModLoaderType): List<String> =
        withContext(Dispatchers.IO) {
            when (loaderType) {
                ModLoaderType.VANILLA -> emptyList()
                ModLoaderType.FABRIC -> fetchJsonArrayLoaderVersions("https://meta.fabricmc.net/v2/versions/loader/$mcVersion")
                ModLoaderType.QUILT -> fetchJsonArrayLoaderVersions("https://meta.quiltmc.org/v3/versions/loader/$mcVersion")
                ModLoaderType.FORGE -> fetchForgeVersions(mcVersion)
                ModLoaderType.NEOFORGE -> fetchNeoForgeVersions(mcVersion)
            }
        }

    suspend fun installModLoaderProfile(
        minecraftVersion: String,
        loaderType: ModLoaderType,
        requestedLoaderVersion: String?
    ): VersionMetadata = withContext(Dispatchers.IO) {
        val loaderVersion = requestedLoaderVersion?.takeIf { it.isNotBlank() }
            ?: listLoaderVersions(minecraftVersion, loaderType).firstOrNull()
            ?: throw IOException("No ${loaderType.displayName} builds available for Minecraft $minecraftVersion")

        val profileId = loaderProfileId(minecraftVersion, loaderType, loaderVersion)
        val profileDir = paths.versionDir(profileId)
        val profileJsonFile = File(profileDir, "$profileId.json")

        val rawJson = when (loaderType) {
            ModLoaderType.FABRIC -> httpGet(
                "https://meta.fabricmc.net/v2/versions/loader/$minecraftVersion/$loaderVersion/profile/json"
            )
            ModLoaderType.QUILT -> httpGet(
                "https://meta.quiltmc.org/v3/versions/loader/$minecraftVersion/$loaderVersion/profile/json"
            )
            ModLoaderType.FORGE -> extractInstallerVersionJson(
                installerUrl = "https://maven.minecraftforge.net/net/minecraftforge/forge/$minecraftVersion-$loaderVersion/forge-$minecraftVersion-$loaderVersion-installer.jar",
                targetDir = profileDir,
                jarName = "forge-$minecraftVersion-$loaderVersion-installer.jar"
            )
            ModLoaderType.NEOFORGE -> extractInstallerVersionJson(
                installerUrl = "https://maven.neoforged.net/releases/net/neoforged/neoforge/$loaderVersion/neoforge-$loaderVersion-installer.jar",
                targetDir = profileDir,
                jarName = "neoforge-$loaderVersion-installer.jar"
            )
            ModLoaderType.VANILLA -> throw IllegalStateException("Vanilla does not require a mod loader profile")
        }

        profileJsonFile.writeText(rawJson)
        logBuffer.append(LogLevel.INFO, "ModLoader", "Saved ${loaderType.displayName} $loaderVersion profile for MC $minecraftVersion")
        json.decodeFromString<VersionMetadata>(rawJson)
    }

    fun loaderProfileId(mcVersion: String, loaderType: ModLoaderType, loaderVersion: String): String =
        "${loaderType.name.lowercase()}-$loaderVersion-$mcVersion"

    private suspend fun extractInstallerVersionJson(
        installerUrl: String,
        targetDir: File,
        jarName: String
    ): String {
        val installerJar = File(targetDir, jarName)
        downloader.downloadSingleWithResume(
            DownloadTask(url = installerUrl, destination = installerJar)
        )
        ZipFile(installerJar).use { zip ->
            val versionEntry = zip.getEntry("version.json")
                ?: throw IOException("Installer archive missing version.json: $jarName")
            return zip.getInputStream(versionEntry).bufferedReader().use { it.readText() }
        }
    }

    private fun fetchJsonArrayLoaderVersions(url: String): List<String> = runCatching {
        val body = httpGet(url)
        json.decodeFromString<List<FabricLoaderWrapper>>(body).map { it.loader.version }
    }.getOrDefault(emptyList())

    private fun fetchForgeVersions(mcVersion: String): List<String> = runCatching {
        val body = httpGet("https://files.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json")
        val promos = json.parseToJsonElement(body).jsonObject["promos"]?.jsonObject ?: return emptyList()
        listOfNotNull(
            promos["$mcVersion-recommended"]?.jsonPrimitive?.content,
            promos["$mcVersion-latest"]?.jsonPrimitive?.content
        ).distinct()
    }.getOrDefault(emptyList())

    private fun fetchNeoForgeVersions(mcVersion: String): List<String> = runCatching {
        val body = httpGet("https://maven.neoforged.net/api/maven/versions/releases/net/neoforged/neoforge")
        val all = json.decodeFromString<NeoForgeVersionsResponse>(body).versions
        val parts = mcVersion.split(".")
        val prefix = if (parts.size >= 2) {
            val minor = parts[1]
            val patch = parts.getOrNull(2) ?: "0"
            "$minor.$patch."
        } else {
            mcVersion
        }
        all.filter { it.startsWith(prefix) }.reversed()
    }.getOrDefault(emptyList())

    private fun httpGet(url: String): String {
        val request = Request.Builder().url(url).get().build()
        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} for $url")
            }
            return body
        }
    }
}
