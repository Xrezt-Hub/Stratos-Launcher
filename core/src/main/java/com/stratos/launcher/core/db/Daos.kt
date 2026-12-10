package com.stratos.launcher.core.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface InstanceDao {
    @Query("SELECT * FROM instances ORDER BY lastPlayedEpochMs DESC, createdAtEpochMs DESC")
    fun observeAll(): Flow<List<InstanceEntity>>

    @Query("SELECT * FROM instances WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): InstanceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: InstanceEntity)

    @Query("UPDATE instances SET isInstalled = :installed WHERE id = :id")
    suspend fun markInstalled(id: String, installed: Boolean)

    @Query("UPDATE instances SET lastPlayedEpochMs = :timestamp WHERE id = :id")
    suspend fun updateLastPlayed(id: String, timestamp: Long)

    @Query("DELETE FROM instances WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface ServerDao {
    @Query("SELECT * FROM servers ORDER BY createdAtEpochMs ASC")
    fun observeAll(): Flow<List<ServerEntity>>

    @Query("SELECT * FROM servers WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ServerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ServerEntity)

    @Query("DELETE FROM servers WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts ORDER BY isActive DESC, lastRefreshedEpochMs DESC")
    fun observeAll(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE isActive = 1 LIMIT 1")
    fun observeActive(): Flow<AccountEntity?>

    @Query("SELECT * FROM accounts WHERE isActive = 1 LIMIT 1")
    suspend fun getActive(): AccountEntity?

    @Query("SELECT * FROM accounts WHERE uuid = :uuid LIMIT 1")
    suspend fun getByUuid(uuid: String): AccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AccountEntity)

    @Query("UPDATE accounts SET isActive = 0")
    suspend fun clearActiveFlags()

    @Query("UPDATE accounts SET isActive = 1 WHERE uuid = :uuid")
    suspend fun markActive(uuid: String)

    @Transaction
    suspend fun setActiveAccount(uuid: String) {
        clearActiveFlags()
        markActive(uuid)
    }

    @Query("DELETE FROM accounts WHERE uuid = :uuid")
    suspend fun deleteByUuid(uuid: String)
}

@Dao
interface ControlLayoutDao {
    @Query("SELECT * FROM control_layouts ORDER BY updatedAtEpochMs DESC")
    fun observeAll(): Flow<List<ControlLayoutEntity>>

    @Query("SELECT * FROM control_layouts WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ControlLayoutEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ControlLayoutEntity)

    @Query("DELETE FROM control_layouts WHERE id = :id")
    suspend fun deleteById(id: String)
}
