package com.stratos.launcher.controls.model

import kotlinx.serialization.Serializable

object GlfwKeys {
    const val ACTION_RELEASE = 0
    const val ACTION_PRESS = 1
    const val ACTION_REPEAT = 2

    const val MOUSE_LEFT = 0
    const val MOUSE_RIGHT = 1
    const val MOUSE_MIDDLE = 2

    const val KEY_SPACE = 32
    const val KEY_1 = 49
    const val KEY_2 = 50
    const val KEY_3 = 51
    const val KEY_4 = 52
    const val KEY_5 = 53
    const val KEY_6 = 54
    const val KEY_7 = 55
    const val KEY_8 = 56
    const val KEY_9 = 57
    const val KEY_A = 65
    const val KEY_D = 68
    const val KEY_E = 69
    const val KEY_F = 70
    const val KEY_Q = 81
    const val KEY_S = 83
    const val KEY_T = 84
    const val KEY_W = 87
    const val KEY_ESCAPE = 256
    const val KEY_ENTER = 257
    const val KEY_TAB = 258
    const val KEY_BACKSPACE = 259
    const val KEY_F3 = 292
    const val KEY_F5 = 294
    const val KEY_LEFT_SHIFT = 340
    const val KEY_LEFT_CONTROL = 341
}

@Serializable
enum class ControlActionType {
    KEY,
    MOUSE_BUTTON,
    SCROLL_UP,
    SCROLL_DOWN,
    TOGGLE_MOUSE_MODE,
    OPEN_KEYBOARD
}

@Serializable
enum class ControlButtonShape {
    ROUNDED_RECT,
    CIRCLE,
    PILL
}

@Serializable
data class ControlButtonConfig(
    val id: String,
    val label: String,
    val actionType: ControlActionType,
    val keyCode: Int = 0,
    val xPercent: Float,
    val yPercent: Float,
    val widthDp: Float = 56f,
    val heightDp: Float = 56f,
    val opacity: Float = 0.65f,
    val toggleable: Boolean = false,
    val shape: ControlButtonShape = ControlButtonShape.ROUNDED_RECT
)

@Serializable
data class ControlLayout(
    val id: String,
    val name: String,
    val schemaVersion: Int = 1,
    val buttons: List<ControlButtonConfig>,
    val mouseEmulationSpeed: Float = 1.2f,
    val gyroSensitivity: Float = 1.0f
)

object DefaultControlLayouts {
    const val DEFAULT_SURVIVAL_ID = "default_survival"
    const val PVP_COMPACT_ID = "pvp_compact"

