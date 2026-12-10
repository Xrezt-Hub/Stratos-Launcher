package com.stratos.launcher.core.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.stratos.launcher.core.model.AccentColorPreset
import com.stratos.launcher.core.model.JavaVersionOption
import com.stratos.launcher.core.model.LauncherSettings
import com.stratos.launcher.core.model.RendererType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.stratosDataStore: DataStore<Preferences> by preferencesDataStore(name = "stratos_settings")

@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val ALLOCATED_RAM_MB = intPreferencesKey("allocated_ram_mb")
        val JVM_ARGUMENTS = stringPreferencesKey("jvm_arguments")
        val RENDERER = stringPreferencesKey("renderer")
        val JAVA_VERSION = stringPreferencesKey("java_version")
        val RESOLUTION_SCALE = floatPreferencesKey("resolution_scale")
        val SHOW_FPS = booleanPreferencesKey("show_fps")
        val GYRO_ENABLED = booleanPreferencesKey("gyro_enabled")
        val GYRO_SENSITIVITY = floatPreferencesKey("gyro_sensitivity")
        val MOUSE_SPEED = floatPreferencesKey("mouse_speed")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val SELECTED_INSTANCE_ID = stringPreferencesKey("selected_instance_id")
        val CURSEFORGE_KEY = stringPreferencesKey("curseforge_api_key")
    }

    val settingsFlow: Flow<LauncherSettings> = context.stratosDataStore.data.map { prefs ->
        val defaults = LauncherSettings()
        LauncherSettings(
            allocatedRamMb = prefs[Keys.ALLOCATED_RAM_MB] ?: defaults.allocatedRamMb,
            jvmArguments = prefs[Keys.JVM_ARGUMENTS] ?: defaults.jvmArguments,
            renderer = prefs[Keys.RENDERER]?.let { runCatching { RendererType.valueOf(it) }.getOrNull() } ?: defaults.renderer,
            javaVersion = prefs[Keys.JAVA_VERSION]?.let { runCatching { JavaVersionOption.valueOf(it) }.getOrNull() } ?: defaults.javaVersion,
            resolutionScale = prefs[Keys.RESOLUTION_SCALE] ?: defaults.resolutionScale,
            showFpsOverlay = prefs[Keys.SHOW_FPS] ?: defaults.showFpsOverlay,
            gyroEnabled = prefs[Keys.GYRO_ENABLED] ?: defaults.gyroEnabled,
            gyroSensitivity = prefs[Keys.GYRO_SENSITIVITY] ?: defaults.gyroSensitivity,
            mouseEmulationSpeed = prefs[Keys.MOUSE_SPEED] ?: defaults.mouseEmulationSpeed,
            accentPreset = prefs[Keys.ACCENT_PRESET]?.let { runCatching { AccentColorPreset.valueOf(it) }.getOrNull() } ?: defaults.accentPreset,
            darkTheme = prefs[Keys.DARK_THEME] ?: defaults.darkTheme,
            selectedInstanceId = prefs[Keys.SELECTED_INSTANCE_ID],
            curseForgeApiKey = prefs[Keys.CURSEFORGE_KEY] ?: defaults.curseForgeApiKey
        )
    }

    suspend fun currentSettings(): LauncherSettings = settingsFlow.first()

    suspend fun update(transform: (LauncherSettings) -> LauncherSettings) {
        val updated = transform(currentSettings())
        context.stratosDataStore.edit { prefs ->
            prefs[Keys.ALLOCATED_RAM_MB] = updated.allocatedRamMb
            prefs[Keys.JVM_ARGUMENTS] = updated.jvmArguments
            prefs[Keys.RENDERER] = updated.renderer.name
            prefs[Keys.JAVA_VERSION] = updated.javaVersion.name
            prefs[Keys.RESOLUTION_SCALE] = updated.resolutionScale
            prefs[Keys.SHOW_FPS] = updated.showFpsOverlay
            prefs[Keys.GYRO_ENABLED] = updated.gyroEnabled
            prefs[Keys.GYRO_SENSITIVITY] = updated.gyroSensitivity
            prefs[Keys.MOUSE_SPEED] = updated.mouseEmulationSpeed
            prefs[Keys.ACCENT_PRESET] = updated.accentPreset.name
            prefs[Keys.DARK_THEME] = updated.darkTheme
            if (updated.selectedInstanceId != null) {
                prefs[Keys.SELECTED_INSTANCE_ID] = updated.selectedInstanceId
            } else {
                prefs.remove(Keys.SELECTED_INSTANCE_ID)
            }
            prefs[Keys.CURSEFORGE_KEY] = updated.curseForgeApiKey
        }
    }
}
