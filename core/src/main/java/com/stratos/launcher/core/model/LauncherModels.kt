package com.stratos.launcher.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class ModLoaderType(val displayName: String, val modrinthSlug: String?) {
    VANILLA("Vanilla", null),
    FABRIC("Fabric", "fabric"),
    QUILT("Quilt", "quilt"),
    FORGE("Forge", "forge"),
    NEOFORGE("NeoForge", "neoforge")
}

@Serializable
enum class RendererType(val displayName: String, val description: String, val requiresVulkan: Boolean) {
    GL4ES("GL4ES", "OpenGL 2.1/3.x over OpenGL ES — highest compatibility across devices", false),
    ZINK_VULKAN("Zink (Vulkan)", "OpenGL 4.6 over Mesa Zink + Vulkan — best for shaders & modern MC", true),
    MOBILEGLUES("MobileGlues", "Modern OpenGL 4.x translation layer optimized for Adreno/Mali GPUs", false),
    ANGLE("ANGLE", "Google ANGLE OpenGL ES backend for driver bug workarounds", false)
}

@Serializable
enum class JavaVersionOption(val majorVersion: Int, val displayName: String) {
    AUTO(0, "Auto (Per MC Version)"),
    JAVA_8(8, "Java 8 (MC <= 1.16.5)"),
    JAVA_17(17, "Java 17 (MC 1.17 – 1.20.4)"),
    JAVA_21(21, "Java 21 (MC 1.20.5+ / 1.21+)")
}

@Serializable
enum class AccentColorPreset(val displayName: String, val primaryHex: Long, val secondaryHex: Long) {
    CYAN("Stratos Cyan", 0xFF38BDF8, 0xFF22D3EE),
    EMERALD("Emerald Pulse", 0xFF34D399, 0xFF10B981),
    VIOLET("Nebula Violet", 0xFFA78BFA, 0xFF8B5CF6),
    AMBER("Solar Amber", 0xFFFBBF24, 0xFFF59E0B),
    ROSE("Crimson Rose", 0xFFFB7185, 0xFFF43F5E),
    COBALT("Deep Cobalt", 0xFF60A5FA, 0xFF3B82F6)
}

@Serializable
data class InstanceProfile(
    val id: String,
    val name: String,
    val minecraftVersion: String,
    val modLoader: ModLoaderType = ModLoaderType.VANILLA,
    val modLoaderVersion: String? = null,
    val gameDirName: String,
    val iconKey: String = "prism",
    val ramOverrideMb: Int? = null,
    val jvmArgsOverride: String? = null,
    val rendererOverride: RendererType? = null,
    val javaVersionOverride: JavaVersionOption = JavaVersionOption.AUTO,
    val controlLayoutId: String = "default_survival",
    val isInstalled: Boolean = false,
    val lastPlayedEpochMs: Long = 0L,
    val createdAtEpochMs: Long = System.currentTimeMillis()
)

@Serializable
data class SavedServer(
    val id: String,
    val name: String,
    val host: String,
    val port: Int = 25565,
    val preferredInstanceId: String? = null,
    val createdAtEpochMs: Long = System.currentTimeMillis()
)

@Serializable
data class ServerPingResult(
    val serverId: String,
    val online: Boolean,
    val motd: String = "",
    val playersOnline: Int = 0,
    val playersMax: Int = 0,
    val versionName: String = "",
    val protocolVersion: Int = -1,
    val latencyMs: Long = -1L,
    val faviconBase64: String? = null,
    val error: String? = null
)

@Serializable
data class MinecraftAccount(
    val uuid: String,
    val username: String,
    val ownsGame: Boolean,
    val isDemoOnly: Boolean,
    val skinUrl: String? = null,
    val skinModel: String = "CLASSIC",
    val capeUrl: String? = null,
    val activeCapeId: String? = null,
    val isActive: Boolean = false,
    val lastRefreshedEpochMs: Long = System.currentTimeMillis()
)

@Serializable
data class LauncherSettings(
    val allocatedRamMb: Int = 2048,
    val jvmArguments: String = "-XX:+UseG1GC -XX:+UnlockExperimentalVMOptions -XX:G1NewSizePercent=20 -XX:G1ReservePercent=20 -XX:MaxGCPauseMillis=50",
    val renderer: RendererType = RendererType.GL4ES,
    val javaVersion: JavaVersionOption = JavaVersionOption.AUTO,
    val resolutionScale: Float = 0.85f,
    val showFpsOverlay: Boolean = true,
    val gyroEnabled: Boolean = false,
    val gyroSensitivity: Float = 1.0f,
    val mouseEmulationSpeed: Float = 1.2f,
    val accentPreset: AccentColorPreset = AccentColorPreset.CYAN,
    val darkTheme: Boolean = true,
    val selectedInstanceId: String? = null,
    val curseForgeApiKey: String = ""
)

@Serializable
enum class LogLevel {
    DEBUG, INFO, WARN, ERROR, FATAL
}

@Serializable
data class LogEntry(
    val timestampMs: Long,
    val level: LogLevel,
    val tag: String,
    val message: String
)

@Serializable
data class CrashReport(
    val timestampMs: Long,
    val exitCode: Int,
    val instanceName: String,
    val summary: String,
    val suggestedFix: String,
    val logTail: String
)

@Serializable
data class DownloadProgress(
    val instanceId: String,
    val phase: String,
    val completedFiles: Int,
    val totalFiles: Int,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val isFinished: Boolean = false,
    val errorMessage: String? = null
) {
    val fraction: Float
        get() = when {
            isFinished -> 1f
            totalBytes > 0L -> (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            totalFiles > 0 -> (completedFiles.toFloat() / totalFiles.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }
}
