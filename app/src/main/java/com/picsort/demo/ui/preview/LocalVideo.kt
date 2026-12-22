package com.picsort.demo.ui.preview

import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.picsort.demo.domain.Media
import com.picsort.demo.domain.clock
import com.picsort.demo.domain.size
import com.picsort.demo.navigation.AppState
import com.picsort.demo.navigation.PicSortModel
import com.picsort.demo.ui.components.*
import com.picsort.demo.ui.theme.tokens
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun LocalVideo(item: Media, app: AppState, model: PicSortModel) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val context = LocalContext.current
    var active by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
    var showInfo by remember { mutableStateOf(true) }
    var savedPosition by remember(item.id) { mutableLongStateOf(0) }
    var muted by remember(item.id) { mutableStateOf(false) }
    var playing by remember(item.id) { mutableStateOf(false) }
    var error by remember(item.id) { mutableStateOf(false) }
    var duration by remember(item.id) { mutableLongStateOf(item.duration * 1000L) }
    var seek by remember(item.id) { mutableStateOf<Float?>(null) }
    val uri = requireNotNull(item.uri).toUri()
    val player = remember(item.id, active) {
        if (active && uri.scheme == "content") ExoPlayer.Builder(context).build() else null
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onPlayerError(failure: PlaybackException) { error = true }
        }
        player?.let {
            error = false
            it.addListener(listener)
            it.volume = if (muted) 0f else 1f
            it.setMediaItem(MediaItem.fromUri(uri), savedPosition)
            it.prepare()
        }
        onDispose {
            player?.removeListener(listener)
            player?.release()
            playing = false
        }
    }
    DisposableEffect(lifecycle, player) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> active = true
                Lifecycle.Event.ON_PAUSE -> player?.pause()
                Lifecycle.Event.ON_STOP -> {
                    player?.let { savedPosition = it.currentPosition }
                    active = false
                }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(player) {
        if (player != null) while (true) {
            if (seek == null) savedPosition = player.currentPosition
            if (player.duration > 0) duration = player.duration
            delay(200)
        }
    }

    BackHandler { player?.pause(); model.back() }
    Column(Modifier.fillMaxSize().background(tokens.canvas)) {
        TopBar("视频预览", { player?.pause(); model.back() }) {
            IconTap(Symbol.INFO, if (showInfo) "收起媒体信息" else "显示媒体信息", { showInfo = !showInfo })
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (player != null && !error) {
                AndroidView(
                    factory = { PlayerView(it).apply { useController = false } },
                    modifier = Modifier.fillMaxSize(), update = { it.player = player },
                    onRelease = { it.player = null },
                )
            } else {
                MediaArtwork(item, Modifier.fillMaxSize(), androidx.compose.ui.layout.ContentScale.Fit)
            }
        }
        Column(Modifier.fillMaxWidth().heightIn(max = 215.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            if (error) Note("无法播放此视频", color = tokens.redInk)
            val limit = duration.coerceAtLeast(1).toFloat()
            Slider((seek ?: savedPosition.toFloat()).coerceIn(0f, limit), { seek = it },
                onValueChangeFinished = {
                    seek?.toLong()?.let { player?.seekTo(it); savedPosition = it }
                    seek = null
                }, valueRange = 0f..limit, enabled = player != null && !error && duration > 0)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!error && player != null) IconTap(if (playing) Symbol.PAUSE else Symbol.PLAY,
                    if (playing) "暂停" else "播放", {
                        if (playing) player.pause()
                        else {
                            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
                            player.play()
                        }
                    })
                Text("${clock((savedPosition / 1000).toInt())} / ${clock((duration / 1000).toInt())}", color = tokens.ink)
                Spacer(Modifier.weight(1f))
                IconTap(if (muted) Symbol.MUTE else Symbol.VOLUME, if (muted) "取消静音" else "静音", {
                    muted = !muted
                    player?.volume = if (muted) 0f else 1f
                })
            }
            if (showInfo) Note("${item.date} · ${item.dimensions} · ${size(item.bytes)}",
                Modifier.align(Alignment.CenterHorizontally).padding(bottom = 6.dp))
        }
        val marked = item.id in app.review.pending
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Action("压缩", { player?.pause(); model.go(com.picsort.demo.navigation.Page.Compress(item.id)) },
            Modifier.weight(1f), outlined = true, symbol = Symbol.SHRINK)
        Action(if (marked) "取消标记" else "标记删除", {
            if (marked) model.restore(setOf(item.id)) else {
                player?.pause()
                model.mark(item.id)
            }
        }, Modifier.weight(1f),
            outlined = true, danger = !marked, enabled = !app.saving, symbol = if (marked) Symbol.UNDO else Symbol.BIN)
        }
    }
}
