package com.stratos.launcher

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.stratos.launcher.controls.ControlLayoutRepository
import com.stratos.launcher.controls.GyroscopeAimController
import com.stratos.launcher.controls.InputRouter
import com.stratos.launcher.controls.TouchControlsOverlay
import com.stratos.launcher.controls.model.DefaultControlLayouts
import com.stratos.launcher.core.db.InstanceDao
import com.stratos.launcher.core.settings.SettingsRepository
import com.stratos.launcher.runtime.GameLaunchService
import com.stratos.launcher.runtime.GameSessionState
import com.stratos.launcher.runtime.NativeJvmBridge
import com.stratos.launcher.ui.theme.StratosTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class GameActivity : ComponentActivity() {

    @Inject lateinit var inputRouter: InputRouter
    @Inject lateinit var controlLayoutRepository: ControlLayoutRepository
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var instanceDao: InstanceDao

    private var gyroController: GyroscopeAimController? = null
    private var currentMouseSpeed: Float = 1.2f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()

        val instanceId = intent.getStringExtra(EXTRA_INSTANCE_ID).orEmpty()
        val serverId = intent.getStringExtra(EXTRA_SERVER_ID)
        val editorOnly = intent.getBooleanExtra(EXTRA_EDITOR_ONLY, false)

        gyroController = GyroscopeAimController(this, inputRouter)

        if (!editorOnly && instanceId.isNotBlank()) {
            GameLaunchService.resetState()
            GameLaunchService.start(this, instanceId, serverId)
        }

        setContent {
            val settings by settingsRepository.settingsFlow.collectAsState(initial = com.stratos.launcher.core.model.LauncherSettings())
            val sessionState by GameLaunchService.sessionState.collectAsState()
            val scope = rememberCoroutineScope()

            var activeLayout by remember { mutableStateOf(DefaultControlLayouts.survivalDefault()) }
            var editMode by remember { mutableStateOf(editorOnly) }
            var fpsDisplay by remember { mutableIntStateOf(60) }

            LaunchedEffect(instanceId) {
                val instance = if (instanceId.isNotBlank()) instanceDao.getById(instanceId)?.toDomain() else null
                val layoutId = instance?.controlLayoutId ?: DefaultControlLayouts.DEFAULT_SURVIVAL_ID
                activeLayout = controlLayoutRepository.getLayout(layoutId)
            }

            LaunchedEffect(settings.gyroEnabled, settings.gyroSensitivity, editMode) {
                currentMouseSpeed = settings.mouseEmulationSpeed
                gyroController?.setSensitivity(settings.gyroSensitivity)
                if (settings.gyroEnabled && !editMode) {
                    gyroController?.start()
                } else {
                    gyroController?.stop()
                }
            }

            LaunchedEffect(Unit) {
                val refreshRate = display?.refreshRate?.toInt()?.coerceIn(30, 144) ?: 60
                while (true) {
                    fpsDisplay = refreshRate
                    delay(1000L)
                }
            }

            StratosTheme(darkTheme = true, accentPreset = settings.accentPreset) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF050810))
                ) {
                    // Native OpenGL/Vulkan Game Rendering Surface
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            SurfaceView(ctx).apply {
                                holder.addCallback(object : SurfaceHolder.Callback {
                                    override fun surfaceCreated(holder: SurfaceHolder) {
                                        val w = (width * settings.resolutionScale).toInt().coerceAtLeast(320)
                                        val h = (height * settings.resolutionScale).toInt().coerceAtLeast(240)
                                        inputRouter.updateSurfaceBounds(w, h)
                                        if (NativeJvmBridge.isNativeLoaded) {
                                            NativeJvmBridge.nativeBindSurface(holder.surface, w, h)
                                        }
                                    }

                                    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                                        val w = (width * settings.resolutionScale).toInt().coerceAtLeast(320)
                                        val h = (height * settings.resolutionScale).toInt().coerceAtLeast(240)
                                        inputRouter.updateSurfaceBounds(w, h)
                                        if (NativeJvmBridge.isNativeLoaded) {
                                            NativeJvmBridge.nativeBindSurface(holder.surface, w, h)
                                        }
                                    }

                                    override fun surfaceDestroyed(holder: SurfaceHolder) {
                                        if (NativeJvmBridge.isNativeLoaded) {
                                            NativeJvmBridge.nativeBindSurface(null, 0, 0)
                                        }
                                    }
                                })
                            }
                        }
                    )

                    // Customizable Touch HUD & Layout Editor
                    TouchControlsOverlay(
                        layout = activeLayout,
                        inputRouter = inputRouter,
                        editMode = editMode,
                        showFpsOverlay = settings.showFpsOverlay,
                        currentFps = fpsDisplay,
                        mouseSpeed = settings.mouseEmulationSpeed,
                        onLayoutChanged = { updated ->
                            activeLayout = updated
                            scope.launch { controlLayoutRepository.saveLayout(updated) }
                        },
                        onExitEditMode = {
                            if (editorOnly) finish() else editMode = false
                        },
                        onExportJson = {
                            val jsonText = controlLayoutRepository.exportToJson(activeLayout)
                            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Stratos Control Layout", jsonText))
                            Toast.makeText(this@GameActivity, "Layout JSON copied to clipboard", Toast.LENGTH_SHORT).show()
                        }
                    )

                    // Quick HUD Edit & Exit controls (top-right corner)
                    if (!editMode) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(onClick = { editMode = true }) {
                                Icon(Icons.Rounded.Tune, contentDescription = "Edit HUD", tint = Color.White.copy(alpha = 0.7f))
                            }
                            IconButton(onClick = { finish() }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Return to Launcher", tint = Color.White.copy(alpha = 0.7f))
                            }
                        }
                    }

                    // Session Lifecycle Modal (Preparing / Crashed / Exited)
                    if (!editorOnly && sessionState !is GameSessionState.Running && sessionState !is GameSessionState.Idle) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xBB050810))
                        ) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.padding(24.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(22.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    when (val state = sessionState) {
                                        is GameSessionState.Preparing -> {
                                            CircularProgressIndicator()
                                            Text("Starting Minecraft: Java Edition", style = MaterialTheme.typography.titleLarge)
                                            Text(state.stage, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }

                                        is GameSessionState.Crashed -> {
                                            Text("Game Exited (Code ${state.exitCode})", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.error)
                                            Text(state.summary, style = MaterialTheme.typography.bodyMedium)
                                            Text("Fix: ${state.suggestedFix}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Spacer(Modifier.height(4.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                OutlinedButton(onClick = { finish() }) { Text("Back to Launcher & Logs") }
                                            }
                                        }

                                        is GameSessionState.Exited -> {
                                            Text("Minecraft Session Ended", style = MaterialTheme.typography.titleLarge)
                                            Button(onClick = { finish() }) { Text("Return to Launcher") }
                                        }

                                        else -> Unit
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (inputRouter.handleAndroidKeyEvent(event)) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (inputRouter.handleGenericMotionEvent(event, currentMouseSpeed)) {
            return true
        }
        return super.dispatchGenericMotionEvent(event)
    }

    override fun onPause() {
        super.onPause()
        gyroController?.stop()
    }

    override fun onDestroy() {
        super.onDestroy()
        gyroController?.stop()
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    companion object {
        private const val EXTRA_INSTANCE_ID = "extra_instance_id"
        private const val EXTRA_SERVER_ID = "extra_server_id"
        private const val EXTRA_EDITOR_ONLY = "extra_editor_only"

        fun launch(context: Context, instanceId: String, serverId: String? = null, editorOnly: Boolean = false) {
            val intent = Intent(context, GameActivity::class.java).apply {
                putExtra(EXTRA_INSTANCE_ID, instanceId)
                if (serverId != null) putExtra(EXTRA_SERVER_ID, serverId)
                putExtra(EXTRA_EDITOR_ONLY, editorOnly)
            }
            context.startActivity(intent)
        }
    }
}
