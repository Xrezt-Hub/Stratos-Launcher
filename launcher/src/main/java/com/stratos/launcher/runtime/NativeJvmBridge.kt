package com.stratos.launcher.runtime

import android.view.Surface

interface NativeLogCallback {
    fun onNativeLog(level: Int, message: String)
}

object NativeJvmBridge {
    @Volatile
    var isNativeLoaded: Boolean = false
        private set

    init {
        isNativeLoaded = runCatching {
            System.loadLibrary("stratos_jni")
            true
        }.getOrDefault(false)
    }

    external fun nativeSetLogCallback(callback: NativeLogCallback?)

    external fun nativeSetEnv(key: String, value: String): Boolean

    external fun nativeChdir(path: String): Boolean

    external fun nativeBindSurface(surface: Surface?, width: Int, height: Int)

    external fun nativeSendKeyEvent(glfwKey: Int, scancode: Int, action: Int, mods: Int)

    external fun nativeSendCursorPos(x: Double, y: Double)

    external fun nativeSendMouseButton(button: Int, action: Int, mods: Int)

    external fun nativeSendScroll(xOffset: Double, yOffset: Double)

    external fun nativeLaunchJvm(
        libJvmPath: String,
        mainClass: String,
        jvmOptions: Array<String>,
        gameArgs: Array<String>
    ): Int
}
