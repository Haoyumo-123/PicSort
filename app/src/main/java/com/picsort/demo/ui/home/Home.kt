package com.picsort.demo.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.picsort.demo.R
import com.picsort.demo.domain.*
import com.picsort.demo.navigation.*
import com.picsort.demo.ui.components.*
import com.picsort.demo.ui.theme.tokens

@Composable
fun Home(app: AppState, model: PicSortModel, requestAccess: () -> Unit, openSettings: () -> Unit) {
    val session = app.review.session
    val catalog = app.catalog
    val photos = catalog.media.filter { it.kind == Kind.PHOTO }
    val videos = catalog.media.filter { it.kind == Kind.VIDEO }
    val cover = catalog.byId[app.review.currentId] ?: catalog.media.firstOrNull()
    val scroll = key(catalog.demo) { rememberScrollState() }
    Column(Modifier.verticalScroll(scroll).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 65.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.brand), null, Modifier.size(58.dp))
            Text("拾影", Modifier.weight(1f), color = tokens.ink, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            IconTap(Symbol.SETTINGS, "设置", { model.go(Page.Settings) }, tokens.muted)
        }
        if (!app.storageReady) {
            if (app.storageError) {
                Heading("暂时无法载入整理记录")
                Action("重新载入", model::loadStorage, Modifier.fillMaxWidth())
            } else {
                CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
                Note("正在载入整理记录")
            }
            return@Column
        }
        if (!catalog.demo && !app.access.granted) {
            Surface(shape = PanelShape, color = tokens.wash) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Heading("浏览手机相册")
                    Note("选择可访问的照片和视频。拾影在本机只读浏览。")
                    Action("授权访问相册", requestAccess, Modifier.fillMaxWidth(), symbol = Symbol.PHOTO)
                    Action("在系统设置管理权限", openSettings, Modifier.fillMaxWidth(), outlined = true)
                }
            }
            if (app.review.pending.isNotEmpty()) HomeRow("待删除 ${app.review.pending.size} 项", "已保存 · 重新授权后可浏览", {
                model.go(Page.Pending)
            }, danger = true) { Glyph(Symbol.BIN, tokens.redInk, Modifier.size(30.dp)) }
            HomeRow("压缩任务", "查看此前保存的任务", { model.go(Page.Jobs) }) {
                Glyph(Symbol.SHRINK, tokens.green, Modifier.size(30.dp))
            }
            Action("体验模拟样片", { model.demo(true) }, Modifier.fillMaxWidth(), outlined = true)
            return@Column
        }
        if (!catalog.demo) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val status = when {
                    app.access.partial -> "仅整理已授权媒体"
                    !app.access.photos -> "仅授权视频"
                    !app.access.videos -> "仅授权照片"
                    else -> "手机相册 · 只读"
                }
                Note(status, Modifier.weight(1f))
                if (app.access.partial) TextButton(onClick = requestAccess) { Text("重新选择") }
                else TextButton(onClick = { model.refresh() }) { Text("刷新") }
            }
        }
        if (app.loading && catalog.media.isEmpty()) {
            CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
            Note("正在读取可访问媒体")
        } else if (app.galleryError || catalog.media.isEmpty()) {
            Heading(if (app.galleryError) "暂时无法读取相册" else "没有可整理的媒体")
            Note(if (app.galleryError) "相册状态可能已变化，可以重新读取。" else "添加照片或视频，或重新选择可访问的媒体。")
            Action("刷新相册", { model.refresh() }, Modifier.fillMaxWidth(), outlined = true)
        } else {
            Surface(shape = RoundedCornerShape(20.dp), color = tokens.wash) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Heading(if (session == null) "开始整理" else "继续整理")
                        Note(if (session == null) {
                            (if (catalog.demo) "模拟媒体" else "可访问媒体") + " · 共 ${catalog.media.size} 项"
                        } else "已查看 ${session.viewed.size} / ${session.ordered.size} 项")
                        if (session != null && session.ordered.isNotEmpty()) {
                            Progress(session.viewed.size.toFloat() / session.ordered.size, Modifier.fillMaxWidth())
                        }
                        Action(if (session == null) "开始整理" else "继续整理", {
                            if (session == null) model.start(Filter.ALL) else model.resume()
                        }, Modifier.fillMaxWidth(), enabled = !app.saving)
                        if (session != null) TextButton(
                            onClick = { model.start(Filter.ALL, new = true) }, enabled = !app.saving,
                        ) { Text("新建整理") }
                    }
                    cover?.let { MediaArtwork(it, Modifier.weight(.59f).aspectRatio(.86f).clip(PanelShape)) }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Heading("媒体分类", Modifier.weight(1f))
                    TextButton(onClick = { model.start(Filter.ALL) }) { Text("全部媒体") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tile("照片", "${photos.size} 张", R.drawable.lake, Modifier.weight(1f),
                        media = if (catalog.demo) null else photos.firstOrNull(), fallback = catalog.demo,
                        enabled = photos.isNotEmpty()) { model.start(Filter.PHOTO) }
                    Tile("视频", "${videos.size} 个", R.drawable.wave, Modifier.weight(1f), video = true,
                        media = if (catalog.demo) null else videos.firstOrNull(), fallback = catalog.demo,
                        enabled = videos.isNotEmpty()) { model.start(Filter.VIDEO) }
                }
            }
            if (catalog.albums.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Heading("按相册整理", Modifier.weight(1f))
                    TextButton(onClick = { model.go(Page.Albums) }) { Text("查看全部"); Glyph(Symbol.RIGHT, tokens.green) }
                }
                catalog.albums.take(2).forEach { album ->
                    HomeRow(album.name, "${catalog.media.count { it.album == album.id }} 项", {
                        model.start(Filter.ALL, album.id)
                    }) {
                        MediaArtwork(album.cover, Modifier.size(width = 61.dp, height = 49.dp).clip(SmallShape))
                    }
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val bytes = app.review.pending.sumOf { catalog.byId[it]?.bytes ?: 0L }
            HomeRow("待删除 ${app.review.pending.size} 项", if (catalog.demo) "预计释放 ${size(bytes)}" else "标记已保存在本机", {
                model.go(Page.Pending)
            }, danger = true) { Glyph(Symbol.BIN, tokens.redInk, Modifier.size(30.dp)) }
            HomeRow("压缩任务", if (catalog.demo) "查看模拟任务" else "查看待检查的压缩副本", { model.go(Page.Jobs) }) {
                Glyph(Symbol.SHRINK, tokens.green, Modifier.size(30.dp))
            }
            Action(if (catalog.demo) "返回手机相册" else "体验模拟样片", { model.demo(!catalog.demo) },
                Modifier.fillMaxWidth(), outlined = true)
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun HomeRow(
    title: String, detail: String, open: () -> Unit, danger: Boolean = false,
    leading: @Composable () -> Unit,
) {
    Row(Modifier.fillMaxWidth().clip(PanelShape).background(if (danger) tokens.redWash else tokens.paper)
        .border(1.dp, tokens.line.copy(alpha = .55f), PanelShape).clickable(onClick = open)
        .padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.width(61.dp), contentAlignment = Alignment.Center) { leading() }
        Column(Modifier.weight(1f)) {
            Text(title, color = tokens.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Note(detail)
        }
        Glyph(Symbol.RIGHT, tokens.muted, Modifier.size(18.dp))
    }
}

@Composable
fun Albums(app: AppState, model: PicSortModel) {
    var filter by rememberSaveable { mutableStateOf(Filter.ALL) }
    var menu by remember { mutableStateOf(false) }
    val ordered = remember(app.catalog, app.sort, filter) { app.sort.order(app.catalog.media.filter(filter::accepts)) }
    val grouped = remember(ordered) { ordered.groupBy(Media::album) }
    val rows = remember(grouped) { grouped.values.chunked(2) }
    Column {
        TopBar("相册", model::back) {
            if (!app.catalog.demo) TextButton(onClick = { model.go(Page.Batch) }) { Text("批量压缩") }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Note("${grouped.size} 个相册 · ${ordered.size} 项", Modifier.weight(1f))
            Box {
                OutlinedButton(onClick = { menu = true }, contentPadding = PaddingValues(horizontal = 11.dp)) {
                    Text(app.sort.label)
                    Spacer(Modifier.width(4.dp))
                    Glyph(Symbol.DOWN, tokens.green, Modifier.size(16.dp))
                }
                DropdownMenu(menu, { menu = false }) {
                    Sort.entries.forEach { sort ->
                        DropdownMenuItem(text = { Text(sort.label) }, onClick = { menu = false; model.sort(sort) })
                    }
                }
            }
        }
        Segments(Filter.entries.map(Filter::label), filter.ordinal, { filter = Filter.entries[it] },
            Modifier.fillMaxWidth(.72f).padding(horizontal = 16.dp, vertical = 8.dp))
        androidx.compose.foundation.lazy.LazyColumn(contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(rows.size) { index ->
                val row = rows[index]
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { items ->
                        val cover = items.first()
                        val isVideo = items.all { it.kind == Kind.VIDEO }
                        Tile(cover.albumLabel, "${items.size} 项", cover.art, Modifier.weight(1f),
                            isVideo, if (isVideo && cover.duration > 0) cover.time else null, media = cover) {
                            model.start(filter, cover.album)
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}
