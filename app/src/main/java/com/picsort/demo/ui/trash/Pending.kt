package com.picsort.demo.ui.trash

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.picsort.demo.domain.*
import com.picsort.demo.navigation.*
import com.picsort.demo.platform.TrashCoordinator
import com.picsort.demo.ui.components.*
import com.picsort.demo.ui.theme.tokens

@Composable
fun Pending(app: AppState, model: PicSortModel) {
    val all = app.review.pending.mapNotNull(app.catalog.byId::get)
    val hidden = app.review.pending.size - all.size
    val totalBytes = all.sumOf { it.bytes ?: 0L }
    val photos = all.count { it.kind == Kind.PHOTO }
    var filter by rememberSaveable { mutableStateOf(Filter.ALL) }
    var selecting by rememberSaveable { mutableStateOf(false) }
    var selection by remember { mutableStateOf(setOf<String>()) }
    var dialog by rememberSaveable { mutableStateOf("") }
    val shown = all.filter(filter::accepts).sortedByDescending(Media::timestamp)
    val eligibleIds = if (selecting) selection else all.mapTo(mutableSetOf(), Media::id)
    val batch = all.filter { it.id in eligibleIds }.take(TrashCoordinator.BATCH_LIMIT)
    val batchBytes = batch.sumOf { it.bytes ?: 0L }
    val batchPhotos = batch.count { it.kind == Kind.PHOTO }
    val availableToAct = !app.saving && !app.trashBusy && !app.loading
    BackHandler(enabled = app.trashBusy) {}

    Column(Modifier.fillMaxSize()) {
        TopBar("待删除", { if (!app.trashBusy) model.back() }) {
            TextButton(onClick = { selecting = !selecting; selection = emptySet() }, enabled = availableToAct && all.isNotEmpty()) {
                Text(if (selecting) "完成" else "选择")
            }
        }
        Surface(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp), shape = PanelShape, color = tokens.paper) {
            Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(4.dp, 60.dp).background(tokens.red, CircleShape))
                Column {
                    Heading("${app.review.pending.size} 项待删除")
                    Note("预计释放 ${size(totalBytes)}")
                    if (hidden > 0) Note("$hidden 项当前不可访问 · 标记继续保留")
                    val interrupted = !app.catalog.demo &&
                        (app.trashHistory.latest?.count(TrashStatus.INTERRUPTED) ?: 0) > 0
                    if (interrupted) Note("上次回收确认中断 · 可在此重新检查标记")
                    Note(if (app.catalog.demo) "模拟标记 · 原文件尚未删除" else "仅记录标记 · 相册只读")
                }
            }
        }
        Segments(listOf("全部 (${all.size})", "照片 ($photos)", "视频 (${all.size - photos})"),
            filter.ordinal, { filter = Filter.entries[it] }, Modifier.fillMaxWidth().padding(16.dp))
        if (shown.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Glyph(Symbol.BIN, tokens.muted, Modifier.size(38.dp))
                    Spacer(Modifier.height(14.dp))
                    Heading(if (all.isEmpty() && hidden > 0) "当前没有可访问的标记媒体" else if (all.isEmpty()) "暂无待删除媒体" else "此分类暂无标记")
                    Note("在整理页点按删除后，可在这里恢复标记")
                }
            }
        } else {
            LazyVerticalGrid(GridCells.Fixed(3), Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(shown, key = Media::id) { item ->
                    val selected = item.id in selection
                    Box(Modifier.aspectRatio(.99f).clip(SmallShape)
                        .border(if (selected) 3.dp else 0.dp, if (selected) tokens.green else Color.Transparent, SmallShape)
                        .clickable(enabled = availableToAct, onClickLabel = if (selecting) "选择 ${item.name}" else "预览 ${item.name}") {
                            if (selecting) selection = if (selected) selection - item.id else selection + item.id
                            else model.go(Page.Preview(item.id))
                        }) {
                        MediaArtwork(item, Modifier.fillMaxSize())
                        Box(Modifier.align(Alignment.TopEnd).padding(3.dp).background(tokens.paper.copy(alpha = .95f), CircleShape)) {
                            if (selecting) Checkbox(selected, {
                                selection = if (it) selection + item.id else selection - item.id
                            })
                            else if (availableToAct) IconTap(Symbol.UNDO, "恢复 ${item.name}", { model.restore(setOf(item.id)) })
                        }
                        Text(size(item.bytes), Modifier.align(Alignment.BottomStart).padding(5.dp)
                            .background(tokens.paper.copy(alpha = .93f), SmallShape).padding(horizontal = 5.dp),
                            color = tokens.ink, fontSize = 11.sp)
                        if (item.kind == Kind.VIDEO) DurationBadge(item, Modifier.align(Alignment.BottomEnd).padding(5.dp))
                    }
                }
            }
        }
        Note(when {
            app.trashBusy -> "正在等待系统确认或核验结果"
            app.catalog.demo -> "回收站流程演示"
            else -> "确认后由系统授权移入回收站"
        }, Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Action(if (selecting) "恢复所选 (${selection.size})" else "全部恢复",
                { dialog = "restore" }, Modifier.weight(1f), outlined = true,
                enabled = availableToAct && if (selecting) selection.isNotEmpty() else app.review.pending.isNotEmpty())
            Action("移入回收站", { dialog = "trash" }, Modifier.weight(1f), danger = true,
                enabled = availableToAct && batch.isNotEmpty(), symbol = Symbol.BIN)
        }
    }

    if (dialog == "restore") AlertDialog(
        onDismissRequest = { dialog = "" },
        title = { Text(if (selecting) "恢复所选标记？" else "恢复全部标记？") },
        text = { Text(if (!selecting && hidden > 0) "同时清除当前不可访问的媒体标记。" else "可访问媒体会重新出现在原排序位置。") },
        confirmButton = { TextButton(onClick = {
            model.restore(if (selecting) selection.intersect(all.map(Media::id).toSet()) else app.review.pending.toSet())
            selection = emptySet()
            selecting = false
            dialog = ""
        }) { Text("确认恢复") } },
        dismissButton = { TextButton(onClick = { dialog = "" }) { Text("取消") } },
    )
    if (dialog == "trash") AlertDialog(
        onDismissRequest = { dialog = "" },
        title = { Text(if (app.catalog.demo) "移入系统回收站 · 演示" else "移入系统回收站？") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("本批照片 $batchPhotos 张、视频 ${batch.size - batchPhotos} 个。彻底清除后预计释放 ${size(batchBytes)}。")
                if (batch.any { it.bytes == null }) Note("未知大小的文件未计入预计空间。")
                if (app.catalog.demo) Note("演示模式保留全部待删除标记。")
                else Note("系统将要求确认。回收站里的文件仍占用空间。")
                if (eligibleIds.size > TrashCoordinator.BATCH_LIMIT || hidden > 0)
                    Note("本批最多处理 ${TrashCoordinator.BATCH_LIMIT} 个可访问项目，其余标记继续保留。")
            }
        },
        confirmButton = { TextButton(onClick = {
            dialog = ""
            if (app.catalog.demo) model.go(Page.Report) else model.requestTrash(eligibleIds)
        }, enabled = batch.isNotEmpty() && availableToAct) {
            Text(if (app.catalog.demo) "查看整理结果" else "继续系统确认")
        } },
        dismissButton = { TextButton(onClick = { dialog = "" }) { Text("取消") } },
    )
}

