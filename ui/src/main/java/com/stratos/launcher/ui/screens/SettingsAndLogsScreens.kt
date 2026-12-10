package com.stratos.launcher.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stratos.launcher.core.model.AccentColorPreset
import com.stratos.launcher.core.model.CrashReport
import com.stratos.launcher.core.model.JavaVersionOption
import com.stratos.launcher.core.model.LauncherSettings
import com.stratos.launcher.core.model.LogEntry
import com.stratos.launcher.core.model.LogLevel
import com.stratos.launcher.core.model.RendererType
import com.stratos.launcher.core.util.DeviceHardwareInfo
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: LauncherSettings,
    hardware: DeviceHardwareInfo,
    installedJavaMajors: List<Int>,
    isBusy: Boolean,
    onRamChange: (Int) -> Unit,
    onJvmArgsChange: (String) -> Unit,
    onRendererChange: (RendererType) -> Unit,
    onJavaOptionChange: (JavaVersionOption) -> Unit,
    onInstallJavaMajor: (Int) -> Unit,
    onResolutionScaleChange: (Float) -> Unit,
    onFpsToggle: (Boolean) -> Unit,
    onGyroToggle: (Boolean) -> Unit,
    onGyroSensitivityChange: (Float) -> Unit,
    onMouseSpeedChange: (Float) -> Unit,
    onAccentChange: (AccentColorPreset) -> Unit,
    onDarkThemeToggle: (Boolean) -> Unit,
    onCurseForgeKeyChange: (String) -> Unit,
    onImportControlJson: (String) -> Unit
) {
    var jvmArgsDraft by remember(settings.jvmArguments) { mutableStateOf(settings.jvmArguments) }
    var curseKeyDraft by remember(settings.curseForgeApiKey) { mutableStateOf(settings.curseForgeApiKey) }
    var importJsonDraft by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Settings & Performance", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Device: ${hardware.primaryAbi} • ${hardware.totalRamMb} MB RAM • Vulkan: ${if (hardware.supportsVulkan) "Supported" else "Unavailable"}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Memory & JVM
        item {
            SettingsCard("Memory & Java Runtime") {
                Text("Allocated RAM: ${settings.allocatedRamMb} MB (Safe range: ${hardware.safeMinRamMb}–${hardware.safeMaxRamMb} MB)")
                Slider(
                    value = settings.allocatedRamMb.toFloat(),
                    onValueChange = { onRamChange((it / 128f).roundToInt() * 128) },
                    valueRange = hardware.safeMinRamMb.toFloat()..hardware.safeMaxRamMb.toFloat()
                )

                Text("Java Version Selection", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    JavaVersionOption.entries.forEach { opt ->
                        FilterChip(
                            selected = settings.javaVersion == opt,
                            onClick = { onJavaOptionChange(opt) },
                            label = { Text(opt.displayName) }
                        )
                    }
                }

                Text("Bundled / Managed Android JREs (${hardware.primaryAbi})", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(8, 17, 21).forEach { major ->
                        val installed = major in installedJavaMajors
                        OutlinedButton(
                            enabled = !isBusy,
                            onClick = { onInstallJavaMajor(major) }
                        ) {
                            Text(if (installed) "Java $major ✓" else "Install Java $major")
                        }
                    }
                }

                OutlinedTextField(
                    value = jvmArgsDraft,
                    onValueChange = { jvmArgsDraft = it },
                    label = { Text("Custom JVM Arguments") },
                    modifier = Modifier.fillMaxWidth()
                )
                Button(onClick = { onJvmArgsChange(jvmArgsDraft) }) { Text("Save JVM Arguments") }
            }
        }

        // Graphics & Renderer
        item {
            SettingsCard("Renderer & Display") {
                RendererType.entries.forEach { renderer ->
                    val supported = !renderer.requiresVulkan || hardware.supportsVulkan
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = supported) { onRendererChange(renderer) }
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                renderer.displayName + if (!supported) " (Requires Vulkan)" else "",
                                fontWeight = if (settings.renderer == renderer) FontWeight.Bold else FontWeight.Normal,
                                color = if (settings.renderer == renderer) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            Text(renderer.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (settings.renderer == renderer) {
                            Text("Selected", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
                Text("Resolution Scale: ${(settings.resolutionScale * 100).roundToInt()}%")
                Slider(
                    value = settings.resolutionScale,
                    onValueChange = onResolutionScaleChange,
                    valueRange = 0.5f..1.0f
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Show In-Game FPS Overlay")
                    Switch(checked = settings.showFpsOverlay, onCheckedChange = onFpsToggle)
                }
            }
        }

        // Controls & Gyro
        item {
            SettingsCard("Controls, Gyroscope & Mouse Emulation") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Gyroscope Camera Aiming")
                    Switch(checked = settings.gyroEnabled, onCheckedChange = onGyroToggle)
                }
                Text("Gyroscope Sensitivity: ${"%.1f".format(settings.gyroSensitivity)}x")
                Slider(
                    value = settings.gyroSensitivity,
                    onValueChange = onGyroSensitivityChange,
                    valueRange = 0.3f..2.5f
                )
                Text("Mouse Emulation Speed: ${"%.1f".format(settings.mouseEmulationSpeed)}x")
                Slider(
                    value = settings.mouseEmulationSpeed,
                    onValueChange = onMouseSpeedChange,
                    valueRange = 0.4f..2.5f
                )
                OutlinedTextField(
                    value = importJsonDraft,
                    onValueChange = { importJsonDraft = it },
                    label = { Text("Import Control Layout JSON") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3
                )
                OutlinedButton(
                    enabled = importJsonDraft.isNotBlank(),
                    onClick = {
                        onImportControlJson(importJsonDraft)
                        importJsonDraft = ""
                    }
                ) { Text("Import Layout") }
            }
        }

        // Appearance & APIs
        item {
            SettingsCard("Appearance & Content APIs") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Dark Theme")
                    Switch(checked = settings.darkTheme, onCheckedChange = onDarkThemeToggle)
                }

                Text("Accent Color", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AccentColorPreset.entries.forEach { preset ->
                        val selected = settings.accentPreset == preset
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(preset.primaryHex))
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) Color.White else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable { onAccentChange(preset) }
                        )
                    }
                }

                OutlinedTextField(
                    value = curseKeyDraft,
                    onValueChange = { curseKeyDraft = it },
                    label = { Text("CurseForge API Key (Optional; Modrinth needs no key)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(onClick = { onCurseForgeKeyChange(curseKeyDraft) }) { Text("Save API Key") }
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            content()
        }
    }
}

