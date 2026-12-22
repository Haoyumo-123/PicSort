package com.picsort.demo.ui.compression

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.picsort.demo.domain.*
import com.picsort.demo.navigation.*
import com.picsort.demo.ui.components.*
import com.picsort.demo.ui.theme.tokens
import kotlinx.coroutines.delay

@Composable
fun MediaUnavailable(model: PicSortModel) {
    Column {
        TopBar("媒体不可用", model::back)
        Note("请重新检查相册授权或原件状态。", Modifier.padding(16.dp))
    }
}

@Composable
fun LocalJobs(model: PicSortModel) {
    val queue = model.compression
    val state by queue.state.collectAsState()
    var detail by remember { mutableStateOf<CompressionJob?>(null) }
    val waiting = state.jobs.any { it.status == CompressionStatus.WAITING }
    Column {
        TopBar("压缩任务", model::back) {
            TextButton(onClick = { model.go(Page.Batch) }, enabled = state.ready) { Text("添加媒体") }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)) {
            item {
                Note("任务仅在前台运行。保存前可检查副本，原件保持原样。")
                state.error?.let { Note(it, color = tokens.redInk) }
            }
            if (!state.ready) item { Note("正在载入任务") }
            else if (state.jobs.isEmpty()) item { Note("暂无压缩任务") }
            items(state.jobs.asReversed(), key = CompressionJob::id) { job ->
                val progress = state.progress.takeIf { state.activeId == job.id }
                val detailText = (if (job.status == CompressionStatus.SAVING && job.error != null) "副本状态待确认"
                    else job.status.label) + (progress?.let { " · $it%" } ?: "")
                when (job.status) {
                    CompressionStatus.FAILED, CompressionStatus.CANCELLED, CompressionStatus.INTERRUPTED -> {
                        FileRow(job.source, detailText, Modifier.fillMaxWidth()) {
                            TextButton(onClick = { detail = job }) { Text("详情") }
                            TextButton(onClick = { queue.retry(job.id) }) { Text("重试") }
                        }
                    }
                    else -> FileRow(job.source, detailText, Modifier.fillMaxWidth()) {
                        when (job.status) {
                            CompressionStatus.RUNNING, CompressionStatus.WAITING ->
                                IconTap(Symbol.CLOSE, "取消 ${job.source.name}", { queue.cancel(job.id) })
                            CompressionStatus.READY -> TextButton(onClick = { model.go(Page.Output(job.id)) }) {
                                Text("查看")
                            }
                            CompressionStatus.SAVED -> Glyph(Symbol.CHECK, tokens.green)
                            else -> Unit
                        }
                    }
                }
                if (job.status == CompressionStatus.RUNNING) {
                    if (progress == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else Progress(progress / 100f, Modifier.fillMaxWidth())
                }
            }
        }
        if (waiting) Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Action("继续等待任务", queue::resume, Modifier.weight(1f), enabled = state.activeId == null)
            Action("取消等待任务", { queue.cancelWaiting() }, Modifier.weight(1f), outlined = true)
        }
    }
    detail?.let { job ->
        AlertDialog(onDismissRequest = { detail = null }, title = { Text(job.status.label) },
            text = { Text(job.error ?: if (job.status == CompressionStatus.INTERRUPTED) "导出未完成，可在前台重新开始。" else "任务已取消。") },
            confirmButton = { TextButton(onClick = { detail = null }) { Text("关闭") } })
    }
}

