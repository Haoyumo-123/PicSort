package com.picsort.demo.data.local

import android.content.Context
import androidx.room.Room
import com.picsort.demo.data.local.ReviewRows.EntryRow
import com.picsort.demo.data.local.ReviewRows.MarkRow
import com.picsort.demo.data.local.ReviewRows.SessionRow
import com.picsort.demo.domain.Filter
import com.picsort.demo.domain.ReviewState
import com.picsort.demo.domain.Session
import com.picsort.demo.domain.Sort
import com.picsort.demo.domain.TrashBatch
import com.picsort.demo.domain.TrashHistory
import com.picsort.demo.domain.TrashItem
import com.picsort.demo.domain.TrashStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.Callable

enum class ReviewScope { GALLERY, DEMO }

class ReviewStorage(context: Context) {
    private val database = Room.databaseBuilder(context, ReviewDatabase::class.java, "review.db")
        .addMigrations(ReviewDatabase.MIGRATION_1_2, ReviewDatabase.MIGRATION_2_3).build()
    val compression = CompressionStorage(database.compression())
    private val dao = database.review()
    private val trash = database.trash()

    suspend fun load(): Map<ReviewScope, ReviewState> = withContext(Dispatchers.IO) {
        database.runInTransaction(Callable {
            ReviewScope.entries.associateWith { scope ->
                val session = dao.session(scope.name)?.let { row ->
                    val entries = dao.entries(scope.name)
                    Session(
                        label = row.label,
                        ordered = entries.map { it.mediaId },
                        current = row.currentId,
                        viewed = entries.filter { it.viewed }.mapTo(mutableSetOf()) { it.mediaId },
                        filter = enumValueOr(row.filter, Filter.ALL),
                        sort = enumValueOr(row.sort, Sort.NEWEST),
                        album = row.album,
                    )
                }
                ReviewState(session, dao.marks(scope.name).map { it.mediaId })
            }
        })
    }

    suspend fun save(scope: ReviewScope, before: ReviewState, after: ReviewState, clearTrash: Boolean = false) = withContext(Dispatchers.IO) {
        database.runInTransaction {
            if (clearTrash) trash.clearHistory()
            val previous = before.session
            val session = after.session
            if (session == null) {
                if (previous != null) dao.removeSession(scope.name)
            } else if (session != previous) {
                dao.saveSession(SessionRow(scope.name, session.label, session.filter.name, session.sort.name,
                    session.album, session.current))
                if (previous == null || previous.ordered != session.ordered ||
                    !session.viewed.containsAll(previous.viewed)) {
                    dao.clearEntries(scope.name)
                    dao.addEntries(session.ordered.mapIndexed { position, mediaId ->
                        EntryRow(scope.name, mediaId, position, mediaId in session.viewed)
                    })
                } else {
                    (session.viewed - previous.viewed).forEach { dao.markViewed(scope.name, it) }
                }
            }

            val oldMarks = before.pending.toSet()
            val newMarks = after.pending.toSet()
            (oldMarks - newMarks).forEach { dao.removeMark(scope.name, it) }
            if (after.pending.any { it !in oldMarks }) {
                var order = dao.lastMarkOrder(scope.name)
                after.pending.filterNot(oldMarks::contains).forEach {
                    dao.insertMark(MarkRow(scope.name, it, ++order))
                }
            }
        }
    }
    suspend fun loadTrashHistory(): TrashHistory = withContext(Dispatchers.IO) {
        database.runInTransaction(Callable {
            trash.interruptWaitingItems()
            trashHistory()
        })
    }

    suspend fun beginTrash(batch: TrashBatch) = withContext(Dispatchers.IO) {
        database.runInTransaction {
            trash.insertBatch(TrashRows.BatchRow(batch.id, batch.startedAt))
            trash.insertItems(batch.rows())
        }
    }

    suspend fun finishTrash(batch: TrashBatch): TrashHistory = withContext(Dispatchers.IO) {
        database.runInTransaction(Callable {
            trash.updateItems(batch.rows())
            batch.verified.forEach { dao.removeMark(ReviewScope.GALLERY.name, it.mediaId) }
            trashHistory()
        })
    }

    private fun trashHistory(): TrashHistory {
        val latest = trash.latestBatch()?.let { batch ->
            TrashBatch(batch.id, batch.startedAt, trash.items(batch.id).map {
                TrashItem(it.mediaId, it.uri, it.bytes, enumValueOr(it.status, TrashStatus.UNVERIFIED))
            })
        }
        return TrashHistory(latest, trash.verifiedSizes().distinctBy { it.mediaId }.associate { it.mediaId to it.bytes })
    }

    private fun TrashBatch.rows() = items.map { TrashRows.ItemRow(id, it.mediaId, it.uri, it.bytes, it.status.name) }

}

internal inline fun <reified T : Enum<T>> enumValueOr(value: String?, fallback: T): T =
    enumValues<T>().firstOrNull { it.name == value } ?: fallback
