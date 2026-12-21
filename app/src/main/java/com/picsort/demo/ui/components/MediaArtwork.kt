package com.picsort.demo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import coil3.compose.SubcomposeAsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.video.videoFrameMillis
import com.picsort.demo.domain.Kind
import com.picsort.demo.domain.Media
import com.picsort.demo.ui.theme.tokens

@Composable
fun MediaArtwork(item: Media, modifier: Modifier = Modifier, scale: ContentScale = ContentScale.Crop) {
    val uri = item.uri
    if (uri == null) {
        Artwork(item.art, modifier, scale)
        return
    }
    val context = LocalContext.current
    val request = remember(item.id, uri, item.kind, item.timestamp) {
        ImageRequest.Builder(context).data(uri.toUri())
            .diskCachePolicy(CachePolicy.DISABLED)
            .memoryCacheKey("${item.id}:${item.timestamp}")
            .apply { if (item.kind == Kind.VIDEO) videoFrameMillis(0) }.build()
    }
    SubcomposeAsyncImage(request, null, modifier, contentScale = scale,
        error = {
            Box(Modifier.fillMaxSize().background(tokens.mat), contentAlignment = Alignment.Center) {
                Glyph(if (item.kind == Kind.VIDEO) Symbol.VIDEO else Symbol.PHOTO, tokens.muted)
            }
        },
    )
}
