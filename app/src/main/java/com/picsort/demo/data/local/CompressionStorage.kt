package com.picsort.demo.data.local

import com.picsort.demo.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

class CompressionStorage(private val dao: CompressionDao) {
    suspend fun load() = withContext(Dispatchers.IO) { dao.list().map { it.decode() } }
    suspend fun save(jobs: List<CompressionJob>) = withContext(Dispatchers.IO) { dao.save(jobs.map { it.encode() }) }

    private fun CompressionJob.encode(): CompressionRow {
        val json = JSONObject().apply {
            put("id", source.id); put("uri", source.uri); put("name", source.name)
            put("kind", source.kind.name); put("sourceBytes", source.bytes); put("sourceWidth", source.width)
            put("sourceHeight", source.height); put("generation", source.generation)
            put("taken", source.taken); put("duration", source.duration)
            put("width", spec.width); put("height", spec.height); put("format", spec.format)
            put("quality", spec.quality); put("fps", spec.fps); put("hevc", spec.hevc)
            put("audio", spec.audio); put("bitrate", spec.bitrate)
            output?.let {
                put("outputBytes", it.bytes); put("outputWidth", it.width); put("outputHeight", it.height)
                put("outputDuration", it.durationMs)
            }
            put("published", publishedUri); put("error", error)
        }
        return CompressionRow(id, createdAt, status.name, json.toString())
    }

    private fun CompressionRow.decode(): CompressionJob {
        val data = JSONObject(payload)
        val media = with(data) {
            Media(getString("id"), getString("name"), 0, "", 0, nullableLong("sourceBytes"),
                getInt("sourceWidth"), getInt("sourceHeight"), getInt("duration"), uri = getString("uri"),
                mediaKind = Kind.valueOf(getString("kind")), generation = nullableLong("generation"), taken = nullableLong("taken"))
        }
        val spec = with(data) {
            CompressionSpec(getInt("width"), getInt("height"), getString("format"), getInt("quality"),
                getInt("fps"), getBoolean("hevc"), getBoolean("audio"), nullableLong("bitrate")?.toInt())
        }
        val output = data.nullableLong("outputBytes")?.let {
            OutputMedia(it, data.getInt("outputWidth"), data.getInt("outputHeight"), data.optLong("outputDuration"))
        }
        return CompressionJob(id, media, spec, createdAt, CompressionStatus.valueOf(status),
            output, data.nullableString("published"), data.nullableString("error"))
    }

    private fun JSONObject.nullableLong(key: String) = if (isNull(key)) null else getLong(key)
    private fun JSONObject.nullableString(key: String) = if (isNull(key)) null else getString(key)
}
