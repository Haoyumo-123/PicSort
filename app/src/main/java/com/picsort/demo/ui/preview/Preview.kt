package com.picsort.demo.ui.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.picsort.demo.domain.*
import com.picsort.demo.navigation.*
import com.picsort.demo.ui.components.*
import com.picsort.demo.ui.theme.tokens
import kotlinx.coroutines.delay

@Composable
fun Preview(item: Media, app: AppState, model: PicSortModel) {
    if (item.uri != null && item.kind == Kind.VIDEO) {
        LocalVideo(item, app, model)
        return
    }
    var showInfo by rememberSaveable(item.id) { mutableStateOf(true) }
    var playing by remember(item.id) { mutableStateOf(false) }
    var mute by rememberSaveable(item.id) { mutableStateOf(false) }
    var position by rememberSaveable(item.id) { mutableFloatStateOf(0f) }
    var scale by rememberSaveable(item.id) { mutableFloatStateOf(1f) }
    var offset by remember(item.id) { mutableStateOf(Offset.Zero) }
    val video = item.kind == Kind.VIDEO
    val marked = item.id in app.review.pending
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) playing = false }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(playing) {
        while (playing && position < item.duration) {
            delay(250)
            position = (position + .25f).coerceAtMost(item.duration.toFloat())
        }
        if (position >= item.duration) playing = false
    }

    Column(Modifier.fillMaxSize().background(tokens.canvas)) {
        TopBar(if (video) "视频预览" else "照片预览", model::back) {
            IconTap(Symbol.INFO, if (showInfo) "收起媒体信息" else "显示媒体信息", { showInfo = !showInfo })
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val imageHeight = (maxHeight - if (video) 190.dp else 62.dp).coerceAtLeast(110.dp)
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally) {
                BoxWithConstraints(Modifier.fillMaxWidth().height(imageHeight).padding(horizontal = if (video) 0.dp else 12.dp)
                    .clipToBounds(), contentAlignment = Alignment.Center) {
                    val density = LocalDensity.current
                    val width = with(density) { maxWidth.toPx() }
                    val height = with(density) { maxHeight.toPx() }
                    val transform = rememberTransformableState { zoom, pan, _ ->
                        scale = (scale * zoom).coerceIn(1f, 4f)
                        val limitX = width * (scale - 1f) / 2
                        val limitY = height * (scale - 1f) / 2
                        offset = Offset((offset.x + pan.x).coerceIn(-limitX, limitX), (offset.y + pan.y).coerceIn(-limitY, limitY))
                    }
                    val interactions = if (video) Modifier else Modifier.pointerInput(item.id) {
                        detectTapGestures(onDoubleTap = {
                            scale = if (scale == 1f) 2.3f else 1f
                            offset = Offset.Zero
                        })
                    }.transformable(transform, canPan = { scale > 1f })
                    MediaArtwork(item, Modifier.fillMaxSize().then(interactions).graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }, ContentScale.Fit)
                }
                if (video) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        Slider(position, { position = it }, valueRange = 0f..item.duration.toFloat())
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconTap(if (playing) Symbol.PAUSE else Symbol.PLAY,
                                if (playing) "暂停演示" else "播放演示", {
                                    if (position >= item.duration) position = 0f
                                    playing = !playing
                                })
                            Text("${clock(position.toInt())} / ${item.time}", color = tokens.ink)
                            Spacer(Modifier.weight(1f))
                            IconTap(if (mute) Symbol.MUTE else Symbol.VOLUME, if (mute) "取消静音" else "静音", { mute = !mute })
                        }
                        Note("模拟视频 · 封面与播放控制演示", Modifier.align(Alignment.CenterHorizontally))
                    }
                }
                if (showInfo) {
                    Text("${item.date}\n${item.dimensions} · ${size(item.bytes)}" +
                        if (video) " · ${item.time}" else "", Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        color = tokens.muted, textAlign = TextAlign.Center, fontSize = 14.sp, lineHeight = 21.sp)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            if (app.catalog.demo) Action("压缩", { playing = false; model.go(Page.Compress(item.id)) }, Modifier.weight(1f),
                outlined = true, symbol = Symbol.SHRINK)
            Action(if (marked) "取消标记" else "标记删除", {
                if (marked) model.restore(setOf(item.id)) else model.mark(item.id)
            }, Modifier.weight(1f), outlined = true, danger = !marked, enabled = !app.saving,
                symbol = if (marked) Symbol.UNDO else Symbol.BIN)
        }
    }
}
