package com.stratos.launcher.core.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.stratos.launcher.core.model.InstanceProfile
import com.stratos.launcher.core.model.JavaVersionOption
import com.stratos.launcher.core.model.MinecraftAccount
import com.stratos.launcher.core.model.ModLoaderType
import com.stratos.launcher.core.model.RendererType
import com.stratos.launcher.core.model.SavedServer

@Entity(tableName = "instances")
data class InstanceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val minecraftVersion: String,
    val modLoader: String,
    val modLoaderVersion: String?,
    val gameDirName: String,
    val iconKey: String,
    val ramOverrideMb: Int?,
    val jvmArgsOverride: String?,
    val rendererOverride: String?,
    val javaVersionOverride: String,
    val controlLayoutId: String,
    val isInstalled: Boolean,
    val lastPlayedEpochMs: Long,
    val createdAtEpochMs: Long
) {
    fun toDomain(): InstanceProfile = InstanceProfile(
        id = id,
        name = name,
        minecraftVersion = minecraftVersion,
        modLoader = runCatching { ModLoaderType.valueOf(modLoader) }.getOrDefault(ModLoaderType.VANILLA),
        modLoaderVersion = modLoaderVersion,
        gameDirName = gameDirName,
        iconKey = iconKey,
        ramOverrideMb = ramOverrideMb,
        jvmArgsOverride = jvmArgsOverride,
        rendererOverride = rendererOverride?.let { runCatching { RendererType.valueOf(it) }.getOrNull() },
        javaVersionOverride = runCatching { JavaVersionOption.valueOf(javaVersionOverride) }.getOrDefault(JavaVersionOption.AUTO),
        controlLayoutId = controlLayoutId,
        isInstalled = isInstalled,
        lastPlayedEpochMs = lastPlayedEpochMs,
        createdAtEpochMs = createdAtEpochMs
    )

    companion object {
        fun fromDomain(profile: InstanceProfile): InstanceEntity = InstanceEntity(
            id = profile.id,
            name = profile.name,
            minecraftVersion = profile.minecraftVersion,
            modLoader = profile.modLoader.name,
            modLoaderVersion = profile.modLoaderVersion,
            gameDirName = profile.gameDirName,
            iconKey = profile.iconKey,
            ramOverrideMb = profile.ramOverrideMb,
            jvmArgsOverride = profile.jvmArgsOverride,
            rendererOverride = profile.rendererOverride?.name,
            javaVersionOverride = profile.javaVersionOverride.name,
            controlLayoutId = profile.controlLayoutId,
            isInstalled = profile.isInstalled,
            lastPlayedEpochMs = profile.lastPlayedEpochMs,
            createdAtEpochMs = profile.createdAtEpochMs
        )
    }
}

@Entity(tableName = "servers")
data class ServerEntity(
    @PrimaryKey val id: String,
    val name: String,
    val host: String,
    val port: Int,
    val preferredInstanceId: String?,
    val createdAtEpochMs: Long
) {
    fun toDomain(): SavedServer = SavedServer(
        id = id,
        name = name,
        host = host,
        port = port,
        preferredInstanceId = preferredInstanceId,
        createdAtEpochMs = createdAtEpochMs
    )

    companion object {
        fun fromDomain(server: SavedServer): ServerEntity = ServerEntity(
            id = server.id,
            name = server.name,
            host = server.host,
            port = server.port,
            preferredInstanceId = server.preferredInstanceId,
            createdAtEpochMs = server.createdAtEpochMs
        )
    }
}

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey val uuid: String,
    val username: String,
    val ownsGame: Boolean,
    val isDemoOnly: Boolean,
    val skinUrl: String?,
    val skinModel: String,
    val capeUrl: String?,
    val activeCapeId: String?,
    val isActive: Boolean,
    val lastRefreshedEpochMs: Long
) {
    fun toDomain(): MinecraftAccount = MinecraftAccount(
        uuid = uuid,
        username = username,
        ownsGame = ownsGame,
        isDemoOnly = isDemoOnly,
        skinUrl = skinUrl,
        skinModel = skinModel,
        capeUrl = capeUrl,
        activeCapeId = activeCapeId,
        isActive = isActive,
        lastRefreshedEpochMs = lastRefreshedEpochMs
    )

    companion object {
        fun fromDomain(account: MinecraftAccount): AccountEntity = AccountEntity(
            uuid = account.uuid,
            username = account.username,
            ownsGame = account.ownsGame,
            isDemoOnly = account.isDemoOnly,
            skinUrl = account.skinUrl,
            skinModel = account.skinModel,
            capeUrl = account.capeUrl,
            activeCapeId = account.activeCapeId,
            isActive = account.isActive,
            lastRefreshedEpochMs = account.lastRefreshedEpochMs
        )
    }
}

@Entity(tableName = "control_layouts")
data class ControlLayoutEntity(
    @PrimaryKey val id: String,
    val name: String,
    val payloadJson: String,
    val updatedAtEpochMs: Long
)
