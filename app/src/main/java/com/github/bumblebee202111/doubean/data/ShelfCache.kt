package com.github.bumblebee202111.doubean.data

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

internal data class ShelfSnapshot(val rows: List<Title>, val time: Long, val cursor: ShelfCursor = ShelfCursor(0))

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
            else {
                val meta = JSONObject(raw)
                val next = meta.optInt("next",0).takeIf { it in 1..36 } ?: 0
                val cursor = ShelfCursor(next, next > 0 && meta.optBoolean("end",false))
                Catalog.collection(section,raw).takeIf { it.isNotEmpty() }?.let { ShelfSnapshot(it,time,cursor) }
            }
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
            val score = row.score.toDoubleOrNull()
            if (score != null || row.votes > 0) {
                val rating = JSONObject().put("count",row.votes)
                if (score != null) rating.put("value",score)
                obj.put("rating",rating)
            }
            items.put(obj)
        }
        return JSONObject().put("subject_collection_items",items).toString()
    }

    suspend fun put(context: Context, section: Section, rows: List<Title>, cursor: ShelfCursor) = withContext(Dispatchers.IO) {
        val encoded = JSONObject(encode(rows))
        if (!cursor.stalled && rows.size <= 36) encoded.put("next",cursor.next).put("end",cursor.end)
        write(file(context,section,"shelf"),encoded.toString())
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
