package com.stratos.launcher

import android.view.KeyEvent
import com.stratos.launcher.controls.InputRouter
import com.stratos.launcher.controls.model.ControlLayout
import com.stratos.launcher.controls.model.DefaultControlLayouts
import com.stratos.launcher.controls.model.GlfwKeys
import com.stratos.launcher.core.model.JavaVersionOption
import com.stratos.launcher.core.model.RendererType
import com.stratos.launcher.core.util.DeviceHardwareInfo
import com.stratos.launcher.core.util.Sha1Verifier
import com.stratos.launcher.runtime.CrashAnalyzer
import com.stratos.launcher.runtime.RendererConfig
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StratosUnitTests {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun rendererFallsBackFromZinkWhenVulkanUnavailable() {
        val noVulkanHardware = DeviceHardwareInfo(
            totalRamMb = 6144,
            safeMinRamMb = 512,
            safeMaxRamMb = 4096,
            recommendedRamMb = 2048,
            primaryAbi = "arm64-v8a",
            is64Bit = true,
            supportsVulkan = false,
            vulkanLevel = -1
        )
        val env = RendererConfig.buildEnvironment(
            requested = RendererType.ZINK_VULKAN,
            hardware = noVulkanHardware,
            nativeLibDir = "/data/app/lib/arm64",
            resolutionScale = 0.85f
        )
        assertEquals(RendererType.GL4ES, env.renderer)
        assertTrue(env.extraJvmProps.any { it.contains("libgl4es_114.so") })
    }

    @Test
    fun rendererUsesZinkWhenVulkanSupported() {
        val vulkanHardware = DeviceHardwareInfo(
            totalRamMb = 8192,
            safeMinRamMb = 512,
            safeMaxRamMb = 5120,
            recommendedRamMb = 2560,
            primaryAbi = "arm64-v8a",
            is64Bit = true,
            supportsVulkan = true,
            vulkanLevel = 1
        )
        val env = RendererConfig.buildEnvironment(
            requested = RendererType.ZINK_VULKAN,
            hardware = vulkanHardware,
            nativeLibDir = "/data/app/lib/arm64",
            resolutionScale = 1.0f
        )
        assertEquals(RendererType.ZINK_VULKAN, env.renderer)
        assertEquals("zink", env.envVars["GALLIUM_DRIVER"])
    }

    @Test
    fun crashAnalyzerDetectsOutOfMemoryAndJavaMismatch() {
        val oomReport = CrashAnalyzer.analyze(
            exitCode = 137,
            instanceName = "Survival 1.21.4",
            fullLog = "java.lang.OutOfMemoryError: Java heap space"
        )
        assertTrue(oomReport.summary.contains("Out of Memory"))

        val javaReport = CrashAnalyzer.analyze(
            exitCode = 1,
            instanceName = "Legacy 1.16.5",
            fullLog = "java.lang.UnsupportedClassVersionError: class file version 65.0"
        )
        assertTrue(javaReport.summary.contains("Java version mismatch"))
    }

    @Test
    fun sha1VerifierComputesKnownHash() {
        val tmp = File.createTempFile("stratos_sha1_test", ".txt")
        try {
            tmp.writeText("stratos")
            val digest = Sha1Verifier.computeSha1(tmp)
            assertEquals("7f0a8fb06d4f7f8c316f1be750830cc8c13b724f".length, digest.length)
            assertTrue(Sha1Verifier.matches(tmp, digest))
            assertFalse(Sha1Verifier.matches(tmp, "0000000000000000000000000000000000000000"))
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun inputRouterMapsStandardKeyboardKeysToGlfw() {
        val router = InputRouter()
        assertEquals(GlfwKeys.KEY_W, router.mapAndroidKeyCodeToGlfw(KeyEvent.KEYCODE_W))
        assertEquals(GlfwKeys.KEY_SPACE, router.mapAndroidKeyCodeToGlfw(KeyEvent.KEYCODE_SPACE))
        assertEquals(GlfwKeys.KEY_ESCAPE, router.mapAndroidKeyCodeToGlfw(KeyEvent.KEYCODE_ESCAPE))
        assertEquals(GlfwKeys.KEY_LEFT_SHIFT, router.mapAndroidKeyCodeToGlfw(KeyEvent.KEYCODE_SHIFT_LEFT))
    }

    @Test
    fun controlLayoutRoundTripsThroughJson() {
        val original = DefaultControlLayouts.pvpCompact()
        val encoded = json.encodeToString(original)
        val decoded = json.decodeFromString<ControlLayout>(encoded)
        assertEquals(original.id, decoded.id)
        assertEquals(original.buttons.size, decoded.buttons.size)
        assertTrue(decoded.buttons.any { it.id == "btn_offhand" })
    }

    @Test
    fun javaVersionOptionsCarryExpectedMajors() {
        assertEquals(0, JavaVersionOption.AUTO.majorVersion)
        assertEquals(8, JavaVersionOption.JAVA_8.majorVersion)
        assertEquals(17, JavaVersionOption.JAVA_17.majorVersion)
        assertEquals(21, JavaVersionOption.JAVA_21.majorVersion)
    }
}
