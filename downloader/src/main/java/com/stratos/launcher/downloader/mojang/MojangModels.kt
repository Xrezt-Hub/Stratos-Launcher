package com.stratos.launcher.downloader.mojang

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class VersionManifestV2(
    val latest: LatestVersions,
    val versions: List<VersionSummary>
)

@Serializable
data class LatestVersions(
    val release: String,
    val snapshot: String
)

@Serializable
data class VersionSummary(
    val id: String,
    val type: String,
    val url: String,
    val time: String = "",
    val releaseTime: String = "",
    val sha1: String = ""
)

@Serializable
data class VersionMetadata(
    val id: String,
    val inheritsFrom: String? = null,
    val mainClass: String = "net.minecraft.client.main.Main",
    val type: String = "release",
    val assets: String? = null,
    val assetIndex: AssetIndexInfo? = null,
    val downloads: VersionDownloads? = null,
    val javaVersion: JavaVersionRequirement? = null,
    val libraries: List<LibraryEntry> = emptyList(),
    val minecraftArguments: String? = null,
    val arguments: LaunchArgumentsBlock? = null
)

@Serializable
data class AssetIndexInfo(
    val id: String,
    val sha1: String,
    val size: Long = 0L,
    val totalSize: Long = 0L,
    val url: String
)

@Serializable
data class VersionDownloads(
    val client: DownloadArtifact? = null
)

@Serializable
data class DownloadArtifact(
    val path: String? = null,
    val sha1: String? = null,
    val size: Long = 0L,
    val url: String
)

@Serializable
data class JavaVersionRequirement(
    val component: String = "java-runtime-delta",
    val majorVersion: Int = 21
)

@Serializable
data class LibraryEntry(
    val name: String,
    val url: String? = null,
    val downloads: LibraryDownloads? = null,
    val rules: List<LibraryRule> = emptyList()
)

@Serializable
data class LibraryDownloads(
    val artifact: DownloadArtifact? = null,
    val classifiers: Map<String, DownloadArtifact> = emptyMap()
)

@Serializable
data class LibraryRule(
    val action: String,
    val os: OsRule? = null
)

@Serializable
data class OsRule(
    val name: String? = null,
    val arch: String? = null
)

@Serializable
data class LaunchArgumentsBlock(
    val game: List<JsonElement> = emptyList(),
    val jvm: List<JsonElement> = emptyList()
)

@Serializable
data class AssetIndexFile(
    val objects: Map<String, AssetObject> = emptyMap()
)

@Serializable
data class AssetObject(
    val hash: String,
    val size: Long = 0L
)

@Serializable
data class MinecraftNewsResponse(
    val entries: List<MinecraftNewsEntry> = emptyList()
)

@Serializable
data class MinecraftNewsEntry(
    val id: String = "",
    val title: String = "",
    val category: String = "",
    val date: String = "",
    val text: String = "",
    val readMoreLink: String = "",
    @SerialName("playPageImage") val playPageImage: NewsImage? = null
)

@Serializable
data class NewsImage(
    val url: String = ""
)
