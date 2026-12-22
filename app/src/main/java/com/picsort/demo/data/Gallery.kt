package com.picsort.demo.data

import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.os.Bundle
import android.os.CancellationSignal
import android.provider.MediaStore
import android.content.ContentResolver
import android.net.Uri
import com.picsort.demo.domain.Kind
import com.picsort.demo.domain.Media
import com.picsort.demo.domain.Sort
import com.picsort.demo.platform.GalleryAccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class MediaAlbum(val id: String, val name: String, val cover: Media)

data class Catalog(val media: List<Media> = emptyList(), val demo: Boolean = false) {
    val byId = media.associateBy(Media::id)
    val albums = Sort.NEWEST.order(media).groupBy(Media::album).map { (key, items) ->
        MediaAlbum(key, items.first().albumLabel, items.first())
    }
}

class Gallery(private val context: Context) {
    private val resolver = context.contentResolver
    private val pageSize = 160

    suspend fun read(access: GalleryAccess): Catalog = withContext(Dispatchers.IO) {
        if (!access.granted) return@withContext Catalog()
        val media = mutableListOf<Media>()
        for (volume in MediaStore.getExternalVolumeNames(context).sorted()) {
            val version = MediaStore.getVersion(context, volume)
            if (access.photos || access.selected) {
                readKind(volume, version, MediaStore.Images.Media.getContentUri(volume), Kind.PHOTO, media)
            }
            if (access.videos || access.selected) {
                readKind(volume, version, MediaStore.Video.Media.getContentUri(volume), Kind.VIDEO, media)
            }
        }
        Catalog(media)
    }

    private suspend fun readKind(volume: String, version: String, collection: Uri, kind: Kind, out: MutableList<Media>) {
        var after = -1L
        val projection = arrayOf("_id", "_display_name", "_size", "width", "height", "datetaken", "date_modified",
            "bucket_id", "bucket_display_name", "orientation", "generation_added", "date_added", "generation_modified") +
            if (kind == Kind.VIDEO) arrayOf("duration") else emptyArray()
        val dateFormat = SimpleDateFormat("yyyy年M月d日", Locale.SIMPLIFIED_CHINESE)
        while (true) {
            currentCoroutineContext().ensureActive()
            val args = Bundle().apply {
                putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "_id > ? AND is_pending = 0 AND is_trashed = 0")
                putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf(after.toString()))
                putStringArray(ContentResolver.QUERY_ARG_SORT_COLUMNS, arrayOf("_id"))
                putInt(ContentResolver.QUERY_ARG_SORT_DIRECTION, ContentResolver.QUERY_SORT_DIRECTION_ASCENDING)
                putInt(ContentResolver.QUERY_ARG_LIMIT, pageSize)
            }
            val page = suspendCancellableCoroutine { continuation ->
                val cancellation = CancellationSignal()
                continuation.invokeOnCancellation { cancellation.cancel() }
                try {
                    val result = resolver.query(collection, projection, args, cancellation)?.use { cursor ->
                        buildList {
                            val idx = projection.associateWith(cursor::getColumnIndexOrThrow)
                            while (size < pageSize && cursor.moveToNext()) {
                                if (!continuation.isActive) break
                                val id = cursor.getLong(idx.getValue("_id"))
                                val uri = ContentUris.withAppendedId(collection, id).toString()
                                val taken = cursor.number(idx.getValue("datetaken"))
                                val modified = cursor.number(idx.getValue("date_modified"))?.times(1000)
                                val date = taken ?: modified
                                val rotation = cursor.getInt(idx.getValue("orientation"))
                                val w = cursor.getInt(idx.getValue("width"))
                                val h = cursor.getInt(idx.getValue("height"))
                                val rotated = rotation == 90 || rotation == 270
                                val duration = idx["duration"]?.let { cursor.number(it) } ?: 0L
                                val bucket = cursor.getString(idx.getValue("bucket_id")) ?: "unknown"
                                val bucketName = cursor.getString(idx.getValue("bucket_display_name")) ?: "其他"
                                val item = Media(
                                     id = stableMediaId(uri, version, cursor.getLong(idx.getValue("generation_added")),
                                        cursor.getLong(idx.getValue("date_added"))),
                                    name = cursor.getString(idx.getValue("_display_name")) ?: "未命名媒体",
                                    art = 0, album = "$volume:$bucket", day = 0,
                                    bytes = cursor.number(idx.getValue("_size")),
                                    width = if (rotated) h else w, height = if (rotated) w else h,
                                    duration = (duration / 1000).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                                    uri = uri, albumLabel = bucketName, mediaKind = kind,
                                    generation = cursor.number(idx.getValue("generation_modified")), taken = taken,
                                    timestamp = date ?: 0, dateLabel = date?.let {
                                        dateFormat.format(Date(it)) + if (taken == null) "（修改）" else ""
                                    } ?: "日期未知",
                                )
                                add(id to item)
                            }
                        }
                    }.orEmpty()
                    continuation.resume(result)
                } catch (error: Exception) {
                    continuation.resumeWithException(error)
                }
            }
            if (page.isEmpty()) break
            out += page.map { it.second }
            after = page.last().first
            if (page.size < pageSize) break
        }
    }

    private fun Cursor.number(index: Int): Long? = if (isNull(index)) null else getLong(index).takeIf { it > 0L }
}

internal fun stableMediaId(uri: String, version: String, generationAdded: Long, dateAdded: Long): String =
    "$uri#${version.length}:$version:$generationAdded:$dateAdded"
