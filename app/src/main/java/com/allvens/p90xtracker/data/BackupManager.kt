package com.allvens.p90xtracker.data

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import androidx.room.withTransaction
import com.allvens.p90xtracker.data.database.AppDatabase
import com.allvens.p90xtracker.data.model.DayProgress
import com.allvens.p90xtracker.data.model.UserPlan
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonDeserializer
import com.google.gson.JsonPrimitive
import com.google.gson.JsonSerializer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Manages backup and restore operations for the app
 */
class BackupManager(
    private val context: Context,
    private val database: AppDatabase,
    private val settingsManager: SettingsManager
) {
    
    private val gson: Gson = GsonBuilder()
        .setPrettyPrinting()
        // Without this Gson reflects into java.time.LocalDate's private fields and needs
        // Unsafe to read them back. Serialise the ISO string Room already uses instead.
        .registerTypeAdapter(
            LocalDate::class.java,
            JsonSerializer<LocalDate> { src, _, _ -> JsonPrimitive(src.toString()) }
        )
        .registerTypeAdapter(
            LocalDate::class.java,
            JsonDeserializer { json, _, _ ->
                if (json.isJsonObject) {
                    // Backups written before this adapter existed: {"year":..,"month":..,"day":..}
                    val o = json.asJsonObject
                    LocalDate.of(
                        o.get("year").asInt,
                        o.get("month").asInt,
                        o.get("day").asInt
                    )
                } else {
                    LocalDate.parse(json.asString)
                }
            }
        )
        .create()

    private companion object {
        const val BACKUP_VERSION = 1
    }
    
    data class BackupData(
        val version: Int,
        val timestamp: String,
        val userPlan: UserPlan?,
        val dayProgress: List<DayProgress>,
        val settings: BackupSettings
    )
    
    data class BackupSettings(
        // JSON name kept for older backups. Holds the folder-picker tree URI now; a persisted
        // grant doesn't survive reinstall, so on restore the user may need to pick it again.
        val videoFolderPath: String,
        val isDarkMode: Boolean?
    )
    
    data class BackupFile(
        val uri: Uri,
        val displayName: String,
        val lastModified: Long
    )
    
    /**
     * Create a backup automatically in Documents/P90XTracker folder
     * Also cleans up backups older than 2 weeks
     */
    suspend fun createBackupAutomatically(): Uri? = withContext(Dispatchers.IO) {
        try {
            // Clean up old backups first
            cleanupOldBackups()
            
            // Use MediaStore for Android 10+ or direct file access for older versions
            val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                createBackupUsingMediaStore()
            } else {
                createBackupUsingDirectFile()
            }
            
            // Mark that a backup has been created
            if (uri != null) {
                settingsManager.setHasCreatedBackup(true)
            }
            
            uri
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Create a backup and save to the given folder URI (for user-selected folders)
     */
    suspend fun createBackup(folderUri: Uri): Uri? = withContext(Dispatchers.IO) {
        try {
            val backupData = collectBackupData()
            val json = gson.toJson(backupData)
            
            val timestamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
                .withZone(ZoneId.systemDefault())
                .format(Instant.now())
            val filename = "p90x_backup_$timestamp.json"
            
            val docUri = DocumentsContract.buildDocumentUriUsingTree(
                folderUri, 
                DocumentsContract.getTreeDocumentId(folderUri)
            )
            
            val newFileUri = DocumentsContract.createDocument(
                context.contentResolver,
                docUri,
                "application/json",
                filename
            )
            
            if (newFileUri != null) {
                context.contentResolver.openOutputStream(newFileUri)?.use { output ->
                    output.write(json.toByteArray())
                }
                // Mark that a backup has been created
                settingsManager.setHasCreatedBackup(true)
                return@withContext newFileUri
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        null
    }
    
    private suspend fun createBackupUsingMediaStore(): Uri? {
        try {
            val backupData = collectBackupData()
            val json = gson.toJson(backupData)
            
            val timestamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
                .withZone(ZoneId.systemDefault())
                .format(Instant.now())
            val filename = "p90x_backup_$timestamp.json"
            
            // Use MediaStore to create file in Documents/P90XTracker
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val contentValues = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, filename)
                    put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "application/json")
                    put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, 
                        "${Environment.DIRECTORY_DOCUMENTS}/P90XTracker")
                }
                
                val uri = resolver.insert(
                    android.provider.MediaStore.Files.getContentUri("external"),
                    contentValues
                )
                
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { output ->
                        output.write(json.toByteArray())
                    }
                    return uri
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return null
    }
    
    private suspend fun createBackupUsingDirectFile(): Uri? {
        try {
            val backupData = collectBackupData()
            val json = gson.toJson(backupData)
            
            val timestamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
                .withZone(ZoneId.systemDefault())
                .format(Instant.now())
            val filename = "p90x_backup_$timestamp.json"
            
            // Create folder in Documents directory
            @Suppress("DEPRECATION")
            val documentsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
            val backupDir = java.io.File(documentsDir, "P90XTracker")
            
            if (!backupDir.exists()) {
                backupDir.mkdirs()
            }
            
            val backupFile = java.io.File(backupDir, filename)
            backupFile.writeText(json)
            
            return Uri.fromFile(backupFile)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return null
    }
    
    /**
     * Import backup from a file URI
     */
    suspend fun importBackup(fileUri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val json = context.contentResolver.openInputStream(fileUri)?.use { input ->
                input.bufferedReader().readText()
            } ?: return@withContext false

            val backupData = gson.fromJson(json, BackupData::class.java)
                ?: return@withContext false
            if (backupData.version > BACKUP_VERSION) return@withContext false

            restoreBackupData(backupData)
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }
    
    /**
     * Clean up old backups, keeping only the last 2 weeks (14 days)
     */
    suspend fun cleanupOldBackups() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cleanupOldBackupsMediaStore()
            } else {
                cleanupOldBackupsDirectFile()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
    
    private fun cleanupOldBackupsMediaStore() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val twoWeeksAgo = System.currentTimeMillis() - (14 * 24 * 60 * 60 * 1000L)
                
                val selection = "${android.provider.MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? AND " +
                        "${android.provider.MediaStore.MediaColumns.DISPLAY_NAME} LIKE ? AND " +
                        "${android.provider.MediaStore.MediaColumns.DATE_MODIFIED} < ?"
                val selectionArgs = arrayOf(
                    "%${Environment.DIRECTORY_DOCUMENTS}/P90XTracker%",
                    "p90x_backup_%.json",
                    (twoWeeksAgo / 1000).toString()
                )
                
                resolver.delete(
                    android.provider.MediaStore.Files.getContentUri("external"),
                    selection,
                    selectionArgs
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
    
    private fun cleanupOldBackupsDirectFile() {
        try {
            @Suppress("DEPRECATION")
            val documentsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
            val backupDir = java.io.File(documentsDir, "P90XTracker")
            
            if (backupDir.exists() && backupDir.isDirectory) {
                val twoWeeksAgo = System.currentTimeMillis() - (14 * 24 * 60 * 60 * 1000L)
                val backupFiles = backupDir.listFiles { file ->
                    file.name.startsWith("p90x_backup_") && file.name.endsWith(".json")
                } ?: return
                
                backupFiles.forEach { file ->
                    if (file.lastModified() < twoWeeksAgo) {
                        file.delete()
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
    
    /**
     * List all backup files in the given folder URI
     */
    suspend fun listBackups(folderUri: Uri): List<BackupFile> = withContext(Dispatchers.IO) {
        val backups = mutableListOf<BackupFile>()
        
        try {
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
                folderUri,
                DocumentsContract.getTreeDocumentId(folderUri)
            )
            
            val cursor = context.contentResolver.query(
                childrenUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED
                ),
                null, null, null
            )
            
            cursor?.use {
                while (it.moveToNext()) {
                    val name = it.getString(0)
                    val docId = it.getString(1)
                    val modified = it.getLong(2)
                    
                    if (name.startsWith("p90x_backup_") && name.endsWith(".json")) {
                        val fileUri = DocumentsContract.buildDocumentUriUsingTree(folderUri, docId)
                        backups.add(BackupFile(fileUri, name, modified))
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        
        // Sort by last modified, newest first
        backups.sortedByDescending { it.lastModified }
    }
    
    /**
     * Collect all data to backup
     */
    private suspend fun collectBackupData(): BackupData {
        val userPlan = database.userPlanDao().getActivePlanOnce()
        val dayProgress = if (userPlan != null) {
            database.dayProgressDao().getAllProgressOnce(userPlan.planType)
        } else {
            emptyList()
        }
        
        val videoFolderPath = settingsManager.videoFolderUri.first()?.toString() ?: ""
        val isDarkMode = settingsManager.isDarkMode.first()
        
        return BackupData(
            version = BACKUP_VERSION,
            timestamp = Instant.now().toString(),
            userPlan = userPlan,
            dayProgress = dayProgress,
            settings = BackupSettings(
                videoFolderPath = videoFolderPath,
                isDarkMode = isDarkMode
            )
        )
    }
    
    /**
     * Restore data from backup
     */
    private suspend fun restoreBackupData(backupData: BackupData) {
        // One transaction: a failure part-way through must not leave an empty database.
        database.withTransaction {
            database.userPlanDao().deleteAllPlans()
            database.dayProgressDao().deleteAll()

            backupData.userPlan?.let { plan ->
                database.userPlanDao().insertPlan(plan)
            }
            if (backupData.dayProgress.isNotEmpty()) {
                database.dayProgressDao().insertAll(backupData.dayProgress)
            }
        }

        // Restore settings
        // A tree URI only works with a persisted grant, which never survives a reinstall or a
        // different device. Restoring one blindly would clobber a working folder selection, so
        // only apply it when this device still holds the grant; otherwise leave the current
        // selection alone.
        backupData.settings.videoFolderPath
            .takeIf { it.startsWith("content://") }
            ?.let(Uri::parse)
            ?.takeIf { uri ->
                context.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission }
            }
            ?.let { settingsManager.setVideoFolderUri(it) }
        settingsManager.setDarkMode(backupData.settings.isDarkMode)
    }
}
