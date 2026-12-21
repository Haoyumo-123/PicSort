package com.picsort.demo.navigation

import androidx.lifecycle.ViewModel
import com.picsort.demo.data.Samples
import com.picsort.demo.domain.Filter
import com.picsort.demo.domain.Media
import com.picsort.demo.domain.ReviewState
import com.picsort.demo.domain.Sort
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class Appearance(val label: String) { SYSTEM("跟随系统"), LIGHT("浅色"), DARK("深色") }

sealed interface Page {
    data object Home : Page
    data object Albums : Page
    data object Review : Page
    data object Pending : Page
    data object Report : Page
    data object Settings : Page
    data object Jobs : Page
    data class Preview(val id: String) : Page
    data class Compress(val id: String) : Page
    data class Compare(val id: String, val preset: String, val width: Int, val height: Int) : Page
}

enum class JobStatus(val label: String) {
    WAITING("等待演示"), READY("待检查 · 模拟"), SAVED("已确认 · 模拟"), CANCELLED("已取消"), FAILED("失败 · 演示格式不支持");
}

data class DemoJob(val target: Page.Compare, val status: JobStatus)

data class AppState(
    val review: ReviewState = ReviewState(),
    val stack: List<Page> = listOf(Page.Home),
    val appearance: Appearance = Appearance.SYSTEM,
    val haptics: Boolean = true,
    val sort: Sort = Sort.NEWEST,
    val photoPreset: String = "均衡",
    val videoPreset: String = "高清 1080P",
    val jobs: Map<String, DemoJob> = mapOf(
        "wave" to DemoJob(Page.Compare("wave", "高清 1080P", 576, 324), JobStatus.WAITING),
        "sunset" to DemoJob(Page.Compare("sunset", "均衡", 440, 209), JobStatus.READY),
        "architecture" to DemoJob(Page.Compare("architecture", "均衡", 444, 224), JobStatus.FAILED),
    ),
) {
    val page get() = stack.last()
}

class PicSortModel : ViewModel() {
    private val mutable = MutableStateFlow(AppState())
    val state = mutable.asStateFlow()

    fun go(page: Page) = mutable.update { it.copy(stack = it.stack + page) }
    fun back() = mutable.update { if (it.stack.size > 1) it.copy(stack = it.stack.dropLast(1)) else it }
    fun home() = mutable.update { it.copy(stack = listOf(Page.Home)) }
    fun resume() = mutable.update { it.copy(stack = listOf(Page.Home, Page.Review)) }

    fun start(filter: Filter, album: String? = null) = mutable.update { app ->
        val media = Samples.media.filter { filter.accepts(it) && (album == null || it.album == album) }
        val label = listOfNotNull(album, if (filter == Filter.ALL) "全部媒体" else filter.label).joinToString(" · ")
        app.copy(
            review = app.review.start(label, app.sort.order(media).map(Media::id)),
            stack = if (app.page == Page.Albums) app.stack + Page.Review else listOf(Page.Home, Page.Review),
        )
    }

    fun commit(before: ReviewState, after: ReviewState) =
        mutable.update { if (it.review == before) it.copy(review = after) else it }

    fun restore(ids: Set<String>) = mutable.update { it.copy(review = it.review.restore(ids)) }
    fun mark(id: String) = mutable.update { app ->
        app.copy(review = app.review.mark(id), stack = app.stack.dropLast(1))
    }

    fun appearance(value: Appearance) = mutable.update { it.copy(appearance = value) }
    fun haptics(value: Boolean) = mutable.update { it.copy(haptics = value) }
    fun sort(value: Sort) = mutable.update { it.copy(sort = value) }
    fun preset(photo: Boolean, value: String) = mutable.update {
        if (photo) it.copy(photoPreset = value) else it.copy(videoPreset = value)
    }
    fun reset() = mutable.update { it.copy(review = ReviewState()) }

    fun jobs(ids: Set<String>, status: JobStatus) = mutable.update { app ->
        app.copy(jobs = app.jobs.mapValues { (id, job) -> if (id in ids) job.copy(status = status) else job })
    }

    fun compare(target: Page.Compare) = mutable.update {
        it.copy(
            jobs = it.jobs + (target.id to DemoJob(target, JobStatus.READY)),
            stack = it.stack + target,
        )
    }

    fun finishCompare(target: Page.Compare, confirm: Boolean, mark: Boolean) = mutable.update { app ->
        val status = if (confirm) JobStatus.SAVED else JobStatus.CANCELLED
        val jobs = app.jobs + (target.id to DemoJob(target, status))
        val review = if (confirm && mark) app.review.mark(target.id) else app.review
        val parent = app.stack.dropLast(1)
        app.copy(review = review, jobs = jobs, stack = if (parent.lastOrNull() is Page.Compress) parent.dropLast(1) else parent)
    }
}
