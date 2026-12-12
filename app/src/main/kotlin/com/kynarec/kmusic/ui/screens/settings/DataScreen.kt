package com.kynarec.kmusic.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kynarec.kmusic.R
import com.kynarec.kmusic.enums.PopupType
import com.kynarec.kmusic.ui.viewModels.AppViewModel
import com.kynarec.kmusic.ui.viewModels.DataViewModel
import com.kynarec.kmusic.utils.SmartMessage
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.FileKitMode
import io.github.vinceglb.filekit.dialogs.openFilePicker
import io.github.vinceglb.filekit.dialogs.openFileSaver
import io.github.vinceglb.filekit.name
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinActivityViewModel
import java.time.LocalDate

@Composable
fun DataScreen(
    appViewModel: AppViewModel = koinActivityViewModel(),
    dataViewModel: DataViewModel = koinActivityViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val showControlBar = appViewModel.state.collectAsStateWithLifecycle().value.showControlBar
    val bottomPadding = if (showControlBar) 70.dp else 0.dp

    var showDeleteDatabaseDialog by remember { mutableStateOf(false) }
    var showDeleteDownloadsDialog by remember { mutableStateOf(false) }
    var pendingImportFile by remember { mutableStateOf<PlatformFile?>(null) }

    val dataUiState by dataViewModel.uiState.collectAsStateWithLifecycle()
    val isDatabaseBusy = dataUiState.isExportingDatabase || dataUiState.isImportingDatabase

    LaunchedEffect(dataUiState) {
        dataViewModel.updateStats()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        item {
            ElevatedCard() {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Header Row
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.rounded_download_24),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "Downloads",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = songsCountFormatted(dataUiState.downloadsCount),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = formatSize(dataUiState.downloadsBytes),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Stored locally on your device",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        }

                        FilledIconButton(
                            onClick = { showDeleteDownloadsDialog = true },
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier.size(42.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete all downloads",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        item {
            ElevatedCard(
                modifier = Modifier.padding(top = 12.dp) // Space between the cards
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Header Row
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Image,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary // Different color for distinction
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "Image Cache",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )

                    // Info and Action
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = formatSize(dataUiState.imageBytes),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Album covers and artist photos",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        }

                        // Delete Button
                        FilledIconButton(
                            onClick = { dataViewModel.clearImageCache() },
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                            ),
                            modifier = Modifier.size(42.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Clear image cache",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        item {
            ElevatedCard(
                modifier = Modifier.padding(top = 12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Header Row
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Storage,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "Database",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

                    // Info and Action
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = formatSize(dataUiState.databaseBytes),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Metadata, favorites, and history",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        }

                        // Delete Button (Danger action)
                        FilledIconButton(
                            onClick = { showDeleteDatabaseDialog = true },
                            enabled = !isDatabaseBusy,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            modifier = Modifier.size(42.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Clear library database",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalButton(
                            onClick = {
                                scope.launch {
                                    val dateStr = LocalDate.now().toString()
                                    val destination = runCatching {
                                        FileKit.openFileSaver(
                                            suggestedName = "kmusic_backup_$dateStr",
                                            defaultExtension = "db"
                                        )
                                    }.getOrElse { e ->
                                        SmartMessage(
                                            message = "Could not open file saver: ${e.message}",
                                            type = PopupType.Error,
                                            context = context
                                        )
                                        null
                                    }
                                    if (destination != null) {
                                        dataViewModel.exportDatabase(destination) { result ->
                                            result.onSuccess {
                                                SmartMessage(
                                                    message = "Database exported successfully",
                                                    type = PopupType.Success,
                                                    context = context
                                                )
                                            }.onFailure { e ->
                                                SmartMessage(
                                                    message = "Export failed: ${e.message}",
                                                    type = PopupType.Error,
                                                    durationLong = true,
                                                    context = context
                                                )
                                            }
                                        }
                                    }
                                }
                            },
                            enabled = !isDatabaseBusy,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (dataUiState.isExportingDatabase) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Upload,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(if (dataUiState.isExportingDatabase) "Exporting…" else "Export")
                        }

                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val pickedFile = runCatching {
                                        FileKit.openFilePicker(mode = FileKitMode.Single)
                                    }.getOrElse { e ->
                                        SmartMessage(
                                            message = "Could not open file picker: ${e.message}",
                                            type = PopupType.Error,
                                            context = context
                                        )
                                        null
                                    }
                                    if (pickedFile != null) {
                                        pendingImportFile = pickedFile
                                    }
                                }
                            },
                            enabled = !isDatabaseBusy,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (dataUiState.isImportingDatabase) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(if (dataUiState.isImportingDatabase) "Importing…" else "Import")
                        }
                    }
                }
            }
        }

        if (showControlBar) {
            item {
                Spacer(Modifier.height(bottomPadding))
            }
        }
    }
    if (showDeleteDatabaseDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDatabaseDialog = false },
            title = { Text("Wipe Database?") },
            text = { Text("This will delete all your playlists, favorites, and history.") },
            confirmButton = {
                TextButton(onClick = {
                    dataViewModel.clearDatabase()
                    showDeleteDatabaseDialog = false
                }) { Text("Clear Everything", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDatabaseDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDeleteDownloadsDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDownloadsDialog = false },
            title = { Text("Delete All Downloads?") },
            text = { Text("This will delete all your downloaded songs.") },
            confirmButton = {
                TextButton(onClick = {
                    dataViewModel.clearEntireDownloadCache()
                    showDeleteDownloadsDialog = false
                }) { Text("Clear Downloads", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDownloadsDialog = false }) { Text("Cancel") }
            }
        )
    }

    pendingImportFile?.let { fileToImport ->
        AlertDialog(
            onDismissRequest = { pendingImportFile = null },
            title = { Text("Import Database?") },
            text = {
                Text(
                    "Importing \"${fileToImport.name}\" will overwrite all your current playlists, favorites, and history, and restart the app."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingImportFile = null
                        dataViewModel.importDatabase(fileToImport) { errorMessage ->
                            SmartMessage(
                                message = "Import failed: $errorMessage",
                                type = PopupType.Error,
                                durationLong = true,
                                context = context
                            )
                        }
                    }
                ) {
                    Text("Import & Restart", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingImportFile = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

fun formatSize(bytes: Long): String {
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0

    return when {
        gb >= 1.0 -> "%.2f GB".format(gb)
        mb >= 1.0 -> "%.2f MB".format(mb)
        kb >= 1.0 -> "%.2f KB".format(kb)
        else -> "$bytes Bytes"
    }
}

fun songsCountFormatted(count: Int): String {
    val songText = if (count == 1) "song" else "songs"
    return "$count $songText"
}