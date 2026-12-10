package com.stratos.launcher.controls

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import com.stratos.launcher.controls.model.GlfwKeys
import com.stratos.launcher.runtime.NativeJvmBridge
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

@Singleton
class InputRouter @Inject constructor() {

    private var cursorX: Double = 640.0
    private var cursorY: Double = 360.0
    private var surfaceWidth: Double = 1280.0
    private var surfaceHeight: Double = 720.0

    private val _mouseModeEnabled = MutableStateFlow(false)
    val mouseModeEnabled: StateFlow<Boolean> = _mouseModeEnabled.asStateFlow()

    private val _virtualCursorPos = MutableStateFlow(640f to 360f)
    val virtualCursorPos: StateFlow<Pair<Float, Float>> = _virtualCursorPos.asStateFlow()

    private var gamepadW = false
    private var gamepadA = false
    private var gamepadS = false
    private var gamepadD = false
    private var gamepadLeftTrigger = false
    private var gamepadRightTrigger = false

    fun updateSurfaceBounds(width: Int, height: Int) {
        if (width > 0 && height > 0) {
            surfaceWidth = width.toDouble()
            surfaceHeight = height.toDouble()
            cursorX = cursorX.coerceIn(0.0, surfaceWidth)
            cursorY = cursorY.coerceIn(0.0, surfaceHeight)
            _virtualCursorPos.value = cursorX.toFloat() to cursorY.toFloat()
        }
    }

    fun setMouseMode(enabled: Boolean) {
        _mouseModeEnabled.value = enabled
    }

    fun toggleMouseMode() {
        _mouseModeEnabled.value = !_mouseModeEnabled.value
    }

    fun sendKey(glfwKey: Int, pressed: Boolean, mods: Int = 0) {
        if (!NativeJvmBridge.isNativeLoaded) return
        val action = if (pressed) GlfwKeys.ACTION_PRESS else GlfwKeys.ACTION_RELEASE
        NativeJvmBridge.nativeSendKeyEvent(glfwKey, 0, action, mods)
    }

    fun sendMouseButton(button: Int, pressed: Boolean, mods: Int = 0) {
        if (!NativeJvmBridge.isNativeLoaded) return
        val action = if (pressed) GlfwKeys.ACTION_PRESS else GlfwKeys.ACTION_RELEASE
        NativeJvmBridge.nativeSendMouseButton(button, action, mods)
    }

    fun sendScroll(verticalDelta: Double) {
        if (!NativeJvmBridge.isNativeLoaded) return
        NativeJvmBridge.nativeSendScroll(0.0, verticalDelta)
    }

    fun moveCursorBy(dx: Double, dy: Double, clampToScreen: Boolean = _mouseModeEnabled.value) {
        cursorX += dx
        cursorY += dy
        if (clampToScreen) {
            cursorX = cursorX.coerceIn(0.0, surfaceWidth)
            cursorY = cursorY.coerceIn(0.0, surfaceHeight)
        }
        _virtualCursorPos.value = cursorX.toFloat() to cursorY.toFloat()
        if (NativeJvmBridge.isNativeLoaded) {
            NativeJvmBridge.nativeSendCursorPos(cursorX, cursorY)
        }
    }

    fun setCursorPosition(x: Double, y: Double) {
        cursorX = x.coerceIn(0.0, surfaceWidth)
        cursorY = y.coerceIn(0.0, surfaceHeight)
        _virtualCursorPos.value = cursorX.toFloat() to cursorY.toFloat()
        if (NativeJvmBridge.isNativeLoaded) {
            NativeJvmBridge.nativeSendCursorPos(cursorX, cursorY)
        }
    }

    /**
     * Handles physical keyboard & gamepad digital button events.
     */
    fun handleAndroidKeyEvent(event: KeyEvent): Boolean {
        val isDown = event.action == KeyEvent.ACTION_DOWN
        val isUp = event.action == KeyEvent.ACTION_UP
        if (!isDown && !isUp) return false

        // Gamepad buttons
        if (event.source and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD ||
            event.source and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK
        ) {
            return handleGamepadButton(event.keyCode, isDown)
        }

        val glfwKey = mapAndroidKeyCodeToGlfw(event.keyCode) ?: return false
        sendKey(glfwKey, isDown, extractGlfwMods(event))
        return true
    }

