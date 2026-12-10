package com.stratos.launcher.runtime

import com.stratos.launcher.core.model.RendererType
import com.stratos.launcher.core.util.DeviceHardwareInfo

data class RendererEnvironment(
    val renderer: RendererType,
    val envVars: Map<String, String>,
    val extraJvmProps: List<String>
)

object RendererConfig {
    fun buildEnvironment(
        requested: RendererType,
        hardware: DeviceHardwareInfo,
        nativeLibDir: String,
        resolutionScale: Float
    ): RendererEnvironment {
        val effective = if (requested == RendererType.ZINK_VULKAN && !hardware.supportsVulkan) {
            RendererType.GL4ES
        } else {
            requested
        }

        val env = linkedMapOf<String, String>(
            "STRATOS_RENDERER" to effective.name,
            "STRATOS_RES_SCALE" to "%.2f".format(resolutionScale.coerceIn(0.4f, 1.0f)),
            "POJAV_RENDERER" to effective.name.lowercase(),
            "ANDROID_NATIVE_LIB_DIR" to nativeLibDir
        )
        val jvmProps = mutableListOf<String>()

        when (effective) {
            RendererType.GL4ES -> {
                env["LIBGL_ES"] = "3"
                env["LIBGL_MIPMAP"] = "3"
                env["LIBGL_NORMALIZE"] = "1"
                env["LIBGL_NOINTOVLHACK"] = "1"
                env["LIBGL_GL"] = "21"
                jvmProps += "-Dorg.lwjgl.opengl.libname=libgl4es_114.so"
            }
            RendererType.ZINK_VULKAN -> {
                env["GALLIUM_DRIVER"] = "zink"
                env["MESA_GL_VERSION_OVERRIDE"] = "4.6"
                env["MESA_GLSL_VERSION_OVERRIDE"] = "460"
                env["MESA_LOADER_DRIVER_OVERRIDE"] = "zink"
                env["ZINK_DESCRIPTORS"] = "lazy"
                jvmProps += "-Dorg.lwjgl.opengl.libname=libOSMesa.so"
            }
            RendererType.MOBILEGLUES -> {
                env["MG_DIR_PATH"] = "$nativeLibDir/mobileglues"
                env["LIBGL_ES"] = "3"
                jvmProps += "-Dorg.lwjgl.opengl.libname=libmobileglues.so"
            }
            RendererType.ANGLE -> {
                env["ANGLE_DEFAULT_PLATFORM"] = if (hardware.supportsVulkan) "vulkan" else "gles"
                env["LIBGL_ES"] = "3"
                jvmProps += "-Dorg.lwjgl.opengl.libname=libGLESv2_angle.so"
            }
        }

        jvmProps += "-Dorg.lwjgl.glfw.libname=libglfw.so"
        jvmProps += "-Dorg.lwjgl.openal.libname=libopenal.so"
        jvmProps += "-Dorg.lwjgl.util.Debug=false"

        return RendererEnvironment(
            renderer = effective,
            envVars = env,
            extraJvmProps = jvmProps
        )
    }
}
