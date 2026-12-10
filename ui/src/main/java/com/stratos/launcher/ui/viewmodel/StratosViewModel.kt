package com.stratos.launcher.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stratos.launcher.auth.AccountRepository
import com.stratos.launcher.auth.model.AuthResult
import com.stratos.launcher.auth.model.DeviceCodeResponse
import com.stratos.launcher.auth.model.MinecraftCape
import com.stratos.launcher.controls.ControlLayoutRepository
import com.stratos.launcher.controls.model.ControlLayout
import com.stratos.launcher.core.db.InstanceDao
import com.stratos.launcher.core.db.InstanceEntity
import com.stratos.launcher.core.db.ServerDao
import com.stratos.launcher.core.db.ServerEntity
import com.stratos.launcher.core.logging.LogBuffer
import com.stratos.launcher.core.model.AccentColorPreset
import com.stratos.launcher.core.model.CrashReport
import com.stratos.launcher.core.model.DownloadProgress
import com.stratos.launcher.core.model.InstanceProfile
import com.stratos.launcher.core.model.JavaVersionOption
import com.stratos.launcher.core.model.LauncherSettings
import com.stratos.launcher.core.model.LogEntry
import com.stratos.launcher.core.model.MinecraftAccount
import com.stratos.launcher.core.model.ModLoaderType
import com.stratos.launcher.core.model.RendererType
import com.stratos.launcher.core.model.SavedServer
import com.stratos.launcher.core.model.ServerPingResult
import com.stratos.launcher.core.settings.SettingsRepository
import com.stratos.launcher.core.util.DeviceCapabilities
import com.stratos.launcher.core.util.DeviceHardwareInfo
import com.stratos.launcher.downloader.modloader.ModLoaderInstaller
import com.stratos.launcher.downloader.mods.ContentCategory
import com.stratos.launcher.downloader.mods.ContentProvider
import com.stratos.launcher.downloader.mods.InstalledContentItem
import com.stratos.launcher.downloader.mods.ModContentRepository
import com.stratos.launcher.downloader.mods.RemoteContentItem
import com.stratos.launcher.downloader.mojang.MinecraftNewsEntry
import com.stratos.launcher.downloader.mojang.MojangInstaller
import com.stratos.launcher.downloader.mojang.VersionSummary
import com.stratos.launcher.downloader.server.ServerPinger
import com.stratos.launcher.downloader.worker.InstanceDownloadWorker
import com.stratos.launcher.runtime.GameLaunchService
import com.stratos.launcher.runtime.GameSessionState
import com.stratos.launcher.runtime.JavaRuntimeManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class StratosViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val instanceDao: InstanceDao,
    private val serverDao: ServerDao,
    private val accountRepository: AccountRepository,
    private val settingsRepository: SettingsRepository,
    private val mojangInstaller: MojangInstaller,
    private val modLoaderInstaller: ModLoaderInstaller,
    private val modContentRepository: ModContentRepository,
    private val serverPinger: ServerPinger,
    private val runtimeManager: JavaRuntimeManager,
    private val controlLayoutRepository: ControlLayoutRepository,
    private val deviceCapabilities: DeviceCapabilities,
    private val logBuffer: LogBuffer
) : ViewModel() {

    val hardwareInfo: DeviceHardwareInfo = deviceCapabilities.inspect()

    val settings: StateFlow<LauncherSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, LauncherSettings(allocatedRamMb = hardwareInfo.recommendedRamMb))

    val instances: StateFlow<List<InstanceProfile>> = instanceDao.observeAll()
        .map { list -> list.map { it.toDomain() } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val servers: StateFlow<List<SavedServer>> = serverDao.observeAll()
        .map { list -> list.map { it.toDomain() } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val accounts: StateFlow<List<MinecraftAccount>> = accountRepository.accountsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val activeAccount: StateFlow<MinecraftAccount?> = accountRepository.activeAccountFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val controlLayouts: StateFlow<List<ControlLayout>> = controlLayoutRepository.layoutsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val downloadProgress: StateFlow<DownloadProgress?> = mojangInstaller.progress
    val gameSessionState: StateFlow<GameSessionState> = GameLaunchService.sessionState
    val logEntries: StateFlow<List<LogEntry>> = logBuffer.entries
    val lastCrash: StateFlow<CrashReport?> = logBuffer.lastCrash

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _mcVersions = MutableStateFlow<List<VersionSummary>>(emptyList())
    val mcVersions: StateFlow<List<VersionSummary>> = _mcVersions.asStateFlow()

    private val _news = MutableStateFlow<List<MinecraftNewsEntry>>(emptyList())
    val news: StateFlow<List<MinecraftNewsEntry>> = _news.asStateFlow()

    private val _serverPings = MutableStateFlow<Map<String, ServerPingResult>>(emptyMap())
    val serverPings: StateFlow<Map<String, ServerPingResult>> = _serverPings.asStateFlow()

    private val _installedJavaMajors = MutableStateFlow<List<Int>>(emptyList())
    val installedJavaMajors: StateFlow<List<Int>> = _installedJavaMajors.asStateFlow()

    private val _deviceCodeSession = MutableStateFlow<DeviceCodeResponse?>(null)
    val deviceCodeSession: StateFlow<DeviceCodeResponse?> = _deviceCodeSession.asStateFlow()

    private val _availableCapes = MutableStateFlow<List<MinecraftCape>>(emptyList())
    val availableCapes: StateFlow<List<MinecraftCape>> = _availableCapes.asStateFlow()

    private val _modResults = MutableStateFlow<List<RemoteContentItem>>(emptyList())
    val modResults: StateFlow<List<RemoteContentItem>> = _modResults.asStateFlow()

    private val _installedContent = MutableStateFlow<List<InstalledContentItem>>(emptyList())
    val installedContent: StateFlow<List<InstalledContentItem>> = _installedContent.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private var authPollingJob: Job? = null

    init {
        viewModelScope.launch {
            controlLayoutRepository.ensureDefaultsSeeded()
            refreshInstalledRuntimes()
            seedInitialServersIfEmpty()
            loadRemoteManifestAndNews()
        }
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun selectedInstance(): InstanceProfile? {
        val currentId = settings.value.selectedInstanceId
        val list = instances.value
        return list.firstOrNull { it.id == currentId } ?: list.firstOrNull()
    }

    fun selectInstance(instanceId: String) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(selectedInstanceId = instanceId) }
        }
    }

    fun createInstance(
        name: String,
        mcVersion: String,
        modLoader: ModLoaderType,
        installNow: Boolean = true
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val loaderVersion = if (modLoader != ModLoaderType.VANILLA) {
                    modLoaderInstaller.listLoaderVersions(mcVersion, modLoader).firstOrNull()
                } else {
                    null
                }
                val id = "inst_${UUID.randomUUID().toString().take(8)}"
                val safeDir = name.lowercase().replace(Regex("[^a-z0-9_-]"), "_").ifBlank { id }
                val profile = InstanceProfile(
                    id = id,
                    name = name.trim().ifBlank { "MC $mcVersion ${modLoader.displayName}" },
                    minecraftVersion = mcVersion,
                    modLoader = modLoader,
                    modLoaderVersion = loaderVersion,
                    gameDirName = "${safeDir}_${id.takeLast(4)}",
                    isInstalled = false
                )
                instanceDao.upsert(InstanceEntity.fromDomain(profile))
                settingsRepository.update { it.copy(selectedInstanceId = profile.id) }
                if (installNow) {
                    InstanceDownloadWorker.enqueue(appContext, profile.id)
                    _statusBanner.value = "Queued installation for ${profile.name}"
                }
            } catch (t: Throwable) {
                _statusBanner.value = "Could not create instance: ${t.message}"
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun installInstance(instanceId: String) {
        InstanceDownloadWorker.enqueue(appContext, instanceId)
        _statusBanner.value = "Started background download & SHA-1 verification"
    }

    fun deleteInstance(instanceId: String) {
        viewModelScope.launch {
            instanceDao.deleteById(instanceId)
            _statusBanner.value = "Instance deleted"
        }
    }

    // --- Servers ---

    fun upsertServer(id: String?, name: String, host: String, port: Int, preferredInstanceId: String?) {
        viewModelScope.launch {
            val server = SavedServer(
                id = id ?: "srv_${UUID.randomUUID().toString().take(8)}",
                name = name.trim().ifBlank { host.trim() },
                host = host.trim(),
                port = port.coerceIn(1, 65535),
                preferredInstanceId = preferredInstanceId
            )
            serverDao.upsert(ServerEntity.fromDomain(server))
            pingServer(server)
        }
    }

    fun deleteServer(serverId: String) {
        viewModelScope.launch {
            serverDao.deleteById(serverId)
            _serverPings.update { it - serverId }
        }
    }

    fun pingAllServers() {
        servers.value.forEach { pingServer(it) }
    }

    fun pingServer(server: SavedServer) {
        viewModelScope.launch {
            val result = serverPinger.ping(server)
            _serverPings.update { it + (server.id to result) }
        }
    }

    // --- Microsoft Auth & Skins/Capes ---

    fun startMicrosoftLogin() {
        authPollingJob?.cancel()
        authPollingJob = viewModelScope.launch {
            _isBusy.value = true
            try {
                val deviceCode = accountRepository.startDeviceCodeSignIn()
                _deviceCodeSession.value = deviceCode
                _isBusy.value = false
                when (val result = accountRepository.completeDeviceCodeSignIn(deviceCode)) {
                    is AuthResult.Authenticated -> {
                        _deviceCodeSession.value = null
                        _statusBanner.value = if (result.ownsGame) {
                            "Signed in as ${result.username} (Verified Java Edition Owner)"
                        } else {
                            "Signed in as ${result.username} (Official Demo Mode — Java Edition not owned)"
                        }
                        refreshCapes()
                    }
                    is AuthResult.Failure -> {
                        _deviceCodeSession.value = null
                        _statusBanner.value = result.reason
                    }
                }
            } catch (t: Throwable) {
                _isBusy.value = false
                _deviceCodeSession.value = null
                _statusBanner.value = "Microsoft sign-in error: ${t.message}"
            }
        }
    }

    fun cancelMicrosoftLogin() {
        authPollingJob?.cancel()
        _deviceCodeSession.value = null
    }

    fun activateOfficialDemo() {
        viewModelScope.launch {
            accountRepository.createOfficialDemoAccount()
            _statusBanner.value = "Official Demo Mode enabled"
        }
    }

    fun selectAccount(uuid: String) {
        viewModelScope.launch {
            accountRepository.setActiveAccount(uuid)
            refreshCapes()
        }
    }

    fun removeAccount(uuid: String) {
        viewModelScope.launch {
            accountRepository.removeAccount(uuid)
            _statusBanner.value = "Account removed"
        }
    }

    fun refreshCapes() {
        viewModelScope.launch {
            _availableCapes.value = accountRepository.fetchCapesForActive()
        }
    }

    fun uploadSkin(skinFile: File, slimModel: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = accountRepository.uploadSkinForActive(skinFile, slimModel)
            _isBusy.value = false
            _statusBanner.value = result.fold(
                onSuccess = { "Skin updated for ${it.username}" },
                onFailure = { "Skin upload failed: ${it.message}" }
            )
        }
    }

    fun selectCape(capeId: String?) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = accountRepository.selectCapeForActive(capeId)
            _isBusy.value = false
            _statusBanner.value = result.fold(
                onSuccess = { if (capeId == null) "Cape hidden" else "Cape equipped" },
                onFailure = { "Cape update failed: ${it.message}" }
            )
        }
    }

    // --- Mods, Resource Packs & Shaders ---

    fun searchContent(
        query: String,
        provider: ContentProvider,
        category: ContentCategory
    ) {
        val instance = selectedInstance()
        val mcVersion = instance?.minecraftVersion ?: "1.21.4"
        val loader = instance?.modLoader ?: ModLoaderType.FABRIC

        viewModelScope.launch {
            _isBusy.value = true
            val result = modContentRepository.search(query, provider, category, mcVersion, loader)
            _isBusy.value = false
            result.fold(
                onSuccess = { _modResults.value = it },
                onFailure = { _statusBanner.value = it.message ?: "Search failed" }
            )
        }
    }

    fun refreshInstalledContent(category: ContentCategory) {
        val instance = selectedInstance() ?: return
        viewModelScope.launch {
            _installedContent.value = modContentRepository.listInstalled(instance, category)
        }
    }

    fun installContentItem(item: RemoteContentItem) {
        val instance = selectedInstance()
        if (instance == null) {
            _statusBanner.value = "Create and select an instance first."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val result = modContentRepository.installWithDependencies(item, instance)
            _isBusy.value = false
            result.fold(
                onSuccess = { files ->
                    _statusBanner.value = "Installed ${files.size} file(s): ${files.firstOrNull().orEmpty()}"
                    refreshInstalledContent(item.category)
                },
                onFailure = { _statusBanner.value = "Install failed: ${it.message}" }
            )
        }
    }

    fun toggleInstalledItem(item: InstalledContentItem) {
        viewModelScope.launch {
            modContentRepository.toggleEnabled(item)
            refreshInstalledContent(item.category)
        }
    }

    fun deleteInstalledItem(item: InstalledContentItem) {
        viewModelScope.launch {
            modContentRepository.deleteInstalled(item)
            refreshInstalledContent(item.category)
        }
    }

    fun updateAllMods() {
        val instance = selectedInstance() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val result = modContentRepository.updateAllModrinthMods(instance)
            _isBusy.value = false
            result.fold(
                onSuccess = { count ->
                    _statusBanner.value = if (count > 0) "Updated $count mod(s)" else "All mods are up to date"
                    refreshInstalledContent(ContentCategory.MOD)
                },
                onFailure = { _statusBanner.value = "Update check failed: ${it.message}" }
            )
        }
    }

    // --- Settings, Runtimes & Controls ---

    fun updateRam(ramMb: Int) = updateSettings { it.copy(allocatedRamMb = ramMb.coerceIn(hardwareInfo.safeMinRamMb, hardwareInfo.safeMaxRamMb)) }
    fun updateJvmArgs(args: String) = updateSettings { it.copy(jvmArguments = args) }
    fun updateRenderer(renderer: RendererType) = updateSettings { it.copy(renderer = renderer) }
    fun updateJavaVersion(option: JavaVersionOption) = updateSettings { it.copy(javaVersion = option) }
    fun updateResolutionScale(scale: Float) = updateSettings { it.copy(resolutionScale = scale.coerceIn(0.4f, 1.0f)) }
    fun updateFpsOverlay(show: Boolean) = updateSettings { it.copy(showFpsOverlay = show) }
    fun updateGyroEnabled(enabled: Boolean) = updateSettings { it.copy(gyroEnabled = enabled) }
    fun updateGyroSensitivity(value: Float) = updateSettings { it.copy(gyroSensitivity = value) }
    fun updateMouseSpeed(value: Float) = updateSettings { it.copy(mouseEmulationSpeed = value) }
    fun updateAccentPreset(preset: AccentColorPreset) = updateSettings { it.copy(accentPreset = preset) }
    fun updateDarkTheme(dark: Boolean) = updateSettings { it.copy(darkTheme = dark) }
    fun updateCurseForgeKey(key: String) = updateSettings { it.copy(curseForgeApiKey = key.trim()) }

    fun installJavaRuntime(majorVersion: Int) {
        viewModelScope.launch {
            _isBusy.value = true
            runCatching {
                runtimeManager.ensureRuntimeInstalled(majorVersion) { status ->
                    _statusBanner.value = status
                }
            }.fold(
                onSuccess = {
                    refreshInstalledRuntimes()
                    _statusBanner.value = "Java $majorVersion (${it.abi}) ready"
                },
                onFailure = { _statusBanner.value = "JRE $majorVersion install failed: ${it.message}" }
            )
            _isBusy.value = false
        }
    }

    fun importControlLayoutJson(rawJson: String) {
        viewModelScope.launch {
            val result = controlLayoutRepository.importFromJson(rawJson)
            _statusBanner.value = result.fold(
                onSuccess = { "Imported control layout: ${it.name}" },
                onFailure = { "Invalid layout JSON: ${it.message}" }
            )
        }
    }

    fun exportLayoutJson(layout: ControlLayout): String = controlLayoutRepository.exportToJson(layout)

    fun clearLogs() = logBuffer.clear()

    fun exportLogsText(): String = logBuffer.exportAsText()

    private fun updateSettings(transform: (LauncherSettings) -> LauncherSettings) {
        viewModelScope.launch { settingsRepository.update(transform) }
    }

    private fun refreshInstalledRuntimes() {
        _installedJavaMajors.value = runtimeManager.listInstalledMajors()
    }

    private suspend fun loadRemoteManifestAndNews() {
        runCatching { mojangInstaller.fetchVersionManifest().versions }
            .onSuccess { versions -> _mcVersions.value = versions.filter { it.type == "release" }.take(40) }
        _news.value = mojangInstaller.fetchNews()
    }

    private suspend fun seedInitialServersIfEmpty() {
        if (servers.value.isEmpty()) {
            val hypixel = SavedServer(
                id = "srv_hypixel",
                name = "Hypixel Network",
                host = "mc.hypixel.net",
                port = 25565
            )
            serverDao.upsert(ServerEntity.fromDomain(hypixel))
            pingServer(hypixel)
        }
    }
}
