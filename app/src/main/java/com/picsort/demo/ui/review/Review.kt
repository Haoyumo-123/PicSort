package com.picsort.demo.ui.review

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.ScaleFactor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.picsort.demo.domain.*
import com.picsort.demo.navigation.*
import com.picsort.demo.platform.motionDuration
import com.picsort.demo.ui.components.*
import com.picsort.demo.ui.theme.tokens
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

private enum class Move { BROWSE, MARK, UNDO }
private data class Motion(val source: ReviewState, val target: ReviewState, val type: Move)
private data class Pose(val position: Float, val scale: Float, val opacity: Float)

@Composable
fun Review(app: AppState, model: PicSortModel) {
    val state = app.review
    val latest by rememberUpdatedState(state)
    val session = state.session ?: return
    val previousState = remember(state) { state.navigate(-1) }
    val nextState = remember(state) { state.navigate(1) }
    val media = app.catalog.byId[state.currentId]
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val frames = remember { Animatable(0f) }
    val bounce = remember { Animatable(0f) }
    var motion by remember { mutableStateOf<Motion?>(null) }
    var busy by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var drag by remember { mutableFloatStateOf(0f) }
    val activeMotion = motion?.takeIf { it.source == state }
    val canAct = !busy && !dragging && !app.loading && !app.saving

    fun transition(target: ReviewState, type: Move, from: Float = 0f) {
        val before = latest
        if (target == before || busy) return
        busy = true
        if (app.haptics) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        scope.launch {
            try {
                frames.snapTo(from)
                motion = Motion(before, target, type)
                drag = 0f
                frames.animateTo(1f, tween(motionDuration(context, if (type == Move.MARK) 240 else 280),
                    easing = FastOutSlowInEasing))
                model.commit(before, target)?.join()
                if (model.state.value.review != before) {
                    // Hold the final pose until Compose has received the committed cards.
                    snapshotFlow { latest }.first { it != before }
                }
            } finally {
                motion = null
                busy = false
            }
        }
    }

    fun endSwipe(step: Int) {
        dragging = false
        val before = latest
        val dest = if (step == 0) before else before.navigate(step)
        if (dest != before) {
            transition(dest, Move.BROWSE, abs(drag).coerceAtMost(1f))
        } else if (drag != 0f) {
            busy = true
            scope.launch {
                bounce.snapTo(drag)
                bounce.animateTo(0f, tween(motionDuration(context, 280), easing = FastOutSlowInEasing)) {
                    drag = value
                }
                busy = false
            }
        }
    }

    BackHandler(enabled = !canAct) {}
    Column {
        TopBar(if (session.label == "照片") "照片整理" else if (session.label == "视频") "视频整理" else "媒体整理",
            { if (canAct) model.back() }, centered = true) {
            TextButton(onClick = { model.go(Page.Pending) }, enabled = canAct,
                modifier = Modifier.semantics { contentDescription = "待删除 ${state.pending.size} 项" },
                contentPadding = PaddingValues(horizontal = 6.dp)) {
                Glyph(Symbol.BIN, tokens.ink, Modifier.size(23.dp))
                Spacer(Modifier.width(5.dp))
                Text(state.pending.size.toString(), color = tokens.ink, fontSize = 17.sp)
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val landscape = maxWidth >= 510.dp && maxWidth > maxHeight * 1.28f
            val showProgress: @Composable () -> Unit = {
                Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Heading(session.label, Modifier.weight(1f))
                        Note("已查看 ${session.viewed.size} / ${session.ordered.size}")
                    }
                    Spacer(Modifier.height(8.dp))
                    Progress(if (session.ordered.isEmpty()) 0f else session.viewed.size.toFloat() / session.ordered.size,
                        Modifier.fillMaxWidth(), tokens.red)
                }
            }
            val showDeck: @Composable (Dp) -> Unit = { deckHeight ->
                if (media == null && activeMotion == null) {
                    Column(Modifier.height(deckHeight).fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                        Glyph(Symbol.STACK, tokens.muted, Modifier.size(42.dp))
                        Spacer(Modifier.height(12.dp))
                        Heading(if (session.ordered.any(state.unavailable::contains)) "部分媒体当前不可访问" else "没有可整理的媒体")
                        Note(if (state.pending.isEmpty()) "请选择其他媒体分类" else "可在待删除列表恢复标记")
                    }
                } else {
                    val dragTarget = when {
                        drag < 0f -> nextState
                        drag > 0f -> previousState
                        else -> state
                    }
                    val poseTarget = activeMotion?.target ?: dragTarget
                    val fraction = if (activeMotion == null) abs(drag).coerceAtMost(1f) else frames.value
                    val edgeOffset = if (activeMotion == null && dragTarget == state) drag * .22f else 0f
                    Deck(app.catalog.byId, state, poseTarget, activeMotion?.type ?: Move.BROWSE, fraction, edgeOffset, deckHeight,
                        dragEnabled = !busy && !app.loading && !app.saving, canTap = canAct, onDrag = { drag = it },
                        onStart = { dragging = true }, onEnd = { step -> endSwipe(step) },
                        onPreview = { id -> model.go(Page.Preview(id)) })
                }
            }
            val showActions: @Composable () -> Unit = {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (media != null) {
                        Note("${media.date} · ${size(media.bytes)} · ${media.kind.label}" +
                            if (media.duration > 0) " · ${media.time}" else "", Modifier.padding(horizontal = 12.dp))
                        Note("当前位置 ${state.index + 1} / ${state.available.size}", Modifier.padding(top = 2.dp))
                        TextButton(onClick = { model.go(Page.Compress(media.id)) }, enabled = canAct) {
                            Glyph(Symbol.SHRINK, if (canAct) tokens.green else tokens.muted, Modifier.size(19.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("压缩")
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically) {
                        RoundAction("上一张", Symbol.LEFT, canAct && state.neighbor(-1) != null) {
                            transition(state.navigate(-1), Move.BROWSE)
                        }
                        RoundAction("删除", Symbol.BIN, canAct && media != null, danger = true) {
                            if (media != null) transition(state.mark(media.id), Move.MARK)
                        }
                        RoundAction("下一张", Symbol.RIGHT, canAct && state.neighbor(1) != null) {
                            transition(state.navigate(1), Move.BROWSE)
                        }
                    }
                    Spacer(Modifier.height(5.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (state.canUndo) TextButton(
                            onClick = { transition(state.undo(), Move.UNDO) }, enabled = canAct
                        ) {
                            Glyph(Symbol.UNDO, tokens.muted, Modifier.size(20.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("撤销标记")
                        }
                        TextButton(onClick = { model.go(Page.Pending) }, enabled = canAct) {
                            Text("待删除 ${state.pending.size} 项")
                        }
                        TextButton(onClick = { model.go(Page.Report) }, enabled = canAct) { Text("整理结果") }
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
            if (landscape) {
                val deckHeight = (maxHeight - 64.dp).coerceAtLeast(108.dp)
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1.32f).verticalScroll(rememberScrollState())) {
                        showProgress()
                        showDeck(deckHeight)
                    }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        showActions()
                    }
                }
            } else {
                val deckHeight = (maxHeight * .53f).coerceIn(190.dp, 470.dp)
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    showProgress()
                    Spacer(Modifier.height(12.dp))
                    showDeck(deckHeight)
                    showActions()
                }
            }
        }
    }
}

@Composable
private fun Deck(
    catalog: Map<String, Media>, state: ReviewState, target: ReviewState, type: Move, t: Float, edge: Float, height: Dp,
    dragEnabled: Boolean, canTap: Boolean, onDrag: (Float) -> Unit, onStart: () -> Unit,
    onEnd: (Int) -> Unit, onPreview: (String) -> Unit,
) {
    val density = LocalDensity.current
    val start by rememberUpdatedState(onStart)
    val dragCallback by rememberUpdatedState(onDrag)
    val end by rememberUpdatedState(onEnd)
    val canDrag by rememberUpdatedState(dragEnabled)

    fun pose(slot: Int) = Pose(slot.toFloat(), if (slot == 0) 1f else .87f,
        when (abs(slot)) { 0 -> 1f; 1 -> .82f; else -> 0f })
    fun mix(a: Float, b: Float) = a + (b - a) * t
    val before = deckSlots(state)
    val after = deckSlots(target)
    val ids = (before.keys + after.keys).filter(catalog::containsKey)
    val direction = if (target.currentId == state.neighbor(-1)) -1 else 1
    BoxWithConstraints(Modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
        val width = ((maxWidth - 32.dp) * .72f).coerceIn(100.dp, 430.dp)
        val frameHeight = (height - 14.dp).coerceAtMost(width * 1.38f)
        val cardPx = with(density) { width.toPx() }
        val down = with(density) { 11.dp.toPx() }
        val sideSpan = (maxWidth / 2 - width * .435f - frameHeight * .061f - 7.dp).coerceAtLeast(15.dp)
        val travel = with(density) { minOf(width * .39f, sideSpan).toPx() }
        ids.forEach { id ->
            key(id) {
                val fromSlot = before[id]
                val toSlot = after[id]
                val from = if (fromSlot != null) pose(fromSlot)
                    else if (type == Move.UNDO && toSlot == 0) Pose(0f, .74f, 0f)
                    else pose((toSlot ?: 0) + direction).copy(opacity = 0f)
                val to = if (type == Move.MARK && fromSlot == 0) Pose(0f, .72f, 0f)
                    else if (toSlot != null) pose(toSlot)
                    else pose((fromSlot ?: 0) - direction).copy(opacity = 0f)
                val position = mix(from.position, to.position)
                val item = catalog.getValue(id)
                val layer = if (type == Move.MARK && fromSlot == 0) 4f else 3f - abs(position)
                Box(Modifier.zIndex(layer).size(width, frameHeight).graphicsLayer {
                    translationX = position * travel + edge * cardPx
                    translationY = abs(position).coerceAtMost(1f) * down
                    rotationZ = position.coerceIn(-1.5f, 1.5f) * 8f
                    scaleX = mix(from.scale, to.scale)
                    scaleY = scaleX
                    alpha = mix(from.opacity, to.opacity)
                }.shadow(8.dp, androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp)).background(tokens.mat)
                    .border(2.dp, tokens.paper, androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
                    .padding(2.dp)) {
                    val previewMix = abs(position).coerceIn(0f, 1f)
                    DeckArtwork(item, previewMix)
                    if (item.kind == Kind.VIDEO) {
                        PlayBadge(Modifier.align(Alignment.Center).graphicsLayer { alpha = 1f - previewMix })
                        if (item.duration > 0) DurationBadge(item, Modifier.align(Alignment.BottomEnd).padding(10.dp)
                            .graphicsLayer { alpha = 1f - previewMix })
                    }
                }
            }
        }
        val current = state.currentId?.let(catalog::get)
        if (current != null) {
            Box(Modifier.zIndex(9f).size(width, frameHeight)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
                .pointerInput(current.id, cardPx) {
                    var fraction = 0f
                    var valid = false
                    val tracker = VelocityTracker()
                    val threshold = 760.dp.toPx()
                    detectHorizontalDragGestures(
                        onDragStart = {
                            valid = canDrag
                            fraction = 0f
                            tracker.resetTracking()
                            if (valid) start()
                        },
                        onDragCancel = { if (valid) end(0); valid = false },
                        onDragEnd = {
                            if (valid) end(swipeStep(fraction, tracker.calculateVelocity().x, threshold))
                            valid = false
                        },
                    ) { change, amount ->
                        if (valid) {
                            tracker.addPosition(change.uptimeMillis, change.position)
                            fraction = (fraction + amount / cardPx).coerceIn(-1f, 1f)
                            change.consume()
                            dragCallback(fraction)
                        }
                    }
                }
                .semantics { contentDescription = "${current.kind.label}，${current.name}，第 ${state.index + 1} 项，共 ${state.available.size} 项" }
                .clickable(enabled = canTap, role = Role.Button, onClickLabel = "打开全屏预览") { onPreview(current.id) })
        }
    }
}

@Composable
private fun DeckArtwork(item: Media, sideFraction: Float) {
    val fraction by rememberUpdatedState(sideFraction)
    val scale = remember {
        object : ContentScale {
            override fun computeScaleFactor(srcSize: Size, dstSize: Size): ScaleFactor {
                val fit = ContentScale.Fit.computeScaleFactor(srcSize, dstSize)
                val crop = ContentScale.Crop.computeScaleFactor(srcSize, dstSize)
                val mix = fraction * fraction
                return ScaleFactor(fit.scaleX + (crop.scaleX - fit.scaleX) * mix,
                    fit.scaleY + (crop.scaleY - fit.scaleY) * mix)
            }
        }
    }
    // One painter and one constrained image per card, regardless of its position.
    MediaArtwork(item, Modifier.fillMaxSize(), scale)
}

private fun deckSlots(state: ReviewState): Map<String, Int> {
    val index = state.index
    if (index < 0) return emptyMap()
    val ids = state.available
    return (-2..2).mapNotNull { slot -> ids.getOrNull(index + slot)?.let { it to slot } }.toMap()
}

@Composable
private fun RoundAction(label: String, icon: Symbol, enabled: Boolean, danger: Boolean = false, click: () -> Unit) {
    val fill = when {
        !enabled -> tokens.line.copy(alpha = .44f)
        danger -> tokens.red
        else -> tokens.paper
    }
    val ink = when {
        !enabled -> tokens.muted
        danger -> Color(0xFF280506)
        else -> tokens.ink
    }
    Column(Modifier.clip(PanelShape).clickable(enabled = enabled, role = Role.Button,
        onClickLabel = if (danger) "加入待删除列表" else label, onClick = click).padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(if (danger) 68.dp else 56.dp).shadow(if (enabled) 5.dp else 0.dp, CircleShape)
            .background(fill, CircleShape), contentAlignment = Alignment.Center) {
            Glyph(icon, ink, Modifier.size(if (danger) 31.dp else 25.dp))
        }
        Spacer(Modifier.height(7.dp))
        Text(label, color = if (danger && enabled) tokens.redInk else ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}
