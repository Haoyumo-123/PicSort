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

data class TrashHistory(val latest: TrashBatch? = null, val verifiedIds: Set<String> = emptySet())
