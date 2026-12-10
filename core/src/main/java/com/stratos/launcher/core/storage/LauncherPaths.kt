package com.stratos.launcher.core.storage

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LauncherPaths @Inject constructor(
    @ApplicationContext context: Context
) {
    val rootDir: File = File(context.getExternalFilesDir(null) ?: context.filesDir, "stratos").apply { mkdirs() }
    val internalRuntimeDir: File = File(context.filesDir, "runtimes").apply { mkdirs() }
    val nativeLibsCacheDir: File = File(context.filesDir, "native_cache").apply { mkdirs() }

    val versionsDir: File = File(rootDir, "versions").apply { mkdirs() }
    val librariesDir: File = File(rootDir, "libraries").apply { mkdirs() }
    val assetsDir: File = File(rootDir, "assets").apply { mkdirs() }
    val assetIndexesDir: File = File(assetsDir, "indexes").apply { mkdirs() }
    val assetObjectsDir: File = File(assetsDir, "objects").apply { mkdirs() }
    val instancesDir: File = File(rootDir, "instances").apply { mkdirs() }
    val logsDir: File = File(rootDir, "logs").apply { mkdirs() }

    fun versionDir(versionId: String): File = File(versionsDir, versionId).apply { mkdirs() }

    fun instanceDir(gameDirName: String): File = File(instancesDir, gameDirName).apply { mkdirs() }

    fun instanceModsDir(gameDirName: String): File = File(instanceDir(gameDirName), "mods").apply { mkdirs() }

    fun instanceResourcePacksDir(gameDirName: String): File = File(instanceDir(gameDirName), "resourcepacks").apply { mkdirs() }

    fun instanceShaderPacksDir(gameDirName: String): File = File(instanceDir(gameDirName), "shaderpacks").apply { mkdirs() }

    fun runtimeDir(majorVersion: Int, abi: String): File =
        File(internalRuntimeDir, "jre-$majorVersion-$abi").apply { mkdirs() }

    fun latestLogFile(): File = File(logsDir, "latest.log")
}
