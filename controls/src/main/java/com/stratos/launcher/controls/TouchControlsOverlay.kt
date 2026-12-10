package com.stratos.launcher.controls

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stratos.launcher.controls.model.ControlActionType
import com.stratos.launcher.controls.model.ControlButtonConfig
import com.stratos.launcher.controls.model.ControlButtonShape
import com.stratos.launcher.controls.model.ControlLayout
import com.stratos.launcher.controls.model.GlfwKeys
import java.util.UUID
import kotlin.math.roundToInt

@Composable
fun TouchControlsOverlay(
    layout: ControlLayout,
    inputRouter: InputRouter,
    editMode: Boolean,
    showFpsOverlay: Boolean,
    currentFps: Int,
    mouseSpeed: Float,
    onLayoutChanged: (ControlLayout) -> Unit,
    onExitEditMode: () -> Unit,
    onExportJson: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val mouseMode by inputRouter.mouseModeEnabled.collectAsState()
    val cursorPos by inputRouter.virtualCursorPos.collectAsState()
    val activeToggles = remember { mutableStateMapOf<String, Boolean>() }
    val pressedButtons = remember { mutableStateMapOf<String, Boolean>() }
    var selectedButtonId by remember(editMode) { mutableStateOf<String?>(null) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val heightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        // Background camera/mouse drag pad (active only in Play mode)
        if (!editMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(mouseSpeed, mouseMode) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val factor = mouseSpeed.coerceIn(0.3f, 3.0f).toDouble()
                            inputRouter.moveCursorBy(
                                dx = dragAmount.x * factor,
                                dy = dragAmount.y * factor,
                                clampToScreen = mouseMode
                            )
                        }
                    }
            )
        }

        // Render all configured HUD controls
        layout.buttons.forEach { button ->
            val xPx = (button.xPercent.coerceIn(0f, 0.94f) * widthPx).roundToInt()
            val yPx = (button.yPercent.coerceIn(0f, 0.92f) * heightPx).roundToInt()
            val isSelected = editMode && selectedButtonId == button.id
            val isPressed = pressedButtons[button.id] == true || activeToggles[button.id] == true

            val shape = when (button.shape) {
                ControlButtonShape.CIRCLE -> CircleShape
                ControlButtonShape.PILL -> RoundedCornerShape(50)
                ControlButtonShape.ROUNDED_RECT -> RoundedCornerShape(14.dp)
            }

            val baseColor = when {
                isSelected -> MaterialTheme.colorScheme.primary
                isPressed -> MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                else -> Color(0xFF0F172A)
            }
            val borderColor = when {
                isSelected -> Color.White
                isPressed -> MaterialTheme.colorScheme.secondary
                else -> Color.White.copy(alpha = 0.45f)
            }

            val interactionModifier = if (editMode) {
                Modifier.pointerInput(button.id, widthPx, heightPx, layout) {
                    detectDragGestures(
                        onDragStart = { selectedButtonId = button.id },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val updatedButtons = layout.buttons.map { item ->
                                if (item.id == button.id) {
                                    item.copy(
                                        xPercent = (item.xPercent + dragAmount.x / widthPx).coerceIn(0f, 0.93f),
                                        yPercent = (item.yPercent + dragAmount.y / heightPx).coerceIn(0f, 0.90f)
                                    )
                                } else {
                                    item
                                }
                            }
                            onLayoutChanged(layout.copy(buttons = updatedButtons))
                        }
                    )
                }
            } else {
                Modifier.pointerInput(button.id, button.actionType, button.keyCode, button.toggleable) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        if (button.toggleable) {
                            val next = !(activeToggles[button.id] ?: false)
                            activeToggles[button.id] = next
                            dispatchControlAction(button, pressed = next, inputRouter = inputRouter)
                            waitForUpOrCancellation()
                        } else {
                            pressedButtons[button.id] = true
                            dispatchControlAction(button, pressed = true, inputRouter = inputRouter)
                            waitForUpOrCancellation()
                            pressedButtons[button.id] = false
                            dispatchControlAction(button, pressed = false, inputRouter = inputRouter)
                        }
                    }
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .offset { IntOffset(xPx, yPx) }
                    .size(width = button.widthDp.dp, height = button.heightDp.dp)
                    .alpha(if (editMode) button.opacity.coerceAtLeast(0.45f) else button.opacity)
                    .clip(shape)
                    .background(baseColor)
                    .border(width = if (isSelected) 2.dp else 1.dp, color = borderColor, shape = shape)
                    .then(interactionModifier)
            ) {
                Text(
                    text = button.label,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }

        // Virtual Mouse Pointer (shown when Mouse Emulation mode is active)
        if (!editMode && mouseMode) {
            Icon(
                imageVector = Icons.Rounded.NearMe,
                contentDescription = "Virtual Cursor",
                tint = Color.White,
                modifier = Modifier
                    .offset { IntOffset(cursorPos.first.roundToInt(), cursorPos.second.roundToInt()) }
                    .size(22.dp)
            )
        }

        // FPS Badge
        if (showFpsOverlay && !editMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xAA0B1220))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "$currentFps FPS${if (mouseMode) " • MOUSE" else ""}",
                    color = Color(0xFF38BDF8),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Interactive Layout Editor Toolbar
        if (editMode) {
            val selectedButton = layout.buttons.firstOrNull { it.id == selectedButtonId }
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xEE0F172A)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(12.dp)
                    .fillMaxWidth(0.92f)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = selectedButton?.let { "Editing: ${it.label}" } ?: "Drag any button to reposition",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(onClick = {
                                val newBtn = ControlButtonConfig(
                                    id = "custom_${UUID.randomUUID().toString().take(6)}",
                                    label = "KEY",
                                    actionType = ControlActionType.KEY,
                                    keyCode = GlfwKeys.KEY_F,
                                    xPercent = 0.48f,
                                    yPercent = 0.45f
                                )
                                onLayoutChanged(layout.copy(buttons = layout.buttons + newBtn))
                                selectedButtonId = newBtn.id
                            }) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add")
                            }
                            OutlinedButton(onClick = onExportJson) {
                                Text("Export JSON")
                            }
                            Button(onClick = onExitEditMode) {
                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Done")
                            }
                        }
                    }

                    if (selectedButton != null) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Size: ${selectedButton.widthDp.roundToInt()}dp", color = Color.LightGray, fontSize = 11.sp)
                                Slider(
                                    value = selectedButton.widthDp,
                                    onValueChange = { size ->
                                        onLayoutChanged(
                                            layout.copy(
                                                buttons = layout.buttons.map {
                                                    if (it.id == selectedButton.id) it.copy(widthDp = size, heightDp = size) else it
                                                }
                                            )
                                        )
                                    },
                                    valueRange = 36f..96f
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Opacity: ${(selectedButton.opacity * 100).roundToInt()}%", color = Color.LightGray, fontSize = 11.sp)
                                Slider(
                                    value = selectedButton.opacity,
                                    onValueChange = { alpha ->
                                        onLayoutChanged(
                                            layout.copy(
                                                buttons = layout.buttons.map {
                                                    if (it.id == selectedButton.id) it.copy(opacity = alpha) else it
                                                }
                                            )
                                        )
                                    },
                                    valueRange = 0.2f..1.0f
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Toggle", color = Color.LightGray, fontSize = 11.sp)
                                Spacer(Modifier.width(4.dp))
                                Switch(
                                    checked = selectedButton.toggleable,
                                    onCheckedChange = { toggle ->
                                        onLayoutChanged(
                                            layout.copy(
                                                buttons = layout.buttons.map {
                                                    if (it.id == selectedButton.id) it.copy(toggleable = toggle) else it
                                                }
                                            )
                                        )
                                    }
                                )
                            }
                            IconButton(onClick = {
                                onLayoutChanged(layout.copy(buttons = layout.buttons.filterNot { it.id == selectedButton.id }))
                                selectedButtonId = null
                            }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete Button", tint = Color(0xFFFB7185))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun dispatchControlAction(
    button: ControlButtonConfig,
    pressed: Boolean,
    inputRouter: InputRouter
) {
    when (button.actionType) {
        ControlActionType.KEY -> inputRouter.sendKey(button.keyCode, pressed)
        ControlActionType.MOUSE_BUTTON -> inputRouter.sendMouseButton(button.keyCode, pressed)
        ControlActionType.SCROLL_UP -> if (pressed) inputRouter.sendScroll(1.0)
        ControlActionType.SCROLL_DOWN -> if (pressed) inputRouter.sendScroll(-1.0)
        ControlActionType.TOGGLE_MOUSE_MODE -> inputRouter.setMouseMode(pressed)
        ControlActionType.OPEN_KEYBOARD -> if (pressed) inputRouter.sendKey(GlfwKeys.KEY_T, true)
    }
}
