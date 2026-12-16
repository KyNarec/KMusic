package com.kynarec.kmusic.ui.viewModels

import android.app.Application
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.Log
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import com.kynarec.kmusic.data.db.KmusicDatabase
import com.kynarec.kmusic.data.db.entities.Song
import com.kynarec.kmusic.service.DownloadService
import com.kynarec.kmusic.service.PlayerServiceModern
import com.kynarec.kmusic.service.innertube.playSongById
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.copyTo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.milliseconds

@OptIn(UnstableApi::class)
class DataViewModel (
    private val application: Application,
    private val downloadManager: DownloadManager,
    private val downloadCache: SimpleCache,
    private val database: KmusicDatabase
) : ViewModel() {
    private val _uiState = MutableStateFlow(DataUiState())
    val uiState: StateFlow<DataUiState> = _uiState.asStateFlow()

    private val _downloadingSongs = MutableStateFlow<Map<String, Int>>(emptyMap())
    val downloadingSongs: StateFlow<Map<String, Int>> = _downloadingSongs.asStateFlow()

    private val _completedDownloadIds = MutableStateFlow<Set<String>>(emptySet())
    val completedDownloadIds: StateFlow<Set<String>> = _completedDownloadIds.asStateFlow()

    init {
        observeDownloads()
        updateStats()
    }

    fun updateStats() {
        Log.i("DataViewModel", downloadCache.cacheSpace.toString())
        val dbName = KmusicDatabase.DATABASE_NAME
        val dbFile = application.getDatabasePath(dbName)
        val dbDir = dbFile.parentFile
        val dbBytes =
            dbDir?.listFiles()?.filter { it.name.startsWith(dbName) }?.sumOf { it.length() } ?: 0L
        val coilCacheDir = File(application.cacheDir, "image_cache")
        val imgBytes = if (coilCacheDir.exists()) {
            coilCacheDir.walkTopDown().map { it.length() }.sum()
        } else 0L

        val downloadsCount = getDownloadedSongsCount()
        val downloadsBytes = getDownloadSize()
        _uiState.update {
            it.copy(
                downloadsCount = downloadsCount,
                downloadsBytes = downloadsBytes,
                imageBytes = imgBytes,
                databaseBytes = dbBytes
            )
        }
    }

    private fun observeDownloads() {
        viewModelScope.launch(Dispatchers.IO) {
            while (true) {
                val downloading = mutableMapOf<String, Int>()
                val completed = mutableSetOf<String>()

                val cursor = downloadManager.downloadIndex.getDownloads()
                try {
                    while (cursor.moveToNext()) {
                        val download = cursor.download
                        when (download.state) {
                            Download.STATE_COMPLETED -> completed.add(download.request.id)
                            Download.STATE_DOWNLOADING, Download.STATE_QUEUED, Download.STATE_RESTARTING -> {
                                downloading[download.request.id] = download.percentDownloaded.toInt()
                            }
                            else -> completed.remove(download.request.id)
                        }
                    }
                } finally {
                    cursor.close()
                }

                _downloadingSongs.value = downloading
                _completedDownloadIds.value = completed

                delay((if (downloading.isEmpty()) 1000 else 500).milliseconds)
            }
        }
    }

    fun addDownload(song: Song) {
        val context = application.applicationContext
        viewModelScope.launch {
            val uri = playSongById(song.id)
            if (uri == "NA" || uri.isEmpty()) return@launch

            val imageRequest = coil.request.ImageRequest.Builder(context)
                .data(song.thumbnail)
                .size(600, 600)
                .precision(coil.size.Precision.EXACT)
                .build()
            context.imageLoader.enqueue(imageRequest)

            val downloadRequest = DownloadRequest.Builder(
                song.id,
                uri.toUri()
            )
                .setCustomCacheKey(song.id)
                .setData(song.title.toByteArray(Charsets.UTF_8))
                .build()

            androidx.media3.exoplayer.offline.DownloadService.sendAddDownload(
                context,
                DownloadService::class.java,
                downloadRequest,
                /* foreground = */ false
            )
            Log.i("MusicViewModel", "Sent request to add download: ${song.id}")

        }
        updateStats()
    }

    fun addDownloads(songs: List<Song>) {
        val context = application.applicationContext
        viewModelScope.launch {
            songs.forEach { song ->
                if (_completedDownloadIds.value.any { it == song.id }) return@forEach

                val uri = playSongById(song.id)
                if (uri == "NA" || uri.isEmpty()) return@forEach

                val imageRequest = coil.request.ImageRequest.Builder(context)
                    .data(song.thumbnail)
                    .size(600, 600)
                    .precision(coil.size.Precision.EXACT)
                    .build()
                context.imageLoader.enqueue(imageRequest)

                val downloadRequest = DownloadRequest.Builder(
                    song.id,
                    uri.toUri()
                )
                    .setCustomCacheKey(song.id)
                    .setData(song.title.toByteArray(Charsets.UTF_8))
                    .build()

                androidx.media3.exoplayer.offline.DownloadService.sendAddDownload(
                    context,
                    DownloadService::class.java,
                    downloadRequest,
                    /* foreground = */ false
                )
                Log.i("MusicViewModel", "Sent request to add download: ${song.id}")
            }

        }
        updateStats()
    }

    fun removeDownload(song: Song) {
        val context = application.applicationContext
        androidx.media3.exoplayer.offline.DownloadService.sendRemoveDownload(
            context,
            DownloadService::class.java,
            song.id,
            /* foreground = */ false
        )
        Log.i("MusicViewModel", "Sent request to remove download: ${song.id}")
        updateStats()
    }

    fun removeDownloads(songs: List<Song>) {
        val context = application.applicationContext
        songs.forEach { song ->
            androidx.media3.exoplayer.offline.DownloadService.sendRemoveDownload(
                context,
                DownloadService::class.java,
                song.id,
                /* foreground = */ false
            )
            Log.i("MusicViewModel", "Sent request to remove download: ${song.id}")
        }
        updateStats()
    }

    fun removeAllDownloads() {
        val context = application.applicationContext
        androidx.media3.exoplayer.offline.DownloadService.sendRemoveAllDownloads(
            context,
            DownloadService::class.java,
            /* foreground = */ false
        )
        Log.i("MusicViewModel", "Sent request to remove ALL downloads")
        updateStats()
    }

    fun removeAllDownloading() {
        val context = application.applicationContext
        downloadingSongs.value.forEach { (songId, _) ->
            androidx.media3.exoplayer.offline.DownloadService.sendSetStopReason(
                context,
                DownloadService::class.java,
                songId,
                Download.STATE_STOPPED,
                /* foreground = */ false
            )
        }

    }

    fun isSongDownloaded(songId: String): Boolean {
        val download = downloadManager.downloadIndex.getDownload(songId)
        return download != null && download.state == Download.STATE_COMPLETED
    }

    fun getDownloadedSongsCount(): Int {
        val cursor = downloadManager.downloadIndex.getDownloads()
        var count = 0
        try {
            while (cursor.moveToNext()) {
                if (cursor.download.state == Download.STATE_COMPLETED) count++
            }
        } finally {
            cursor.close()
        }
        return count
    }
    fun clearEntireDownloadCache() {
        viewModelScope.launch(Dispatchers.IO) {
            val allKeys = downloadCache.keys

            allKeys.forEach { key ->
                downloadCache.removeResource(key)
            }
            downloadManager.removeAllDownloads()
            updateStats()
            Log.i("MusicViewModel", "Cache is now completely empty.")
        }
    }

    fun getDownloadSize(): Long =
        downloadCache.cacheSpace

    @kotlin.OptIn(ExperimentalCoilApi::class)
    fun clearImageCache() {
        val imageLoader = application.imageLoader
        imageLoader.diskCache?.clear()
        imageLoader.memoryCache?.clear()
        updateStats()
    }

    fun clearDatabase() {
        viewModelScope.launch(Dispatchers.IO) {
            database.clearAllTables()
            Log.i("MusicViewModel", "Database library cleared successfully")
            updateStats()
        }
    }

    fun exportDatabase(
        destination: PlatformFile,
        onComplete: (Result<Unit>) -> Unit
    ) {
        if (_uiState.value.isExportingDatabase || _uiState.value.isImportingDatabase) return
        _uiState.update { it.copy(isExportingDatabase = true) }

        viewModelScope.launch(Dispatchers.IO) {
            val tempExportFile = File(application.cacheDir, "kmusic_export_temp.db")
            val result = try {
                if (tempExportFile.exists()) {
                    tempExportFile.delete()
                }
                val escapedPath = tempExportFile.absolutePath.replace("'", "''")
                database.openHelper.writableDatabase.execSQL("VACUUM INTO '$escapedPath'")

                if (!tempExportFile.exists() || tempExportFile.length() == 0L) {
                    throw IOException("Failed to create database backup file.")
                }

                PlatformFile(tempExportFile) copyTo destination
                Log.i("DataViewModel", "Database exported successfully")
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("DataViewModel", "Failed to export database", e)
                Result.failure(e)
            } finally {
                tempExportFile.delete()
                _uiState.update { it.copy(isExportingDatabase = false) }
            }

            withContext(Dispatchers.Main) {
                onComplete(result)
            }
        }
    }

    fun importDatabase(
        source: PlatformFile,
        onError: (String) -> Unit
    ) {
        if (_uiState.value.isExportingDatabase || _uiState.value.isImportingDatabase) return
        _uiState.update { it.copy(isImportingDatabase = true) }

        viewModelScope.launch(Dispatchers.IO) {
            val stagingDbName = "kmusic_import_staging.db"
            val stagingDbFile = application.getDatabasePath(stagingDbName)
            val readyDbFile = application.getDatabasePath("kmusic_import_ready.db")

            try {
                stagingDbFile.parentFile?.mkdirs()
                deleteDatabaseFiles(stagingDbFile)
                deleteDatabaseFiles(readyDbFile)

                // 1. Copy user-selected file to staging path
                source copyTo PlatformFile(stagingDbFile)

                // 2. Validate SQLite header, integrity, version bounds, and core KMusic tables
                validateImportedSqliteFile(stagingDbFile)

                // 3. Open via Room to run all required migrations (e.g. v11 -> v13) and schema validation
                //    before touching the active database, then compact into a single standalone .db file.
                val stagingRoomDb = KmusicDatabase.buildDatabase(application, stagingDbName)
                try {
                    val writableDb = stagingRoomDb.openHelper.writableDatabase
                    val escapedReadyPath = readyDbFile.absolutePath.replace("'", "''")
                    writableDb.execSQL("VACUUM INTO '$escapedReadyPath'")
                } finally {
                    stagingRoomDb.close()
                }

                if (!readyDbFile.exists() || readyDbFile.length() == 0L) {
                    throw IOException("Failed to prepare migrated database.")
                }

                // 4. Stop background playback service and close the live Room database
                runCatching {
                    application.stopService(Intent(application, PlayerServiceModern::class.java))
                }
                KmusicDatabase.closeDatabase()

                // 5. Override the old database file (removing -wal / -shm / -journal sidecars)
                val targetDbFile = application.getDatabasePath(KmusicDatabase.DATABASE_NAME)
                deleteDatabaseFiles(targetDbFile)

                if (!readyDbFile.renameTo(targetDbFile)) {
                    readyDbFile.copyTo(targetDbFile, overwrite = true)
                }

                deleteDatabaseFiles(stagingDbFile)
                deleteDatabaseFiles(readyDbFile)

                Log.i("DataViewModel", "Database imported and migrated successfully; restarting app")
                withContext(Dispatchers.Main) {
                    restartApplication()
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isImportingDatabase = false) }
                throw e
            } catch (e: Exception) {
                Log.e("DataViewModel", "Failed to import database", e)
                deleteDatabaseFiles(stagingDbFile)
                deleteDatabaseFiles(readyDbFile)
                _uiState.update { it.copy(isImportingDatabase = false) }
                withContext(Dispatchers.Main) {
                    onError(e.message ?: "Unknown error while importing database.")
                }
            }
        }
    }

    private fun validateImportedSqliteFile(file: File) {
        if (!file.exists() || file.length() < 100L) {
            throw IllegalArgumentException("Selected file is empty or too small to be a SQLite database.")
        }

        val expectedHeader = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
        val header = ByteArray(16)
        file.inputStream().use { input ->
            val bytesRead = input.read(header)
            if (bytesRead < 16 || !header.contentEquals(expectedHeader)) {
                throw IllegalArgumentException("Selected file is not a valid SQLite (.db) file.")
            }
        }

        SQLiteDatabase.openDatabase(
            file.absolutePath,
            null,
            SQLiteDatabase.OPEN_READWRITE
        ).use { sqliteDb ->
            sqliteDb.rawQuery("PRAGMA quick_check", null).use { cursor ->
                val checkResult = if (cursor.moveToFirst()) cursor.getString(0) else null
                if (!checkResult.equals("ok", ignoreCase = true)) {
                    throw IllegalArgumentException("Database integrity check failed ($checkResult).")
                }
            }

            val version = sqliteDb.version
            if (version < KmusicDatabase.MIN_SUPPORTED_IMPORT_VERSION) {
                throw IllegalArgumentException(
                    "Database version ($version) is older than the minimum supported version (${KmusicDatabase.MIN_SUPPORTED_IMPORT_VERSION})."
                )
            }
            if (version > KmusicDatabase.CURRENT_VERSION) {
                throw IllegalArgumentException(
                    "Database version ($version) was created by a newer version of KMusic (current: ${KmusicDatabase.CURRENT_VERSION})."
                )
            }

            val tables = mutableSetOf<String>()
            sqliteDb.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { cursor ->
                while (cursor.moveToNext()) {
                    tables.add(cursor.getString(0))
                }
            }
            val requiredTables = listOf("Song", "Playlist", "SongPlaylistMap", "Album", "Artist")
            val missing = requiredTables.filterNot { it in tables }
            if (missing.isNotEmpty()) {
                throw IllegalArgumentException(
                    "Selected database is not a valid KMusic backup (missing tables: ${missing.joinToString()})."
                )
            }
        }
    }

    private fun deleteDatabaseFiles(dbFile: File) {
        val parent = dbFile.parentFile ?: return
        val baseName = dbFile.name
        listOf(
            baseName,
            "$baseName-wal",
            "$baseName-shm",
            "$baseName-journal"
        ).forEach { name ->
            File(parent, name).delete()
        }
    }

    private fun restartApplication() {
        val launchIntent = application.packageManager
            .getLaunchIntentForPackage(application.packageName)
            ?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
        if (launchIntent != null) {
            application.startActivity(launchIntent)
        }
        Runtime.getRuntime().exit(0)
    }
}

@Serializable
data class DataUiState(
    val downloadsCount: Int = 0,
    val downloadsBytes: Long = 0,
    val imageBytes: Long = 0,
    val databaseBytes: Long = 0,
    val isExportingDatabase: Boolean = false,
    val isImportingDatabase: Boolean = false
)