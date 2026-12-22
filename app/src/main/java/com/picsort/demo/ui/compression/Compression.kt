package com.picsort.demo.ui.compression

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.picsort.demo.data.Samples
import com.picsort.demo.domain.*
import com.picsort.demo.navigation.*
import com.picsort.demo.ui.components.*
import com.picsort.demo.ui.theme.tokens
import kotlin.math.roundToInt

data class Preset(val title: String, val bound: Int, val short: Int = 0, val fps: Int = 0) {
    val description get() = when {
        bound == 0 -> "手动设置输出尺寸"
        short == 0 -> "最长边 $bound px"
        else -> "$bound × $short · $fps FPS 上限"
    }
}

val PhotoPresets = listOf(Preset("高清", 3840), Preset("均衡", 2560), Preset("省空间", 1280), Preset("自定义", 0))
val VideoPresets = listOf(Preset("超高清 4K", 3840, 2160, 60), Preset("高清 1080P", 1920, 1080, 60),
    Preset("均衡 720P", 1280, 720, 30), Preset("省空间 480P", 854, 480, 30), Preset("自定义", 0))

fun targetSize(width: Int, height: Int, long: Int, short: Int): Pair<Int, Int> {
    val longest = maxOf(width, height)
    val shortest = minOf(width, height)
    val longScale = long.toDouble() / longest
    val shortScale = if (short == 0) 1.0 else short.toDouble() / shortest
    val scale = minOf(1.0, longScale, shortScale)
    return (width * scale).roundToInt().coerceAtLeast(1) to (height * scale).roundToInt().coerceAtLeast(1)
}

@Composable
fun Parameters(item: Media, app: AppState, model: PicSortModel) {
    val photo = item.kind == Kind.PHOTO
    val presets = if (photo) PhotoPresets else VideoPresets
    var chosen by rememberSaveable(item.id) { mutableIntStateOf(
        presets.indexOfFirst { it.title == if (photo) app.photoPreset else app.videoPreset }.coerceAtLeast(0)
    ) }
    var quality by rememberSaveable(item.id) { mutableFloatStateOf(85f) }
    var format by rememberSaveable(item.id) { mutableStateOf("JPEG") }
    var codec by rememberSaveable(item.id) { mutableStateOf("H.264") }
    var fps by rememberSaveable(item.id) { mutableStateOf("${presets[chosen].fps.takeIf { it > 0 } ?: 60} FPS") }
    var audio by rememberSaveable(item.id) { mutableStateOf(true) }
    var custom by rememberSaveable(item.id) { mutableStateOf("960") }
    val preset = presets[chosen]
    val long = if (preset.bound == 0) custom.toIntOrNull()?.takeIf { it in 16..8192 } else preset.bound
    val goal = long?.takeIf { item.width > 0 && item.height > 0 }?.let { targetSize(item.width, item.height, it, preset.short) }
    var bitrate by rememberSaveable(item.id) { mutableStateOf("") }
    val mbps = bitrate.toIntOrNull()?.takeIf { it in 1..48 }
    val validBitrate = photo || preset.bound != 0 || bitrate.isBlank() || mbps != null
    Column {
        TopBar(if (photo) "照片压缩" else "视频压缩", model::back)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)) {
            FileRow(item, "${item.dimensions} · ${size(item.bytes)}", modifier = Modifier.fillMaxWidth())
            Heading("压缩模式", Modifier.padding(top = 5.dp))
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                presets.forEachIndexed { i, option ->
                    val selected = i == chosen
                    Row(Modifier.fillMaxWidth().clip(PanelShape).background(if (selected) tokens.wash else tokens.paper)
                        .border(1.dp, if (selected) tokens.green else tokens.line, PanelShape)
                        .selectable(selected, role = Role.RadioButton) {
                            chosen = i
                            if (option.fps != 0) fps = "${option.fps} FPS"
                        }.padding(horizontal = 12.dp, vertical = 7.dp).heightIn(min = 46.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected, onClick = null)
                        Column(Modifier.padding(start = 14.dp)) {
                            Text(option.title, fontWeight = FontWeight.SemiBold, color = tokens.ink)
                            Note(option.description)
                        }
                    }
                }
            }
            if (preset.bound == 0) OutlinedTextField(custom, { custom = it.filter(Char::isDigit).take(4) },
                singleLine = true, isError = long == null, label = { Text("最长边（16–8192 px）") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
            if (photo) {
                Option("输出格式", format, listOf("JPEG", "WebP", "PNG")) { format = it }
                if (format != "PNG") Surface(color = tokens.paper, shape = PanelShape) {
                    Column(Modifier.padding(horizontal = 12.dp)) {
                        Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                            Text("画质", Modifier.weight(1f))
                            Note("${quality.roundToInt()}%")
                        }
                        Slider(quality, { quality = it }, valueRange = 10f..100f)
                    }
                }
            } else {
                if (preset.bound == 0) OutlinedTextField(bitrate, { bitrate = it.filter(Char::isDigit).take(2) },
                    singleLine = true, isError = !validBitrate, label = { Text("目标码率 Mbps（留空自动）") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                Option("帧率上限", fps, if (preset.fps == 30) listOf("24 FPS", "30 FPS")
                    else listOf("24 FPS", "30 FPS", "60 FPS")) { fps = it }
                Option("编码", codec, listOf("H.264", "H.265")) { codec = it }
                Row(Modifier.fillMaxWidth().background(tokens.paper, PanelShape).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("保留音频", Modifier.weight(1f), color = tokens.ink)
                    Switch(audio, { audio = it })
                }
            }
            Row(Modifier.fillMaxWidth().background(tokens.paper, PanelShape).padding(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Note("目标尺寸")
                    Text(if (goal == null) "请填写尺寸" else "${goal.first} × ${goal.second}", color = tokens.ink,
                        fontWeight = FontWeight.SemiBold)
                }
                Column(Modifier.weight(1f)) {
                    Note("输出大小")
                    Text("压缩后确定", color = tokens.ink, fontWeight = FontWeight.SemiBold)
                }
            }
            Note(if (app.catalog.demo) "模拟参数 · 使用随应用提供的对比样片" else if (photo)
                "保存独立副本。位置等原始元数据可能省略，动图、HDR 或透明 JPEG 会提示不支持。" else
                "保持拾影在前台。保留音频默认开启，HDR 或额外轨道会提示不支持。")
            Action(if (app.catalog.demo) "开始压缩演示" else "开始压缩", {
                if (goal != null) {
                    if (app.catalog.demo) model.compare(Page.Compare(item.id, preset.title, goal.first, goal.second))
                    else model.queueCompression(item, CompressionSpec(goal.first, goal.second,
                        if (photo) format else "MP4", quality.roundToInt(), fps.substringBefore(' ').toInt(),
                        codec == "H.265", audio, if (!photo && preset.bound == 0) mbps?.times(1_000_000) else null))
                }
            }, Modifier.fillMaxWidth(), enabled = goal != null && validBitrate)
            Spacer(Modifier.height(7.dp))
        }
    }
}

