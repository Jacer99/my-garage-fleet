@file:Suppress("DEPRECATION")

package com.fearmikey.garage.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fearmikey.garage.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

private val Context.googleDriveDataStore by preferencesDataStore(name = "google_drive_preferences")

/**
 * Stores non-sensitive Google Drive backup state in DataStore and sensitive OAuth
 * credentials/tokens in [EncryptedSharedPreferences] via [SecurePreferences].
 */
@Singleton
open class GoogleDrivePreferencesManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    companion object {
        val AUTO_BACKUP_ENABLED_KEY = booleanPreferencesKey("gdrive_auto_backup_enabled")
        val ACCOUNT_EMAIL_KEY = stringPreferencesKey("gdrive_account_email")
        val FOLDER_ID_KEY = stringPreferencesKey("gdrive_folder_id")
        val LAST_BACKUP_TIMESTAMP_KEY = longPreferencesKey("gdrive_last_backup_timestamp")
        val LAST_BACKUP_ERROR_KEY = stringPreferencesKey("gdrive_last_backup_error")
        val CONNECTED_KEY = booleanPreferencesKey("gdrive_connected")

        private const val CLIENT_ID_KEY = "gdrive_client_id"
        private const val CLIENT_SECRET_KEY = "gdrive_client_secret"
        private const val ACCESS_TOKEN_KEY = "gdrive_access_token"
        private const val REFRESH_TOKEN_KEY = "gdrive_refresh_token"
        private const val ACCESS_TOKEN_EXPIRY_KEY = "gdrive_access_token_expiry"
    }

    open val connected: Flow<Boolean> = context.googleDriveDataStore.data
        .map { it[CONNECTED_KEY] ?: false }

    open val autoBackupEnabled: Flow<Boolean> = context.googleDriveDataStore.data
        .map { it[AUTO_BACKUP_ENABLED_KEY] ?: false }

    open val accountEmail: Flow<String> = context.googleDriveDataStore.data
        .map { it[ACCOUNT_EMAIL_KEY] ?: "" }

    open val folderId: Flow<String> = context.googleDriveDataStore.data
        .map { it[FOLDER_ID_KEY] ?: "" }

    open val lastBackupTimestamp: Flow<Long?> = context.googleDriveDataStore.data
        .map { it[LAST_BACKUP_TIMESTAMP_KEY] }

    open val lastBackupError: Flow<String?> = context.googleDriveDataStore.data
        .map { it[LAST_BACKUP_ERROR_KEY] }

    open suspend fun setAutoBackupEnabled(enabled: Boolean) {
        context.googleDriveDataStore.edit { it[AUTO_BACKUP_ENABLED_KEY] = enabled }
    }

    open suspend fun setAccountEmail(email: String) {
        context.googleDriveDataStore.edit { it[ACCOUNT_EMAIL_KEY] = email }
    }

    open suspend fun setFolderId(folderId: String) {
        context.googleDriveDataStore.edit { it[FOLDER_ID_KEY] = folderId }
    }

    open suspend fun setLastBackupTimestamp(timestamp: Long?) {
        context.googleDriveDataStore.edit { prefs ->
            if (timestamp == null) prefs.remove(LAST_BACKUP_TIMESTAMP_KEY)
            else prefs[LAST_BACKUP_TIMESTAMP_KEY] = timestamp
        }
    }

    open suspend fun setLastBackupError(message: String?) {
        context.googleDriveDataStore.edit { prefs ->
            if (message == null) prefs.remove(LAST_BACKUP_ERROR_KEY)
            else prefs[LAST_BACKUP_ERROR_KEY] = message
        }
    }

    open suspend fun setConnected(connected: Boolean) {
        context.googleDriveDataStore.edit { it[CONNECTED_KEY] = connected }
    }

    open suspend fun saveOAuthClient(clientId: String, clientSecret: String) = withContext(Dispatchers.IO) {
        encryptedPrefs().edit()
            .putString(CLIENT_ID_KEY, clientId.trim())
            .putString(CLIENT_SECRET_KEY, clientSecret.trim())
            .apply()
    }

    open fun getClientId(): String =
        encryptedPrefs().getString(CLIENT_ID_KEY, null)?.takeIf { it.isNotBlank() }
            ?: BuildConfig.GOOGLE_DRIVE_CLIENT_ID

    open fun getClientSecret(): String =
        encryptedPrefs().getString(CLIENT_SECRET_KEY, null)?.takeIf { it.isNotBlank() }
            ?: BuildConfig.GOOGLE_DRIVE_CLIENT_SECRET

    open suspend fun saveTokens(
        accessToken: String,
        refreshToken: String?,
        expiresAtEpochMs: Long,
    ) = withContext(Dispatchers.IO) {
        encryptedPrefs().edit().apply {
            putString(ACCESS_TOKEN_KEY, accessToken)
            if (!refreshToken.isNullOrBlank()) {
                putString(REFRESH_TOKEN_KEY, refreshToken)
            }
            putLong(ACCESS_TOKEN_EXPIRY_KEY, expiresAtEpochMs)
        }.apply()
    }

    open fun getAccessToken(): String? = encryptedPrefs().getString(ACCESS_TOKEN_KEY, null)

    open fun getRefreshToken(): String? = encryptedPrefs().getString(REFRESH_TOKEN_KEY, null)

    open fun getAccessTokenExpiryMs(): Long = encryptedPrefs().getLong(ACCESS_TOKEN_EXPIRY_KEY, 0L)

    open fun hasValidCredentials(): Boolean =
        getClientId().isNotBlank() && !getRefreshToken().isNullOrBlank()

    /** Signs out of the Google account while optionally preserving OAuth Client ID/Secret for easy reconnect. */
    open suspend fun clearSession(clearOAuthClient: Boolean = false) = withContext(Dispatchers.IO) {
        context.googleDriveDataStore.edit { prefs ->
            prefs[CONNECTED_KEY] = false
            prefs[AUTO_BACKUP_ENABLED_KEY] = false
            prefs.remove(ACCOUNT_EMAIL_KEY)
            prefs.remove(FOLDER_ID_KEY)
            prefs.remove(LAST_BACKUP_TIMESTAMP_KEY)
            prefs.remove(LAST_BACKUP_ERROR_KEY)
        }
        encryptedPrefs().edit().apply {
            remove(ACCESS_TOKEN_KEY)
            remove(REFRESH_TOKEN_KEY)
            remove(ACCESS_TOKEN_EXPIRY_KEY)
            if (clearOAuthClient) {
                remove(CLIENT_ID_KEY)
                remove(CLIENT_SECRET_KEY)
            }
        }.apply()
    }

    open suspend fun clearAll() = clearSession(clearOAuthClient = true)

    private fun encryptedPrefs(): SharedPreferences =
        SecurePreferences.open(context, SecurePreferences.GOOGLE_DRIVE_SECURE_PREFS)
}
