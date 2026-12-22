package com.picsort.demo.navigation

import android.content.Context
import com.picsort.demo.data.local.CompressionStorage
import com.picsort.demo.domain.*
import com.picsort.demo.platform.CompressionEngine
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

data class CompressionQueueState(
    val jobs: List<CompressionJob> = emptyList(),
    val ready: Boolean = false,
    val activeId: String? = null,
    val progress: Int? = null,
    val error: String? = null,
)

class CompressionQueue(context: Context, private val store: CompressionStorage, private val scope: CoroutineScope) {
    val engine = CompressionEngine(context)
    private val mutable = MutableStateFlow(CompressionQueueState())
    val state = mutable.asStateFlow()
    private val changes = Mutex()
    private var foreground = false
    private var runRequested = false
    private var runner: Job? = null
    private var currentTask: Deferred<OutputMedia>? = null
    private var cancelStatus = CompressionStatus.CANCELLED

    init {
        action {
            val existing = store.load()
            val recovered = existing.map { record ->
                when (record.status) {
                    CompressionStatus.RUNNING -> {
                        removeDraft(record)
                        record.copy(status = CompressionStatus.INTERRUPTED)
                    }
                    CompressionStatus.SAVING -> recoverPublish(record)
                    CompressionStatus.INTERRUPTED -> if (record.publishedUri != null) recoverPublish(record) else record
                    CompressionStatus.READY -> if (draftValid(record)) record else {
                        removeDraft(record)
                        record.copy(status = CompressionStatus.INTERRUPTED, output = null)
                    }
                    CompressionStatus.SAVED, CompressionStatus.CANCELLED, CompressionStatus.FAILED -> {
                        removeDraft(record)
                        record
                    }
                    else -> record
                }
            }
            val changed = recovered.filterIndexed { i, item -> item != existing[i] }
            if (changed.isNotEmpty()) store.save(changed)
            mutable.value = CompressionQueueState(jobs = recovered, ready = true)
        }
    }

    fun foreground(value: Boolean) {
        foreground = value
        if (!value) {
            runRequested = false
            cancelStatus = CompressionStatus.INTERRUPTED
            currentTask?.cancel()
        }
    }

    fun enqueue(items: List<Pair<Media, CompressionSpec>>, completed: () -> Unit = {}) = action {
        if (!mutable.value.ready) return@action
        val created = items.distinctBy { it.first.id }.filter { it.first.uri != null }.map { (item, spec) ->
            CompressionJob(UUID.randomUUID().toString(), item, spec, System.currentTimeMillis())
        }
        if (created.isEmpty()) return@action
        changes.withLock { persist(created) }
        completed()
        resume()
    }

    fun resume() {
        if (!foreground || !mutable.value.ready) return
        runRequested = true
        if (runner?.isActive == true) return
        runner = action {
            try {
                while (foreground && runRequested) {
                    val job = changes.withLock {
                        val waiting = mutable.value.jobs.firstOrNull { it.status == CompressionStatus.WAITING }
                        waiting?.copy(status = CompressionStatus.RUNNING, error = null)?.also { persist(listOf(it)) }
                    } ?: break
                    mutable.update { it.copy(activeId = job.id, progress = null) }
                    val task = scope.async { engine.encode(job) { percent ->
                        mutable.update { if (it.activeId == job.id) it.copy(progress = percent) else it }
                    } }
                    currentTask = task
                    cancelStatus = CompressionStatus.CANCELLED
                    if (!foreground) {
                        cancelStatus = CompressionStatus.INTERRUPTED
                        task.cancel()
                    }
                    val result = try {
                        job.copy(status = CompressionStatus.READY, output = task.await())
                    } catch (cancel: CancellationException) {
                        currentCoroutineContext().ensureActive()
                        removeDraft(job)
                        job.copy(status = cancelStatus)
                    } catch (error: Exception) {
                        removeDraft(job)
                        job.copy(status = CompressionStatus.FAILED, error = errorMessage(error))
                    } finally {
                        currentTask = null
                    }
                    changes.withLock { persist(listOf(result)) }
                    mutable.update { it.copy(activeId = null, progress = null) }
                }
            } finally {
                mutable.update { it.copy(activeId = null, progress = null) }
            }
        }
    }

