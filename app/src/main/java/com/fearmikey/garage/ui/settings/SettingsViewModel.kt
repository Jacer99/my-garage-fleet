package com.fearmikey.garage.ui.settings

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.content.Intent
import com.fearmikey.garage.R
import com.fearmikey.garage.data.local.CloudBackupPreferencesManager
import com.fearmikey.garage.data.local.entity.Vehicle
import com.fearmikey.garage.data.localnet.LocalNetworkAccess
import com.fearmikey.garage.data.remote.lubelogger.LubeLoggerSyncStatus
import com.fearmikey.garage.notification.lubelogger.LubeLoggerSyncWorker
import com.fearmikey.garage.data.repository.AutoBackupManager
import com.fearmikey.garage.data.repository.BackupRepository
import com.fearmikey.garage.data.repository.BackupResult
import com.fearmikey.garage.data.repository.OverdueRemindFrequency
import com.fearmikey.garage.data.repository.PreferencesRepository
import com.fearmikey.garage.data.repository.VehicleRepository
import com.fearmikey.garage.data.repository.WebDavBackupRepository
import com.fearmikey.garage.notification.CloudBackupScheduler
import com.fearmikey.garage.notification.POST_NOTIFICATIONS_PERMISSION
import com.fearmikey.garage.notification.ReminderNotifier
import com.fearmikey.garage.notification.WorkScheduler
import com.fearmikey.garage.obd.ObdConnectionManager
import com.fearmikey.garage.obd.ObdAdapterConfig
import com.fearmikey.garage.obd.ObdDevice
import com.fearmikey.garage.ui.components.LocalNetworkPrompt
import com.fearmikey.garage.widget.WidgetRefresher
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

