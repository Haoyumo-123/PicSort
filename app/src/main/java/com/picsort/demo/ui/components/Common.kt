package com.picsort.demo.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.picsort.demo.domain.Media
import com.picsort.demo.ui.theme.tokens

val PanelShape = RoundedCornerShape(16.dp)
val SmallShape = RoundedCornerShape(8.dp)

@Composable
fun TopBar(title: String, back: () -> Unit, centered: Boolean = false, action: @Composable RowScope.() -> Unit = {}) {
    Box(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 8.dp)) {
        if (centered) Text(title, Modifier.align(Alignment.Center).padding(horizontal = 72.dp),
            color = tokens.ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth().align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
            IconTap(Symbol.LEFT, "返回", back)
            if (!centered) Text(title, Modifier.weight(1f).padding(start = 8.dp),
                color = tokens.ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            else Spacer(Modifier.weight(1f))
            action()
        }
    }
}

@Composable
fun IconTap(symbol: Symbol, label: String, action: () -> Unit, tint: Color = tokens.ink) {
    IconButton(onClick = action, modifier = Modifier.semantics { contentDescription = label }) {
        Glyph(symbol, tint)
    }
}

@Composable fun Heading(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, color = tokens.ink, fontSize = 21.sp, fontWeight = FontWeight.Bold)

@Composable fun Note(text: String, modifier: Modifier = Modifier, color: Color = tokens.muted) =
    Text(text, modifier, color = color, fontSize = 14.sp, lineHeight = 21.sp)

@Composable
fun Progress(value: Float, modifier: Modifier = Modifier, color: Color = tokens.green) {
    LinearProgressIndicator(
        progress = { value.coerceIn(0f, 1f) },
        modifier = modifier.height(6.dp).clip(CircleShape), color = color, trackColor = tokens.line,
        gapSize = 0.dp, drawStopIndicator = {},
    )
}

@Composable
fun Action(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    outlined: Boolean = false, danger: Boolean = false, enabled: Boolean = true, symbol: Symbol? = null,
) {
    val p = tokens
    val background = if (danger) p.red else p.green
    val foreground = if (danger) Color(0xFF280506) else p.onGreen
    val ink = if (danger) p.redInk else p.green
    val content: @Composable RowScope.() -> Unit = {
        if (symbol != null) {
            Glyph(symbol, if (enabled) (if (outlined) ink else foreground) else p.muted, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
    val size = modifier.heightIn(min = 48.dp)
    if (outlined) OutlinedButton(
        onClick, size, enabled, shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = ink),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (enabled) ink else p.line),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp), content = content,
    ) else Button(
        onClick, size, enabled, shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = background, contentColor = foreground),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp), content = content,
    )
}

@Composable
fun Artwork(id: Int, modifier: Modifier = Modifier, scale: ContentScale = ContentScale.Crop) {
    Image(painterResource(id), null, modifier, contentScale = scale)
}

@Composable
fun PlayBadge(modifier: Modifier = Modifier) {
    Box(modifier.size(32.dp).background(Color.Black.copy(alpha = .54f), CircleShape),
        contentAlignment = Alignment.Center) {
        Glyph(Symbol.PLAY, Color.White, Modifier.size(17.dp))
    }
}

@Composable
fun DurationBadge(media: Media, modifier: Modifier = Modifier) {
    Text(media.time, modifier.background(Color.Black.copy(alpha = .7f), RoundedCornerShape(6.dp))
        .padding(horizontal = 6.dp, vertical = 2.dp), color = Color.White, fontSize = 11.sp)
}

@Composable
fun Segments(labels: List<String>, chosen: Int, onChoose: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        labels.forEachIndexed { i, title ->
            val selected = i == chosen
            Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
                .background(if (selected) tokens.green else tokens.line.copy(alpha = .42f))
                .selectable(selected, role = Role.Tab) { onChoose(i) }.padding(horizontal = 5.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center) {
                Text(title, color = if (selected) tokens.onGreen else tokens.ink, fontSize = 14.sp)
            }
        }
    }
}

@Composable
fun Tile(title: String, detail: String, art: Int, modifier: Modifier = Modifier, video: Boolean = false,
         duration: String? = null, media: Media? = null, fallback: Boolean = true,
         enabled: Boolean = true, action: () -> Unit) {
    Column(modifier.clip(PanelShape).background(tokens.paper)
        .border(1.dp, tokens.line.copy(alpha = .6f), PanelShape)
        .clickable(enabled = enabled, role = Role.Button, onClick = action)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.64f)) {
            if (media != null) MediaArtwork(media, Modifier.fillMaxSize())
            else if (fallback) Artwork(art, Modifier.fillMaxSize())
            else Box(Modifier.fillMaxSize().background(tokens.mat), contentAlignment = Alignment.Center) {
                Glyph(if (video) Symbol.VIDEO else Symbol.PHOTO, tokens.muted)
            }
            if (video && enabled) PlayBadge(Modifier.align(Alignment.Center))
            if (duration != null) Text(duration, Modifier.align(Alignment.BottomEnd).padding(6.dp)
                .background(Color.Black.copy(alpha = .6f), SmallShape).padding(horizontal = 4.dp),
                color = Color.White, fontSize = 11.sp)
        }
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(title, color = tokens.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Note(detail)
        }
    }
}
