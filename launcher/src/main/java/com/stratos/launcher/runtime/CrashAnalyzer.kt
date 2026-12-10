package com.stratos.launcher.runtime

import com.stratos.launcher.core.model.CrashReport

object CrashAnalyzer {
    fun analyze(exitCode: Int, instanceName: String, fullLog: String): CrashReport {
        val tail = fullLog.lines().takeLast(45).joinToString("\n")
        val lower = tail.lowercase()

        val (summary, fix) = when {
            lower.contains("outofmemoryerror") || exitCode == 137 ->
                "Out of Memory (JVM heap or Android LMK limit exceeded)" to
                    "Adjust RAM allocation in Settings. Avoid allocating more than 60% of device RAM."

            lower.contains("unsupportedclassversionerror") ->
                "Java version mismatch for this Minecraft build" to
                    "Set Java Runtime to Auto (Java 8 for <=1.16.5, Java 17 for 1.17–1.20.4, Java 21 for 1.20.5+)."

            lower.contains("glfw") || lower.contains("opengl") || lower.contains("vulkan") || lower.contains("egl") ->
                "Graphics renderer or surface initialization error" to
                    "Switch Renderer in Settings (try GL4ES for maximum compatibility or MobileGlues on modern GPUs)."

            lower.contains("mixin") || lower.contains("modloadingexception") || lower.contains("incompatible mod") ->
                "Mod loader or Mixin incompatibility detected" to
                    "Disable recently added mods in the Mod Manager and confirm all mods match the instance MC version."

            lower.contains("dlopen") || exitCode == -10 || exitCode == -11 ->
                "Native JVM runtime could not be loaded" to
                    "Re-verify the Java runtime installation and check device ABI compatibility (ARM64/ARMv7)."

            lower.contains("invalid session") || lower.contains("authentication") ->
                "Minecraft session token rejected or expired" to
                    "Open Accounts and sign in with your Microsoft account again."

            else ->
                "Game process exited unexpectedly (code $exitCode)" to
                    "Review the full crash log in the Logs tab or share it for diagnosis."
        }

        return CrashReport(
            timestampMs = System.currentTimeMillis(),
            exitCode = exitCode,
            instanceName = instanceName,
            summary = summary,
            suggestedFix = fix,
            logTail = tail
        )
    }
}
