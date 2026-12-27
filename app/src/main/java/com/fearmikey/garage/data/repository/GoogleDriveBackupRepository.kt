package com.fearmikey.garage.data.repository

import android.content.Context
import com.fearmikey.garage.data.local.GoogleDrivePreferencesManager
import com.fearmikey.garage.data.remote.gdrive.AccessTokenResult
import com.fearmikey.garage.data.remote.gdrive.GoogleDriveAuthManager
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.time.Instant
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class RemoteDriveBackupInfo(
    val fileId: String,
    val name: String,
    val modifiedTimeMs: Long?,
    val sizeBytes: Long?,
)

sealed interface RemoteDriveCheckResult {
    data class Found(val info: RemoteDriveBackupInfo) : RemoteDriveCheckResult
    data object NotFound : RemoteDriveCheckResult
    data class Failure(val message: String) : RemoteDriveCheckResult
}

/**
 * Backs up and restores the full `garage-backup.zip` (Room database + vehicle photos)
 * to a dedicated `My Garage Fleet` folder on the user's Google Drive via REST API v3.
 *
 * Uses pure OkHttp + OAuth 2.0 PKCE ([GoogleDriveAuthManager]) with zero Google Play Services.
 */
@Singleton
open class GoogleDriveBackupRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val backupRepository: BackupRepository,
    private val preferences: GoogleDrivePreferencesManager,
    private val authManager: GoogleDriveAuthManager,
    baseClient: OkHttpClient,
) {

    private val client = baseClient.newBuilder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .build()

    open suspend fun backupNow(): BackupResult = withContext(Dispatchers.IO) {
        if (!preferences.connected.first()) {
            return@withContext BackupResult.Failure("Google Drive is not connected", retryable = false)
        }

        val token = when (val tokenRes = authManager.getValidAccessToken()) {
            is AccessTokenResult.Token -> tokenRes.accessToken
            is AccessTokenResult.Failure -> {
                preferences.setLastBackupError(tokenRes.message)
                return@withContext BackupResult.Failure(tokenRes.message, retryable = tokenRes.retryable)
            }
        }

        val tempFile = File(context.cacheDir, "gdrive_backup_upload.zip")
        try {
            when (val exportResult = backupRepository.exportBackupToFile(tempFile)) {
                is BackupResult.Failure -> {
                    preferences.setLastBackupError(exportResult.message)
                    return@withContext exportResult
                }
                BackupResult.Success -> Unit
            }

            val folderId = findOrCreateBackupFolder(token)
            val existingFile = findBackupFile(token, folderId)

            val uploadSuccess = if (existingFile != null) {
                updateExistingFile(token, existingFile.fileId, tempFile)
            } else {
                createNewFile(token, folderId, tempFile)
            }

            if (uploadSuccess.isSuccess) {
                preferences.setLastBackupTimestamp(System.currentTimeMillis())
                preferences.setLastBackupError(null)
                BackupResult.Success
            } else {
                val err = uploadSuccess.exceptionOrNull()?.message ?: "Google Drive upload failed"
                preferences.setLastBackupError(err)
                BackupResult.Failure(err, retryable = true)
            }
        } catch (e: Exception) {
            val msg = e.message ?: "Google Drive backup failed"
            preferences.setLastBackupError(msg)
            BackupResult.Failure(msg, retryable = true)
        } finally {
            tempFile.delete()
        }
    }

    /** Checks whether `My Garage Fleet/garage-backup.zip` exists on Drive and returns its metadata. */
    open suspend fun checkRemoteBackup(): RemoteDriveCheckResult = withContext(Dispatchers.IO) {
        if (!preferences.connected.first()) {
            return@withContext RemoteDriveCheckResult.Failure("Google Drive is not connected")
        }
        val token = when (val tokenRes = authManager.getValidAccessToken()) {
            is AccessTokenResult.Token -> tokenRes.accessToken
            is AccessTokenResult.Failure -> return@withContext RemoteDriveCheckResult.Failure(tokenRes.message)
        }
        try {
            val folderId = findBackupFolder(token)
                ?: return@withContext RemoteDriveCheckResult.NotFound
            val file = findBackupFile(token, folderId)
                ?: return@withContext RemoteDriveCheckResult.NotFound
            RemoteDriveCheckResult.Found(file)
        } catch (e: Exception) {
            RemoteDriveCheckResult.Failure(e.message ?: "Could not check Google Drive backup")
        }
    }

    /** Downloads `My Garage Fleet/garage-backup.zip` from Drive and restores it locally. */
    open suspend fun restoreLatestBackup(): BackupResult = withContext(Dispatchers.IO) {
        if (!preferences.connected.first()) {
            return@withContext BackupResult.Failure("Google Drive is not connected", retryable = false)
        }
        val token = when (val tokenRes = authManager.getValidAccessToken()) {
            is AccessTokenResult.Token -> tokenRes.accessToken
            is AccessTokenResult.Failure -> return@withContext BackupResult.Failure(tokenRes.message, retryable = false)
        }

        val tempFile = File(context.cacheDir, "gdrive_backup_download.zip")
        try {
            val folderId = findBackupFolder(token)
                ?: return@withContext BackupResult.Failure("No '$BACKUP_FOLDER_NAME' backup folder found on Google Drive", retryable = false)
            val remoteFile = findBackupFile(token, folderId)
                ?: return@withContext BackupResult.Failure("No backup file ($BACKUP_FILE_NAME) found on Google Drive", retryable = false)

            val downloadReq = Request.Builder()
                .url("$DRIVE_FILES_URL/${remoteFile.fileId}?alt=media")
                .header("Authorization", "Bearer $token")
                .get()
                .build()

            client.newCall(downloadReq).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext BackupResult.Failure("Download failed (HTTP ${response.code})")
                }
                FileOutputStream(tempFile).use { out ->
                    response.body.byteStream().copyTo(out)
                }
            }

            backupRepository.importBackupFromFile(tempFile)
        } catch (e: Exception) {
            BackupResult.Failure(e.message ?: "Google Drive restore failed")
        } finally {
            tempFile.delete()
        }
    }

    private suspend fun findOrCreateBackupFolder(token: String): String {
        val cached = preferences.folderId.first()
        if (cached.isNotBlank() && verifyFolderExists(token, cached)) {
            return cached
        }
        findBackupFolder(token)?.let { existing ->
            preferences.setFolderId(existing)
            return existing
        }

        val metadata = JsonObject().apply {
            addProperty("name", BACKUP_FOLDER_NAME)
            addProperty("mimeType", FOLDER_MIME_TYPE)
        }
        val req = Request.Builder()
            .url("$DRIVE_FILES_URL?fields=id")
            .header("Authorization", "Bearer $token")
            .post(metadata.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        client.newCall(req).execute().use { response ->
            val raw = response.body.string()
            if (!response.isSuccessful) {
                throw IllegalStateException("Could not create Drive folder (HTTP ${response.code}): $raw")
            }
            val id = JsonParser.parseString(raw).asJsonObject.get("id")?.asString
                ?: throw IllegalStateException("Drive did not return folder ID")
            preferences.setFolderId(id)
            return id
        }
    }

    private fun verifyFolderExists(token: String, folderId: String): Boolean {
        val req = Request.Builder()
            .url("$DRIVE_FILES_URL/$folderId?fields=id,trashed")
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        return runCatching {
            client.newCall(req).execute().use { response ->
                if (!response.isSuccessful) return@use false
                val obj = JsonParser.parseString(response.body.string()).asJsonObject
                obj.get("trashed")?.asBoolean != true
            }
        }.getOrDefault(false)
    }

    private fun findBackupFolder(token: String): String? {
        val query = "name='$BACKUP_FOLDER_NAME' and mimeType='$FOLDER_MIME_TYPE' and trashed=false"
        val url = "$DRIVE_FILES_URL?q=${URLEncoder.encode(query, "UTF-8")}&fields=files(id,name)&pageSize=1&orderBy=modifiedTime%20desc"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        client.newCall(req).execute().use { response ->
            val raw = response.body.string()
            if (!response.isSuccessful) {
                throw IllegalStateException("Drive folder lookup failed (HTTP ${response.code})")
            }
            val files = JsonParser.parseString(raw).asJsonObject.getAsJsonArray("files")
            if (files == null || files.size() == 0) return null
            return files[0].asJsonObject.get("id")?.asString
        }
    }

    private fun findBackupFile(token: String, folderId: String): RemoteDriveBackupInfo? {
        val query = "name='$BACKUP_FILE_NAME' and '$folderId' in parents and trashed=false"
        val url = "$DRIVE_FILES_URL?q=${URLEncoder.encode(query, "UTF-8")}&fields=files(id,name,modifiedTime,size)&pageSize=1&orderBy=modifiedTime%20desc"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        client.newCall(req).execute().use { response ->
            val raw = response.body.string()
            if (!response.isSuccessful) {
                throw IllegalStateException("Drive file lookup failed (HTTP ${response.code})")
            }
            return parseFirstBackupFile(raw)
        }
    }

    private fun createNewFile(token: String, folderId: String, file: File): Result<Unit> {
        val metadata = JsonObject().apply {
            addProperty("name", BACKUP_FILE_NAME)
            add("parents", com.google.gson.JsonArray().apply { add(folderId) })
        }
        val multipart = MultipartBody.Builder()
            .setType("multipart/related".toMediaType())
            .addPart(metadata.toString().toRequestBody(JSON_MEDIA_TYPE))
            .addPart(file.asRequestBody(ZIP_MEDIA_TYPE))
            .build()

        val req = Request.Builder()
            .url("$DRIVE_UPLOAD_URL?uploadType=multipart&fields=id,modifiedTime")
            .header("Authorization", "Bearer $token")
            .post(multipart)
            .build()

        return client.newCall(req).execute().use { response ->
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(IllegalStateException("Upload failed (HTTP ${response.code} ${response.message})".trim()))
            }
        }
    }

    private fun updateExistingFile(token: String, fileId: String, file: File): Result<Unit> {
        val req = Request.Builder()
            .url("$DRIVE_UPLOAD_URL/$fileId?uploadType=media&fields=id,modifiedTime")
            .header("Authorization", "Bearer $token")
            .patch(file.asRequestBody(ZIP_MEDIA_TYPE))
            .build()

        return client.newCall(req).execute().use { response ->
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(IllegalStateException("Update failed (HTTP ${response.code} ${response.message})".trim()))
            }
        }
    }

    companion object {
        const val BACKUP_FOLDER_NAME = "My Garage Fleet"
        const val BACKUP_FILE_NAME = "garage-backup.zip"
        private const val FOLDER_MIME_TYPE = "application/vnd.google-apps.folder"
        private const val DRIVE_FILES_URL = "https://www.googleapis.com/drive/v3/files"
        private const val DRIVE_UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val ZIP_MEDIA_TYPE = "application/zip".toMediaType()

        /** Parses the first file entry from a Google Drive `files.list` JSON response. */
        internal fun parseFirstBackupFile(rawJson: String): RemoteDriveBackupInfo? {
            val files = JsonParser.parseString(rawJson).asJsonObject.getAsJsonArray("files")
                ?: return null
            if (files.size() == 0) return null
            val first = files[0].asJsonObject
            val id = first.get("id")?.asString ?: return null
            val name = first.get("name")?.asString ?: BACKUP_FILE_NAME
            val modifiedTimeMs = first.get("modifiedTime")?.asString?.let { raw ->
                runCatching { Instant.parse(raw).toEpochMilli() }.getOrNull()
            }
            val sizeBytes = first.get("size")?.asString?.toLongOrNull()
            return RemoteDriveBackupInfo(
                fileId = id,
                name = name,
                modifiedTimeMs = modifiedTimeMs,
                sizeBytes = sizeBytes,
            )
        }
    }
}