@Composable
private fun Option(title: String, value: String, options: List<String>, set: (String) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.fillMaxWidth().clip(PanelShape).background(tokens.paper).clickable { menu = true }
            .heightIn(min = 48.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), color = tokens.ink)
            Text(value, color = tokens.ink)
            Spacer(Modifier.width(6.dp))
            Glyph(Symbol.DOWN, tokens.muted, Modifier.size(18.dp))
        }
        DropdownMenu(menu, { menu = false }) {
            options.forEach { label ->
                DropdownMenuItem(text = { Text(label) }, onClick = { menu = false; set(label) })
            }
        }
    }
}

@Composable
fun Compare(page: Page.Compare, model: PicSortModel) {
    val item = Samples.byId.getValue(page.id)
    val context = LocalContext.current
    val sample = remember(item.art) {
        val original = context.resources.getResourceEntryName(item.art)
        context.resources.getIdentifier("${original}_small", "drawable", context.packageName)
    }
    var split by rememberSaveable(page.id) { mutableFloatStateOf(.5f) }
    var mark by rememberSaveable(page.id) { mutableStateOf(false) }
    Column {
        TopBar("压缩对比", model::back)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1.16f).clip(PanelShape)
                .background(tokens.mat).pointerInput(Unit) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        split = (change.position.x / size.width).coerceIn(.07f, .93f)
                    }
                }) {
                Artwork(if (sample == 0) item.art else sample, Modifier.fillMaxSize(), ContentScale.Fit)
                Artwork(item.art, Modifier.fillMaxSize().drawWithContent {
                    clipRect(right = size.width * split) { this@drawWithContent.drawContent() }
                }, ContentScale.Fit)
                Box(Modifier.offset(x = maxWidth * split - 1.dp).width(2.dp).fillMaxHeight().background(Color.White))
                Box(Modifier.offset(x = maxWidth * split - 17.dp).align(Alignment.CenterStart).size(34.dp)
                    .background(tokens.paper, CircleShape), contentAlignment = Alignment.Center) {
                    Text("‹ ›", color = tokens.ink, fontWeight = FontWeight.Bold)
                }
                OverlayLabel("原图样片", Modifier.align(Alignment.TopStart).padding(9.dp))
                OverlayLabel("低清样片", Modifier.align(Alignment.TopEnd).padding(9.dp))
            }
            Slider(split, { split = it }, valueRange = .07f.. .93f, modifier = Modifier.fillMaxWidth())
            Surface(shape = PanelShape, color = tokens.paper) {
                Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Note("模拟原件")
                        Text(item.dimensions, color = tokens.ink, fontWeight = FontWeight.SemiBold)
                        Note(size(item.bytes))
                    }
                    Column(Modifier.weight(1f)) {
                        Note("${page.preset} · 目标尺寸")
                        Text("${page.width} × ${page.height}", color = tokens.ink, fontWeight = FontWeight.SemiBold)
                        Note("实际输出大小待测")
                    }
                }
            }
            Surface(shape = PanelShape, color = tokens.wash) {
                Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Glyph(Symbol.INFO, tokens.green)
                    Note("对比使用同一画面的预置样片，空间节省量待实际压缩后计算。")
                }
            }
            Row(Modifier.fillMaxWidth().clickable { mark = !mark }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(mark, { mark = it })
                Text("确认演示后将模拟原件加入待删除", color = tokens.ink)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Action("放弃演示", { model.finishCompare(page, false, false) }, Modifier.weight(1f), outlined = true)
                Action("确认演示", { model.finishCompare(page, true, mark) }, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun OverlayLabel(text: String, modifier: Modifier) =
    Text(text, modifier.background(Color.Black.copy(alpha = .65f), SmallShape).padding(6.dp),
        color = Color.White, fontSize = 12.sp)

@Composable
fun JobsPage(app: AppState, model: PicSortModel) {
    var failure by rememberSaveable { mutableStateOf<String?>(null) }
    val waiting = app.jobs.filterValues { it.status == JobStatus.WAITING }
    Column {
        TopBar("压缩任务", model::back)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Note("${app.jobs.size} 项模拟任务")
            Surface(Modifier.fillMaxWidth(), shape = PanelShape, color = tokens.wash) {
                Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Glyph(Symbol.SHRINK, tokens.green, Modifier.size(30.dp))
                    Column {
                        Heading(if (waiting.isEmpty()) "暂无等待任务" else "${waiting.size} 项等待演示")
                        Note("可检查对比样片、取消等待或查看失败原因")
                    }
                }
            }
            app.jobs.forEach { (id, job) ->
                FileRow(Samples.byId.getValue(id), job.status.label, Modifier.fillMaxWidth()) {
                    when (job.status) {
                        JobStatus.READY -> TextButton(onClick = { model.go(job.target) }) { Text("查看") }
                        JobStatus.WAITING -> {
                            TextButton(onClick = { model.compare(job.target) }) { Text("开始") }
                            IconTap(Symbol.CLOSE, "取消任务", { model.jobs(setOf(id), JobStatus.CANCELLED) })
                        }
                        JobStatus.FAILED -> TextButton(onClick = { failure = id }) { Text("详情") }
                        JobStatus.CANCELLED -> TextButton(onClick = { model.jobs(setOf(id), JobStatus.WAITING) }) { Text("重排") }
                        JobStatus.SAVED -> Glyph(Symbol.CHECK, tokens.green)
                    }
                }
            }
            Action("取消等待任务", { model.jobs(waiting.keys, JobStatus.CANCELLED) }, Modifier.fillMaxWidth(),
                outlined = true, enabled = waiting.isNotEmpty())
        }
    }
    failure?.let { id ->
        AlertDialog(onDismissRequest = { failure = null }, title = { Text("模拟失败详情") },
            text = { Text("该样例演示格式不支持。可更改参数后重新查看演示。") },
            confirmButton = { TextButton(onClick = {
                failure = null
                model.go(Page.Compress(id))
            }) { Text("调整参数") } },
            dismissButton = { TextButton(onClick = { failure = null }) { Text("关闭") } })
    }
}

@Composable
internal fun FileRow(item: Media, detail: String, modifier: Modifier = Modifier,
                    controls: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.background(tokens.paper, PanelShape).padding(9.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Box(Modifier.size(width = 84.dp, height = 62.dp).clip(SmallShape)) {
            MediaArtwork(item, Modifier.fillMaxSize())
            if (item.duration > 0) DurationBadge(item, Modifier.align(Alignment.BottomEnd).padding(4.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(item.name, color = tokens.ink, fontWeight = FontWeight.SemiBold)
            Note(detail)
        }
        controls()
    }
}
