package com.stratos.launcher.ui

import android.content.res.Configuration
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.stratos.launcher.ui.screens.AccountsScreen
import com.stratos.launcher.ui.screens.HomeScreen
import com.stratos.launcher.ui.screens.InstancesScreen
import com.stratos.launcher.ui.screens.LogsScreen
import com.stratos.launcher.ui.screens.ModsBrowserScreen
import com.stratos.launcher.ui.screens.ServersScreen
import com.stratos.launcher.ui.screens.SettingsScreen
import com.stratos.launcher.ui.screens.SplashScreen
import com.stratos.launcher.ui.screens.StratosPrismMark
import com.stratos.launcher.ui.theme.StratosTheme
import com.stratos.launcher.ui.viewmodel.StratosViewModel

enum class StratosTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    INSTANCES("Instances", Icons.Rounded.FolderCopy),
    SERVERS("Servers", Icons.Rounded.Dns),
    MODS("Mods", Icons.Rounded.Extension),
    ACCOUNTS("Accounts", Icons.Rounded.AccountCircle),
    SETTINGS("Settings", Icons.Rounded.Settings),
    LOGS("Logs", Icons.Rounded.Terminal)
}

@Composable
fun StratosAppRoot(
    onLaunchGame: (instanceId: String, serverId: String?, openControlsEditor: Boolean) -> Unit,
    viewModel: StratosViewModel = hiltViewModel()
) {
    val settings by viewModel.settings.collectAsState()
    val instances by viewModel.instances.collectAsState()
    val servers by viewModel.servers.collectAsState()
    val serverPings by viewModel.serverPings.collectAsState()
    val accounts by viewModel.accounts.collectAsState()
    val activeAccount by viewModel.activeAccount.collectAsState()
    val downloadProgress by viewModel.downloadProgress.collectAsState()
    val sessionState by viewModel.gameSessionState.collectAsState()
    val news by viewModel.news.collectAsState()
    val mcVersions by viewModel.mcVersions.collectAsState()
    val deviceCode by viewModel.deviceCodeSession.collectAsState()
    val capes by viewModel.availableCapes.collectAsState()
    val modResults by viewModel.modResults.collectAsState()
    val installedContent by viewModel.installedContent.collectAsState()
    val installedJavaMajors by viewModel.installedJavaMajors.collectAsState()
    val logEntries by viewModel.logEntries.collectAsState()
    val lastCrash by viewModel.lastCrash.collectAsState()
    val statusBanner by viewModel.statusBanner.collectAsState()
    val isBusy by viewModel.isBusy.collectAsState()

    var showSplash by remember { mutableStateOf(true) }
    var currentTab by remember { mutableStateOf(StratosTab.HOME) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusBanner) {
        val message = statusBanner
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearStatusBanner()
        }
    }

    val selectedInstance = remember(instances, settings.selectedInstanceId) {
        instances.firstOrNull { it.id == settings.selectedInstanceId } ?: instances.firstOrNull()
    }

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    StratosTheme(
        darkTheme = settings.darkTheme,
        accentPreset = settings.accentPreset
    ) {
        if (showSplash) {
            SplashScreen(onFinished = { showSplash = false })
        } else {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!isLandscape) {
                        NavigationBar {
                            StratosTab.entries.forEach { tab ->
                                NavigationBarItem(
                                    selected = currentTab == tab,
                                    onClick = { currentTab = tab },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) }
                                )
                            }
                        }
                    }
                }
            ) { paddingValues ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                ) {
                    if (isLandscape) {
                        NavigationRail(
                            header = {
                                StratosPrismMark(
                                    modifier = Modifier
                                        .padding(vertical = 8.dp)
                                        .size(34.dp)
                                )
                            }
                        ) {
                            StratosTab.entries.forEach { tab ->
                                NavigationRailItem(
                                    selected = currentTab == tab,
                                    onClick = { currentTab = tab },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) }
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        AnimatedContent(targetState = currentTab, label = "stratos_tab") { tab ->
                            when (tab) {
                                StratosTab.HOME -> HomeScreen(
                                    isLandscape = isLandscape,
                                    activeAccount = activeAccount,
                                    selectedInstance = selectedInstance,
                                    downloadProgress = downloadProgress,
                                    sessionState = sessionState,
                                    news = news,
                                    onPlayClick = { inst -> onLaunchGame(inst.id, null, false) },
                                    onInstallClick = { inst -> viewModel.installInstance(inst.id) },
                                    onOpenInstances = { currentTab = StratosTab.INSTANCES },
                                    onOpenAccounts = { currentTab = StratosTab.ACCOUNTS },
                                    onOpenControlsEditor = {
                                        val id = selectedInstance?.id ?: "editor_preview"
                                        onLaunchGame(id, null, true)
                                    }
                                )

                                StratosTab.INSTANCES -> InstancesScreen(
                                    instances = instances,
                                    selectedInstanceId = selectedInstance?.id,
                                    availableVersions = mcVersions,
                                    onSelect = viewModel::selectInstance,
                                    onCreate = { name, ver, loader -> viewModel.createInstance(name, ver, loader) },
                                    onInstall = viewModel::installInstance,
                                    onPlay = { inst -> onLaunchGame(inst.id, null, false) },
                                    onDelete = viewModel::deleteInstance
                                )

                                StratosTab.SERVERS -> ServersScreen(
                                    servers = servers,
                                    pings = serverPings,
                                    selectedInstance = selectedInstance,
                                    onPingAll = viewModel::pingAllServers,
                                    onUpsertServer = { id, name, host, port ->
                                        viewModel.upsertServer(id, name, host, port, selectedInstance?.id)
                                    },
                                    onDeleteServer = viewModel::deleteServer,
                                    onQuickJoin = { srv ->
                                        val instId = srv.preferredInstanceId ?: selectedInstance?.id
                                        if (instId != null) onLaunchGame(instId, srv.id, false)
                                    }
                                )

                                StratosTab.MODS -> ModsBrowserScreen(
                                    selectedInstance = selectedInstance,
                                    remoteResults = modResults,
                                    installedItems = installedContent,
                                    isBusy = isBusy,
                                    onSearch = viewModel::searchContent,
                                    onRefreshInstalled = viewModel::refreshInstalledContent,
                                    onInstallItem = viewModel::installContentItem,
                                    onToggleInstalled = viewModel::toggleInstalledItem,
                                    onDeleteInstalled = viewModel::deleteInstalledItem,
                                    onUpdateAllMods = viewModel::updateAllMods
                                )

                                StratosTab.ACCOUNTS -> AccountsScreen(
                                    accounts = accounts,
                                    activeAccount = activeAccount,
                                    deviceCode = deviceCode,
                                    capes = capes,
                                    isBusy = isBusy,
                                    onStartMicrosoftLogin = viewModel::startMicrosoftLogin,
                                    onCancelMicrosoftLogin = viewModel::cancelMicrosoftLogin,
                                    onActivateDemo = viewModel::activateOfficialDemo,
                                    onSelectAccount = viewModel::selectAccount,
                                    onRemoveAccount = viewModel::removeAccount,
                                    onUploadSkin = viewModel::uploadSkin,
                                    onSelectCape = viewModel::selectCape
                                )

                                StratosTab.SETTINGS -> SettingsScreen(
                                    settings = settings,
                                    hardware = viewModel.hardwareInfo,
                                    installedJavaMajors = installedJavaMajors,
                                    isBusy = isBusy,
                                    onRamChange = viewModel::updateRam,
                                    onJvmArgsChange = viewModel::updateJvmArgs,
                                    onRendererChange = viewModel::updateRenderer,
                                    onJavaOptionChange = viewModel::updateJavaVersion,
                                    onInstallJavaMajor = viewModel::installJavaRuntime,
                                    onResolutionScaleChange = viewModel::updateResolutionScale,
                                    onFpsToggle = viewModel::updateFpsOverlay,
                                    onGyroToggle = viewModel::updateGyroEnabled,
                                    onGyroSensitivityChange = viewModel::updateGyroSensitivity,
                                    onMouseSpeedChange = viewModel::updateMouseSpeed,
                                    onAccentChange = viewModel::updateAccentPreset,
                                    onDarkThemeToggle = viewModel::updateDarkTheme,
                                    onCurseForgeKeyChange = viewModel::updateCurseForgeKey,
                                    onImportControlJson = viewModel::importControlLayoutJson
                                )

                                StratosTab.LOGS -> LogsScreen(
                                    entries = logEntries,
                                    lastCrash = lastCrash,
                                    onClearLogs = viewModel::clearLogs,
                                    onExportLogsText = viewModel::exportLogsText
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
