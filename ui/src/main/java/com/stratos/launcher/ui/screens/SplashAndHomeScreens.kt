package com.stratos.launcher.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stratos.launcher.core.model.DownloadProgress
import com.stratos.launcher.core.model.InstanceProfile
import com.stratos.launcher.core.model.MinecraftAccount
import com.stratos.launcher.downloader.mojang.MinecraftNewsEntry
import com.stratos.launcher.runtime.GameSessionState
import com.stratos.launcher.ui.components.Skin3DPreview
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val scale = remember { Animatable(0.75f) }
    val alpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        scale.animateTo(1f, tween(550, easing = FastOutSlowInEasing))
        alpha.animateTo(1f, tween(450))
        delay(650)
        onFinished()
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF0B1220), Color(0xFF17243D))
                )
            )
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .scale(scale.value)
                .alpha(alpha.value)
        ) {
            StratosPrismMark(modifier = Modifier.size(116.dp))
            Spacer(Modifier.height(18.dp))
            Text(
                text = "STRATOS LAUNCHER",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                letterSpacing = 3.sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Minecraft: Java Edition for Android",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF94A3B8)
            )
        }
    }
}

@Composable
fun StratosPrismMark(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val leftFacet = Path().apply {
            moveTo(w * 0.50f, h * 0.14f)
            lineTo(w * 0.16f, h * 0.64f)
            lineTo(w * 0.50f, h * 0.86f)
            close()
        }
        val rightFacet = Path().apply {
            moveTo(w * 0.50f, h * 0.14f)
            lineTo(w * 0.84f, h * 0.64f)
            lineTo(w * 0.50f, h * 0.86f)
            close()
        }
        val crown = Path().apply {
            moveTo(w * 0.50f, h * 0.08f)
            lineTo(w * 0.74f, h * 0.42f)
            lineTo(w * 0.50f, h * 0.54f)
            lineTo(w * 0.26f, h * 0.42f)
            close()
        }
        val core = Path().apply {
            moveTo(w * 0.50f, h * 0.32f)
            lineTo(w * 0.62f, h * 0.48f)
            lineTo(w * 0.50f, h * 0.64f)
            lineTo(w * 0.38f, h * 0.48f)
            close()
        }
        drawCircle(
            color = Color(0x2838BDF8),
            radius = w * 0.46f,
            center = Offset(w / 2f, h / 2f)
        )
        drawPath(leftFacet, Color(0xFF0EA5E9))
        drawPath(rightFacet, Color(0xFF4F46E5))
        drawPath(crown, Color(0xFF38BDF8))
        drawPath(core, Color(0xFFE0F2FE))
    }
}

@Composable
fun HomeScreen(
    isLandscape: Boolean,
    activeAccount: MinecraftAccount?,
    selectedInstance: InstanceProfile?,
    downloadProgress: DownloadProgress?,
    sessionState: GameSessionState,
    news: List<MinecraftNewsEntry>,
    onPlayClick: (InstanceProfile) -> Unit,
    onInstallClick: (InstanceProfile) -> Unit,
    onOpenInstances: () -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenControlsEditor: () -> Unit
) {
    val contentPadding = 16.dp
    if (isLandscape) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1.35f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HeroPlayCard(
                    selectedInstance = selectedInstance,
                    activeAccount = activeAccount,
                    downloadProgress = downloadProgress,
                    sessionState = sessionState,
                    onPlayClick = onPlayClick,
                    onInstallClick = onInstallClick,
                    onOpenInstances = onOpenInstances,
                    onOpenControlsEditor = onOpenControlsEditor
                )
                NewsSection(news = news, modifier = Modifier.weight(1f))
            }
            Column(
                modifier = Modifier
                    .weight(0.85f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Skin3DPreview(
                    username = activeAccount?.username ?: "Not Signed In",
                    skinUrl = activeAccount?.skinUrl,
                    slimArms = activeAccount?.skinModel.equals("SLIM", ignoreCase = true),
                    hasCape = !activeAccount?.capeUrl.isNullOrBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
                OutlinedButton(
                    onClick = onOpenAccounts,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(if (activeAccount == null) "Sign In with Microsoft" else "Manage Account & Skin")
                }
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                HeroPlayCard(
                    selectedInstance = selectedInstance,
                    activeAccount = activeAccount,
                    downloadProgress = downloadProgress,
                    sessionState = sessionState,
                    onPlayClick = onPlayClick,
                    onInstallClick = onInstallClick,
                    onOpenInstances = onOpenInstances,
                    onOpenControlsEditor = onOpenControlsEditor
                )
            }
            item {
                Skin3DPreview(
                    username = activeAccount?.username ?: "Not Signed In",
                    skinUrl = activeAccount?.skinUrl,
                    slimArms = activeAccount?.skinModel.equals("SLIM", ignoreCase = true),
                    hasCape = !activeAccount?.capeUrl.isNullOrBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(230.dp)
                )
            }
            item {
                Text("Minecraft Java Patch Notes", style = MaterialTheme.typography.titleLarge)
            }
            items(news) { entry ->
                NewsCard(entry)
            }
        }
    }
}

