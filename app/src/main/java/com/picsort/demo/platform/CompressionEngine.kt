package com.picsort.demo.platform

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.Presentation
import androidx.media3.transformer.*
import com.picsort.demo.data.stableMediaId
import com.picsort.demo.domain.*
import kotlinx.coroutines.*
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.roundToInt

private class CompressionProblem(message: String) : IllegalStateException(message)

@OptIn(UnstableApi::class)
class CompressionEngine(private val context: Context) {
    private val resolver = context.contentResolver
    private val directory = File(context.filesDir, "compression-drafts").apply { mkdirs() }
    fun draft(job: CompressionJob) = File(directory, "${job.id}.${job.spec.extension}")

    private fun problem(message: String): Nothing = throw CompressionProblem(message)

    suspend fun encode(job: CompressionJob, progress: (Int?) -> Unit): OutputMedia {
        val uri = withContext(Dispatchers.IO) {
            val source = verifySource(job.source)
            val estimate = maxOf(job.source.bytes ?: 0L, job.spec.width.toLong() * job.spec.height * 4)
            requireSpace(directory, estimate)
            if (draft(job).exists() && !draft(job).delete()) problem("暂存文件无法清理")
            source
        }
        val output = if (job.source.kind == Kind.PHOTO) {
            withContext(Dispatchers.IO) { photo(uri, job) }
        } else {
            val input = withContext(Dispatchers.IO) { videoInfo(uri) }
            val target = fit(input.width, input.height, job.spec.width, job.spec.height)
            val width = target.first / 2 * 2
            val height = target.second / 2 * 2
            if (width < 2 || height < 2) problem("视频尺寸过小")
            val removeAudio = !job.spec.audio
            val videoMime = if (job.spec.hevc) MimeTypes.VIDEO_H265 else MimeTypes.VIDEO_H264
            val bitrate = job.spec.bitrate ?: (width * height.toLong() *
                minOf(input.fps ?: job.spec.fps, job.spec.fps) / 12).coerceIn(200_000L, 48_000_000L).toInt()
            export(uri, draft(job), width, height, input, job.spec.fps, videoMime, removeAudio, bitrate, progress)
            withContext(Dispatchers.IO) {
                val verified = videoInfo(draft(job).toUri())
                if (verified.width != width || verified.height != height || verified.mime != videoMime ||
                    verified.audio != (!removeAudio && input.audio) ||
                    abs(verified.duration - input.duration) > maxOf(300, input.duration / 100) ||
                    verified.fps?.let { it > minOf(job.spec.fps, input.fps ?: job.spec.fps) + 1 } == true
                ) problem("输出尺寸、时长、帧率或音轨未通过验证")
                OutputMedia(draft(job).length(), verified.width, verified.height, verified.duration)
            }
        }
        withContext(Dispatchers.IO) { verifySource(job.source) }
        if (output.bytes <= 0) problem("输出文件为空")
        return output
    }

    private fun verifySource(source: Media): Uri {
        val uri = source.uri?.toUri() ?: problem("找不到原件")
        if (uri.scheme != ContentResolver.SCHEME_CONTENT || uri.authority != MediaStore.AUTHORITY) problem("原件地址无效")
        val columns = arrayOf("generation_added", "date_added", "generation_modified", "is_trashed", "is_pending")
        val valid = try {
            resolver.query(uri, columns, null, null, null)?.use { cursor ->
                cursor.moveToFirst() && cursor.getInt(3) == 0 && cursor.getInt(4) == 0 &&
                    stableMediaId(uri.toString(), MediaStore.getVersion(context, MediaStore.getVolumeName(uri)),
                        cursor.getLong(0), cursor.getLong(1)) == source.id &&
                    (source.generation == null || cursor.getLong(2) == source.generation)
            } == true
        } catch (_: RuntimeException) { false }
        if (!valid) problem("原件已变化或失去访问权限，请重新选择")
        return uri
    }

