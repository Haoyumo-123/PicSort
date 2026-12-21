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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.Callable

enum class ReviewScope { GALLERY, DEMO }

class ReviewStorage(context: Context) {
    private val database = Room.databaseBuilder(context, ReviewDatabase::class.java, "review.db").build()
    private val dao = database.review()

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

    suspend fun save(scope: ReviewScope, before: ReviewState, after: ReviewState) = withContext(Dispatchers.IO) {
        database.runInTransaction {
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
}

internal inline fun <reified T : Enum<T>> enumValueOr(value: String?, fallback: T): T =
    enumValues<T>().firstOrNull { it.name == value } ?: fallback
