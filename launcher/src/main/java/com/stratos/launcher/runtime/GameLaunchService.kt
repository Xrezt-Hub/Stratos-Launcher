package com.stratos.launcher.runtime

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.stratos.launcher.auth.AccountRepository
import com.stratos.launcher.auth.model.AuthResult
import com.stratos.launcher.core.db.InstanceDao
import com.stratos.launcher.core.db.ServerDao
import com.stratos.launcher.core.logging.LogBuffer
import com.stratos.launcher.core.model.LogLevel
import com.stratos.launcher.core.settings.SettingsRepository
import com.stratos.launcher.core.util.DeviceCapabilities
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface GameSessionState {
    data object Idle : GameSessionState
    data class Preparing(val stage: String) : GameSessionState
    data class Running(val instanceName: String, val renderer: String, val javaMajor: Int) : GameSessionState
    data class Crashed(val exitCode: Int, val summary: String, val suggestedFix: String) : GameSessionState
    data class Exited(val exitCode: Int) : GameSessionState
}

@AndroidEntryPoint
class GameLaunchService : Service() {

    @Inject lateinit var instanceDao: InstanceDao
    @Inject lateinit var serverDao: ServerDao
    @Inject lateinit var accountRepository: AccountRepository
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var runtimeManager: JavaRuntimeManager
    @Inject lateinit var argumentBuilder: LaunchArgumentBuilder
    @Inject lateinit var deviceCapabilities: DeviceCapabilities
    @Inject lateinit var logBuffer: LogBuffer

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val instanceId = intent?.getStringExtra(EXTRA_INSTANCE_ID)
        val serverId = intent?.getStringExtra(EXTRA_SERVER_ID)

        if (instanceId.isNullOrBlank()) {
            stopSelf()
            return START_NOT_STICKY
        }

        ensureNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification("Launching Minecraft: Java Edition..."))

        serviceScope.launch {
            runGameSession(instanceId, serverId)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }

        return START_NOT_STICKY
    }

    private suspend fun runGameSession(instanceId: String, serverId: String?) {
        val instance = instanceDao.getById(instanceId)?.toDomain()
        if (instance == null) {
            _sessionState.value = GameSessionState.Crashed(-1, "Instance not found", "Select a valid instance.")
            return
        }

        try {
            _sessionState.value = GameSessionState.Preparing("Verifying Microsoft account session...")
            val auth = accountRepository.ensureFreshSession(allowOfflineOwnerFallback = true)
            if (auth !is AuthResult.Authenticated) {
                val msg = (auth as? AuthResult.Failure)?.reason ?: "Authentication failed"
                _sessionState.value = GameSessionState.Crashed(-2, msg, "Sign in with Microsoft in the Accounts tab.")
                return
            }

            val settings = settingsRepository.currentSettings()
            val hardware = deviceCapabilities.inspect()
            val javaOption = if (instance.javaVersionOverride.majorVersion > 0) {
                instance.javaVersionOverride
            } else {
                settings.javaVersion
            }
            val requiredMajor = runtimeManager.resolveMajorVersion(instance.minecraftVersion, javaOption)

            _sessionState.value = GameSessionState.Preparing("Checking Java $requiredMajor runtime...")
            val runtime = runtimeManager.ensureRuntimeInstalled(requiredMajor) { status ->
                _sessionState.value = GameSessionState.Preparing(status)
            }

            val server = serverId?.let { serverDao.getById(it)?.toDomain() }
            _sessionState.value = GameSessionState.Preparing("Building classpath & renderer environment...")
            val plan = argumentBuilder.buildPlan(
                instance = instance,
                settings = settings,
                auth = auth,
                runtime = runtime,
                hardware = hardware,
                nativeLibDir = applicationInfo.nativeLibraryDir,
                quickJoinServer = server
            )

            instanceDao.updateLastPlayed(instance.id, System.currentTimeMillis())

            NativeJvmBridge.nativeSetLogCallback(object : NativeLogCallback {
                override fun onNativeLog(level: Int, message: String) {
                    val mapped = when (level) {
                        2 -> LogLevel.WARN
                        3 -> LogLevel.ERROR
                        else -> LogLevel.INFO
                    }
                    logBuffer.append(mapped, "JVM", message)
                }
            })

            plan.envVars.forEach { (k, v) -> NativeJvmBridge.nativeSetEnv(k, v) }
            NativeJvmBridge.nativeChdir(plan.workingDir.absolutePath)

            val rendererLabel = (instance.rendererOverride ?: settings.renderer).displayName
            logBuffer.append(
                LogLevel.INFO,
                "Launcher",
                "Starting ${instance.name} (MC ${instance.minecraftVersion}, Java ${runtime.majorVersion}, $rendererLabel)"
            )
            _sessionState.value = GameSessionState.Running(
                instanceName = instance.name,
                renderer = rendererLabel,
                javaMajor = runtime.majorVersion
            )

            val exitCode = if (NativeJvmBridge.isNativeLoaded) {
                NativeJvmBridge.nativeLaunchJvm(
                    libJvmPath = plan.runtime.libJvmFile.absolutePath,
                    mainClass = plan.mainClass,
                    jvmOptions = plan.jvmOptions.toTypedArray(),
                    gameArgs = plan.gameArguments.toTypedArray()
                )
            } else {
                logBuffer.append(LogLevel.ERROR, "Launcher", "libstratos_jni.so failed to load on this ABI")
                -99
            }

            if (exitCode == 0) {
                _sessionState.value = GameSessionState.Exited(0)
            } else {
                val report = CrashAnalyzer.analyze(exitCode, instance.name, logBuffer.exportAsText())
                logBuffer.recordCrash(report)
                _sessionState.value = GameSessionState.Crashed(exitCode, report.summary, report.suggestedFix)
            }
        } catch (t: Throwable) {
            logBuffer.append(LogLevel.FATAL, "Launcher", "Launch aborted: ${t.message}")
            val report = CrashAnalyzer.analyze(-50, instance.name, "${t.stackTraceToString()}\n${logBuffer.exportAsText()}")
            logBuffer.recordCrash(report)
            _sessionState.value = GameSessionState.Crashed(-50, t.message ?: report.summary, report.suggestedFix)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Stratos Game Runtime",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Stratos Launcher")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setOngoing(true)
            .build()

    companion object {
        private const val CHANNEL_ID = "stratos_game_runtime"
        private const val NOTIFICATION_ID = 4201
        const val EXTRA_INSTANCE_ID = "extra_instance_id"
        const val EXTRA_SERVER_ID = "extra_server_id"

        private val _sessionState = MutableStateFlow<GameSessionState>(GameSessionState.Idle)
        val sessionState: StateFlow<GameSessionState> = _sessionState.asStateFlow()

        fun resetState() {
            _sessionState.value = GameSessionState.Idle
        }

        fun start(context: Context, instanceId: String, serverId: String? = null) {
            val intent = Intent(context, GameLaunchService::class.java).apply {
                putExtra(EXTRA_INSTANCE_ID, instanceId)
                if (serverId != null) putExtra(EXTRA_SERVER_ID, serverId)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