@Composable
fun Report(app: AppState, model: PicSortModel) {
    val session = app.review.session
    val viewed = session?.viewed.orEmpty()
    val marked = viewed.count(app.review.pending::contains)
    val moved = if (app.catalog.demo) 0 else viewed.count {
        it !in app.review.pending && it in app.trashHistory.verifiedSizes && it !in app.catalog.byId
    }
    val compression by model.compression.state.collectAsState()
    val keptCopies = if (app.catalog.demo) emptyList() else compression.jobs.filter {
        it.status == CompressionStatus.SAVED && it.source.id in viewed &&
            it.source.id !in app.review.pending && it.source.id in app.catalog.byId
    }
    val keptCompressed = keptCopies.map { it.source.id }.distinct().size
    val possibleCompressionSavings = keptCopies.groupBy { it.source.id }.values.sumOf { copies ->
        val original = copies.first().source.bytes
        if (original == null || copies.any { it.output == null }) 0L
        else (original - copies.sumOf { it.output?.bytes ?: 0L }).coerceAtLeast(0L)
    }
    val batch = if (app.catalog.demo) null else app.trashHistory.latest
    val estimates = estimateReportSpace(
        markedSizes = app.review.pending.associateWith { app.catalog.byId[it]?.bytes },
        history = if (app.catalog.demo) TrashHistory() else app.trashHistory,
        viewed = viewed,
        accessible = app.catalog.byId.keys,
    )
    Column {
        TopBar("整理结果", model::back)
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(56.dp).background(tokens.green, CircleShape), contentAlignment = Alignment.Center) {
                Glyph(Symbol.CHECK, tokens.onGreen, Modifier.size(31.dp))
            }
            Heading("本次整理结果")
            Note("共查看 ${viewed.size} 项" + if (app.catalog.demo) "模拟媒体" else "相册媒体")
            Surface(Modifier.fillMaxWidth(), shape = PanelShape, color = tokens.wash) {
                Column(Modifier.padding(16.dp)) {
                    Note("预计释放空间 · 彻底清除后")
                    Text(size(estimates.total.displayBytes), color = tokens.ink, fontSize = 32.sp)
                    if (estimates.total.unknownItems > 0 && estimates.total.displayBytes != null)
                        Note("另有 ${estimates.total.unknownItems} 项大小未知")
                }
            }
            Heading("本次整理", Modifier.fillMaxWidth())
            Stat("已查看未标记", "${viewed.size - marked - moved - keptCompressed} 项", Symbol.CHECK)
            if (keptCompressed > 0) Stat("已压缩 · 原件保留", "$keptCompressed 项", Symbol.SHRINK)
            Stat("已查看待删除", "$marked 项", Symbol.BIN)
            Stat("已核验移入系统回收站", if (app.catalog.demo) "0 项 · 模拟" else "$moved 项", Symbol.STACK)
            if (batch != null) {
                Heading("最近一批回收请求", Modifier.fillMaxWidth())
                Stat("已核验移入", "${batch.verified.size} 项", Symbol.CHECK)
                val cancelled = batch.count(TrashStatus.CANCELLED)
                val interrupted = batch.count(TrashStatus.INTERRUPTED)
                val changed = batch.count(TrashStatus.CHANGED)
                val failed = batch.count(TrashStatus.FAILED)
                val unverified = batch.count(TrashStatus.UNVERIFIED)
                if (cancelled > 0) Stat("已取消 · 标记保留", "$cancelled 项", Symbol.UNDO)
                if (interrupted > 0) Stat("确认中断 · 标记保留", "$interrupted 项", Symbol.INFO)
                if (changed > 0) Stat("媒体身份变化 · 标记保留", "$changed 项", Symbol.INFO)
                if (failed > 0) Stat("处理失败 · 标记保留", "$failed 项", Symbol.INFO)
                if (unverified > 0) Stat("暂未核验 · 标记保留", "$unverified 项", Symbol.INFO)
                Note("回收站中的文件须彻底清除后才会释放空间。")
            }
            Heading("空间明细", Modifier.fillMaxWidth())
            Stat("待删除标记 · ${estimates.marked.totalItems} 项", size(estimates.marked.displayBytes), Symbol.BIN)
            if (!app.catalog.demo) {
                Stat("已核验回收 · ${estimates.recycled.totalItems} 项", size(estimates.recycled.displayBytes), Symbol.STACK)
            }
            if (keptCompressed > 0) {
                Stat("压缩替换原件后预计节省", size(possibleCompressionSavings), Symbol.SHRINK)
                Note("压缩节省量单独列出。保留原件和副本会占用两份空间。")
            }
            if (app.catalog.demo) Stat("待检查压缩演示", "${app.jobs.values.count { it.status == JobStatus.READY }} 项", Symbol.SHRINK) {
                model.go(Page.Jobs)
            }
            Note(if (app.catalog.demo) "预计空间按模拟队列累加。" else
                "回收部分使用本次整理和最近一批的核验记录估算。实际释放空间以系统为准。")
            Action("继续整理", {
                if (session == null) model.start(Filter.ALL) else model.resume()
            }, Modifier.fillMaxWidth())
            Action("返回首页", model::home, Modifier.fillMaxWidth(), outlined = true)
        }
    }
}

@Composable
private fun Stat(label: String, value: String, icon: Symbol, open: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().clip(PanelShape).background(tokens.paper)
        .then(if (open == null) Modifier else Modifier.clickable(onClick = open))
        .heightIn(min = 50.dp).padding(12.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Glyph(icon, tokens.green)
        Text(label, Modifier.weight(1f), color = tokens.ink)
        Note(value)
    }
}
