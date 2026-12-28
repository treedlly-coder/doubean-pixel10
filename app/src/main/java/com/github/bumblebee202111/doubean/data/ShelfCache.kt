package com.github.bumblebee202111.doubean.data

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

// Only public first pages. Queries, marks and account data never go into this cache.
internal object ShelfCache {
    private const val TTL = 24L * 60 * 60 * 1000
    private fun file(context: Context, section: Section) =
        AtomicFile(File(context.cacheDir, "shelf-${section.name}.json"))

    suspend fun read(context: Context, section: Section): List<Title> = withContext(Dispatchers.IO) {
        synchronized(this@ShelfCache) {
            try {
                val source = file(context, section)
                if (System.currentTimeMillis() - source.baseFile.lastModified() !in 0L..TTL) emptyList()
                else Catalog.collection(section, String(source.readFully(), Charsets.UTF_8))
            } catch (_: Exception) { emptyList() }
        }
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
        synchronized(this@ShelfCache) {
            val target = file(context, section)
            val stream = try { target.startWrite() } catch (_: Exception) { return@synchronized }
            try {
                stream.write(encode(rows).toByteArray())
                target.finishWrite(stream)
            } catch (_: Exception) { target.failWrite(stream) }
        }
    }
}
