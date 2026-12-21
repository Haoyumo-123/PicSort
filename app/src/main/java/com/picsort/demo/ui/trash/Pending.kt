package com.picsort.demo.ui.trash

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
import com.picsort.demo.data.Samples
import com.picsort.demo.domain.*
import com.picsort.demo.navigation.*
import com.picsort.demo.ui.components.*
import com.picsort.demo.ui.theme.tokens

@Composable
fun Pending(app: AppState, model: PicSortModel) {
    val all = app.review.pending.map(Samples.byId::getValue)
    val totalBytes = all.sumOf(Media::bytes)
    val photos = all.count { it.kind == Kind.PHOTO }
    var filter by rememberSaveable { mutableStateOf(Filter.ALL) }
    var selecting by rememberSaveable { mutableStateOf(false) }
    var selection by remember { mutableStateOf(setOf<String>()) }
    var dialog by rememberSaveable { mutableStateOf("") }
    val shown = all.filter(filter::accepts).sortedByDescending(Media::day)

    Column(Modifier.fillMaxSize()) {
        TopBar("待删除", model::back) {
            TextButton(onClick = { selecting = !selecting; selection = emptySet() }, enabled = all.isNotEmpty()) {
                Text(if (selecting) "完成" else "选择")
            }
        }
        Surface(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp), shape = PanelShape, color = tokens.paper) {
            Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(4.dp, 60.dp).background(tokens.red, CircleShape))
                Column {
                    Heading("${all.size} 项待删除")
                    Note("预计释放 ${size(totalBytes)}")
                    Note("模拟标记 · 原文件尚未删除")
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
                    Heading(if (all.isEmpty()) "暂无待删除媒体" else "此分类暂无标记")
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
                        .clickable(onClickLabel = if (selecting) "选择 ${item.name}" else "预览 ${item.name}") {
                            if (selecting) selection = if (selected) selection - item.id else selection + item.id
                            else model.go(Page.Preview(item.id))
                        }) {
                        Artwork(item.art, Modifier.fillMaxSize())
                        Box(Modifier.align(Alignment.TopEnd).padding(3.dp).background(tokens.paper.copy(alpha = .95f), CircleShape)) {
                            if (selecting) Checkbox(selected, {
                                selection = if (it) selection + item.id else selection - item.id
                            })
                            else IconTap(Symbol.UNDO, "恢复 ${item.name}", { model.restore(setOf(item.id)) })
                        }
                        Text(size(item.bytes), Modifier.align(Alignment.BottomStart).padding(5.dp)
                            .background(tokens.paper.copy(alpha = .93f), SmallShape).padding(horizontal = 5.dp),
                            color = tokens.ink, fontSize = 11.sp)
                        if (item.kind == Kind.VIDEO) DurationBadge(item, Modifier.align(Alignment.BottomEnd).padding(5.dp))
                    }
                }
            }
        }
        Note("回收站流程演示", Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Action(if (selecting) "恢复所选 (${selection.size})" else "全部恢复",
                { dialog = "restore" }, Modifier.weight(1f), outlined = true,
                enabled = if (selecting) selection.isNotEmpty() else all.isNotEmpty())
            Action("移入回收站", { dialog = "trash" }, Modifier.weight(1f), danger = true,
                enabled = all.isNotEmpty(), symbol = Symbol.BIN)
        }
    }

    if (dialog == "restore") AlertDialog(
        onDismissRequest = { dialog = "" },
        title = { Text(if (selecting) "恢复所选标记？" else "恢复全部标记？") },
        text = { Text("媒体会重新出现在原排序位置。") },
        confirmButton = { TextButton(onClick = {
            model.restore(if (selecting) selection else all.map(Media::id).toSet())
            selection = emptySet()
            selecting = false
            dialog = ""
        }) { Text("确认恢复") } },
        dismissButton = { TextButton(onClick = { dialog = "" }) { Text("取消") } },
    )
    if (dialog == "trash") AlertDialog(
        onDismissRequest = { dialog = "" },
        title = { Text("移入系统回收站 · 演示") },
        text = { Text("照片 $photos 张、视频 ${all.size - photos} 个。彻底清除后预计释放 ${size(totalBytes)}。\n\n演示模式保留全部待删除标记。") },
        confirmButton = { TextButton(onClick = { dialog = ""; model.go(Page.Report) }) { Text("查看整理结果") } },
        dismissButton = { TextButton(onClick = { dialog = "" }) { Text("取消") } },
    )
}

@Composable
fun Report(app: AppState, model: PicSortModel) {
    val session = app.review.session
    val viewed = session?.viewed.orEmpty()
    val marked = viewed.count(app.review.pending::contains)
    val pending = app.review.pending.map(Samples.byId::getValue)
    val bytes = pending.sumOf(Media::bytes)
    Column {
        TopBar("整理结果", model::back)
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(56.dp).background(tokens.green, CircleShape), contentAlignment = Alignment.Center) {
                Glyph(Symbol.CHECK, tokens.onGreen, Modifier.size(31.dp))
            }
            Heading("本次整理结果")
            Note("共查看 ${viewed.size} 项模拟媒体")
            Surface(Modifier.fillMaxWidth(), shape = PanelShape, color = tokens.wash) {
                Column(Modifier.padding(16.dp)) {
                    Note("预计释放空间 · 原件彻底清除后")
                    Text(size(bytes), color = tokens.ink, fontSize = 32.sp)
                }
            }
            Heading("本次整理", Modifier.fillMaxWidth())
            Stat("已查看未标记", "${viewed.size - marked} 项", Symbol.CHECK)
            Stat("已查看待删除", "$marked 项", Symbol.BIN)
            Stat("已移入系统回收站", "0 项 · 模拟", Symbol.STACK)
            Heading("空间明细", Modifier.fillMaxWidth())
            Stat("全部待删除", "${pending.size} 项", Symbol.BIN)
            Stat("待检查压缩演示", "${app.jobs.values.count { it.status == JobStatus.READY }} 项", Symbol.SHRINK) {
                model.go(Page.Jobs)
            }
            Note("预计空间按模拟队列累加。")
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