@Composable
private fun HeroPlayCard(
    selectedInstance: InstanceProfile?,
    activeAccount: MinecraftAccount?,
    downloadProgress: DownloadProgress?,
    sessionState: GameSessionState,
    onPlayClick: (InstanceProfile) -> Unit,
    onInstallClick: (InstanceProfile) -> Unit,
    onOpenInstances: () -> Unit,
    onOpenControlsEditor: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = selectedInstance?.name ?: "No Instance Selected",
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (selectedInstance != null) {
                            "Minecraft ${selectedInstance.minecraftVersion} • ${selectedInstance.modLoader.displayName}"
                        } else {
                            "Create a Minecraft 1.20.x / 1.21.x profile to get started"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(onClick = onOpenInstances, shape = RoundedCornerShape(12.dp)) {
                    Text("Switch")
                }
            }

            if (downloadProgress != null && !downloadProgress.isFinished) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "${downloadProgress.phase} (${downloadProgress.completedFiles}/${downloadProgress.totalFiles})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    LinearProgressIndicator(
                        progress = { downloadProgress.fraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                    )
                }
            }

            if (sessionState is GameSessionState.Preparing || sessionState is GameSessionState.Running) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = when (sessionState) {
                            is GameSessionState.Preparing -> sessionState.stage
                            is GameSessionState.Running -> "Running ${sessionState.instanceName} (Java ${sessionState.javaMajor}, ${sessionState.renderer})"
                            else -> ""
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        when {
                            selectedInstance == null -> onOpenInstances()
                            !selectedInstance.isInstalled -> onInstallClick(selectedInstance)
                            else -> onPlayClick(selectedInstance)
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Icon(
                        imageVector = if (selectedInstance?.isInstalled == true) Icons.Rounded.PlayArrow else Icons.Rounded.Download,
                        contentDescription = null
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = when {
                            selectedInstance == null -> "CREATE INSTANCE"
                            !selectedInstance.isInstalled -> "INSTALL ${selectedInstance.minecraftVersion}"
                            activeAccount?.isDemoOnly == true -> "PLAY DEMO"
                            else -> "PLAY"
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                }

                OutlinedButton(
                    onClick = onOpenControlsEditor,
                    modifier = Modifier.height(54.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = "Controls")
                }
            }
        }
    }
}

@Composable
private fun NewsSection(news: List<MinecraftNewsEntry>, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Release Notes & News", style = MaterialTheme.typography.titleMedium)
        if (news.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(
                    text = "Connect to the internet to load official Mojang Java Edition patch notes.",
                    modifier = Modifier.padding(14.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(news) { entry -> NewsCard(entry) }
            }
        }
    }
}

@Composable
private fun NewsCard(entry: MinecraftNewsEntry) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(entry.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (entry.date.isNotBlank()) {
                Text(entry.date.take(10), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
            if (entry.text.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    entry.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
