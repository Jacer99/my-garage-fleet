package com.fearmikey.garage.notification

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.fearmikey.garage.data.repository.BackupResult
import com.fearmikey.garage.data.repository.GoogleDriveBackupRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Uploads the latest `garage-backup.zip` to Google Drive in the background
 * (used by both the daily periodic schedule and post-edit debounced auto-backups).
 */
@HiltWorker
class GoogleDriveBackupWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val googleDriveBackupRepository: GoogleDriveBackupRepository,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return when (val result = googleDriveBackupRepository.backupNow()) {
            BackupResult.Success -> Result.success()
            is BackupResult.Failure -> if (result.retryable) Result.retry() else Result.failure()
        }
    }

    companion object {
        const val PERIODIC_WORK_NAME = "google-drive-backup-periodic"
        const val EDIT_WORK_NAME = "google-drive-backup-on-edit"
    }
}
