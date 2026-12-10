package com.stratos.launcher.runtime

import com.stratos.launcher.core.logging.LogBuffer
import com.stratos.launcher.core.model.JavaVersionOption
import com.stratos.launcher.core.model.LogLevel
import com.stratos.launcher.core.storage.LauncherPaths
import com.stratos.launcher.core.util.DeviceCapabilities
import com.stratos.launcher.downloader.DownloadTask
import com.stratos.launcher.downloader.ParallelFileDownloader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

data class InstalledRuntime(
    val majorVersion: Int,
    val abi: String,
    val rootDir: File,
    val libJvmFile: File,
    val libDir: File
)

@Singleton
class JavaRuntimeManager @Inject constructor(
    private val paths: LauncherPaths,
    private val deviceCapabilities: DeviceCapabilities,
    private val downloader: ParallelFileDownloader,
    private val logBuffer: LogBuffer
) {
    /**
     * Selects the optimal Java major version for a Minecraft version when AUTO is active.
     * - MC <= 1.16.5 -> Java 8
     * - MC 1.17 – 1.20.4 -> Java 17
     * - MC 1.20.5+ / 1.21+ -> Java 21
     */
    fun resolveMajorVersion(
        minecraftVersion: String,
        overrideOption: JavaVersionOption,
        manifestRequiredMajor: Int? = null
    ): Int {
        if (overrideOption != JavaVersionOption.AUTO) {
            return overrideOption.majorVersion
        }
        if (manifestRequiredMajor != null && manifestRequiredMajor in listOf(8, 17, 21)) {
            return manifestRequiredMajor
        }

        val semver = parseMcVersion(minecraftVersion) ?: return 21
        val (minor, patch) = semver
        return when {
            minor <= 16 -> 8
            minor < 20 || (minor == 20 && patch <= 4) -> 17
            else -> 21
        }
    }

    fun supportedRuntimeAbi(): String {
        val info = deviceCapabilities.inspect()
        return if (info.is64Bit) "arm64-v8a" else "armeabi-v7a"
    }

    fun getInstalledRuntime(majorVersion: Int): InstalledRuntime? {
        val abi = supportedRuntimeAbi()
        val root = paths.runtimeDir(majorVersion, abi)
        val libJvm = findLibJvm(root) ?: return null
        return InstalledRuntime(
            majorVersion = majorVersion,
            abi = abi,
            rootDir = root,
            libJvmFile = libJvm,
            libDir = libJvm.parentFile?.parentFile ?: File(root, "lib")
        )
    }

    fun listInstalledMajors(): List<Int> = listOf(8, 17, 21).filter { getInstalledRuntime(it) != null }

    suspend fun ensureRuntimeInstalled(
        majorVersion: Int,
        onStatus: (String) -> Unit = {}
    ): InstalledRuntime = withContext(Dispatchers.IO) {
        getInstalledRuntime(majorVersion)?.let { return@withContext it }

        val abi = supportedRuntimeAbi()
        val targetDir = paths.runtimeDir(majorVersion, abi)
        val archiveFile = File(paths.internalRuntimeDir, "jre-$majorVersion-$abi.zip")
        val downloadUrl = runtimeArchiveUrl(majorVersion, abi)

        onStatus("Downloading Android JRE $majorVersion ($abi)...")
        logBuffer.append(LogLevel.INFO, "Runtime", "Downloading JRE $majorVersion ($abi) from $downloadUrl")

        downloader.downloadSingleWithResume(
            DownloadTask(
                url = downloadUrl,
                destination = archiveFile
            )
        )

        onStatus("Extracting JRE $majorVersion...")
        extractZipPreservingPermissions(archiveFile, targetDir)
        archiveFile.delete()

        getInstalledRuntime(majorVersion)
            ?: throw IOException("JRE $majorVersion extracted but libjvm.so was not found in ${targetDir.absolutePath}")
    }

    fun runtimeArchiveUrl(majorVersion: Int, abi: String): String {
        val archSlug = if (abi == "arm64-v8a") "aarch64" else "arm"
        return when (majorVersion) {
            8 -> "https://github.com/PojavLauncherTeam/android-openjdk-build-multiarch/releases/latest/download/jre8-$archSlug.zip"
            17 -> "https://github.com/PojavLauncherTeam/android-openjdk-build-multiarch/releases/latest/download/jre17-$archSlug.zip"
            else -> "https://github.com/PojavLauncherTeam/android-openjdk-build-multiarch/releases/latest/download/jre21-$archSlug.zip"
        }
    }

    private fun findLibJvm(root: File): File? {
        if (!root.exists()) return null
        val candidates = listOf(
            File(root, "lib/server/libjvm.so"),
            File(root, "lib/aarch64/server/libjvm.so"),
            File(root, "lib/arm/server/libjvm.so"),
            File(root, "lib/aarch32/client/libjvm.so"),
            File(root, "lib/client/libjvm.so")
        )
        candidates.firstOrNull { it.exists() && it.isFile }?.let { return it }
        return root.walkTopDown().firstOrNull { it.isFile && it.name == "libjvm.so" }
    }

    private fun extractZipPreservingPermissions(zipFile: File, destDir: File) {
        destDir.mkdirs()
        val canonicalDest = destDir.canonicalPath
        ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
            var entry = zis.nextEntry
            val buffer = ByteArray(16 * 1024)
            while (entry != null) {
                val outFile = File(destDir, entry.name)
                if (!outFile.canonicalPath.startsWith(canonicalDest)) {
                    throw SecurityException("Blocked zip-slip entry: ${entry.name}")
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { fos ->
                        while (true) {
                            val count = zis.read(buffer)
                            if (count <= 0) break
                            fos.write(buffer, 0, count)
                        }
                    }
                    if (outFile.name.endsWith(".so") || outFile.parentFile?.name == "bin") {
                        outFile.setExecutable(true, false)
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }

    private fun parseMcVersion(version: String): Pair<Int, Int>? {
        val match = Regex("""^1\.(\d+)(?:\.(\d+))?""").find(version.trim()) ?: return null
        val minor = match.groupValues[1].toIntOrNull() ?: return null
        val patch = match.groupValues[2].toIntOrNull() ?: 0
        return minor to patch
    }
}
