package com.stratos.launcher.controls

import com.stratos.launcher.controls.model.ControlLayout
import com.stratos.launcher.controls.model.DefaultControlLayouts
import com.stratos.launcher.core.db.ControlLayoutDao
import com.stratos.launcher.core.db.ControlLayoutEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ControlLayoutRepository @Inject constructor(
    private val dao: ControlLayoutDao,
    private val json: Json
) {
    val layoutsFlow: Flow<List<ControlLayout>> = dao.observeAll().map { entities ->
        entities.mapNotNull { entity ->
            runCatching { json.decodeFromString<ControlLayout>(entity.payloadJson) }.getOrNull()
        }
    }

    suspend fun ensureDefaultsSeeded() {
        if (dao.getById(DefaultControlLayouts.DEFAULT_SURVIVAL_ID) == null) {
            saveLayout(DefaultControlLayouts.survivalDefault())
        }
        if (dao.getById(DefaultControlLayouts.PVP_COMPACT_ID) == null) {
            saveLayout(DefaultControlLayouts.pvpCompact())
        }
    }

    suspend fun getLayout(layoutId: String): ControlLayout {
        ensureDefaultsSeeded()
        val entity = dao.getById(layoutId) ?: dao.getById(DefaultControlLayouts.DEFAULT_SURVIVAL_ID)
        return entity?.let {
            runCatching { json.decodeFromString<ControlLayout>(it.payloadJson) }.getOrNull()
        } ?: DefaultControlLayouts.survivalDefault()
    }

    suspend fun saveLayout(layout: ControlLayout) {
        dao.upsert(
            ControlLayoutEntity(
                id = layout.id,
                name = layout.name,
                payloadJson = json.encodeToString(layout),
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun duplicateLayout(source: ControlLayout, newName: String): ControlLayout {
        val copy = source.copy(
            id = "layout_${UUID.randomUUID().toString().take(8)}",
            name = newName.trim().ifBlank { "${source.name} Copy" }
        )
        saveLayout(copy)
        return copy
    }

    suspend fun deleteLayout(layoutId: String) {
        if (layoutId == DefaultControlLayouts.DEFAULT_SURVIVAL_ID) return
        dao.deleteById(layoutId)
    }

    fun exportToJson(layout: ControlLayout): String = json.encodeToString(layout)

    suspend fun importFromJson(rawJson: String): Result<ControlLayout> = runCatching {
        val decoded = json.decodeFromString<ControlLayout>(rawJson)
        require(decoded.buttons.isNotEmpty()) { "Imported layout contains no control buttons." }
        val sanitized = decoded.copy(
            id = if (decoded.id.isBlank()) "import_${UUID.randomUUID().toString().take(8)}" else decoded.id,
            name = decoded.name.ifBlank { "Imported Layout" }
        )
        saveLayout(sanitized)
        sanitized
    }
}
