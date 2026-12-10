package com.stratos.launcher.runtime

import com.stratos.launcher.auth.model.AuthResult
import com.stratos.launcher.core.model.InstanceProfile
import com.stratos.launcher.core.model.LauncherSettings
import com.stratos.launcher.core.model.ModLoaderType
import com.stratos.launcher.core.model.SavedServer
import com.stratos.launcher.core.storage.LauncherPaths
import com.stratos.launcher.core.util.DeviceHardwareInfo
import com.stratos.launcher.downloader.modloader.ModLoaderInstaller
import com.stratos.launcher.downloader.mojang.MojangInstaller
import com.stratos.launcher.downloader.mojang.VersionMetadata
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

data class LaunchPlan(
    val runtime: InstalledRuntime,
    val mainClass: String,
    val workingDir: File,
    val envVars: Map<String, String>,
    val jvmOptions: List<String>,
    val gameArguments: List<String>
)

@Singleton
class LaunchArgumentBuilder @Inject constructor(
    private val paths: LauncherPaths,
    private val json: Json,
    private val mojangInstaller: MojangInstaller,
    private val modLoaderInstaller: ModLoaderInstaller
) {
    fun buildPlan(
        instance: InstanceProfile,
        settings: LauncherSettings,
        auth: AuthResult.Authenticated,
        runtime: InstalledRuntime,
        hardware: DeviceHardwareInfo,
        nativeLibDir: String,
        quickJoinServer: SavedServer? = null
    ): LaunchPlan {
        val vanillaMetaFile = File(paths.versionDir(instance.minecraftVersion), "${instance.minecraftVersion}.json")
        if (!vanillaMetaFile.exists()) {
            throw IOException("Version metadata missing for ${instance.minecraftVersion}. Install the instance first.")
        }
        val vanillaMeta = json.decodeFromString<VersionMetadata>(vanillaMetaFile.readText())

        val loaderMeta = if (instance.modLoader != ModLoaderType.VANILLA && !instance.modLoaderVersion.isNullOrBlank()) {
            val loaderId = modLoaderInstaller.loaderProfileId(
                instance.minecraftVersion,
                instance.modLoader,
                instance.modLoaderVersion!!
            )
            val loaderJson = File(paths.versionDir(loaderId), "$loaderId.json")
            if (loaderJson.exists()) json.decodeFromString<VersionMetadata>(loaderJson.readText()) else null
        } else {
            null
        }

        val classpathEntries = linkedSetOf<String>()
        val allLibraries = buildList {
            loaderMeta?.libraries?.let { addAll(it) }
            addAll(vanillaMeta.libraries)
        }
        for (lib in allLibraries) {
            if (!mojangInstaller.isLibraryAllowedOnAndroidLinux(lib)) continue
            val relPath = lib.downloads?.artifact?.path ?: mojangInstaller.mavenNameToPath(lib.name)
            val jarFile = File(paths.librariesDir, relPath)
            if (jarFile.exists()) {
                classpathEntries += jarFile.absolutePath
            }
        }
        val clientJar = File(paths.versionDir(instance.minecraftVersion), "${instance.minecraftVersion}.jar")
        if (!clientJar.exists()) {
            throw IOException("Minecraft client JAR missing: ${clientJar.name}")
        }
        classpathEntries += clientJar.absolutePath

        val ramMb = (instance.ramOverrideMb ?: settings.allocatedRamMb)
            .coerceIn(hardware.safeMinRamMb, hardware.safeMaxRamMb)
        val rawJvmArgs = (instance.jvmArgsOverride?.takeIf { it.isNotBlank() } ?: settings.jvmArguments)
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }

        val renderer = instance.rendererOverride ?: settings.renderer
        val rendererEnv = RendererConfig.buildEnvironment(
            requested = renderer,
            hardware = hardware,
            nativeLibDir = nativeLibDir,
            resolutionScale = settings.resolutionScale
        )

        val gameDir = paths.instanceDir(instance.gameDirName).apply { mkdirs() }
        val mainClass = loaderMeta?.mainClass?.takeIf { it.isNotBlank() } ?: vanillaMeta.mainClass

        val jvmOptions = buildList {
            add("-Xms${(ramMb / 2).coerceAtLeast(256)}m")
            add("-Xmx${ramMb}m")
            add("-Djava.library.path=$nativeLibDir:${runtime.libDir.absolutePath}")
            add("-Djava.io.tmpdir=${paths.nativeLibsCacheDir.absolutePath}")
            add("-Duser.home=${gameDir.absolutePath}")
            add("-Dfml.earlyprogresswindow=false")
            add("-Dminecraft.launcher.brand=StratosLauncher")
            add("-Dminecraft.launcher.version=1.0.0")
            addAll(rendererEnv.extraJvmProps)
            addAll(rawJvmArgs)
            add("-Djava.class.path=${classpathEntries.joinToString(File.pathSeparator)}")
        }

        val assetIndexId = vanillaMeta.assetIndex?.id ?: vanillaMeta.assets ?: instance.minecraftVersion
        val substitutions = mapOf(
            "\${auth_player_name}" to auth.username,
            "\${version_name}" to instance.minecraftVersion,
            "\${game_directory}" to gameDir.absolutePath,
            "\${assets_root}" to paths.assetsDir.absolutePath,
            "\${assets_index_name}" to assetIndexId,
            "\${auth_uuid}" to auth.uuid,
            "\${auth_access_token}" to auth.accessToken,
            "\${user_type}" to if (auth.ownsGame) "msa" else "legacy",
            "\${version_type}" to vanillaMeta.type,
            "\${user_properties}" to "{}",
            "\${clientid}" to "stratos-android",
            "\${auth_xuid}" to auth.uuid
        )

        val gameArgs = mutableListOf<String>()
        val declaredArgs = extractBaseGameArgs(vanillaMeta) + (loaderMeta?.let { extractBaseGameArgs(it) } ?: emptyList())
        if (declaredArgs.isNotEmpty()) {
            declaredArgs.forEach { token ->
                var resolved = token
                substitutions.forEach { (k, v) -> resolved = resolved.replace(k, v) }
                gameArgs += resolved
            }
        } else {
            gameArgs += listOf(
                "--username", auth.username,
                "--version", instance.minecraftVersion,
                "--gameDir", gameDir.absolutePath,
                "--assetsDir", paths.assetsDir.absolutePath,
                "--assetIndex", assetIndexId,
                "--uuid", auth.uuid,
                "--accessToken", auth.accessToken,
                "--userType", if (auth.ownsGame) "msa" else "legacy",
                "--versionType", vanillaMeta.type
            )
        }

        if (auth.isDemoOnly) {
            gameArgs += "--demo"
        }

        if (quickJoinServer != null && !auth.isDemoOnly) {
            if (supportsQuickPlay(instance.minecraftVersion)) {
                gameArgs += listOf("--quickPlayMultiplayer", "${quickJoinServer.host}:${quickJoinServer.port}")
            } else {
                gameArgs += listOf("--server", quickJoinServer.host, "--port", quickJoinServer.port.toString())
            }
        }

        val ldLibraryPath = listOf(
            nativeLibDir,
            runtime.libDir.absolutePath,
            File(runtime.libDir, "server").absolutePath,
            File(runtime.libDir, "jli").absolutePath
        ).distinct().joinToString(":")

        val envVars = linkedMapOf<String, String>().apply {
            put("JAVA_HOME", runtime.rootDir.absolutePath)
            put("LD_LIBRARY_PATH", ldLibraryPath)
            put("HOME", gameDir.absolutePath)
            put("TMPDIR", paths.nativeLibsCacheDir.absolutePath)
            putAll(rendererEnv.envVars)
        }

        return LaunchPlan(
            runtime = runtime,
            mainClass = mainClass,
            workingDir = gameDir,
            envVars = envVars,
            jvmOptions = jvmOptions,
            gameArguments = gameArgs
        )
    }

    fun supportsQuickPlay(mcVersion: String): Boolean {
        val match = Regex("""^1\.(\d+)""").find(mcVersion.trim()) ?: return true
        val minor = match.groupValues[1].toIntOrNull() ?: return true
        return minor >= 20
    }

    private fun extractBaseGameArgs(meta: VersionMetadata): List<String> {
        meta.minecraftArguments?.let { legacy ->
            if (legacy.isNotBlank()) return legacy.split(Regex("\\s+")).filter { it.isNotBlank() }
        }
        val modern = meta.arguments?.game.orEmpty()
        return modern.mapNotNull { el ->
            (el as? JsonPrimitive)?.takeIf { it.isString }?.content
        }
    }
}
