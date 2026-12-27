package com.fearmikey.garage.ui.settings

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.fearmikey.garage.data.repository.RemoteDriveBackupInfo

/**
 * Material 3 Expressive card for Google Drive Backup & Restore inside Settings → Data & Sync.
 */
@Composable
fun GoogleDriveBackupCard(
    uiState: SettingsUiState,
    onOpenSetup: () -> Unit,
    onToggleAutoBackup: (Boolean) -> Unit,
    onBackupNow: () -> Unit,
    onRestoreNow: () -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val working = uiState.isGoogleDriveWorking || uiState.isBusy

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !working) { onOpenSetup() },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (uiState.googleDriveConnected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    },
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        imageVector = when {
                            uiState.googleDriveLastBackupError != null -> Icons.Filled.Error
                            uiState.googleDriveConnected -> Icons.Filled.CloudDone
                            else -> Icons.Filled.CloudUpload
                        },
                        contentDescription = null,
                        tint = when {
                            uiState.googleDriveLastBackupError != null -> MaterialTheme.colorScheme.error
                            uiState.googleDriveConnected -> MaterialTheme.colorScheme.onPrimaryContainer
                            else -> MaterialTheme.colorScheme.onSecondaryContainer
                        },
                        modifier = Modifier.padding(10.dp),
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Google Drive Backup",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    val subtitle = when {
                        uiState.isGoogleDriveWorking -> "Working with Google Drive…"
                        uiState.googleDriveConnected -> {
                            val email = uiState.googleDriveAccountEmail.ifBlank { "Google Account" }
                            val last = uiState.googleDriveLastBackupTimestamp?.let { ts ->
                                DateUtils.getRelativeTimeSpanString(
                                    ts,
                                    System.currentTimeMillis(),
                                    DateUtils.MINUTE_IN_MILLIS,
                                ).toString()
                            }
                            if (last != null) "$email · Last backup $last" else "$email · Not backed up yet"
                        }
                        else -> "Back up & restore both cars across phones via Google Drive"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (uiState.isGoogleDriveWorking) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                } else {
                    IconButton(onClick = onOpenSetup) {
                        Icon(Icons.Filled.Settings, contentDescription = "Configure Google Drive")
                    }
                }
            }

            if (!uiState.googleDriveLastBackupError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = uiState.googleDriveLastBackupError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (!uiState.googleDriveConnected) {
                Button(
                    onClick = onOpenSetup,
                    enabled = !working,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Set up Google Drive")
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleAutoBackup(!uiState.googleDriveAutoBackupEnabled) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Automatic Drive Backup",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "Saves to My Garage Fleet/garage-backup.zip after changes & daily",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = uiState.googleDriveAutoBackupEnabled,
                        onCheckedChange = onToggleAutoBackup,
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilledTonalButton(
                        onClick = onBackupNow,
                        enabled = !working,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Back up now")
                    }
                    OutlinedButton(
                        onClick = onRestoreNow,
                        enabled = !working,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Restore")
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDisconnect, enabled = !working) {
                        Icon(Icons.Filled.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Disconnect", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
fun GoogleDriveConfigDialog(
    uiState: SettingsUiState,
    onSignIn: (clientId: String, clientSecret: String) -> Unit,
    onDisconnect: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    var clientId by remember(uiState.googleDriveClientId) { mutableStateOf(uiState.googleDriveClientId) }
    var clientSecret by remember { mutableStateOf("") }
    var showGuide by remember { mutableStateOf(uiState.googleDriveClientId.isBlank()) }

    AlertDialog(
        onDismissRequest = { if (!uiState.isGoogleDriveWorking) onDismissRequest() },
        shape = RoundedCornerShape(28.dp),
        title = { Text("Google Drive Setup") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (uiState.googleDriveConnected) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                text = "Connected as ${uiState.googleDriveAccountEmail.ifBlank { "Google Account" }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }

                Text(
                    text = "Uses private OAuth 2.0 (drive.file scope only — the app can only see its own My Garage Fleet backup folder).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showGuide = !showGuide },
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "2-Minute Google Cloud Setup Guide",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Icon(
                                imageVector = if (showGuide) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        AnimatedVisibility(visible = showGuide) {
                            Column(
                                modifier = Modifier.padding(top = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "1. Open console.cloud.google.com and create a free project (e.g. My Garage Fleet).",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Text(
                                    text = "2. APIs & Services → Library → enable Google Drive API.",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Text(
                                    text = "3. Google Auth Platform → Audience → External → add your Gmail(s) under Test users.",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Text(
                                    text = "4. Clients → Create Client → Desktop app → paste Client ID & Client Secret below.",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = clientId,
                    onValueChange = { clientId = it },
                    label = { Text("OAuth Client ID (Desktop app)") },
                    placeholder = { Text("xxxx.apps.googleusercontent.com") },
                    singleLine = true,
                    enabled = !uiState.isGoogleDriveWorking,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = clientSecret,
                    onValueChange = { clientSecret = it },
                    label = {
                        Text(
                            if (uiState.googleDriveClientSecretSet) {
                                "OAuth Client Secret (saved — leave blank to keep)"
                            } else {
                                "OAuth Client Secret"
                            },
                        )
                    },
                    placeholder = { Text("GOCSPX-…") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    enabled = !uiState.isGoogleDriveWorking,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (uiState.isGoogleDriveWorking) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text(
                            text = "Waiting for Google sign-in in browser…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSignIn(clientId, clientSecret) },
                enabled = !uiState.isGoogleDriveWorking && clientId.isNotBlank(),
                shape = RoundedCornerShape(999.dp),
            ) {
                Text(if (uiState.googleDriveConnected) "Reconnect Google" else "Sign in with Google")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (uiState.googleDriveConnected) {
                    TextButton(
                        onClick = {
                            onDisconnect()
                            onDismissRequest()
                        },
                        enabled = !uiState.isGoogleDriveWorking,
                    ) {
                        Text("Sign out", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(
                    onClick = onDismissRequest,
                    enabled = !uiState.isGoogleDriveWorking,
                ) {
                    Text("Cancel")
                }
            }
        },
    )
}

@Composable
fun GoogleDriveRestoreConfirmDialog(
    remoteBackup: RemoteDriveBackupInfo,
    onConfirm: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    val context = LocalContext.current
    val modifiedText = remoteBackup.modifiedTimeMs?.let { ts ->
        DateUtils.formatDateTime(
            context,
            ts,
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_SHOW_TIME,
        )
    } ?: "Unknown date"
    val sizeText = remoteBackup.sizeBytes?.let { Formatter.formatShortFileSize(context, it) } ?: "Unknown size"

    AlertDialog(
        onDismissRequest = onDismissRequest,
        shape = RoundedCornerShape(28.dp),
        title = { Text("Restore from Google Drive?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "This will replace all vehicles, maintenance logs, and photos on this phone with the backup stored in your Google Drive.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                HorizontalDivider()
                Text(
                    text = "File: My Garage Fleet/${remoteBackup.name}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = "Last updated: $modifiedText ($sizeText)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Replace & Restore", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text("Cancel")
            }
        },
    )
}
