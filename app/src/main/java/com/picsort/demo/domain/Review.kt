package com.picsort.demo.domain

import java.util.Locale

enum class Kind(val label: String) { PHOTO("照片"), VIDEO("视频") }
enum class Filter(val label: String) {
    ALL("全部"), PHOTO("照片"), VIDEO("视频");

    fun accepts(item: Media) = this == ALL || name == item.kind.name
}
enum class Sort(val label: String) {
    NEWEST("最近拍摄"), OLDEST("最早拍摄"), LARGEST("文件从大到小"), SMALLEST("文件从小到大");

    fun order(media: List<Media>): List<Media> {
        val comparator = when (this) {
            NEWEST -> compareByDescending<Media> { it.timestamp }
            OLDEST -> compareBy<Media> { it.timestamp }
            LARGEST -> compareByDescending<Media> { it.bytes }
            SMALLEST -> compareBy<Media> { it.bytes == null }.thenBy { it.bytes }
        }
        return media.sortedWith(comparator.thenBy { it.id })
    }
}

data class Media(
    val id: String,
    val name: String,
    val art: Int,
    val album: String,
    val day: Int,
    val bytes: Long?,
    val width: Int,
    val height: Int,
    val duration: Int = 0,
    val uri: String? = null,
    val albumLabel: String = album,
    val mediaKind: Kind = if (duration == 0) Kind.PHOTO else Kind.VIDEO,
    val timestamp: Long = day.toLong(),
    val dateLabel: String = "2026年12月${day}日",
    val generation: Long? = null,
    val taken: Long? = null,
) {
    val kind = mediaKind
    val date = dateLabel
    val dimensions = if (width > 0 && height > 0) "$width × $height" else "尺寸未知"
    val time = clock(duration)
}

fun clock(seconds: Int) = "%02d:%02d".format(Locale.ROOT, seconds / 60, seconds % 60)
fun size(bytes: Long?) = if (bytes == null) "大小未知" else if (bytes < 1_000_000) {
    "%.0f KB".format(Locale.ROOT, bytes / 1000.0)
} else {
    "%.1f MB".format(Locale.ROOT, bytes / 1_000_000.0)
}

data class Session(
    val label: String,
    val ordered: List<String>,
    val current: String? = null,
    val viewed: Set<String> = emptySet(),
    val filter: Filter = Filter.ALL,
    val sort: Sort = Sort.NEWEST,
    val album: String? = null,
) {
    fun focus(id: String?) = copy(current = id, viewed = if (id == null) viewed else viewed + id)
}

data class ReviewState(
    val session: Session? = null,
    val pending: List<String> = emptyList(),
    val unavailable: Set<String> = emptySet(),
) {
    val available: List<String> by lazy(LazyThreadSafetyMode.NONE) {
        val marked = pending.toSet()
        session?.ordered.orEmpty().filter { it !in unavailable && it !in marked }
    }
    val currentId = session?.current?.takeUnless { it in unavailable }
    val index: Int by lazy(LazyThreadSafetyMode.NONE) { available.indexOf(currentId) }
    val canUndo get() = pending.any { it !in unavailable }

    fun start(label: String, ids: List<String>, filter: Filter = Filter.ALL,
              sort: Sort = Sort.NEWEST, album: String? = null): ReviewState {
        return copy(session = Session(label, ids, filter = filter, sort = sort, album = album)
            .focus(ids.firstOrNull { it !in pending }))
    }

    fun project(visible: Set<String>): ReviewState {
        val currentSession = session
        val hidden = (currentSession?.ordered.orEmpty() + pending).filterNot(visible::contains).toSet()
        if (currentSession == null || currentSession.current in visible) return copy(unavailable = hidden)
        val marked = pending.toSet()
        val oldIndex = currentSession.ordered.indexOf(currentSession.current)
        val after = currentSession.ordered.drop(oldIndex + 1).firstOrNull { it in visible && it !in marked }
        val before = currentSession.ordered.take(oldIndex.coerceAtLeast(0)).lastOrNull { it in visible && it !in marked }
        val fallback = after ?: before
        return copy(session = if (fallback == null) currentSession else currentSession.focus(fallback),
            unavailable = hidden)
    }

    fun neighbor(step: Int): String? =
        if (index < 0) null else available.getOrNull(index + step)

    fun navigate(step: Int): ReviewState {
        val id = neighbor(step) ?: return this
        return copy(session = session?.focus(id))
    }

    fun mark(id: String): ReviewState {
        if (id in pending || id in unavailable) return this
        val updated = if (session?.current == id) {
            session.focus(neighbor(1) ?: neighbor(-1))
        } else session
        return copy(session = updated, pending = pending + id)
    }

    fun restore(ids: Set<String>, focus: String? = null): ReviewState {
        val currentSession = session
        val restored = pending.filterNot(ids::contains)
        val newFocus = when {
            currentSession == null -> null
            focus in currentSession.ordered && focus in ids && focus !in unavailable -> focus
            currentSession.current != null && currentSession.current !in unavailable -> currentSession.current
            else -> currentSession.ordered.firstOrNull { it !in restored && it !in unavailable } ?: currentSession.current
        }
        return copy(pending = restored, session = currentSession?.focus(newFocus))
    }

    fun undo(): ReviewState {
        val id = pending.lastOrNull { it !in unavailable } ?: return this
        return restore(setOf(id), id)
    }
}

fun swipeStep(fraction: Float, velocityPx: Float, velocityThreshold: Float): Int {
    val sameDirection = fraction * velocityPx > 0
    val passedThreshold = kotlin.math.abs(fraction) >= .22f
    val fling = kotlin.math.abs(fraction) >= .035f && sameDirection &&
        kotlin.math.abs(velocityPx) >= velocityThreshold
    return if (passedThreshold || fling) if (fraction < 0f) 1 else -1 else 0
}
