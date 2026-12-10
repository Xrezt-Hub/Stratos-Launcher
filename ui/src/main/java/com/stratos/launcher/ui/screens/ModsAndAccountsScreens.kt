package com.stratos.launcher.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.stratos.launcher.auth.model.DeviceCodeResponse
import com.stratos.launcher.auth.model.MinecraftCape
import com.stratos.launcher.core.model.InstanceProfile
import com.stratos.launcher.core.model.MinecraftAccount
import com.stratos.launcher.downloader.mods.ContentCategory
import com.stratos.launcher.downloader.mods.ContentProvider
import com.stratos.launcher.downloader.mods.InstalledContentItem
import com.stratos.launcher.downloader.mods.RemoteContentItem
import com.stratos.launcher.ui.components.Skin3DPreview
import java.io.File

@Composable
fun ModsBrowserScreen(
    selectedInstance: InstanceProfile?,
    remoteResults: List<RemoteContentItem>,
    installedItems: List<InstalledContentItem>,
    isBusy: Boolean,
    onSearch: (query: String, provider: ContentProvider, category: ContentCategory) -> Unit,
    onRefreshInstalled: (ContentCategory) -> Unit,
    onInstallItem: (RemoteContentItem) -> Unit,
    onToggleInstalled: (InstalledContentItem) -> Unit,
    onDeleteInstalled: (InstalledContentItem) -> Unit,
    onUpdateAllMods: () -> Unit
) {
    var tabIndex by remember { mutableIntStateOf(0) }
    var provider by remember { mutableStateOf(ContentProvider.MODRINTH) }
    var category by remember { mutableStateOf(ContentCategory.MOD) }
    var query by remember { mutableStateOf("") }

    LaunchedEffect(tabIndex, category, selectedInstance?.id) {
        if (tabIndex == 1) {
            onRefreshInstalled(category)
        } else if (remoteResults.isEmpty()) {
            onSearch(query, provider, category)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Mods, Resource Packs & Shaders", style = MaterialTheme.typography.headlineMedium)
                Text(
                    selectedInstance?.let { "Target: ${it.name} (${it.minecraftVersion} • ${it.modLoader.displayName})" }
                        ?: "Select an instance to install content",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (tabIndex == 1 && category == ContentCategory.MOD) {
                OutlinedButton(onClick = onUpdateAllMods, enabled = !isBusy) {
                    Icon(Icons.Rounded.Update, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Update All")
                }
            }
        }

        TabRow(selectedTabIndex = tabIndex) {
            Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("Browse") })
            Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("Installed (${installedItems.size})") })
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            ContentCategory.entries.forEach { cat ->
                FilterChip(
                    selected = category == cat,
                    onClick = {
                        category = cat
                        if (tabIndex == 0) onSearch(query, provider, cat) else onRefreshInstalled(cat)
                    },
                    label = { Text(cat.displayName) }
                )
            }
            Spacer(Modifier.weight(1f))
            if (tabIndex == 0) {
                ContentProvider.entries.forEach { prov ->
                    FilterChip(
                        selected = provider == prov,
                        onClick = {
                            provider = prov
                            onSearch(query, prov, category)
                        },
                        label = { Text(prov.displayName) }
                    )
                }
            }
        }

        if (tabIndex == 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search ${provider.displayName} ${category.displayName.lowercase()}...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = { onSearch(query, provider, category) }, enabled = !isBusy) {
                    Icon(Icons.Rounded.Search, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Search")
                }
            }

            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(remoteResults, key = { "${it.provider}:${it.id}" }) { item ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AsyncImage(
                                model = item.iconUrl,
                                contentDescription = item.title,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    item.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "By ${item.author} • ${item.downloads} downloads",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Button(
                                enabled = !isBusy && selectedInstance != null,
                                onClick = { onInstallItem(item) }
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Install")
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(installedItems, key = { it.file.absolutePath }) { item ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.displayName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${item.sizeBytes / 1024} KB • ${if (item.enabled) "Enabled" else "Disabled"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (item.enabled) Color(0xFF34D399) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Switch(
                                    checked = item.enabled,
                                    onCheckedChange = { onToggleInstalled(item) }
                                )
                                IconButton(onClick = { onDeleteInstalled(item) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AccountsScreen(
    accounts: List<MinecraftAccount>,
    activeAccount: MinecraftAccount?,
    deviceCode: DeviceCodeResponse?,
    capes: List<MinecraftCape>,
    isBusy: Boolean,
    onStartMicrosoftLogin: () -> Unit,
    onCancelMicrosoftLogin: () -> Unit,
    onActivateDemo: () -> Unit,
    onSelectAccount: (String) -> Unit,
    onRemoveAccount: (String) -> Unit,
    onUploadSkin: (File, Boolean) -> Unit,
    onSelectCape: (String?) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var slimModel by remember { mutableStateOf(activeAccount?.skinModel.equals("SLIM", ignoreCase = true)) }

    val skinPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val temp = File(context.cacheDir, "upload_skin.png")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    temp.outputStream().use { output -> input.copyTo(output) }
                }
                onUploadSkin(temp, slimModel)
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Microsoft & Minecraft Accounts", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Official Microsoft OAuth → Xbox Live → XSTS → Minecraft Services",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onActivateDemo) { Text("Official Demo") }
                    Button(onClick = onStartMicrosoftLogin, enabled = !isBusy) {
                        Icon(Icons.Rounded.AccountCircle, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Sign In with Microsoft")
                    }
                }
            }
        }

        if (deviceCode != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Complete Microsoft Sign-In", style = MaterialTheme.typography.titleLarge)
                        Text("1. Copy the code below and open ${deviceCode.verificationUri}")
                        Text(
                            text = deviceCode.userCode,
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                clipboard.setText(AnnotatedString(deviceCode.userCode))
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(deviceCode.verificationUri))
                                context.startActivity(intent)
                            }) {
                                Icon(Icons.Rounded.OpenInBrowser, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Copy Code & Open Browser")
                            }
                            OutlinedButton(onClick = {
                                clipboard.setText(AnnotatedString(deviceCode.userCode))
                            }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Copy")
                            }
                            OutlinedButton(onClick = onCancelMicrosoftLogin) { Text("Cancel") }
                        }
                    }
                }
            }
        }

        if (activeAccount != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Skin3DPreview(
                            username = activeAccount.username,
                            skinUrl = activeAccount.skinUrl,
                            slimArms = slimModel,
                            hasCape = !activeAccount.capeUrl.isNullOrBlank(),
                            modifier = Modifier
                                .width(170.dp)
                                .height(210.dp)
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Skin & Cape Studio", style = MaterialTheme.typography.titleLarge)
                            Text(
                                if (activeAccount.ownsGame) "Verified Java Edition Ownership — Online Multiplayer Ready"
                                else "Official Demo Account (Online servers require Java Edition ownership)",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (activeAccount.ownsGame) Color(0xFF34D399) else Color(0xFFFBBF24)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = !slimModel, onClick = { slimModel = false }, label = { Text("Classic (Steve)") })
                                FilterChip(selected = slimModel, onClick = { slimModel = true }, label = { Text("Slim (Alex)") })
                            }
                            Button(
                                enabled = activeAccount.ownsGame && !isBusy,
                                onClick = { skinPicker.launch("image/png") }
                            ) {
                                Icon(Icons.Rounded.Upload, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Upload Skin PNG")
                            }
                            if (capes.isNotEmpty()) {
                                Text("Owned Capes", style = MaterialTheme.typography.labelMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(
                                        selected = activeAccount.activeCapeId == null,
                                        onClick = { onSelectCape(null) },
                                        label = { Text("None") }
                                    )
                                    capes.forEach { cape ->
                                        FilterChip(
                                            selected = activeAccount.activeCapeId == cape.id,
                                            onClick = { onSelectCape(cape.id) },
                                            label = { Text(cape.alias.ifBlank { "Cape" }) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        items(accounts, key = { it.uuid }) { account ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(account.username, style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (account.ownsGame) "Microsoft Account (Java Edition)" else "Official Demo Mode",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!account.isActive) {
                            OutlinedButton(onClick = { onSelectAccount(account.uuid) }) { Text("Use") }
                        } else {
                            Text("Active", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                        IconButton(onClick = { onRemoveAccount(account.uuid) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Remove", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}
