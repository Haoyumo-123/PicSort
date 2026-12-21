package com.picsort.demo.domain

enum class TrashStatus {
    WAITING, VERIFIED, CANCELLED, CHANGED, UNVERIFIED, FAILED, INTERRUPTED;
}

data class TrashItem(
    val mediaId: String,
    val uri: String,
    val bytes: Long?,
    val status: TrashStatus = TrashStatus.WAITING,
)

data class TrashBatch(val id: String, val startedAt: Long, val items: List<TrashItem>) {
    fun count(status: TrashStatus) = items.count { it.status == status }
    val verified get() = items.filter { it.status == TrashStatus.VERIFIED }
}

data class TrashHistory(val latest: TrashBatch? = null, val verifiedSizes: Map<String, Long?> = emptyMap())

data class SpaceEstimate(val knownBytes: Long, val unknownItems: Int, val totalItems: Int) {
    val displayBytes: Long? get() = knownBytes.takeUnless { unknownItems > 0 && unknownItems == totalItems }
}

data class ReportSpace(val marked: SpaceEstimate, val recycled: SpaceEstimate) {
    val total = SpaceEstimate(
        marked.knownBytes + recycled.knownBytes,
        marked.unknownItems + recycled.unknownItems,
        marked.totalItems + recycled.totalItems,
    )
}

fun estimateReportSpace(
    markedSizes: Map<String, Long?>, history: TrashHistory, viewed: Set<String>, accessible: Set<String>,
): ReportSpace {
    val recent = history.latest?.verified.orEmpty().mapTo(mutableSetOf(), TrashItem::mediaId)
    val recycled = history.verifiedSizes.filterKeys {
        it !in markedSizes && it !in accessible && (it in viewed || it in recent)
    }
    fun estimate(sizes: Map<String, Long?>) =
        SpaceEstimate(sizes.values.sumOf { it ?: 0L }, sizes.values.count { it == null }, sizes.size)
    return ReportSpace(estimate(markedSizes), estimate(recycled))
}
