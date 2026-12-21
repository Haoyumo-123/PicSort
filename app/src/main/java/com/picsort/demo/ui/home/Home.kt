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
import com.picsort.demo.data.Samples
import com.picsort.demo.domain.*
import com.picsort.demo.navigation.*
import com.picsort.demo.ui.components.*
import com.picsort.demo.ui.theme.tokens

@Composable
fun Home(app: AppState, model: PicSortModel) {
    val session = app.review.session
    val cover = Samples.byId[session?.current]?.art ?: R.drawable.mountain
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 65.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.brand), null, Modifier.size(58.dp))
            Text("拾影", Modifier.weight(1f), color = tokens.ink, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            IconTap(Symbol.SETTINGS, "设置", { model.go(Page.Settings) }, tokens.muted)
        }
        Surface(shape = RoundedCornerShape(20.dp), color = tokens.wash) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Heading(if (session == null) "开始整理" else "继续整理")
                    Note(if (session == null) "模拟媒体 · 共 ${Samples.media.size} 项"
                        else "已查看 ${session.viewed.size} / ${session.ordered.size} 项")
                    if (session != null && session.ordered.isNotEmpty()) {
                        Progress(session.viewed.size.toFloat() / session.ordered.size, Modifier.fillMaxWidth())
                    }
                    Action(if (session == null) "开始整理" else "继续整理", {
                        if (session == null) model.start(Filter.ALL) else model.resume()
                    }, Modifier.fillMaxWidth())
                }
                Artwork(cover, Modifier.weight(.59f).aspectRatio(.86f).clip(PanelShape))
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Heading("媒体分类", Modifier.weight(1f))
                TextButton(onClick = { model.start(Filter.ALL) }) { Text("全部媒体") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Tile("照片", "${Samples.media.count { it.kind == Kind.PHOTO }} 张", R.drawable.lake,
                    Modifier.weight(1f)) { model.start(Filter.PHOTO) }
                Tile("视频", "${Samples.media.count { it.kind == Kind.VIDEO }} 个", R.drawable.wave,
                    Modifier.weight(1f), video = true) { model.start(Filter.VIDEO) }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Heading("按相册整理", Modifier.weight(1f))
                TextButton(onClick = { model.go(Page.Albums) }) { Text("查看全部"); Glyph(Symbol.RIGHT, tokens.green) }
            }
            Samples.albums.take(2).forEachIndexed { index, album ->
                HomeRow(album.name, "${Samples.media.count { it.album == album.name }} 项", {
                    model.start(Filter.ALL, album.name)
                }) {
                    Artwork(if (index == 0) R.drawable.flower else R.drawable.ridge,
                        Modifier.size(width = 61.dp, height = 49.dp).clip(SmallShape))
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val bytes = app.review.pending.sumOf { Samples.byId.getValue(it).bytes }
            HomeRow("待删除 ${app.review.pending.size} 项", "预计释放 ${size(bytes)}", {
                model.go(Page.Pending)
            }, danger = true) { Glyph(Symbol.BIN, tokens.redInk, Modifier.size(30.dp)) }
            HomeRow("压缩任务", "查看模拟任务", { model.go(Page.Jobs) }) {
                Glyph(Symbol.SHRINK, tokens.green, Modifier.size(30.dp))
            }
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
    val grouped = Samples.media.filter(filter::accepts).groupBy(Media::album)
    val albums = Samples.albums.filter { it.name in grouped }
        .sortedBy { album -> app.sort.order(Samples.media).indexOfFirst { it.album == album.name && filter.accepts(it) } }
    Column {
        TopBar("相册", model::back)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Note("${albums.size} 个相册 · ${grouped.values.sumOf { it.size }} 项", Modifier.weight(1f))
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
            Segments(Filter.entries.map(Filter::label), filter.ordinal, { filter = Filter.entries[it] }, Modifier.fillMaxWidth(.72f))
            albums.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { album ->
                        val items = grouped.getValue(album.name)
                        val isVideo = items.all { it.kind == Kind.VIDEO }
                        Tile(album.name, "${items.size} 项", if (filter == Filter.VIDEO) items.first().art else album.cover,
                            Modifier.weight(1f), isVideo, if (isVideo) items.first().time else null) {
                            model.start(filter, album.name)
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
