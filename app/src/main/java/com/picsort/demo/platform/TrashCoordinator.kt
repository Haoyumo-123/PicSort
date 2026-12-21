package com.picsort.demo.platform

import android.app.PendingIntent
import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import androidx.core.net.toUri
import com.picsort.demo.data.stableMediaId
import com.picsort.demo.domain.TrashItem
import com.picsort.demo.domain.TrashStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class TrashInspection { ACTIVE, TRASHED, CHANGED, UNKNOWN }

internal fun preflightStatus(inspection: TrashInspection): TrashStatus = when (inspection) {
    TrashInspection.ACTIVE -> TrashStatus.WAITING
    TrashInspection.CHANGED -> TrashStatus.CHANGED
    TrashInspection.TRASHED, TrashInspection.UNKNOWN -> TrashStatus.UNVERIFIED
}

internal fun verifiedStatus(inspection: TrashInspection): TrashStatus = when (inspection) {
    TrashInspection.TRASHED -> TrashStatus.VERIFIED
    TrashInspection.ACTIVE -> TrashStatus.FAILED
    TrashInspection.CHANGED -> TrashStatus.CHANGED
    TrashInspection.UNKNOWN -> TrashStatus.UNVERIFIED
}

class TrashCoordinator(private val context: Context) {
    suspend fun prepare(items: List<TrashItem>): List<TrashItem> = withContext(Dispatchers.IO) {
        require(items.size <= BATCH_LIMIT)
        items.map { it.copy(status = preflightStatus(inspect(it))) }
    }

    suspend fun request(items: List<TrashItem>): PendingIntent = withContext(Dispatchers.IO) {
        require(items.isNotEmpty() && items.size <= BATCH_LIMIT)
        val uris = items.map { it.uri.toUri() }
        require(uris.all(::isMediaUri) && uris.distinct().size == uris.size)
        check(items.all { inspect(it) == TrashInspection.ACTIVE })
        MediaStore.createTrashRequest(context.contentResolver, uris, true)
    }

    suspend fun verify(items: List<TrashItem>): List<TrashItem> = withContext(Dispatchers.IO) {
        items.map { item ->
            if (item.status != TrashStatus.WAITING) item
            else item.copy(status = verifiedStatus(inspect(item)))
        }
    }

    private fun inspect(item: TrashItem): TrashInspection {
        val uri = item.uri.toUri()
        if (!isMediaUri(uri)) return TrashInspection.CHANGED
        val columns = arrayOf("generation_added", "date_added", "is_trashed", "is_pending")
        val args = Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE)
        }
        return try {
            val version = MediaStore.getVersion(context, MediaStore.getVolumeName(uri))
            context.contentResolver.query(uri, columns, args, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use TrashInspection.UNKNOWN
                val identity = stableMediaId(uri.toString(), version, cursor.getLong(0), cursor.getLong(1))
                when {
                    identity != item.mediaId -> TrashInspection.CHANGED
                    cursor.getInt(3) != 0 -> TrashInspection.UNKNOWN
                    cursor.isNull(2) -> TrashInspection.UNKNOWN
                    cursor.getInt(2) == 1 -> TrashInspection.TRASHED
                    else -> TrashInspection.ACTIVE
                }
            } ?: TrashInspection.UNKNOWN
        } catch (_: RuntimeException) {
            TrashInspection.UNKNOWN
        }
    }

    companion object {
        const val BATCH_LIMIT = 200

        private fun isMediaUri(uri: Uri): Boolean {
            val segments = uri.pathSegments
            return uri.scheme == ContentResolver.SCHEME_CONTENT && uri.authority == MediaStore.AUTHORITY &&
                segments.size == 4 && segments[1] in setOf("images", "video") && segments[2] == "media" &&
                segments[3].toLongOrNull() != null
        }
    }
}
