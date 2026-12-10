package com.stratos.launcher.downloader.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.stratos.launcher.core.db.InstanceDao
import com.stratos.launcher.downloader.mojang.MojangInstaller
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class InstanceDownloadWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val instanceDao: InstanceDao,
    private val mojangInstaller: MojangInstaller
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val instanceId = inputData.getString(KEY_INSTANCE_ID) ?: return Result.failure()
        val profile = instanceDao.getById(instanceId)?.toDomain() ?: return Result.failure()

        return runCatching {
            mojangInstaller.installInstance(profile)
            instanceDao.markInstalled(instanceId, true)
            Result.success()
        }.getOrElse { error ->
            Result.failure(
                Data.Builder()
                    .putString(KEY_ERROR, error.message ?: "Installation failed")
                    .build()
            )
        }
    }

    companion object {
        const val KEY_INSTANCE_ID = "instance_id"
        const val KEY_ERROR = "error_message"

        fun enqueue(context: Context, instanceId: String) {
            val request = OneTimeWorkRequestBuilder<InstanceDownloadWorker>()
                .setInputData(Data.Builder().putString(KEY_INSTANCE_ID, instanceId).build())
                .addTag("install_$instanceId")
                .build()
            WorkManager.getInstance(context).enqueue(request)
        }
    }
}
