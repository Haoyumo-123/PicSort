package com.picsort.demo.domain

enum class CompressionStatus(val label: String) {
    WAITING("等待中"), RUNNING("压缩中"), READY("待检查"), SAVING("保存中"),
    SAVED("已保存"), FAILED("失败"), CANCELLED("已取消"), INTERRUPTED("已中断"),
}

data class CompressionSpec(
    val width: Int, val height: Int, val format: String = "JPEG", val quality: Int = 85,
    val fps: Int = 60, val hevc: Boolean = false, val audio: Boolean = true, val bitrate: Int? = null,
) {
    val extension get() = when (format) { "JPEG" -> "jpg"; else -> format.lowercase(java.util.Locale.ROOT) }
    val mime get() = when (format) {
        "JPEG" -> "image/jpeg"
        "WebP" -> "image/webp"
        "PNG" -> "image/png"
        else -> "video/mp4"
    }
}

data class OutputMedia(val bytes: Long, val width: Int, val height: Int, val durationMs: Long = 0)

data class CompressionJob(
    val id: String, val source: Media, val spec: CompressionSpec, val createdAt: Long,
    val status: CompressionStatus = CompressionStatus.WAITING, val output: OutputMedia? = null,
    val publishedUri: String? = null, val error: String? = null,
) {
    val displayName: String
        get() {
            val stem = source.name.substringBeforeLast('.').take(38)
                .trimEnd { it.isHighSurrogate() }
                .map { if (it.isISOControl() || it in setOf('<', '>', ':', '"', '/', '\\', '|', '?', '*')) '_' else it }
                .joinToString("").trimStart('.', ' ').ifBlank { "Media" }
            return "$stem-PicSort-$id.${spec.extension}"
        }
}