data class SettingsUiState(
    val isBusy: Boolean = false,
    val message: String? = null,
    val units: String = "metric",
    val currency: String = "USD",
    val theme: String = "system",
    val amoledDark: Boolean = false,
    val dynamicColor: Boolean = true,
    val appPalette: String = "default",
    val vehicleThemingEnabled: Boolean = true,
    val defaultVehicleId: Long? = null,
    val maintenanceMileageWindow: Int = 500,
    val maintenanceDaysWindow: Int = 10,
    val documentExpirationRemindersEnabled: Boolean = true,
    val documentExpirationDaysWindow: Int = 30,
    val overdueRemindFrequency: OverdueRemindFrequency = OverdueRemindFrequency.DEFAULT,
    val affiliateLinksEnabled: Boolean = false,
    val mileageReimbursementRate: Double = com.fearmikey.garage.data.local.PreferencesManager.DEFAULT_MILEAGE_REIMBURSEMENT_RATE,
    val showFuelTrendGraph: Boolean = true,
    val showFleetOverview: Boolean = false,
    /** Issue #113: trip (GPS) distance between fill-ups on the fuel list. */
    val fuelGpsDistance: Boolean = false,
    val vehicles: List<Vehicle> = emptyList(),
    /** True once an import has completed; the UI should prompt the user to restart the app. */
    val importSucceeded: Boolean = false,
    /** Set when an import failed after the database was closed (and rolled back); the app must restart. */
    val importFailedRestartMessage: String? = null,
    val cloudSyncEnabled: Boolean = false,
    val webdavUrl: String = "",
    val webdavUsername: String = "",
    val webdavPasswordSet: Boolean = false,
    /** WebDAV backups are paused because Garage Server sync is on for the same server. */
    val webdavPausedForSync: Boolean = false,
    val lubeLoggerConfigured: Boolean = false,
    val lubeLoggerSyncEnabled: Boolean = true,
    val lubeLoggerServerUrl: String = "",
    val lubeLoggerUsername: String = "",
    val lubeLoggerApiKey: String = "",
    val lubeLoggerUnitSystem: String = "imperial",
    /** What actually happened the last time Garage talked to the LubeLogger server. */
    val lubeLoggerStatus: LubeLoggerSyncStatus = LubeLoggerSyncStatus.NeverSynced,
    val isSyncing: Boolean = false,
    val lastSyncTimestamp: Long? = null,
    val lastSyncError: String? = null,
    val localBackupEnabled: Boolean = false,
    val localBackupFolderUri: String = "",
    val lastLocalBackupTimestamp: Long? = null,
    val lastLocalBackupError: String? = null,
    val notificationPermissionGranted: Boolean = false,
    val savedObdAdapter: ObdAdapterConfig? = null,
    val pairedObdDevices: List<ObdDevice> = emptyList(),
    val bleObdDevices: List<ObdDevice> = emptyList(),
    val isObdBleScanning: Boolean = false,
    val googleDriveConnected: Boolean = false,
    val googleDriveAccountEmail: String = "",
    val googleDriveAutoBackupEnabled: Boolean = false,
    val googleDriveClientId: String = "",
    val googleDriveClientSecretSet: Boolean = false,
    val googleDriveLastBackupTimestamp: Long? = null,
    val googleDriveLastBackupError: String? = null,
    val isGoogleDriveWorking: Boolean = false,
    val googleDriveRemoteBackup: com.fearmikey.garage.data.repository.RemoteDriveBackupInfo? = null,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val backupRepository: BackupRepository,
    private val preferencesRepository: PreferencesRepository,
    private val vehicleRepository: VehicleRepository,
    private val webDavBackupRepository: WebDavBackupRepository,
    private val cloudBackupPreferencesManager: CloudBackupPreferencesManager,
    private val autoBackupManager: AutoBackupManager,
    private val reminderNotifier: ReminderNotifier,
    private val obdConnectionManager: ObdConnectionManager,
    private val lubeLoggerCredentialsManager: com.fearmikey.garage.data.remote.lubelogger.LubeLoggerCredentialsManager,
    /** Null only in tests that don't care about Garage Server sync. */
    private val garageSyncPreferences: com.fearmikey.garage.data.sync.GarageSyncPreferences? = null,
    /** Null only in tests. */
    private val tripUnitNormalizer: com.fearmikey.garage.data.trip.TripUnitNormalizer? = null,
    /** Null only in tests that don't exercise Google Drive backup. */
    private val googleDrivePreferencesManager: com.fearmikey.garage.data.local.GoogleDrivePreferencesManager? = null,
    /** Null only in tests that don't exercise Google Drive backup. */
    private val googleDriveAuthManager: com.fearmikey.garage.data.remote.gdrive.GoogleDriveAuthManager? = null,
    /** Null only in tests that don't exercise Google Drive backup. */
    private val googleDriveBackupRepository: com.fearmikey.garage.data.repository.GoogleDriveBackupRepository? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        _uiState.update { 
            it.copy(
                lubeLoggerConfigured = lubeLoggerCredentialsManager.isConfigured(),
                lubeLoggerSyncEnabled = lubeLoggerCredentialsManager.isSyncEnabled(),
                lubeLoggerServerUrl = lubeLoggerCredentialsManager.getServerUrl() ?: "",
                lubeLoggerUsername = lubeLoggerCredentialsManager.getUsername() ?: "",
                lubeLoggerApiKey = lubeLoggerCredentialsManager.getApiKey() ?: "",
                lubeLoggerUnitSystem = lubeLoggerCredentialsManager.getUnitSystem(),
            ) 
        }
        viewModelScope.launch {
            lubeLoggerCredentialsManager.syncStatus().collect { status ->
                _uiState.update { it.copy(lubeLoggerStatus = status) }
                // Confirm the outcome of a sync the user started from Settings.
                if (awaitingManualLubeLoggerSync) {
                    when (status) {
                        is LubeLoggerSyncStatus.Success -> {
                            awaitingManualLubeLoggerSync = false
                            showMessage(context.getString(R.string.msg_ll_sync_done))
                        }
                        is LubeLoggerSyncStatus.Failed -> {
                            awaitingManualLubeLoggerSync = false
                            showMessage(context.getString(R.string.msg_ll_sync_failed, status.message))
                        }
                        else -> Unit
                    }
                }
            }
        }
        viewModelScope.launch {
            preferencesRepository.unitsType.collect { units ->
                _uiState.update { it.copy(units = units) }
            }
        }
        viewModelScope.launch {
            preferencesRepository.currencyCode.collect { currency ->
                _uiState.update { it.copy(currency = currency) }
            }
        }
        viewModelScope.launch {
            preferencesRepository.themeType.collect { theme ->
                _uiState.update { it.copy(theme = theme) }
            }
        }
        viewModelScope.launch {
            preferencesRepository.amoledDark.collect { amoled ->
                _uiState.update { it.copy(amoledDark = amoled) }
            }
        }
        viewModelScope.launch {
            preferencesRepository.dynamicColor.collect { dynamic ->
                _uiState.update { it.copy(dynamicColor = dynamic) }
            }
        }
        viewModelScope.launch {
            preferencesRepository.appPalette.collect { palette ->
                _uiState.update { it.copy(appPalette = palette) }
            }
        }
        viewModelScope.launch {
            preferencesRepository.vehicleThemingEnabled.collect { enabled ->
                _uiState.update { it.copy(vehicleThemingEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            preferencesRepository.defaultVehicleId.collect { id ->
                _uiState.update { it.copy(defaultVehicleId = id) }
            }
        }
        viewModelScope.launch {
            preferencesRepository.maintenanceMileageWindow.collect { miles ->
                _uiState.update { it.copy(maintenanceMileageWindow = miles) }
            }
        }
        viewModelScope.launch {
            preferencesRepository.maintenanceDaysWindow.collect { days ->
                _uiState.update { it.copy(maintenanceDaysWindow = days) }
            }
        }
        viewModelScope.launch {
            preferencesRepository.affiliateLinksEnabled.collect { enabled ->
                _uiState.update { it.copy(affiliateLinksEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            preferencesRepository.mileageReimbursementRate.collect { rate ->
                _uiState.update { it.copy(mileageReimbursementRate = rate) }
            }
        }
        viewModelScope.launch {
            preferencesRepository.showFuelTrendGraph.collect { enabled ->
                _uiState.update { it.copy(showFuelTrendGraph = enabled) }
            }
        }
        viewModelScope.launch {
            preferencesRepository.showFleetOverview.collect { enabled ->
                _uiState.update { it.copy(showFleetOverview = enabled) }
            }
        }
        viewModelScope.launch {
            preferencesRepository.fuelGpsDistance.collect { enabled ->
                _uiState.update { it.copy(fuelGpsDistance = enabled) }
            }
        }
        viewModelScope.launch {
            preferencesRepository.documentExpirationRemindersEnabled.collect { enabled ->
                _uiState.update { it.copy(documentExpirationRemindersEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            preferencesRepository.documentExpirationDaysWindow.collect { days ->
                _uiState.update { it.copy(documentExpirationDaysWindow = days) }
            }
        }
        viewModelScope.launch {
            preferencesRepository.overdueRemindFrequency.collect { frequency ->
                _uiState.update { it.copy(overdueRemindFrequency = frequency) }
            }
        }
        viewModelScope.launch {
            preferencesRepository.savedObdAdapter.collect { adapter ->
                _uiState.update { it.copy(savedObdAdapter = adapter) }
            }
        }
        viewModelScope.launch {
            vehicleRepository.getAllVehicles().collect { vehicles ->
                _uiState.update { it.copy(vehicles = vehicles) }
            }
        }
        viewModelScope.launch {
            cloudBackupPreferencesManager.cloudSyncEnabled.collect { enabled ->
                _uiState.update { it.copy(cloudSyncEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            cloudBackupPreferencesManager.webdavUrl.collect { url ->
                _uiState.update { it.copy(webdavUrl = url) }
            }
        }
        garageSyncPreferences?.let { syncPrefs ->
            viewModelScope.launch {
                combine(syncPrefs.settings, cloudBackupPreferencesManager.webdavUrl) { sync, url ->
                    com.fearmikey.garage.data.sync.WebDavSyncOverlap.paused(sync, url)
                }.collect { paused -> _uiState.update { it.copy(webdavPausedForSync = paused) } }
            }
        }
        viewModelScope.launch {
            cloudBackupPreferencesManager.webdavUsername.collect { username ->
                _uiState.update { it.copy(webdavUsername = username) }
            }
        }
        viewModelScope.launch {
            cloudBackupPreferencesManager.lastSyncTimestamp.collect { timestamp ->
                _uiState.update { it.copy(lastSyncTimestamp = timestamp) }
            }
        }
        viewModelScope.launch {
            cloudBackupPreferencesManager.lastSyncError.collect { error ->
                _uiState.update { it.copy(lastSyncError = error) }
            }
        }
        viewModelScope.launch {
            cloudBackupPreferencesManager.localBackupEnabled.collect { enabled ->
                _uiState.update { it.copy(localBackupEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            cloudBackupPreferencesManager.localBackupFolderUri.collect { uri ->
                _uiState.update { it.copy(localBackupFolderUri = uri) }
            }
        }
        viewModelScope.launch {
            cloudBackupPreferencesManager.lastLocalBackupTimestamp.collect { timestamp ->
                _uiState.update { it.copy(lastLocalBackupTimestamp = timestamp) }
            }
        }
        viewModelScope.launch {
            cloudBackupPreferencesManager.lastLocalBackupError.collect { error ->
                _uiState.update { it.copy(lastLocalBackupError = error) }
            }
        }
        _uiState.update { it.copy(webdavPasswordSet = !cloudBackupPreferencesManager.getWebdavPassword().isNullOrBlank()) }
        googleDrivePreferencesManager?.let { gdrive ->
            _uiState.update {
                it.copy(
                    googleDriveClientId = gdrive.getClientId(),
                    googleDriveClientSecretSet = gdrive.getClientSecret().isNotBlank(),
                )
            }
            viewModelScope.launch {
                gdrive.connected.collect { connected ->
                    _uiState.update { it.copy(googleDriveConnected = connected) }
                }
            }
            viewModelScope.launch {
                gdrive.accountEmail.collect { email ->
                    _uiState.update { it.copy(googleDriveAccountEmail = email) }
                }
            }
            viewModelScope.launch {
                gdrive.autoBackupEnabled.collect { enabled ->
                    _uiState.update { it.copy(googleDriveAutoBackupEnabled = enabled) }
                }
            }
            viewModelScope.launch {
                gdrive.lastBackupTimestamp.collect { ts ->
                    _uiState.update { it.copy(googleDriveLastBackupTimestamp = ts) }
                }
            }
            viewModelScope.launch {
                gdrive.lastBackupError.collect { err ->
                    _uiState.update { it.copy(googleDriveLastBackupError = err) }
                }
            }
        }
        refreshNotificationPermissionState()
    }

    fun refreshNotificationPermissionState() {
        val granted = try {
            ContextCompat.checkSelfPermission(
                context,
                POST_NOTIFICATIONS_PERMISSION,
            ) == PackageManager.PERMISSION_GRANTED
        } catch (_: Exception) {
            false
        }
        _uiState.update { it.copy(notificationPermissionGranted = granted) }
    }

    fun sendTestNotification() {
        refreshNotificationPermissionState()
        val sent = reminderNotifier.notifyTest()
        _uiState.update {
            it.copy(
                message = if (sent) {
                    context.getString(R.string.msg_test_sent)
                } else {
                    context.getString(R.string.msg_notifications_disabled)
                },
            )
        }
    }

    fun setUnits(units: String) {
        viewModelScope.launch {
            // Pin any not-yet-converted older trip to the unit it was read in so far (DECISIONS.md D7).
            tripUnitNormalizer?.normalizeLegacyTrips()
            preferencesRepository.setUnitsType(units)
        }
    }

    fun setCurrency(currency: String) {
        viewModelScope.launch {
            preferencesRepository.setCurrencyCode(currency)
        }
    }

    fun setTheme(theme: String) {
        viewModelScope.launch {
            preferencesRepository.setThemeType(theme)
        }
    }

    fun setAmoledDark(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setAmoledDark(enabled)
        }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setDynamicColor(enabled)
        }
    }

    fun setAppPalette(palette: String) {
        viewModelScope.launch {
            preferencesRepository.setAppPalette(palette)
        }
    }

    fun setVehicleThemingEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setVehicleThemingEnabled(enabled)
        }
    }

    fun setDefaultVehicleId(vehicleId: Long?) {
        viewModelScope.launch {
            preferencesRepository.setDefaultVehicleId(vehicleId)
            WidgetRefresher.refresh(context)
        }
    }

    fun setMaintenanceMileageWindow(miles: Int) {
        viewModelScope.launch {
            preferencesRepository.setMaintenanceMileageWindow(miles)
            WorkScheduler.triggerImmediateReminderCheck(context)
        }
    }

    fun setMaintenanceDaysWindow(days: Int) {
        viewModelScope.launch {
            preferencesRepository.setMaintenanceDaysWindow(days)
            WorkScheduler.triggerImmediateReminderCheck(context)
        }
    }

    fun setDocumentExpirationRemindersEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setDocumentExpirationRemindersEnabled(enabled)
            WorkScheduler.triggerImmediateReminderCheck(context)
        }
    }

    fun setDocumentExpirationDaysWindow(days: Int) {
        viewModelScope.launch {
            preferencesRepository.setDocumentExpirationDaysWindow(days)
            WorkScheduler.triggerImmediateReminderCheck(context)
        }
    }

    fun setOverdueRemindFrequency(frequency: OverdueRemindFrequency) {
        // No immediate check: the next periodic check uses the new period.
        viewModelScope.launch {
            preferencesRepository.setOverdueRemindFrequency(frequency)
        }
    }

    fun setAffiliateLinksEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setAffiliateLinksEnabled(enabled)
        }
    }

    fun setMileageReimbursementRate(rate: Double) {
        viewModelScope.launch {
            preferencesRepository.setMileageReimbursementRate(rate)
        }
    }

    fun setFuelGpsDistance(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setFuelGpsDistance(enabled)
        }
    }

    fun setShowFuelTrendGraph(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setShowFuelTrendGraph(enabled)
        }
    }

    fun setShowFleetOverview(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setShowFleetOverview(enabled)
        }
    }

    /** Refreshes the list of paired Bluetooth devices. Requires BLUETOOTH_CONNECT. */
    fun loadPairedObdDevices() {
        _uiState.update { it.copy(pairedObdDevices = obdConnectionManager.getPairedObdDevices()) }
    }

    fun setSavedObdAdapter(config: ObdAdapterConfig) {
        stopObdBleScan()
        viewModelScope.launch {
            preferencesRepository.setSavedObdAdapter(config)
        }
    }

    fun clearSavedObdAdapter() {
        stopObdBleScan()
        viewModelScope.launch {
            preferencesRepository.setSavedObdAdapter(null)
        }
    }

    private var obdBleScanJob: Job? = null

    /** Scans for nearby Bluetooth LE OBD2 adapters. Requires BLUETOOTH_SCAN. */
    fun startObdBleScan() {
        obdBleScanJob?.cancel()
        _uiState.update { it.copy(isObdBleScanning = true, bleObdDevices = emptyList()) }
        obdBleScanJob = viewModelScope.launch {
            try {
                withTimeoutOrNull(OBD_BLE_SCAN_DURATION_MS) {
                    obdConnectionManager.scanBleDevices().collect { device ->
                        _uiState.update { state ->
                            if (state.bleObdDevices.any { it.address == device.address }) {
                                state
                            } else {
                                state.copy(
                                    bleObdDevices = (state.bleObdDevices + device).sortedWith(
                                        compareByDescending<ObdDevice> { it.looksLikeObdAdapter }.thenBy { it.name.lowercase() },
                                    ),
                                )
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(message = context.getString(R.string.msg_ble_scan_failed)) }
            } finally {
                _uiState.update { it.copy(isObdBleScanning = false) }
            }
        }
    }

    fun stopObdBleScan() {
        obdBleScanJob?.cancel()
        obdBleScanJob = null
        _uiState.update { it.copy(isObdBleScanning = false) }
    }

    fun exportBackup(destination: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, message = null) }
            when (val result = backupRepository.exportBackup(destination)) {
                BackupResult.Success -> _uiState.update {
                    it.copy(isBusy = false, message = context.getString(R.string.msg_export_ok))
                }
                is BackupResult.Failure -> _uiState.update {
                    it.copy(isBusy = false, message = context.getString(R.string.msg_export_failed, result.message))
                }
            }
        }
    }

    fun importBackup(source: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, message = null) }
            when (val result = backupRepository.importBackup(source)) {
                BackupResult.Success -> _uiState.update {
                    it.copy(isBusy = false, importSucceeded = true)
                }
                is BackupResult.Failure -> _uiState.update {
                    val message = context.getString(R.string.msg_import_failed, result.message)
                    if (result.restartRequired) {
                        // The database was closed for the restore, so the app can't continue without a restart.
                        it.copy(isBusy = false, importFailedRestartMessage = message)
                    } else {
                        it.copy(isBusy = false, message = message)
                    }
                }
            }
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, message = null) }
            
            lubeLoggerCredentialsManager.clearCredentials()
            cloudBackupPreferencesManager.clearAll()
            googleDrivePreferencesManager?.clearAll()
            
            com.fearmikey.garage.notification.CloudBackupScheduler.scheduleOrCancel(context, false)
            com.fearmikey.garage.notification.GoogleDriveBackupScheduler.scheduleOrCancel(context, false)
            val workManager = androidx.work.WorkManager.getInstance(context)
            workManager.cancelUniqueWork("LubeLoggerSync")
            workManager.cancelUniqueWork("LubeLoggerPeriodicSync")
            workManager.cancelUniqueWork("LubeLoggerImmediateSync")
            workManager.cancelUniqueWork(LubeLoggerSyncWorker.MANUAL_WORK_NAME)
            
            when (val result = backupRepository.clearAllData()) {
                BackupResult.Success -> _uiState.update {
                    it.copy(isBusy = false, message = context.getString(R.string.msg_cleared))
                }
                is BackupResult.Failure -> _uiState.update {
                    it.copy(isBusy = false, message = context.getString(R.string.msg_clear_failed, result.message))
                }
            }
        }
    }

    fun setCloudSyncEnabled(enabled: Boolean) {
        viewModelScope.launch {
            cloudBackupPreferencesManager.setCloudSyncEnabled(enabled)
            CloudBackupScheduler.scheduleOrCancel(context, enabled)
        }
    }

    fun setLocalBackupEnabled(enabled: Boolean) {
        viewModelScope.launch {
            cloudBackupPreferencesManager.setLocalBackupEnabled(enabled)
            if (enabled) {
                autoBackupManager.performAutoBackup()
            }
        }
    }

    fun setLocalBackupFolderUri(uri: Uri) {
        try {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, flags)
        } catch (_: Exception) {
            // Ignored if taking persistable permission is not supported
        }
        viewModelScope.launch {
            cloudBackupPreferencesManager.setLocalBackupFolderUri(uri.toString())
            cloudBackupPreferencesManager.setLocalBackupEnabled(true)
            autoBackupManager.performAutoBackup()
        }
    }

    fun triggerLocalBackupNow() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, message = null) }
            when (val result = autoBackupManager.performAutoBackup()) {
                BackupResult.Success -> _uiState.update {
                    it.copy(isBusy = false, message = context.getString(R.string.msg_local_ok))
                }
                is BackupResult.Failure -> _uiState.update {
                    it.copy(isBusy = false, message = context.getString(R.string.msg_local_failed, result.message))
                }
            }
        }
    }

    fun setLubeLoggerSyncEnabled(enabled: Boolean) {
        lubeLoggerCredentialsManager.setSyncEnabled(enabled)
        _uiState.update { it.copy(lubeLoggerSyncEnabled = enabled) }
        if (!enabled) {
            val workManager = androidx.work.WorkManager.getInstance(context)
            workManager.cancelUniqueWork("LubeLoggerSync")
            workManager.cancelUniqueWork("LubeLoggerPeriodicSync")
            workManager.cancelUniqueWork("LubeLoggerImmediateSync")
            workManager.cancelUniqueWork(LubeLoggerSyncWorker.MANUAL_WORK_NAME)
        }
    }

    fun setLubeLoggerCredentials(
        url: String,
        username: String,
        password: String?,
        apiKey: String?,
        unitSystem: String = "imperial",
        syncEnabled: Boolean = true,
    ) {
        lubeLoggerCredentialsManager.saveCredentials(url, username, password, apiKey, unitSystem, syncEnabled)
        _uiState.update { 
            it.copy(
                lubeLoggerConfigured = lubeLoggerCredentialsManager.isConfigured(),
                lubeLoggerSyncEnabled = syncEnabled,
                lubeLoggerServerUrl = url,
                lubeLoggerUsername = username,
                lubeLoggerApiKey = apiKey ?: "",
                lubeLoggerUnitSystem = unitSystem,
            ) 
        }
        
        // Enqueue an immediate sync if they just configured it and sync is enabled
        if (lubeLoggerCredentialsManager.isConfigured() && syncEnabled) {
            syncLubeLoggerNow()
        }
    }

    private var awaitingManualLubeLoggerSync = false

    /** Android 17's local network permission, asked when WebDAV or LubeLogger is on the local network. */
    val localNetwork = LocalNetworkPrompt()

    fun syncLubeLoggerNow() {
        if (_uiState.value.lubeLoggerStatus is LubeLoggerSyncStatus.Syncing) return
        viewModelScope.launch {
            // A local LubeLogger needs the local network permission on Android 17: ask first, and
            // sync once it is granted (the worker would only time out).
            val host = LocalNetworkAccess.blockedHost(context, lubeLoggerCredentialsManager.getServerUrl())
            if (host != null) {
                localNetwork.ask(host) { syncLubeLoggerNow() }
            } else {
                enqueueManualLubeLoggerSync()
            }
        }
    }

    private fun enqueueManualLubeLoggerSync() {
        if (_uiState.value.lubeLoggerStatus is LubeLoggerSyncStatus.Syncing) return
        awaitingManualLubeLoggerSync = true
        // Show progress right away; the worker confirms success or failure when it finishes.
        lubeLoggerCredentialsManager.markSyncStarted()
        val request = androidx.work.OneTimeWorkRequestBuilder<LubeLoggerSyncWorker>()
            .addTag(LubeLoggerSyncWorker.TAG_MANUAL)
            .build()
        androidx.work.WorkManager.getInstance(context).enqueueUniqueWork(
            LubeLoggerSyncWorker.MANUAL_WORK_NAME,
            androidx.work.ExistingWorkPolicy.KEEP,
            request,
        )
    }

    fun setWebdavCredentials(url: String, username: String, password: String) {
        viewModelScope.launch {
            cloudBackupPreferencesManager.setWebdavUrl(url)
            cloudBackupPreferencesManager.setWebdavUsername(username)
            if (password.isNotEmpty()) {
                cloudBackupPreferencesManager.setWebdavPassword(password)
            }
            _uiState.update {
                it.copy(webdavPasswordSet = !cloudBackupPreferencesManager.getWebdavPassword().isNullOrBlank())
            }
            CloudBackupScheduler.scheduleOrCancel(context, _uiState.value.cloudSyncEnabled)
            // A local WebDAV server: ask for the local network permission now, while the user is here.
            LocalNetworkAccess.blockedHost(context, url)?.let { host -> localNetwork.ask(host) }
        }
    }

    fun syncNow() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, message = null) }
            when (val result = webDavBackupRepository.syncNow()) {
                BackupResult.Success -> _uiState.update {
                    it.copy(isSyncing = false, message = context.getString(R.string.msg_cloud_ok))
                }
                is BackupResult.Failure -> {
                    val host = result.localNetworkHost
                    _uiState.update {
                        // A blocked local server gets the permission prompt instead of an error snackbar.
                        it.copy(isSyncing = false, message = if (host == null) context.getString(R.string.msg_cloud_failed, result.message) else null)
                    }
                    if (host != null) localNetwork.ask(host) { syncNow() }
                }
            }
        }
    }

    fun testConnection(url: String, username: String, password: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, message = null) }
            when (val result = webDavBackupRepository.testConnection(url, username, password)) {
                BackupResult.Success -> _uiState.update {
                    it.copy(isBusy = false, message = context.getString(R.string.msg_connection_ok))
                }
                is BackupResult.Failure -> {
                    val host = result.localNetworkHost
                    _uiState.update {
                        it.copy(isBusy = false, message = if (host == null) context.getString(R.string.msg_connection_failed, result.message) else null)
                    }
                    if (host != null) localNetwork.ask(host) { testConnection(url, username, password) }
                }
            }
        }
    }

    fun signInGoogleDrive(
        clientId: String,
        clientSecret: String,
        openBrowser: (String) -> Unit,
        onConnected: () -> Unit = {},
    ) {
        val prefs = googleDrivePreferencesManager ?: return
        val auth = googleDriveAuthManager ?: return
        viewModelScope.launch {
            val effectiveSecret = clientSecret.trim().ifBlank { prefs.getClientSecret() }
            _uiState.update {
                it.copy(
                    isGoogleDriveWorking = true,
                    message = null,
                    googleDriveClientId = clientId.trim(),
                    googleDriveClientSecretSet = effectiveSecret.isNotBlank(),
                )
            }
            when (val res = auth.signIn(clientId, effectiveSecret, openBrowser)) {
                is com.fearmikey.garage.data.remote.gdrive.GoogleDriveAuthResult.Success -> {
                    prefs.setAutoBackupEnabled(true)
                    com.fearmikey.garage.notification.GoogleDriveBackupScheduler.scheduleOrCancel(context, enabled = true)
                    _uiState.update {
                        it.copy(
                            isGoogleDriveWorking = false,
                            googleDriveClientId = prefs.getClientId(),
                            googleDriveClientSecretSet = prefs.getClientSecret().isNotBlank(),
                            message = "Connected to Google Drive as ${res.email}",
                        )
                    }
                    onConnected()
                }
                is com.fearmikey.garage.data.remote.gdrive.GoogleDriveAuthResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isGoogleDriveWorking = false,
                            message = res.message,
                        )
                    }
                }
            }
        }
    }

    fun setGoogleDriveAutoBackupEnabled(enabled: Boolean) {
        val prefs = googleDrivePreferencesManager ?: return
        viewModelScope.launch {
            prefs.setAutoBackupEnabled(enabled)
            com.fearmikey.garage.notification.GoogleDriveBackupScheduler.scheduleOrCancel(context, enabled = enabled)
            if (enabled) {
                com.fearmikey.garage.notification.GoogleDriveBackupScheduler.enqueueAfterEdit(context)
            }
        }
    }

    fun backupToGoogleDriveNow() {
        val repo = googleDriveBackupRepository ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isGoogleDriveWorking = true, message = null) }
            when (val result = repo.backupNow()) {
                BackupResult.Success -> _uiState.update {
                    it.copy(isGoogleDriveWorking = false, message = "Backed up to Google Drive (My Garage Fleet)")
                }
                is BackupResult.Failure -> _uiState.update {
                    it.copy(isGoogleDriveWorking = false, message = "Google Drive backup failed: ${result.message}")
                }
            }
        }
    }

    fun prepareGoogleDriveRestore() {
        val repo = googleDriveBackupRepository ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isGoogleDriveWorking = true, message = null) }
            when (val check = repo.checkRemoteBackup()) {
                is com.fearmikey.garage.data.repository.RemoteDriveCheckResult.Found -> _uiState.update {
                    it.copy(isGoogleDriveWorking = false, googleDriveRemoteBackup = check.info)
                }
                com.fearmikey.garage.data.repository.RemoteDriveCheckResult.NotFound -> _uiState.update {
                    it.copy(
                        isGoogleDriveWorking = false,
                        message = "No backup found yet in Google Drive (My Garage Fleet/garage-backup.zip)",
                    )
                }
                is com.fearmikey.garage.data.repository.RemoteDriveCheckResult.Failure -> _uiState.update {
                    it.copy(isGoogleDriveWorking = false, message = check.message)
                }
            }
        }
    }

    fun dismissGoogleDriveRestorePrompt() {
        _uiState.update { it.copy(googleDriveRemoteBackup = null) }
    }

    fun confirmGoogleDriveRestore() {
        val repo = googleDriveBackupRepository ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isGoogleDriveWorking = true, googleDriveRemoteBackup = null, message = null) }
            when (val result = repo.restoreLatestBackup()) {
                BackupResult.Success -> _uiState.update {
                    it.copy(isGoogleDriveWorking = false, importSucceeded = true)
                }
                is BackupResult.Failure -> _uiState.update {
                    val message = context.getString(R.string.msg_import_failed, result.message)
                    if (result.restartRequired) {
                        it.copy(isGoogleDriveWorking = false, importFailedRestartMessage = message)
                    } else {
                        it.copy(isGoogleDriveWorking = false, message = message)
                    }
                }
            }
        }
    }

    fun disconnectGoogleDrive(clearOAuthClient: Boolean = false) {
        val auth = googleDriveAuthManager ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isGoogleDriveWorking = true, message = null) }
            com.fearmikey.garage.notification.GoogleDriveBackupScheduler.scheduleOrCancel(context, enabled = false)
            auth.disconnect(clearOAuthClient = clearOAuthClient)
            _uiState.update {
                it.copy(
                    isGoogleDriveWorking = false,
                    googleDriveRemoteBackup = null,
                    message = "Disconnected from Google Drive",
                )
            }
        }
    }

    fun showMessage(message: String) {
        _uiState.update { it.copy(message = message) }
    }

    private companion object {
        const val OBD_BLE_SCAN_DURATION_MS = 12_000L
    }

    fun consumeMessage() {
        _uiState.update { it.copy(message = null) }
    }
}
