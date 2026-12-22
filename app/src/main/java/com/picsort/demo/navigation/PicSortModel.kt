package com.picsort.demo.navigation

import android.app.Application
import android.app.PendingIntent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.picsort.demo.data.Catalog
import com.picsort.demo.data.Gallery
import com.picsort.demo.data.Samples
import com.picsort.demo.data.local.PreferencesStorage
import com.picsort.demo.data.local.ReviewScope
import com.picsort.demo.data.local.ReviewStorage
import com.picsort.demo.domain.Filter
import com.picsort.demo.domain.Media
import com.picsort.demo.domain.ReviewState
import com.picsort.demo.domain.Sort
import com.picsort.demo.domain.TrashBatch
import com.picsort.demo.domain.TrashHistory
import com.picsort.demo.domain.TrashItem
import com.picsort.demo.domain.TrashStatus
import com.picsort.demo.platform.TrashCoordinator
import com.picsort.demo.platform.GalleryAccess
import com.picsort.demo.platform.galleryAccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

enum class Appearance(val label: String) { SYSTEM("跟随系统"), LIGHT("浅色"), DARK("深色") }

sealed interface Page {
    data object Home : Page
    data object Albums : Page
    data object Review : Page
    data object Pending : Page
    data object Report : Page
    data object Settings : Page
    data object Jobs : Page
    data object Batch : Page
    data class Output(val id: String) : Page
    data class Preview(val id: String) : Page
    data class Compress(val id: String) : Page
    data class Compare(val id: String, val preset: String, val width: Int, val height: Int) : Page
}

enum class JobStatus(val label: String) {
    WAITING("等待演示"), READY("待检查 · 模拟"), SAVED("已确认 · 模拟"), CANCELLED("已取消"), FAILED("失败 · 演示格式不支持");
}

data class DemoJob(val target: Page.Compare, val status: JobStatus)

data class StartRequest(val filter: Filter, val album: String?)

data class AppState(
    val catalog: Catalog = Catalog(),
    val access: GalleryAccess = GalleryAccess(false, false, false),
    val loading: Boolean = false,
    val galleryError: Boolean = false,
    val storageReady: Boolean = false,
    val storageError: Boolean = false,
    val saving: Boolean = false,
    val trashBusy: Boolean = false,
    val trashHistory: TrashHistory = TrashHistory(),
    val newSession: StartRequest? = null,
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

    fun withCatalog(updated: Catalog, scopedAccess: GalleryAccess): AppState {
        val existing = updated.byId.keys
        val currentStack = stack.takeWhile { it !is Page.Preview || it.id in existing }
        return copy(catalog = updated, access = scopedAccess, loading = false, galleryError = false,
            review = review.project(existing), stack = currentStack.ifEmpty { listOf(Page.Home) })
    }
}

class PicSortModel(private val application: Application) : AndroidViewModel(application) {
    private val mutable = MutableStateFlow(AppState())
    private val gallery = Gallery(application)
    private val storage = ReviewStorage(application)
    val compression = CompressionQueue(application, storage.compression, viewModelScope)
    private val preferences = PreferencesStorage(application)
    private val trashCoordinator = TrashCoordinator(application)
    private val sender = Channel<PendingIntent>(Channel.BUFFERED)
    val trashRequests = sender.receiveAsFlow()
    private var activeBatch: TrashBatch? = null
    private var retained = emptyMap<ReviewScope, ReviewState>()
    private var refreshJob: Job? = null
    private var loadJob: Job? = null
    val state = mutable.asStateFlow()

    init {
        loadStorage()
        viewModelScope.launch {
            preferences.values.catch { error ->
                if (error is CancellationException) throw error
                mutable.update { it.copy(storageError = true) }
            }.collect { prefs ->
                mutable.update { it.copy(appearance = prefs.appearance, haptics = prefs.haptics,
                    sort = prefs.sort, photoPreset = prefs.photoPreset, videoPreset = prefs.videoPreset) }
            }
        }
    }

