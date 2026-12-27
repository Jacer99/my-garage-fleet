package com.fearmikey.garage.notification

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/** Schedules daily and post-edit automatic Google Drive backups via WorkManager. */
object GoogleDriveBackupScheduler {

    fun scheduleOrCancel(context: Context, enabled: Boolean) {
        val workManager = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
        if (enabled) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<GoogleDriveBackupWorker>(1, TimeUnit.DAYS)
                .setConstraints(constraints)
                .build()
            workManager.enqueueUniquePeriodicWork(
                GoogleDriveBackupWorker.PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        } else {
            workManager.cancelUniqueWork(GoogleDriveBackupWorker.PERIODIC_WORK_NAME)
            workManager.cancelUniqueWork(GoogleDriveBackupWorker.EDIT_WORK_NAME)
        }
    }

    /** Queues a debounced upload shortly after local edits, waiting for network connectivity. */
    fun enqueueAfterEdit(context: Context) {
        val workManager = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<GoogleDriveBackupWorker>()
            .setConstraints(constraints)
            .setInitialDelay(15, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork(
            GoogleDriveBackupWorker.EDIT_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }
}
