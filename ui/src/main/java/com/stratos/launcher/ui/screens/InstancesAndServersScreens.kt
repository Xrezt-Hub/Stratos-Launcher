package com.stratos.launcher.ui.screens

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stratos.launcher.core.model.InstanceProfile
import com.stratos.launcher.core.model.ModLoaderType
import com.stratos.launcher.core.model.SavedServer
import com.stratos.launcher.core.model.ServerPingResult
import com.stratos.launcher.downloader.mojang.VersionSummary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InstancesScreen(
    instances: List<InstanceProfile>,
    selectedInstanceId: String?,
    availableVersions: List<VersionSummary>,
    onSelect: (String) -> Unit,
    onCreate: (name: String, version: String, loader: ModLoaderType) -> Unit,
    onInstall: (String) -> Unit,
    onPlay: (InstanceProfile) -> Unit,
    onDelete: (String) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Instances", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Isolated game directories with per-profile mod loaders",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(onClick = { showCreateDialog = true }, shape = RoundedCornerShape(14.dp)) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("New Instance")
            }
        }

        if (instances.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("No instances yet", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Create your first Vanilla, Fabric, Quilt, Forge, or NeoForge profile (e.g., 1.21.4 or 1.20.4).",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = { showCreateDialog = true }) { Text("Create Instance") }
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(instances, key = { it.id }) { profile ->
                    val isSelected = profile.id == selectedInstanceId
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(profile.name, style = MaterialTheme.typography.titleLarge)
                                    if (isSelected) {
                                        Icon(
                                            Icons.Rounded.CheckCircle,
                                            contentDescription = "Selected",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Text(
                                    "MC ${profile.minecraftVersion} • ${profile.modLoader.displayName}${profile.modLoaderVersion?.let { " $it" }.orEmpty()}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    if (profile.isInstalled) "Installed • Folder: ${profile.gameDirName}" else "Not installed yet",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (profile.isInstalled) Color(0xFF34D399) else Color(0xFFFBBF24)
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (!isSelected) {
                                    OutlinedButton(onClick = { onSelect(profile.id) }) { Text("Select") }
                                }
                                if (profile.isInstalled) {
                                    Button(onClick = { onPlay(profile) }) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                        Text("Play")
                                    }
                                } else {
                                    Button(onClick = { onInstall(profile.id) }) {
                                        Icon(Icons.Rounded.Download, contentDescription = null)
                                        Text("Install")
                                    }
                                }
                                IconButton(onClick = { onDelete(profile.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        val defaultVersion = availableVersions.firstOrNull()?.id ?: "1.21.4"
        var name by remember { mutableStateOf("Survival $defaultVersion") }
        var version by remember { mutableStateOf(defaultVersion) }
        var selectedLoader by remember { mutableStateOf(ModLoaderType.FABRIC) }
        val quickVersions = remember(availableVersions) {
            val fetched = availableVersions.take(6).map { it.id }
            if (fetched.isNotEmpty()) fetched else listOf("1.21.4", "1.21.1", "1.20.4", "1.20.1", "1.19.4", "1.16.5")
        }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Create Instance") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Instance Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = version,
                        onValueChange = { version = it },
                        label = { Text("Minecraft Version") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        quickVersions.forEach { v ->
                            FilterChip(
                                selected = version == v,
                                onClick = { version = v },
                                label = { Text(v) }
                            )
                        }
                    }
                    Text("Mod Loader", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ModLoaderType.entries.forEach { loader ->
                            FilterChip(
                                selected = selectedLoader == loader,
                                onClick = { selectedLoader = loader },
                                label = { Text(loader.displayName) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onCreate(name, version.trim(), selectedLoader)
                    showCreateDialog = false
                }) {
                    Text("Create & Install")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun ServersScreen(
    servers: List<SavedServer>,
    pings: Map<String, ServerPingResult>,
    selectedInstance: InstanceProfile?,
    onPingAll: () -> Unit,
    onUpsertServer: (id: String?, name: String, host: String, port: Int) -> Unit,
    onDeleteServer: (String) -> Unit,
    onQuickJoin: (SavedServer) -> Unit
) {
    var editingServer by remember { mutableStateOf<SavedServer?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Multiplayer Servers", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "One-tap Join launches straight into online-mode servers",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onPingAll, shape = RoundedCornerShape(14.dp)) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Ping All")
                }
                Button(onClick = {
                    editingServer = null
                    showAddDialog = true
                }, shape = RoundedCornerShape(14.dp)) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Add Server")
                }
            }
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(servers, key = { it.id }) { server ->
                val ping = pings[server.id]
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ServerFavicon(faviconBase64 = ping?.faviconBase64)

                        Column(modifier = Modifier.weight(1f)) {
                            Text(server.name, style = MaterialTheme.typography.titleLarge)
                            Text(
                                "${server.host}:${server.port}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = when {
                                    ping == null -> "Pinging..."
                                    ping.online -> ping.motd
                                    else -> ping.error ?: "Offline / unreachable"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (ping?.online == true) {
                                Text(
                                    text = "${ping.playersOnline}/${ping.playersMax} players • ${ping.latencyMs}ms • ${ping.versionName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF34D399),
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(onClick = {
                                editingServer = server
                                showAddDialog = true
                            }) { Text("Edit") }

                            Button(
                                enabled = selectedInstance?.isInstalled == true,
                                onClick = { onQuickJoin(server) }
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                Text("Join")
                            }

                            IconButton(onClick = { onDeleteServer(server.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        val initial = editingServer
        var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
        var host by remember(initial) { mutableStateOf(initial?.host.orEmpty()) }
        var portText by remember(initial) { mutableStateOf((initial?.port ?: 25565).toString()) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text(if (initial == null) "Add Server" else "Edit Server") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Server Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = host,
                        onValueChange = { host = it },
                        label = { Text("Server Address (e.g. mc.hypixel.net)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = portText,
                        onValueChange = { portText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Port") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = host.isNotBlank(),
                    onClick = {
                        onUpsertServer(initial?.id, name, host, portText.toIntOrNull() ?: 25565)
                        showAddDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ServerFavicon(faviconBase64: String?) {
    val bitmap = remember(faviconBase64) {
        if (faviconBase64.isNullOrBlank()) null
        else runCatching {
            val bytes = Base64.decode(faviconBase64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(52.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        if (bitmap != null) {
            Image(bitmap = bitmap, contentDescription = "Server Favicon", modifier = Modifier.fillMaxSize())
        } else {
            Icon(Icons.Rounded.Dns, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
    }
}