    /**
     * Handles physical mouse motion/scroll and gamepad analog sticks & triggers.
     */
    fun handleGenericMotionEvent(event: MotionEvent, sensitivity: Float): Boolean {
        // Physical mouse
        if (event.isFromSource(InputDevice.SOURCE_MOUSE)) {
            when (event.actionMasked) {
                MotionEvent.ACTION_HOVER_MOVE, MotionEvent.ACTION_MOVE -> {
                    setCursorPosition(event.x.toDouble(), event.y.toDouble())
                    return true
                }
                MotionEvent.ACTION_SCROLL -> {
                    val vScroll = event.getAxisValue(MotionEvent.AXIS_VSCROLL).toDouble()
                    if (vScroll != 0.0) sendScroll(vScroll)
                    return true
                }
                MotionEvent.ACTION_BUTTON_PRESS -> {
                    when (event.actionButton) {
                        MotionEvent.BUTTON_PRIMARY -> sendMouseButton(GlfwKeys.MOUSE_LEFT, true)
                        MotionEvent.BUTTON_SECONDARY -> sendMouseButton(GlfwKeys.MOUSE_RIGHT, true)
                        MotionEvent.BUTTON_TERTIARY -> sendMouseButton(GlfwKeys.MOUSE_MIDDLE, true)
                    }
                    return true
                }
                MotionEvent.ACTION_BUTTON_RELEASE -> {
                    when (event.actionButton) {
                        MotionEvent.BUTTON_PRIMARY -> sendMouseButton(GlfwKeys.MOUSE_LEFT, false)
                        MotionEvent.BUTTON_SECONDARY -> sendMouseButton(GlfwKeys.MOUSE_RIGHT, false)
                        MotionEvent.BUTTON_TERTIARY -> sendMouseButton(GlfwKeys.MOUSE_MIDDLE, false)
                    }
                    return true
                }
            }
        }

        // Physical gamepad sticks & triggers
        if (event.isFromSource(InputDevice.SOURCE_JOYSTICK) && event.action == MotionEvent.ACTION_MOVE) {
            val deadzone = 0.22f
            val lx = event.getAxisValue(MotionEvent.AXIS_X)
            val ly = event.getAxisValue(MotionEvent.AXIS_Y)
            updateStickKey(ly < -deadzone, gamepadW) { pressed ->
                gamepadW = pressed
                sendKey(GlfwKeys.KEY_W, pressed)
            }
            updateStickKey(ly > deadzone, gamepadS) { pressed ->
                gamepadS = pressed
                sendKey(GlfwKeys.KEY_S, pressed)
            }
            updateStickKey(lx < -deadzone, gamepadA) { pressed ->
                gamepadA = pressed
                sendKey(GlfwKeys.KEY_A, pressed)
            }
            updateStickKey(lx > deadzone, gamepadD) { pressed ->
                gamepadD = pressed
                sendKey(GlfwKeys.KEY_D, pressed)
            }

            // Right analog stick -> camera look / cursor movement
            val rx = event.getAxisValue(MotionEvent.AXIS_Z)
            val ry = event.getAxisValue(MotionEvent.AXIS_RZ)
            if (abs(rx) > deadzone || abs(ry) > deadzone) {
                val scale = 14.0 * sensitivity.coerceIn(0.3f, 3.0f)
                moveCursorBy(
                    dx = (if (abs(rx) > deadzone) rx else 0f) * scale,
                    dy = (if (abs(ry) > deadzone) ry else 0f) * scale
                )
            }

            // Triggers -> Right/Left click (Use / Attack)
            val rTrigger = event.getAxisValue(MotionEvent.AXIS_RTRIGGER)
            val lTrigger = event.getAxisValue(MotionEvent.AXIS_LTRIGGER)
            updateStickKey(rTrigger > 0.35f, gamepadRightTrigger) { pressed ->
                gamepadRightTrigger = pressed
                sendMouseButton(GlfwKeys.MOUSE_LEFT, pressed)
            }
            updateStickKey(lTrigger > 0.35f, gamepadLeftTrigger) { pressed ->
                gamepadLeftTrigger = pressed
                sendMouseButton(GlfwKeys.MOUSE_RIGHT, pressed)
            }
            return true
        }

        return false
    }

    private fun handleGamepadButton(keyCode: Int, isDown: Boolean): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_BUTTON_A -> sendKey(GlfwKeys.KEY_SPACE, isDown)
            KeyEvent.KEYCODE_BUTTON_B -> sendKey(GlfwKeys.KEY_LEFT_SHIFT, isDown)
            KeyEvent.KEYCODE_BUTTON_Y -> sendKey(GlfwKeys.KEY_E, isDown)
            KeyEvent.KEYCODE_BUTTON_X -> sendKey(GlfwKeys.KEY_Q, isDown)
            KeyEvent.KEYCODE_BUTTON_START -> sendKey(GlfwKeys.KEY_ESCAPE, isDown)
            KeyEvent.KEYCODE_BUTTON_SELECT -> sendKey(GlfwKeys.KEY_TAB, isDown)
            KeyEvent.KEYCODE_BUTTON_THUMBL -> sendKey(GlfwKeys.KEY_LEFT_CONTROL, isDown)
            KeyEvent.KEYCODE_BUTTON_THUMBR -> sendKey(GlfwKeys.KEY_F5, isDown)
            KeyEvent.KEYCODE_BUTTON_L1 -> if (isDown) sendScroll(1.0)
            KeyEvent.KEYCODE_BUTTON_R1 -> if (isDown) sendScroll(-1.0)
            else -> return false
        }
        return true
    }

    private inline fun updateStickKey(shouldBePressed: Boolean, currentlyPressed: Boolean, apply: (Boolean) -> Unit) {
        if (shouldBePressed != currentlyPressed) {
            apply(shouldBePressed)
        }
    }

    private fun extractGlfwMods(event: KeyEvent): Int {
        var mods = 0
        if (event.isShiftPressed) mods = mods or 0x0001
        if (event.isCtrlPressed) mods = mods or 0x0002
        if (event.isAltPressed) mods = mods or 0x0004
        return mods
    }

    fun mapAndroidKeyCodeToGlfw(keyCode: Int): Int? = when (keyCode) {
        KeyEvent.KEYCODE_SPACE -> GlfwKeys.KEY_SPACE
        KeyEvent.KEYCODE_ESCAPE -> GlfwKeys.KEY_ESCAPE
        KeyEvent.KEYCODE_ENTER -> GlfwKeys.KEY_ENTER
        KeyEvent.KEYCODE_TAB -> GlfwKeys.KEY_TAB
        KeyEvent.KEYCODE_DEL -> GlfwKeys.KEY_BACKSPACE
        KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT -> GlfwKeys.KEY_LEFT_SHIFT
        KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_CTRL_RIGHT -> GlfwKeys.KEY_LEFT_CONTROL
        KeyEvent.KEYCODE_F3 -> GlfwKeys.KEY_F3
        KeyEvent.KEYCODE_F5 -> GlfwKeys.KEY_F5
        in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> 48 + (keyCode - KeyEvent.KEYCODE_0)
        in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z -> 65 + (keyCode - KeyEvent.KEYCODE_A)
        else -> null
    }
}
