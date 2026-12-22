package com.picsort.demo.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.picsort.demo.domain.Sort
import com.picsort.demo.navigation.*
import com.picsort.demo.ui.components.*
import com.picsort.demo.ui.compression.*
import com.picsort.demo.ui.theme.tokens

@Composable
fun SettingsPage(app: AppState, model: PicSortModel, requestAccess: () -> Unit, openSettings: () -> Unit) {
    var dialog by remember { mutableStateOf("") }
    Column {
        TopBar("设置", model::back)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Section("外观与交互") {
                Setting("外观模式", app.appearance.label, Symbol.MOON) { dialog = "外观模式" }
                HorizontalDivider(color = tokens.line)
                Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Glyph(Symbol.PHOTO, tokens.muted)
                    Text("触觉反馈", Modifier.weight(1f), color = tokens.ink)
                    Switch(app.haptics, model::haptics)
                }
                HorizontalDivider(color = tokens.line)
                Setting("默认排序", app.sort.label, Symbol.SORT) { dialog = "默认排序" }
            }
            if (app.catalog.demo) Section("压缩设置") {
                Setting("照片画质", app.photoPreset, Symbol.PHOTO) { dialog = "照片画质" }
                HorizontalDivider(color = tokens.line)
                Setting("视频画质", app.videoPreset, Symbol.VIDEO) { dialog = "视频画质" }
            }
            Section("数据与权限") {
                Setting("相册访问权限", if (app.catalog.demo) "模拟模式" else if (app.access.partial) "部分访问"
                    else if (app.access.granted) "已授权" else "未授权", Symbol.PHOTO) { dialog = "相册访问权限" }
                HorizontalDivider(color = tokens.line)
                Setting("应用缓存", "0 KB", Symbol.STACK) { dialog = "应用缓存" }
                HorizontalDivider(color = tokens.line)
                Setting("重置整理记录", "", Symbol.RETRY) { dialog = "重置整理记录" }
            }
            Section("关于拾影") {
                Setting("隐私说明", "", Symbol.INFO) { dialog = "隐私说明" }
                HorizontalDivider(color = tokens.line)
                Setting("版本", "1.0.2 · M4", Symbol.INFO)
            }
            Spacer(Modifier.height(5.dp))
        }
    }
    val choices = when (dialog) {
        "外观模式" -> Appearance.entries.map(Appearance::label)
        "默认排序" -> Sort.entries.map(Sort::label)
        "照片画质" -> PhotoPresets.dropLast(1).map(Preset::title)
        "视频画质" -> VideoPresets.dropLast(1).map(Preset::title)
        else -> emptyList()
    }
    if (choices.isNotEmpty()) {
        val action = dialog
        AlertDialog(onDismissRequest = { dialog = "" }, title = { Text(dialog) },
            text = {
                Column {
                    choices.forEachIndexed { i, choice ->
                        TextButton(onClick = {
                            when (action) {
                                "外观模式" -> model.appearance(Appearance.entries[i])
                                "默认排序" -> model.sort(Sort.entries[i])
                                else -> model.preset(action == "照片画质", choice)
                            }
                            dialog = ""
                        }, modifier = Modifier.fillMaxWidth()) { Text(choice) }
                    }
                }
            }, confirmButton = { TextButton(onClick = { dialog = "" }) { Text("取消") } })
    } else if (dialog.isNotEmpty()) {
        val resetting = dialog == "重置整理记录"
        val explanation = when (dialog) {
            "相册访问权限" -> if (app.catalog.demo) "模拟样片无需相册权限。" else "允许拾影只读浏览相册中已授权的照片和视频。"
            "应用缓存" -> "示例图随应用提供，当前没有媒体缓存可清理。"
            "重置整理记录" -> "清除当前模式下保存的整理、待删除标记和回收记录。已移入回收站的媒体可在支持此功能的系统相册中恢复。"
            else -> "拾影离线运行。相册媒体只在本机读取，整理标记与偏好保存在本机。"
        }
        AlertDialog(onDismissRequest = { dialog = "" }, title = { Text(dialog) },
            text = { Text(explanation) },
            confirmButton = { TextButton(onClick = {
                if (resetting) model.reset()
                if (dialog == "相册访问权限" && !app.catalog.demo) requestAccess()
                dialog = ""
            }) {
                Text(if (resetting) "确认重置" else if (dialog == "相册访问权限" && !app.catalog.demo) "选择授权" else "关闭")
            } },
            dismissButton = {
                if (resetting) TextButton(onClick = { dialog = "" }) { Text("取消") }
                if (dialog == "相册访问权限" && !app.catalog.demo) TextButton(onClick = { dialog = ""; openSettings() }) { Text("系统设置") }
            })
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(PanelShape).background(tokens.paper)) {
        Text(title, Modifier.fillMaxWidth().background(tokens.wash).padding(horizontal = 12.dp, vertical = 7.dp),
            color = tokens.green, fontWeight = FontWeight.SemiBold)
        content()
    }
}

@Composable
private fun Setting(title: String, value: String, symbol: Symbol, action: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
        .then(if (action != null) Modifier.clickable(onClick = action) else Modifier).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Glyph(symbol, tokens.muted)
        Text(title, Modifier.weight(1f), color = tokens.ink)
        Note(value)
        if (action != null) Glyph(Symbol.RIGHT, tokens.muted, Modifier.size(17.dp))
    }
}