@Composable
fun BatchCompression(app: AppState, model: PicSortModel) {
    var filter by rememberSaveable { mutableStateOf(Filter.ALL) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var album by rememberSaveable { mutableStateOf<String?>(null) }
    var albumMenu by remember { mutableStateOf(false) }
    val list = remember(filter, app.catalog, app.sort, album) {
        app.sort.order(app.catalog.media.filter {
            it.uri != null && filter.accepts(it) && it.width > 0 && it.height > 0 &&
                (album == null || it.album == album)
        })
    }
    val queue by model.compression.state.collectAsState()
    Column {
        TopBar("批量压缩", model::back)
        Column(Modifier.padding(horizontal = 16.dp)) {
            Segments(Filter.entries.map(Filter::label), filter.ordinal, { filter = Filter.entries[it] }, Modifier.fillMaxWidth())
            Box {
                TextButton(onClick = { albumMenu = true }) {
                    Text(app.catalog.albums.find { it.id == album }?.name ?: "全部相册")
                }
                DropdownMenu(expanded = albumMenu, onDismissRequest = { albumMenu = false }) {
                    DropdownMenuItem(text = { Text("全部相册") }, onClick = { album = null; albumMenu = false })
                    app.catalog.albums.forEach { choice ->
                        DropdownMenuItem(text = { Text(choice.name) }, onClick = { album = choice.id; albumMenu = false })
                    }
                }
            }
            Note("每项按媒体类型使用设置中的默认预设。", Modifier.padding(bottom = 6.dp))
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)) {
            items(list, key = Media::id) { item ->
                val checked = item.id in selected
                FileRow(item, "${item.kind.label} · ${size(item.bytes)}",
                    Modifier.fillMaxWidth().clickable { selected = if (checked) selected - item.id else selected + item.id }) {
                    Checkbox(checked, { selected = if (it) selected + item.id else selected - item.id })
                }
            }
        }
        Action("加入任务（${selected.size}）", {
            val items = selected.mapNotNull(app.catalog.byId::get).mapNotNull { item ->
                if (item.width <= 0 || item.height <= 0) return@mapNotNull null
                val photo = item.kind == Kind.PHOTO
                val presets = if (photo) PhotoPresets else VideoPresets
                val option = presets.firstOrNull { it.title == (if (photo) app.photoPreset else app.videoPreset) && it.bound > 0 }
                    ?: presets[1]
                val target = targetSize(item.width, item.height, option.bound, option.short)
                item to CompressionSpec(target.first, target.second, if (photo) "JPEG" else "MP4",
                    fps = option.fps.takeIf { it > 0 } ?: 60)
            }
            model.compression.enqueue(items) { model.back(); model.go(Page.Jobs) }
        }, Modifier.fillMaxWidth().padding(16.dp), enabled = queue.ready && selected.isNotEmpty())
    }
}

@Composable
fun LocalOutput(id: String, app: AppState, model: PicSortModel) {
    val queue = model.compression
    val queueState by queue.state.collectAsState()
    val job = queueState.jobs.find { it.id == id }
    val output = job?.output
    if (job == null || output == null) {
        MediaUnavailable(model)
        return
    }
    val saving = job.status == CompressionStatus.SAVING
    val canSave = job.status == CompressionStatus.READY
    val outputUri = job.publishedUri?.takeIf { job.status == CompressionStatus.SAVED }
        ?: queue.engine.draft(job).toUri().toString()
    val copy = job.source.copy(id = job.id, uri = outputUri, bytes = output.bytes, width = output.width, height = output.height)
    val canMark = job.source.id in app.catalog.byId && job.source.id !in app.review.pending && !app.trashBusy && !app.saving
    var mark by rememberSaveable(id) { mutableStateOf(false) }
    Column {
        TopBar("压缩对比", model::back)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)) {
            if (job.source.kind == Kind.PHOTO) PhotoComparison(job.source, copy)
            else VideoComparison(job.source, copy)
            Surface(shape = PanelShape, color = tokens.paper) {
                Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Note("原件")
                        Text(job.source.dimensions)
                        Note(size(job.source.bytes))
                    }
                    Column(Modifier.weight(1f)) {
                        Note("副本 · ${job.spec.format}")
                        Text(copy.dimensions)
                        Note(size(output.bytes))
                    }
                }
            }
            val delta = job.source.bytes?.minus(output.bytes)
            Surface(shape = PanelShape, color = tokens.wash) {
                Note(when {
                    delta == null -> "原件大小未知"
                    delta > 0 -> "副本小 ${size(delta)}。原件彻底清除后才可能节省这部分空间。"
                    delta < 0 -> "副本大 ${size(-delta)}，本次压缩没有节省空间。"
                    else -> "副本与原件大小相同。"
                }, Modifier.padding(14.dp))
            }
            job.error?.let { Note(it, color = tokens.redInk) }
            queueState.error?.let { Note(it, color = tokens.redInk) }
            if (canSave || saving) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(mark && canMark, { mark = it }, enabled = canMark && !saving)
                    Text("保存后将原件加入待删除")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Action("放弃副本", { queue.discard(id, model::back) }, Modifier.weight(1f), outlined = true, enabled = !saving)
                    Action(if (saving) "保存中" else "保存压缩副本", {
                        queue.saveCopy(id) { sourceId ->
                            if (mark && canMark) model.markCompressedSource(sourceId)
                            model.refresh()
                        }
                    }, Modifier.weight(1f), enabled = !saving)
                }
            } else if (job.status == CompressionStatus.SAVED) {
                Note("副本已保存到系统相册的 PicSort 文件夹。")
                Action("返回压缩任务", model::back, Modifier.fillMaxWidth(), outlined = true)
            }
        }
    }
}