    private suspend fun photo(uri: Uri, job: CompressionJob): OutputMedia {
        if (resolver.getType(uri) !in setOf("image/jpeg", "image/png", "image/webp", "image/heif", "image/heic")) {
            problem("暂不支持此照片格式或动图")
        }
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            if (info.isAnimated || info.colorSpace?.isWideGamut == true) problem("暂不支持动图或广色域照片")
            val target = fit(info.size.width, info.size.height, job.spec.width, job.spec.height)
            if (target.first.toLong() * target.second > 20_000_000L) problem("目标像素过多，请选更小的尺寸")
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetSize(target.first, target.second)
        }
        try {
            currentCoroutineContext().ensureActive()
            if (Build.VERSION.SDK_INT >= 34 && bitmap.hasGainmap()) problem("暂不支持 HDR 增益图")
            val format = when (job.spec.format) {
                "JPEG" -> {
                    if (bitmap.hasAlpha()) problem("照片包含透明度，请选择 WebP 或 PNG")
                    Bitmap.CompressFormat.JPEG
                }
                "WebP" -> Bitmap.CompressFormat.WEBP_LOSSY
                "PNG" -> Bitmap.CompressFormat.PNG
                else -> problem("不支持此输出格式")
            }
            val file = draft(job)
            if (!file.outputStream().use { bitmap.compress(format, job.spec.quality, it) }) problem("照片编码失败")
            currentCoroutineContext().ensureActive()
            val preview = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                if (info.size.width != bitmap.width || info.size.height != bitmap.height) problem("照片尺寸核验失败")
                val scaled = fit(info.size.width, info.size.height, 128, 128)
                decoder.setTargetSize(scaled.first, scaled.second)
            }
            preview.recycle()
            return OutputMedia(file.length(), bitmap.width, bitmap.height)
        } finally { bitmap.recycle() }
    }

    private data class VideoInfo(
        val width: Int, val height: Int, val duration: Long, val fps: Int?, val audio: Boolean, val mime: String,
    )

    private fun videoInfo(uri: Uri): VideoInfo {
        val extractor = MediaExtractor()
        val metadata = MediaMetadataRetriever()
        try {
            extractor.setDataSource(context, uri, null)
            metadata.setDataSource(context, uri)
            var video: MediaFormat? = null
            var audio = false
            for (i in 0 until extractor.trackCount) {
                val track = extractor.getTrackFormat(i)
                val mime = track.getString(MediaFormat.KEY_MIME).orEmpty()
                when {
                    mime.startsWith("video/") && video == null -> video = track
                    mime.startsWith("audio/") && !audio -> audio = true
                    else -> problem("暂不支持多音轨、字幕或额外轨道的视频")
                }
            }
            val format = video ?: problem("无法读取视频画面")
            val transfer = format.optionalInt(MediaFormat.KEY_COLOR_TRANSFER)
            if (transfer in listOf(MediaFormat.COLOR_TRANSFER_ST2084, MediaFormat.COLOR_TRANSFER_HLG) ||
                format.optionalInt(MediaFormat.KEY_COLOR_STANDARD) == MediaFormat.COLOR_STANDARD_BT2020
            ) problem("暂不支持 HDR 视频")
            val rotation = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val width = format.getInteger(MediaFormat.KEY_WIDTH)
            val height = format.getInteger(MediaFormat.KEY_HEIGHT)
            val duration = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
            if (duration <= 0 || width <= 0 || height <= 0) problem("无法读取视频时长或尺寸")
            val swap = rotation == 90 || rotation == 270
            return VideoInfo(if (swap) height else width, if (swap) width else height, duration,
                format.optionalInt(MediaFormat.KEY_FRAME_RATE)?.takeIf { it > 0 }, audio,
                format.getString(MediaFormat.KEY_MIME).orEmpty())
        } finally {
            extractor.release()
            metadata.release()
        }
    }

    private fun MediaFormat.optionalInt(key: String): Int? = if (containsKey(key)) {
        runCatching { getInteger(key) }.getOrElse { runCatching { getFloat(key).roundToInt() }.getOrNull() }
    } else null

    private suspend fun export(uri: Uri, file: File, width: Int, height: Int, input: VideoInfo, fps: Int,
                               mime: String, removeAudio: Boolean, bitrate: Int, progress: (Int?) -> Unit) =
        withContext(Dispatchers.Main.immediate) {
            coroutineScope {
                val effects = buildList<Effect> {
                    add(Presentation.createForWidthAndHeight(width, height, Presentation.LAYOUT_SCALE_TO_FIT))
                    if (input.fps == null || input.fps > fps) add(FrameDropEffect.createDefaultFrameDropEffect(fps.toFloat()))
                }
                val edited = EditedMediaItem.Builder(MediaItem.fromUri(uri)).setRemoveAudio(removeAudio)
                    .setEffects(Effects(emptyList(), effects)).build()
                var transformer: Transformer? = null
                val poll = launch {
                    val progressHolder = ProgressHolder()
                    while (isActive) {
                        val engine = transformer
                        progress(if (engine?.getProgress(progressHolder) == Transformer.PROGRESS_STATE_AVAILABLE)
                            progressHolder.progress else null)
                        delay(250)
                    }
                }
                try {
                    suspendCancellableCoroutine<Unit> { waiting ->
                        val listener = object : Transformer.Listener {
                            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                                if (waiting.isActive) waiting.resume(Unit)
                            }

                            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                                if (waiting.isActive) waiting.resumeWithException(
                                    CompressionProblem("视频导出失败，请尝试降低分辨率或选择 H.264"),
                                )
                            }
                        }
                        val settings = VideoEncoderSettings.Builder().setBitrate(bitrate).build()
                        val encoder = DefaultEncoderFactory.Builder(context).setEnableFallback(false)
                            .setRequestedVideoEncoderSettings(settings).build()
                        val engine = Transformer.Builder(context).setVideoMimeType(mime)
                            .setAudioMimeType(MimeTypes.AUDIO_AAC).setEncoderFactory(encoder).addListener(listener).build()
                        transformer = engine
                        engine.start(edited, file.absolutePath)
                    }
                } finally {
                    poll.cancel()
                    transformer?.cancel()
                }
            }
        }

    suspend fun beginPublish(job: CompressionJob): Uri = withContext(Dispatchers.IO) {
        verifySource(job.source)
        val bytes = job.output?.bytes ?: problem("压缩结果不存在")
        if (draft(job).length() != bytes) problem("暂存文件已变化，请重新压缩")
        requireSpace(context.getExternalFilesDir(null) ?: problem("外部存储不可用"), bytes)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, job.displayName)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath(job))
            put(MediaStore.MediaColumns.MIME_TYPE, job.spec.mime)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
            job.source.taken?.let { put(MediaStore.MediaColumns.DATE_TAKEN, it) }
        }
        resolver.insert(collection(job), values) ?: problem("无法创建独立副本")
    }

    suspend fun publish(job: CompressionJob, uri: Uri) = withContext(Dispatchers.IO) {
        verifySource(job.source)
        if (ownedState(job, uri) != 1) problem("副本暂存状态异常")
        val expected = job.output?.bytes ?: problem("压缩结果不存在")
        val written = resolver.openOutputStream(uri, "w")?.use { output ->
            draft(job).inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val length = input.read(buffer)
                    if (length < 0) break
                    output.write(buffer, 0, length)
                    total += length
                }
                total
            }
        }
        if (written != expected || resolver.openFileDescriptor(uri, "r")?.use { it.statSize } != expected)
            problem("独立副本大小核验失败")
        verifySource(job.source)
        if (resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null) != 1)
            problem("无法发布副本")
    }

    suspend fun inspectPublish(job: CompressionJob): String? = withContext(Dispatchers.IO) {
        val uri = job.publishedUri?.toUri() ?: findOwnedOutput(job) ?: return@withContext null
        when (ownedState(job, uri)) {
            1 -> {
                if (resolver.delete(uri, null, null) != 1) problem("未完成的副本仍待清理")
                null
            }
            0 -> if (resolver.openFileDescriptor(uri, "r")?.use { it.statSize } == job.output?.bytes) uri.toString() else null
            else -> null
        }
    }

    private fun findOwnedOutput(job: CompressionJob): Uri? {
        val args = Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_INCLUDE)
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "_display_name = ? AND relative_path = ? AND owner_package_name = ?")
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf(job.displayName, relativePath(job), context.packageName))
        }
        return resolver.query(collection(job), arrayOf("_id"), args, null)?.use { cursor ->
            if (cursor.moveToFirst()) android.content.ContentUris.withAppendedId(collection(job), cursor.getLong(0)) else null
        }
    }

    private fun ownedState(job: CompressionJob, uri: Uri): Int? {
        if (uri.toString() == job.source.uri || !uri.toString().startsWith(collection(job).toString() + "/")) return null
        val cols = arrayOf("_display_name", "relative_path", "owner_package_name", "is_pending")
        return resolver.query(uri, cols, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst() && cursor.getString(0) == job.displayName &&
                cursor.getString(1) == relativePath(job) && cursor.getString(2) == context.packageName
            ) cursor.getInt(3) else null
        }
    }

    private fun collection(job: CompressionJob) = if (job.source.kind == Kind.PHOTO)
        MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    else MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    private fun relativePath(job: CompressionJob) =
        (if (job.source.kind == Kind.PHOTO) Environment.DIRECTORY_PICTURES else Environment.DIRECTORY_MOVIES) + "/PicSort/"

    private fun requireSpace(directory: File, bytes: Long) {
        if (StatFs(directory.absolutePath).availableBytes - bytes < 16L * 1024 * 1024) problem("可用存储空间不足")
    }
}

internal fun fit(width: Int, height: Int, maxWidth: Int, maxHeight: Int): Pair<Int, Int> {
    require(width > 0 && height > 0 && maxWidth > 0 && maxHeight > 0)
    val factor = minOf(1.0, maxWidth.toDouble() / width, maxHeight.toDouble() / height)
    return (width * factor).roundToInt().coerceAtLeast(1) to (height * factor).roundToInt().coerceAtLeast(1)
}
