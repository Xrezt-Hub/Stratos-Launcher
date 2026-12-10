package com.stratos.launcher.core.di

import android.content.Context
import androidx.room.Room
import com.stratos.launcher.core.db.AccountDao
import com.stratos.launcher.core.db.ControlLayoutDao
import com.stratos.launcher.core.db.InstanceDao
import com.stratos.launcher.core.db.ServerDao
import com.stratos.launcher.core.db.StratosDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object CoreModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
        prettyPrint = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header("User-Agent", "StratosLauncher/1.0 (Android; Minecraft Java Edition)")
                .build()
            chain.proceed(request)
        }
        .build()

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): StratosDatabase =
        Room.databaseBuilder(
            context,
            StratosDatabase::class.java,
            "stratos_launcher.db"
        ).fallbackToDestructiveMigration().build()

    @Provides
    fun provideInstanceDao(db: StratosDatabase): InstanceDao = db.instanceDao()

    @Provides
    fun provideServerDao(db: StratosDatabase): ServerDao = db.serverDao()

    @Provides
    fun provideAccountDao(db: StratosDatabase): AccountDao = db.accountDao()

    @Provides
    fun provideControlLayoutDao(db: StratosDatabase): ControlLayoutDao = db.controlLayoutDao()
}
