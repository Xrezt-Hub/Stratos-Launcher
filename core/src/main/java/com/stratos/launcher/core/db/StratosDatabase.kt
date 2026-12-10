package com.stratos.launcher.core.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        InstanceEntity::class,
        ServerEntity::class,
        AccountEntity::class,
        ControlLayoutEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class StratosDatabase : RoomDatabase() {
    abstract fun instanceDao(): InstanceDao
    abstract fun serverDao(): ServerDao
    abstract fun accountDao(): AccountDao
    abstract fun controlLayoutDao(): ControlLayoutDao
}
