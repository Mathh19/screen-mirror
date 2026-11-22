package io.screenmirror.media

import android.app.RecoverableSecurityException
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import io.screenmirror.domain.SavedVideo
import java.io.IOException

/** Where Recorder writes and the gallery reads (S-08: the app's own MediaStore folder, no file paths). */
internal val VIDEO_DIR = "${Environment.DIRECTORY_MOVIES}/ScreenMirror"

internal fun videoCollection(): Uri = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

val SavedVideo.uri: Uri get() = ContentUris.withAppendedId(videoCollection(), id)

/**
 * RN-18: the app's videos in Movies/ScreenMirror, last written first. Without a storage permission MediaStore only returns
 * the files this app owns; pending ones (a recording in progress) are left out by default. Throws when the query fails.
 */
fun queryVideos(resolver: ContentResolver): List<SavedVideo> {
    val projection = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.DATE_ADDED,
        MediaStore.Video.VideoColumns.DURATION, MediaStore.MediaColumns.SIZE)
    // MediaStore stores the folder with a trailing slash; the bare form is a cheap guard against OEM variations.
    val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} IN (?, ?)"
    // BUG-05: by when the file was finished, not started: a recording that outlived a replay save is the newest one.
    val order = "${MediaStore.MediaColumns.DATE_MODIFIED} DESC, ${MediaStore.MediaColumns._ID} DESC"
    val cursor = resolver.query(videoCollection(), projection, selection, arrayOf("$VIDEO_DIR/", VIDEO_DIR), order)
        ?: throw IOException("MediaStore query failed")
    return cursor.use { c ->
        buildList {
            while (c.moveToNext()) {
                // getLong() is 0 for a NULL column (e.g. a file MediaStore hasn't scanned yet): no duration tag then.
                add(SavedVideo(c.getLong(0), c.getString(1).orEmpty(), c.getLong(2) * MS_PER_SECOND, c.getLong(3), c.getLong(4)))
            }
        }
    }
}

private const val MS_PER_SECOND = 1_000L

/** What a delete or rename did. */
sealed interface EditResult {
    data object Done : EditResult

    /**
     * The file belongs to another install (RN-18): the system has to ask the user first. [applied] = on RESULT_OK the
     * system already did the edit (API 30+ delete request); otherwise the edit must be run again with `retry = true`.
     */
    class NeedsConsent(val request: IntentSender, val applied: Boolean) : EditResult

    class Failed(val detail: String?) : EditResult
}

/** [retry] = after the user's consent: a 2nd SecurityException is a failure, not another consent loop. */
fun deleteVideo(resolver: ContentResolver, uri: Uri, retry: Boolean = false): EditResult =
    edit(resolver, uri, delete = true, retry) { resolver.delete(uri, null, null) }

/** [displayName] comes validated by [io.screenmirror.domain.renameError]; MediaStore renames the file on disk. */
fun renameVideo(resolver: ContentResolver, uri: Uri, displayName: String, retry: Boolean = false): EditResult =
    edit(resolver, uri, delete = false, retry) {
        resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, displayName) }, null, null)
    }

private fun edit(resolver: ContentResolver, uri: Uri, delete: Boolean, retry: Boolean, op: () -> Int): EditResult = try {
    if (op() > 0) EditResult.Done else EditResult.Failed("nenhuma linha alterada")
} catch (e: SecurityException) {
    when {
        retry -> EditResult.Failed(e.message)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
            val request = if (delete) MediaStore.createDeleteRequest(resolver, listOf(uri)) else MediaStore.createWriteRequest(resolver, listOf(uri))
            EditResult.NeedsConsent(request.intentSender, applied = delete)
        }
        e is RecoverableSecurityException -> EditResult.NeedsConsent(e.userAction.actionIntent.intentSender, applied = false) // API 29
        else -> EditResult.Failed(e.message)
    }
} catch (e: Exception) {
    EditResult.Failed(e.message ?: e.javaClass.simpleName)
}
