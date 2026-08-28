package com.allvens.p90xtracker.data

import android.content.ContentResolver
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract

/**
 * Finds workout videos inside the folder the user picked with the system folder picker.
 *
 * Reads go through the DocumentsProvider that owns the tree, not through MediaStore, so a
 * folder hidden from media players (a leading dot, or a `.nomedia` marker) still works. The
 * old `java.io.File` lookup needed READ_MEDIA_VIDEO, which only unlocks files MediaStore has
 * classified as video - and it classifies hidden folders as nothing, so those were invisible
 * to the app as well as to the player.
 */
object VideoLibrary {

    private val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "avi", "m4v")

    /** Snapshot of a folder: lower-cased workout name -> document Uri. */
    class Index internal constructor(private val byName: Map<String, Uri>) {
        val size: Int get() = byName.size
        fun find(workoutName: String): Uri? = byName[workoutName.trim().lowercase()]
    }

    /**
     * Lookup key for a file name, or null when it isn't a video we play.
     * "Chest & Back.MP4" -> "chest & back". Pure; covered by VideoLibraryTest.
     */
    fun videoKey(displayName: String): String? {
        val dot = displayName.lastIndexOf('.')
        if (dot <= 0) return null
        if (displayName.substring(dot + 1).lowercase() !in VIDEO_EXTENSIONS) return null
        return displayName.substring(0, dot).trim().lowercase().ifEmpty { null }
    }

    /**
     * Lists the picked folder and its immediate subfolders. Blocking - call on Dispatchers.IO.
     *
     * Null means the tree can't be read: the grant was revoked, the folder was deleted, or the
     * stored value predates the folder picker. Callers show "choose the folder again".
     */
    fun index(context: Context, treeUri: Uri): Index? {
        val resolver = context.contentResolver
        val rootId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return null
        val byName = HashMap<String, Uri>()
        val subfolders = ArrayList<String>()
        try {
            // Precedence is deliberate and deterministic: a file in the picked folder itself
            // wins over a same-named one in a subfolder, and subfolders are visited in name
            // order rather than whatever order the provider happens to return.
            val rootReadable = listChildren(resolver, treeUri, rootId) { name, id, isDir ->
                if (isDir) subfolders += id else add(byName, treeUri, name, id)
            }
            if (!rootReadable) return null
            subfolders.sort()
            for (folderId in subfolders) {
                // One unreadable subfolder shouldn't hide the rest of the library.
                listChildren(resolver, treeUri, folderId) { name, id, isDir ->
                    if (!isDir) add(byName, treeUri, name, id)
                }
            }
        } catch (e: Exception) {
            // SecurityException when the grant is gone; the provider throws
            // IllegalArgumentException / UnsupportedOperationException for a vanished tree.
            return null
        }
        return Index(byName)
    }

    private fun add(byName: MutableMap<String, Uri>, treeUri: Uri, name: String, docId: String) {
        val key = videoKey(name) ?: return
        byName.putIfAbsent(key, DocumentsContract.buildDocumentUriUsingTree(treeUri, docId))
    }

    /** False when the provider refuses the query - callers must not mistake that for "empty". */
    private inline fun listChildren(
        resolver: ContentResolver,
        treeUri: Uri,
        parentDocId: String,
        onChild: (name: String, docId: String, isDir: Boolean) -> Unit
    ): Boolean {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val cursor = resolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_MIME_TYPE
            ),
            null, null, null
        ) ?: return false
        cursor.use {
            while (it.moveToNext()) {
                val name = it.getString(0)
                val id = it.getString(1)
                if (name == null || id == null) continue
                // A provider that omits the MIME column would otherwise hide whole subfolders.
                val mime = it.getString(2)
                    ?: resolver.getType(DocumentsContract.buildDocumentUriUsingTree(treeUri, id))
                onChild(name, id, mime == DocumentsContract.Document.MIME_TYPE_DIR)
            }
        }
        return true
    }

    /** Duration in whole minutes, or null if the file can't be probed. Blocking. */
    fun durationMinutes(context: Context, uri: Uri): Int? = try {
        MediaMetadataRetriever().use { retriever ->
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.let { (it / 60_000).toInt() }
        }
    } catch (e: Exception) {
        null
    }

    /** Short label for a picked tree: "primary:Videos/.P90X" -> ".P90X". */
    fun folderLabel(treeUri: Uri): String =
        runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?.substringAfterLast(':')
            ?.substringAfterLast('/')
            ?.ifBlank { null }
            ?: treeUri.toString()
}
