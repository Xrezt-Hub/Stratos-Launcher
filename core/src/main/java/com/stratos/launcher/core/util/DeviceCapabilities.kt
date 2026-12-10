package com.stratos.launcher.core.util

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class DeviceHardwareInfo(
    val totalRamMb: Int,
    val safeMinRamMb: Int,
    val safeMaxRamMb: Int,
    val recommendedRamMb: Int,
    val primaryAbi: String,
    val is64Bit: Boolean,
    val supportsVulkan: Boolean,
    val vulkanLevel: Int
)

@Singleton
class DeviceCapabilities @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun inspect(): DeviceHardwareInfo {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)

        val totalMb = (memInfo.totalMem / (1024L * 1024L)).toInt().coerceAtLeast(1024)
        val abis = Build.SUPPORTED_ABIS
        val primaryAbi = abis.firstOrNull() ?: "arm64-v8a"
        val is64Bit = abis.any { it.contains("64") }

        val maxBudget = if (is64Bit) {
            ((totalMb * 0.65f).toInt()).coerceIn(1024, 8192)
        } else {
            // 32-bit JVM address space limit
            ((totalMb * 0.45f).toInt()).coerceIn(512, 1152)
        }
        val minBudget = 512
        val recommended = ((totalMb * 0.35f).toInt()).coerceIn(1024, maxBudget)

        val pm = context.packageManager
        val hasVulkan = pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL)
        val vulkanLevel = when {
            pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL, 1) -> 1
            pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL, 0) -> 0
            else -> -1
        }

        return DeviceHardwareInfo(
            totalRamMb = totalMb,
            safeMinRamMb = minBudget,
            safeMaxRamMb = maxBudget,
            recommendedRamMb = recommended,
            primaryAbi = primaryAbi,
            is64Bit = is64Bit,
            supportsVulkan = hasVulkan,
            vulkanLevel = vulkanLevel
        )
    }
}