@Composable
fun LogsScreen(
    entries: List<LogEntry>,
    lastCrash: CrashReport?,
    onClearLogs: () -> Unit,
    onExportLogsText: () -> String
) {
    val context = LocalContext.current
    var filterLevel by remember { mutableStateOf<LogLevel?>(null) }
    val filtered = remember(entries, filterLevel) {
        if (filterLevel == null) entries else entries.filter { it.level == filterLevel }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Runtime Logs & Crash Analyzer", style = MaterialTheme.typography.headlineMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onClearLogs) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Clear")
                }
                Button(onClick = {
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "Stratos Launcher Crash/Runtime Log")
                        putExtra(Intent.EXTRA_TEXT, onExportLogsText())
                    }
                    context.startActivity(Intent.createChooser(share, "Share Stratos Log"))
                }) {
                    Icon(Icons.Rounded.Share, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Share Log")
                }
            }
        }

        if (lastCrash != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF3B1220)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = Color(0xFFFB7185))
                    Column {
                        Text(
                            "Crash Detected (Exit ${lastCrash.exitCode}) — ${lastCrash.instanceName}",
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFDA4AF)
                        )
                        Text(lastCrash.summary, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                        Text("Suggested Fix: ${lastCrash.suggestedFix}", color = Color(0xFFCBD5E1), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = filterLevel == null, onClick = { filterLevel = null }, label = { Text("All") })
            LogLevel.entries.forEach { lvl ->
                FilterChip(selected = filterLevel == lvl, onClick = { filterLevel = lvl }, label = { Text(lvl.name) })
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF070C16)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                items(filtered) { entry ->
                    val color = when (entry.level) {
                        LogLevel.ERROR, LogLevel.FATAL -> Color(0xFFFB7185)
                        LogLevel.WARN -> Color(0xFFFBBF24)
                        LogLevel.INFO -> Color(0xFFE2E8F0)
                        LogLevel.DEBUG -> Color(0xFF94A3B8)
                    }
                    Text(
                        text = "[${entry.level.name}/${entry.tag}] ${entry.message}",
                        color = color,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
            }
        }
    }
}