    fun cancel(id: String) {
        if (state.value.activeId == id) {
            cancelStatus = CompressionStatus.CANCELLED
            currentTask?.cancel()
        } else updateWaiting(setOf(id))
    }

    fun cancelWaiting() = updateWaiting(state.value.jobs.mapTo(mutableSetOf()) { it.id })

    private fun updateWaiting(ids: Set<String>) = action {
        changes.withLock {
            val waiting = state.value.jobs.filter { it.id in ids && it.status == CompressionStatus.WAITING }
            if (waiting.isNotEmpty()) persist(waiting.map { it.copy(status = CompressionStatus.CANCELLED) })
        }
    }

    fun retry(id: String) = action {
        changes.withLock {
            val job = state.value.jobs.find { it.id == id } ?: return@withLock
            if (job.status !in setOf(CompressionStatus.FAILED, CompressionStatus.INTERRUPTED, CompressionStatus.CANCELLED))
                return@withLock
            if (job.publishedUri != null) {
                persist(listOf(recoverPublish(job)))
            } else {
                persist(listOf(job.copy(status = CompressionStatus.WAITING, error = null, output = null)))
            }
        }
        resume()
    }

    fun discard(id: String, completed: () -> Unit) = action {
        changes.withLock {
            val job = state.value.jobs.find { it.id == id && it.status == CompressionStatus.READY } ?: return@withLock
            persist(listOf(job.copy(status = CompressionStatus.CANCELLED, output = null)))
            removeDraft(job)
            completed()
        }
    }

    fun saveCopy(id: String, completed: (String) -> Unit) = action {
        val saving = changes.withLock {
            val ready = state.value.jobs.find { it.id == id && it.status == CompressionStatus.READY } ?: return@withLock null
            ready.copy(status = CompressionStatus.SAVING, error = null).also { persist(listOf(it)) }
        } ?: return@action
        var submitted = saving
        val result = try {
            val uri = engine.beginPublish(saving)
            submitted = saving.copy(publishedUri = uri.toString())
            changes.withLock { persist(listOf(submitted)) }
            engine.publish(submitted, uri)
            submitted.copy(status = CompressionStatus.SAVED)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            val resolved = recoverPublish(submitted)
            if (resolved.status == CompressionStatus.SAVED) resolved
            else resolved.copy(error = errorMessage(error))
        }
        changes.withLock { persist(listOf(result)) }
        if (result.status == CompressionStatus.SAVED) {
            removeDraft(result)
            completed(result.source.id)
        }
    }

    fun dismissError() = mutable.update { it.copy(error = null) }

    private suspend fun recoverPublish(job: CompressionJob): CompressionJob {
        val published = try {
            engine.inspectPublish(job)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            // Keep the journal if the state of the associated MediaStore row is uncertain.
            return job.copy(status = CompressionStatus.SAVING, error = "系统副本状态待确认，请重新打开应用")
        }
        if (published != null) {
            removeDraft(job)
            return job.copy(status = CompressionStatus.SAVED, publishedUri = published)
        }
        return if (draftValid(job)) job.copy(status = CompressionStatus.READY, publishedUri = null)
        else job.copy(status = CompressionStatus.INTERRUPTED, publishedUri = null, output = null)
    }

    private suspend fun draftValid(job: CompressionJob) = withContext(Dispatchers.IO) {
        job.output?.bytes?.let { it > 0 && engine.draft(job).length() == it } == true
    }
    private suspend fun removeDraft(job: CompressionJob) = withContext(Dispatchers.IO) { engine.draft(job).delete() }
    private suspend fun persist(jobs: List<CompressionJob>) {
        store.save(jobs)
        val replacement = jobs.associateBy(CompressionJob::id)
        mutable.update { state ->
            state.copy(jobs = (state.jobs.associateBy(CompressionJob::id) + replacement).values.sortedBy(CompressionJob::createdAt))
        }
    }

    private fun errorMessage(error: Exception) = error.message?.takeIf { it.any { c -> c in '一'..'龥' } }
        ?: "无法处理此文件，请检查文件状态、设备编码能力和可用空间"

    private fun action(block: suspend CoroutineScope.() -> Unit) = scope.launch {
        try {
            block()
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            mutable.update { it.copy(error = "压缩任务记录未能更新，请重新打开应用后核对状态") }
        }
    }
}