    fun loadStorage() {
        if (loadJob?.isActive == true) return
        mutable.update { it.copy(storageError = false) }
        loadJob = viewModelScope.launch {
            try {
                retained = storage.load()
                val history = storage.loadTrashHistory()
                mutable.update { app ->
                    app.copy(storageReady = true, trashHistory = history, review = saved(app).project(app.catalog.byId.keys))
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                mutable.update { it.copy(storageError = true) }
            }
        }
    }

    fun clearStorageError() = mutable.update { it.copy(storageError = false) }

    private fun scope(app: AppState) = if (app.catalog.demo) ReviewScope.DEMO else ReviewScope.GALLERY
    private fun saved(app: AppState) = retained[scope(app)] ?: ReviewState()

    fun demo(enabled: Boolean) {
        if (!state.value.storageReady || state.value.saving || state.value.trashBusy) return
        refreshJob?.cancel()
        mutable.update { app ->
            val next = app.copy(catalog = if (enabled) Catalog(Samples.media, demo = true) else Catalog(),
                stack = listOf(Page.Home), loading = false, galleryError = false, newSession = null)
            next.copy(review = saved(next).project(next.catalog.byId.keys))
        }
        if (!enabled) refresh(invalidateAccess = true)
    }

    fun refresh(invalidateAccess: Boolean = false) {
        val access = galleryAccess(application)
        if (mutable.value.catalog.demo) {
            mutable.update { it.copy(access = access) }
            return
        }
        refreshJob?.cancel()
        if (!access.granted) {
            mutable.update { it.copy(review = saved(it)).withCatalog(Catalog(), access) }
            return
        }
        mutable.update { app ->
            val visibilityChanged = invalidateAccess || app.access != access
            app.copy(catalog = if (visibilityChanged) Catalog() else app.catalog, access = access,
                loading = true, galleryError = false)
        }
        refreshJob = viewModelScope.launch {
            try {
                val catalog = gallery.read(access)
                val latest = galleryAccess(application)
                if (latest != access) {
                    refresh(invalidateAccess = true)
                } else mutable.update { it.copy(review = saved(it)).withCatalog(catalog, latest) }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: RuntimeException) {
                mutable.update { it.copy(review = saved(it)).withCatalog(Catalog(), galleryAccess(application)).copy(galleryError = true) }
            }
        }
    }

    fun go(page: Page) = mutable.update { it.copy(stack = it.stack + page) }
    fun back() = mutable.update { if (it.stack.size > 1) it.copy(stack = it.stack.dropLast(1)) else it }
    fun home() = mutable.update { it.copy(stack = listOf(Page.Home)) }
    fun resume() = mutable.update { it.copy(stack = listOf(Page.Home, Page.Review)) }

    fun start(filter: Filter, album: String? = null, new: Boolean = false) {
        val app = state.value
        if (!app.storageReady || app.saving || app.loading || app.trashBusy) return
        val prior = app.review.session
        if (prior != null && prior.ordered.isNotEmpty()) {
            if (!new && prior.filter == filter && prior.sort == app.sort && prior.album == album) {
                mutable.update { it.copy(stack = it.stack + Page.Review) }
                return
            }
            mutable.update { it.copy(newSession = StartRequest(filter, album)) }
        } else begin(filter, album)
    }

    fun cancelNewSession() = mutable.update { it.copy(newSession = null) }

    fun confirmNewSession() {
        val request = state.value.newSession ?: return
        cancelNewSession()
        begin(request.filter, request.album)
    }

    private fun begin(filter: Filter, album: String?) {
        val app = state.value
        if (!app.storageReady || app.saving || app.loading || app.trashBusy) return
        val media = app.catalog.media.filter { filter.accepts(it) && (album == null || it.album == album) }
        val albumName = app.catalog.albums.firstOrNull { it.id == album }?.name
        val label = listOfNotNull(albumName, if (filter == Filter.ALL) "全部媒体" else filter.label).joinToString(" · ")
        writeReview(app.review.start(label, app.sort.order(media).map(Media::id), filter, app.sort, album)) {
            it.copy(stack = if (it.page == Page.Albums) it.stack + Page.Review else listOf(Page.Home, Page.Review))
        }
    }

    fun commit(before: ReviewState, after: ReviewState): Job? {
        val app = state.value
        return if (app.review == before && !app.loading) writeReview(after) else null
    }

    fun restore(ids: Set<String>) = writeReview(state.value.review.restore(ids))

    fun mark(id: String) {
        val app = state.value
        if (app.loading || id !in app.catalog.byId) return
        writeReview(app.review.mark(id)) { it.copy(stack = it.stack.dropLast(1)) }
    }

    private fun writeReview(next: ReviewState, clearTrash: Boolean = false, update: (AppState) -> AppState = { it }): Job? {
        val app = state.value
        if (!app.storageReady || app.saving || app.trashBusy) return null
        val scope = scope(app)
        val before = saved(app)
        val record = next.copy(unavailable = emptySet())
        if (record == before && !clearTrash) {
            mutable.update(update)
            return null
        }
        mutable.update { it.copy(saving = true) }
        return viewModelScope.launch {
            try {
                storage.save(scope, before, record, clearTrash)
                retained = retained + (scope to record)
                mutable.update { current ->
                    val updated = current.copy(saving = false, review = saved(current).project(current.catalog.byId.keys),
                        trashHistory = if (clearTrash) TrashHistory() else current.trashHistory)
                    if (current.stack == app.stack) update(updated) else updated
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                mutable.update { it.copy(saving = false, storageError = true) }
            }
        }
    }

    private fun writePreference(change: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                change()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                mutable.update { it.copy(storageError = true) }
            }
        }
    }