    fun survivalDefault(): ControlLayout = ControlLayout(
        id = DEFAULT_SURVIVAL_ID,
        name = "Default Survival",
        buttons = listOf(
            // Left WASD cluster
            ControlButtonConfig("btn_w", "W", ControlActionType.KEY, GlfwKeys.KEY_W, 0.11f, 0.56f, 56f, 56f),
            ControlButtonConfig("btn_a", "A", ControlActionType.KEY, GlfwKeys.KEY_A, 0.04f, 0.70f, 56f, 56f),
            ControlButtonConfig("btn_s", "S", ControlActionType.KEY, GlfwKeys.KEY_S, 0.11f, 0.83f, 56f, 56f),
            ControlButtonConfig("btn_d", "D", ControlActionType.KEY, GlfwKeys.KEY_D, 0.18f, 0.70f, 56f, 56f),
            ControlButtonConfig(
                "btn_sneak", "SNEAK", ControlActionType.KEY, GlfwKeys.KEY_LEFT_SHIFT,
                0.11f, 0.70f, 52f, 52f, toggleable = true, shape = ControlButtonShape.CIRCLE
            ),
            ControlButtonConfig(
                "btn_sprint", "SPR", ControlActionType.KEY, GlfwKeys.KEY_LEFT_CONTROL,
                0.18f, 0.56f, 48f, 44f, toggleable = true, shape = ControlButtonShape.PILL
            ),

            // Right action cluster
            ControlButtonConfig(
                "btn_jump", "JUMP", ControlActionType.KEY, GlfwKeys.KEY_SPACE,
                0.86f, 0.74f, 68f, 68f, shape = ControlButtonShape.CIRCLE
            ),
            ControlButtonConfig(
                "btn_attack", "ATK", ControlActionType.MOUSE_BUTTON, GlfwKeys.MOUSE_LEFT,
                0.76f, 0.62f, 64f, 64f, shape = ControlButtonShape.CIRCLE
            ),
            ControlButtonConfig(
                "btn_use", "USE", ControlActionType.MOUSE_BUTTON, GlfwKeys.MOUSE_RIGHT,
                0.86f, 0.54f, 60f, 60f, shape = ControlButtonShape.CIRCLE
            ),
            ControlButtonConfig(
                "btn_inv", "INV", ControlActionType.KEY, GlfwKeys.KEY_E,
                0.76f, 0.80f, 54f, 44f, shape = ControlButtonShape.PILL
            ),
            ControlButtonConfig(
                "btn_drop", "Q", ControlActionType.KEY, GlfwKeys.KEY_Q,
                0.68f, 0.80f, 44f, 44f, shape = ControlButtonShape.CIRCLE
            ),

            // Top utility bar
            ControlButtonConfig("btn_esc", "ESC", ControlActionType.KEY, GlfwKeys.KEY_ESCAPE, 0.03f, 0.04f, 52f, 36f, 0.55f, shape = ControlButtonShape.PILL),
            ControlButtonConfig("btn_chat", "CHAT", ControlActionType.KEY, GlfwKeys.KEY_T, 0.12f, 0.04f, 56f, 36f, 0.55f, shape = ControlButtonShape.PILL),
            ControlButtonConfig("btn_f3", "F3", ControlActionType.KEY, GlfwKeys.KEY_F3, 0.21f, 0.04f, 44f, 36f, 0.55f, shape = ControlButtonShape.PILL),
            ControlButtonConfig("btn_f5", "CAM", ControlActionType.KEY, GlfwKeys.KEY_F5, 0.28f, 0.04f, 52f, 36f, 0.55f, shape = ControlButtonShape.PILL),
            ControlButtonConfig("btn_tab", "TAB", ControlActionType.KEY, GlfwKeys.KEY_TAB, 0.78f, 0.04f, 52f, 36f, 0.55f, shape = ControlButtonShape.PILL),
            ControlButtonConfig(
                "btn_mouse", "MOUSE", ControlActionType.TOGGLE_MOUSE_MODE, 0,
                0.87f, 0.04f, 64f, 36f, 0.65f, toggleable = true, shape = ControlButtonShape.PILL
            ),

            // Hotbar scroll arrows
            ControlButtonConfig("btn_scroll_l", "<", ControlActionType.SCROLL_UP, 0, 0.36f, 0.86f, 40f, 40f, 0.5f, shape = ControlButtonShape.CIRCLE),
            ControlButtonConfig("btn_scroll_r", ">", ControlActionType.SCROLL_DOWN, 0, 0.60f, 0.86f, 40f, 40f, 0.5f, shape = ControlButtonShape.CIRCLE)
        )
    )

    fun pvpCompact(): ControlLayout = survivalDefault().copy(
        id = PVP_COMPACT_ID,
        name = "PvP Compact",
        buttons = survivalDefault().buttons.map { btn ->
            when (btn.id) {
                "btn_attack" -> btn.copy(xPercent = 0.74f, yPercent = 0.58f, widthDp = 72f, heightDp = 72f, opacity = 0.75f)
                "btn_use" -> btn.copy(xPercent = 0.86f, yPercent = 0.48f, widthDp = 64f, heightDp = 64f, opacity = 0.75f)
                "btn_sprint" -> btn.copy(toggleable = true, opacity = 0.75f)
                else -> btn
            }
        } + ControlButtonConfig(
            id = "btn_offhand",
            label = "OFF",
            actionType = ControlActionType.KEY,
            keyCode = GlfwKeys.KEY_F,
            xPercent = 0.68f,
            yPercent = 0.66f,
            widthDp = 46f,
            heightDp = 46f,
            opacity = 0.65f,
            shape = ControlButtonShape.CIRCLE
        )
    )
}
