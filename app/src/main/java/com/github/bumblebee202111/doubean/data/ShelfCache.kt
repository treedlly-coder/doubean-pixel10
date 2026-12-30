package com.github.bumblebee202111.doubean.data

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

internal data class ShelfSnapshot(val rows: List<Title>, val time: Long)

// Only public first pages and daily picks. Queries, marks and account data stay out.
internal object ShelfCache {
    private const val TTL = 24L * 60 * 60 * 1000
    private fun file(context: Context, section: Section, kind: String) =
        AtomicFile(File(context.cacheDir, "$kind-${section.name}.json"))

    private fun <T> readFile(source: AtomicFile, parse: (String,Long) -> T?): T? = synchronized(this) {
        try {
            val raw = String(source.readFully(), Charsets.UTF_8)
            parse(raw, source.baseFile.lastModified())
        } catch (_: Exception) { null }
    }

    suspend fun read(context: Context, section: Section) = withContext(Dispatchers.IO) {
        readFile(file(context,section,"shelf")) { raw, time ->
            if (System.currentTimeMillis() - time !in 0L..TTL) null
            else Catalog.collection(section,raw).takeIf { it.isNotEmpty() }?.let { ShelfSnapshot(it,time) }
        }
    }

    suspend fun daily(context: Context, section: Section) = withContext(Dispatchers.IO) {
        readFile(file(context,section,"daily")) { raw, _ -> DailyPicks.decode(section,raw) }
    }

    internal fun encode(rows: List<Title>): String {
        val items = JSONArray()
        for (row in rows.take(36)) {
            val obj = JSONObject().put("id", row.id).put("title",row.title)
                .put("img",row.image).put("card_subtitle",row.subtitle).put("year",row.year.ifBlank { row.note })
            row.score.toDoubleOrNull()?.let {
                obj.put("rating",JSONObject().put("value",it).put("count",row.votes))
            }
            items.put(obj)
        }
        return JSONObject().put("subject_collection_items",items).toString()
    }

    suspend fun put(context: Context, section: Section, rows: List<Title>) = withContext(Dispatchers.IO) {
        write(file(context,section,"shelf"),encode(rows))
    }

    suspend fun saveDaily(context: Context, section: Section, picks: DailyPicks) = withContext(Dispatchers.IO) {
        write(file(context,section,"daily"),picks.encode())
    }

    private fun write(target: AtomicFile, raw: String) {
        synchronized(this) {
            val stream = try { target.startWrite() } catch (_: Exception) { return }
            try {
                stream.write(raw.toByteArray())
                target.finishWrite(stream)
            } catch (_: Exception) { target.failWrite(stream) }
        }
    }
}