    fun appearance(value: Appearance) = writePreference { preferences.appearance(value) }
    fun haptics(value: Boolean) = writePreference { preferences.haptics(value) }
    fun sort(value: Sort) = writePreference { preferences.sort(value) }
    fun preset(photo: Boolean, value: String) = writePreference { preferences.preset(photo, value) }
    fun reset() = writeReview(ReviewState(), clearTrash = !state.value.catalog.demo)

    fun requestTrash(ids: Set<String>) {
        val app = state.value
        if (app.catalog.demo || app.page != Page.Pending || !app.storageReady ||
            app.loading || app.saving || app.trashBusy) return
        val requested = app.review.pending.asSequence().filter(ids::contains)
            .mapNotNull { id -> app.catalog.byId[id]?.let { media ->
                media.uri?.let { TrashItem(id, it, media.bytes) }
            } }.take(TrashCoordinator.BATCH_LIMIT).toList()
        if (requested.isEmpty()) return
        mutable.update { it.copy(trashBusy = true) }
        viewModelScope.launch {
            try {
                val batch = TrashBatch(UUID.randomUUID().toString(), System.currentTimeMillis(),
                    trashCoordinator.prepare(requested))
                storage.beginTrash(batch)
                val allowed = batch.items.filter { it.status == TrashStatus.WAITING }
                if (allowed.isEmpty()) {
                    saveTrashResult(batch)
                } else {
                    activeBatch = batch
                    val request = try {
                        trashCoordinator.request(allowed)
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (_: RuntimeException) {
                        receiveTrashResult(approved = false, launchFailed = true)
                        return@launch
                    }
                    sender.send(request)
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                activeBatch = null
                mutable.update { it.copy(trashBusy = false, storageError = true) }
                refresh()
            }
        }
    }

    fun receiveTrashResult(approved: Boolean, launchFailed: Boolean = false) {
        val batch = activeBatch ?: return
        activeBatch = null
        viewModelScope.launch {
            try {
                val items = if (approved) trashCoordinator.verify(batch.items) else batch.items.map {
                    if (it.status != TrashStatus.WAITING) it
                    else it.copy(status = if (launchFailed) TrashStatus.FAILED else TrashStatus.CANCELLED)
                }
                saveTrashResult(batch.copy(items = items))
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                mutable.update { it.copy(trashBusy = false, storageError = true) }
                refresh()
            }
        }
    }

    private suspend fun saveTrashResult(batch: TrashBatch) {
        val history = storage.finishTrash(batch)
        val moved = batch.verified.mapTo(mutableSetOf()) { it.mediaId }
        val galleryReview = retained[ReviewScope.GALLERY] ?: ReviewState()
        retained = retained + (ReviewScope.GALLERY to galleryReview.copy(
            pending = galleryReview.pending.filterNot(moved::contains),
        ))
        mutable.update { app ->
            val catalog = Catalog(app.catalog.media.filterNot { it.id in moved })
            app.copy(trashBusy = false, trashHistory = history, catalog = catalog,
                review = saved(app).project(catalog.byId.keys),
                stack = if (app.page == Page.Report) app.stack else app.stack + Page.Report)
        }
        refresh()
    }

    fun queueCompression(item: Media, spec: com.picsort.demo.domain.CompressionSpec) {
        compression.enqueue(listOf(item to spec)) { go(Page.Jobs) }
    }

    fun markCompressedSource(id: String) {
        val app = state.value
        if (!app.catalog.demo && id in app.catalog.byId && id !in app.review.pending)
            writeReview(app.review.mark(id))
    }

    fun jobs(ids: Set<String>, status: JobStatus) = mutable.update { app ->
        app.copy(jobs = app.jobs.mapValues { (id, job) -> if (id in ids) job.copy(status = status) else job })
    }

    fun compare(target: Page.Compare) = mutable.update {
        it.copy(jobs = it.jobs + (target.id to DemoJob(target, JobStatus.READY)), stack = it.stack + target)
    }

    fun finishCompare(target: Page.Compare, confirm: Boolean, mark: Boolean) {
        val update: (AppState) -> AppState = { app ->
            val status = if (confirm) JobStatus.SAVED else JobStatus.CANCELLED
            val jobs = app.jobs + (target.id to DemoJob(target, status))
            val parent = app.stack.dropLast(1)
            app.copy(jobs = jobs, stack = if (parent.lastOrNull() is Page.Compress) parent.dropLast(1) else parent)
        }
        if (confirm && mark) writeReview(state.value.review.mark(target.id), update = update)
        else mutable.update(update)
    }
}