@Composable
private fun PhotoComparison(original: Media, copy: Media) {
    var split by rememberSaveable { mutableFloatStateOf(.5f) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    val transform = rememberTransformableState { scale, offset, _ ->
        zoom = (zoom * scale).coerceIn(1f, 4f)
        pan = if (zoom == 1f) Offset.Zero else pan + offset
    }
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1.18f).clip(PanelShape).background(tokens.mat)
        .transformable(transform, canPan = { zoom > 1f })
        .pointerInput(zoom == 1f) {
            if (zoom == 1f) detectHorizontalDragGestures { change, _ ->
                change.consume()
                split = (change.position.x / size.width).coerceIn(.07f, .93f)
            }
        }) {
        val scaled = Modifier.fillMaxSize().graphicsLayer {
            scaleX = zoom; scaleY = zoom
            translationX = pan.x.coerceIn(-size.width * (zoom - 1f) / 2, size.width * (zoom - 1f) / 2)
            translationY = pan.y.coerceIn(-size.height * (zoom - 1f) / 2, size.height * (zoom - 1f) / 2)
        }
        MediaArtwork(copy, scaled, ContentScale.Fit)
        Box(Modifier.fillMaxSize().drawWithContent {
            clipRect(right = size.width * split) { this@drawWithContent.drawContent() }
        }) { MediaArtwork(original, scaled, ContentScale.Fit) }
        Box(Modifier.offset(x = maxWidth * split).width(2.dp).fillMaxHeight().background(Color.White))
    }
    Slider(split, { split = it }, valueRange = .07f.. .93f, modifier = Modifier.fillMaxWidth())
    Note("左侧原图 · 右侧压缩副本")
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoComparison(original: Media, copy: Media) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var playing by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var alternate by rememberSaveable { mutableIntStateOf(0) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(1L) }
    var seeking by remember { mutableFloatStateOf(-1f) }
    val player = remember(original.id, copy.id) { ExoPlayer.Builder(context).build() }
    DisposableEffect(player, lifecycle) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onPlayerError(error: PlaybackException) { failed = true }
        }
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) player.pause() }
        player.addListener(listener)
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            player.removeListener(listener)
            player.release()
        }
    }
    val uri = if (alternate == 0) original.uri else copy.uri
    LaunchedEffect(uri) {
        failed = false
        val resume = player.playWhenReady
        val current = player.currentPosition
        player.setMediaItem(MediaItem.fromUri(requireNotNull(uri).toUri()), current)
        player.playWhenReady = resume
        player.prepare()
    }
    LaunchedEffect(player) {
        while (true) {
            position = player.currentPosition
            if (player.duration > 0) duration = player.duration
            delay(200)
        }
    }
    Segments(listOf("原视频", "压缩副本"), alternate, { alternate = it }, Modifier.fillMaxWidth())
    AndroidView(factory = { PlayerView(it).apply { useController = false; this.player = player } },
        onRelease = { it.player = null }, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9))
    if (failed) Note("当前视频无法播放", color = tokens.redInk)
    Slider((if (seeking < 0) position.toFloat() else seeking).coerceIn(0f, duration.toFloat()),
        { seeking = it }, valueRange = 0f..duration.toFloat(),
        onValueChangeFinished = { if (seeking >= 0) player.seekTo(seeking.toLong()); seeking = -1f },
        enabled = !failed)
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconTap(if (playing) Symbol.PAUSE else Symbol.PLAY, if (playing) "暂停" else "播放",
            { if (playing) player.pause() else player.play() })
        Note("${clock((position / 1000).toInt())} / ${clock((duration / 1000).toInt())}")
    }
}
