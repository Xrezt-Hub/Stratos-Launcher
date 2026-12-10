package com.stratos.launcher.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URL
import kotlin.math.cos
import kotlin.math.sin

private data class Vec3(val x: Float, val y: Float, val z: Float)

private data class BoxPart(
    val cx: Float,
    val cy: Float,
    val cz: Float,
    val w: Float,
    val h: Float,
    val d: Float,
    val baseColor: Color
)

private data class ProjectedFace(
    val points: List<Offset>,
    val depth: Float,
    val color: Color
)

/**
 * Interactive 3D-projected Minecraft avatar preview (drag horizontally/vertically to orbit).
 * Samples colors from the logged-in player's skin texture when available.
 */
@Composable
fun Skin3DPreview(
    username: String,
    skinUrl: String?,
    slimArms: Boolean,
    hasCape: Boolean,
    modifier: Modifier = Modifier
) {
    var yawDeg by remember { mutableFloatStateOf(-24f) }
    var pitchDeg by remember { mutableFloatStateOf(10f) }
    var palette by remember(skinUrl) { mutableStateOf(DefaultPalette) }

    LaunchedEffect(skinUrl) {
        if (!skinUrl.isNullOrBlank()) {
            palette = withContext(Dispatchers.IO) {
                runCatching {
                    val bmp = URL(skinUrl).openStream().use { BitmapFactory.decodeStream(it) }
                    if (bmp != null) extractSkinPalette(bmp) else DefaultPalette
                }.getOrDefault(DefaultPalette)
            }
        } else {
            palette = DefaultPalette
        }
    }

    val accent = MaterialTheme.colorScheme.primary

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF132038), Color(0xFF0B1220))
                )
            )
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    yawDeg = (yawDeg + dragAmount.x * 0.65f) % 360f
                    pitchDeg = (pitchDeg + dragAmount.y * 0.35f).coerceIn(-35f, 45f)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val scale = minOf(size.width, size.height) / 42f
            val center = Offset(size.width / 2f, size.height * 0.52f)
            val armWidth = if (slimArms) 3f else 4f
            val armOffset = 4f + armWidth / 2f

            val parts = buildList {
                // Head (8x8x8)
                add(BoxPart(0f, -12f, 0f, 8f, 8f, 8f, palette.head))
                // Torso (8x12x4)
                add(BoxPart(0f, -2f, 0f, 8f, 12f, 4f, palette.torso))
                // Left & Right Arms
                add(BoxPart(-armOffset, -2f, 0f, armWidth, 12f, 4f, palette.arms))
                add(BoxPart(armOffset, -2f, 0f, armWidth, 12f, 4f, palette.arms))
                // Left & Right Legs
                add(BoxPart(-2f, 10f, 0f, 4f, 12f, 4f, palette.legs))
                add(BoxPart(2f, 10f, 0f, 4f, 12f, 4f, palette.legs))
                if (hasCape) {
                    add(BoxPart(0f, 0f, -3.2f, 9f, 15f, 1f, accent))
                }
            }

            // Ground glow ellipse
            drawCircle(
                color = accent.copy(alpha = 0.14f),
                radius = scale * 9f,
                center = Offset(center.x, center.y + scale * 16.5f)
            )

            drawProjectedCharacter(
                parts = parts,
                yawRad = Math.toRadians(yawDeg.toDouble()).toFloat(),
                pitchRad = Math.toRadians(pitchDeg.toDouble()).toFloat(),
                scale = scale,
                center = center
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = username,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "Drag to rotate 3D preview",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF94A3B8)
            )
        }
    }
}

private data class SkinPalette(
    val head: Color,
    val torso: Color,
    val arms: Color,
    val legs: Color
)

private val DefaultPalette = SkinPalette(
    head = Color(0xFFD4A373),
    torso = Color(0xFF0EA5E9),
    arms = Color(0xFF38BDF8),
    legs = Color(0xFF334155)
)

private fun extractSkinPalette(bitmap: Bitmap): SkinPalette {
    fun sample(x: Int, y: Int, fallback: Color): Color {
        if (x !in 0 until bitmap.width || y !in 0 until bitmap.height) return fallback
        val px = bitmap.getPixel(x, y)
        return if ((px ushr 24) < 32) fallback else Color(px)
    }
    return SkinPalette(
        head = sample(11, 11, DefaultPalette.head),
        torso = sample(23, 24, DefaultPalette.torso),
        arms = sample(45, 24, DefaultPalette.arms),
        legs = sample(6, 24, DefaultPalette.legs)
    )
}

private fun DrawScope.drawProjectedCharacter(
    parts: List<BoxPart>,
    yawRad: Float,
    pitchRad: Float,
    scale: Float,
    center: Offset
) {
    val cosY = cos(yawRad)
    val sinY = sin(yawRad)
    val cosP = cos(pitchRad)
    val sinP = sin(pitchRad)

    fun transform(v: Vec3): Vec3 {
        val x1 = v.x * cosY - v.z * sinY
        val z1 = v.x * sinY + v.z * cosY
        val y2 = v.y * cosP - z1 * sinP
        val z2 = v.y * sinP + z1 * cosP
        return Vec3(x1, y2, z2)
    }

    fun project(v: Vec3): Offset {
        val perspective = 75f / (75f - v.z)
        return Offset(
            x = center.x + v.x * scale * perspective,
            y = center.y + v.y * scale * perspective
        )
    }

    val faces = mutableListOf<ProjectedFace>()
    val faceDefs = listOf(
        Triple(intArrayOf(0, 1, 2, 3), 1.0f, "front"),
        Triple(intArrayOf(5, 4, 7, 6), 0.72f, "back"),
        Triple(intArrayOf(4, 0, 3, 7), 0.84f, "left"),
        Triple(intArrayOf(1, 5, 6, 2), 0.88f, "right"),
        Triple(intArrayOf(4, 5, 1, 0), 1.12f, "top"),
        Triple(intArrayOf(3, 2, 6, 7), 0.62f, "bottom")
    )

    for (part in parts) {
        val hw = part.w / 2f
        val hh = part.h / 2f
        val hd = part.d / 2f
        val verts = arrayOf(
            Vec3(part.cx - hw, part.cy - hh, part.cz + hd),
            Vec3(part.cx + hw, part.cy - hh, part.cz + hd),
            Vec3(part.cx + hw, part.cy + hh, part.cz + hd),
            Vec3(part.cx - hw, part.cy + hh, part.cz + hd),
            Vec3(part.cx - hw, part.cy - hh, part.cz - hd),
            Vec3(part.cx + hw, part.cy - hh, part.cz - hd),
            Vec3(part.cx + hw, part.cy + hh, part.cz - hd),
            Vec3(part.cx - hw, part.cy + hh, part.cz - hd)
        ).map(::transform)

        for ((indices, shade, _) in faceDefs) {
            val pts3 = indices.map { verts[it] }
            val avgDepth = pts3.map { it.z }.average().toFloat()
            val shaded = Color(
                red = (part.baseColor.red * shade).coerceIn(0f, 1f),
                green = (part.baseColor.green * shade).coerceIn(0f, 1f),
                blue = (part.baseColor.blue * shade).coerceIn(0f, 1f),
                alpha = 1f
            )
            faces += ProjectedFace(
                points = pts3.map(::project),
                depth = avgDepth,
                color = shaded
            )
        }
    }

    faces.sortedBy { it.depth }.forEach { face ->
        val path = Path().apply {
            moveTo(face.points[0].x, face.points[0].y)
            for (i in 1 until face.points.size) {
                lineTo(face.points[i].x, face.points[i].y)
            }
            close()
        }
        drawPath(path = path, color = face.color)
        drawPath(path = path, color = Color(0x33000000), style = Stroke(width = 1.1f))
    }
}
