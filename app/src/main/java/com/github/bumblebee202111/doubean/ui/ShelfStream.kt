package com.github.bumblebee202111.doubean.ui

import androidx.compose.runtime.*
import com.github.bumblebee202111.doubean.data.*
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import java.util.zip.InflaterInputStream
import kotlinx.coroutines.*

// A lightweight index keeps item keys stable when older rows leave the decoded window.
// Only public catalog metadata is packed, never pictures, account state or the Activity.
internal class ShelfBlock private constructor(
    val section: Section, val packed: ByteArray, rows: List<Title>
) {
    var loaded by mutableStateOf<List<Title>?>(rows)
    fun unpack(): List<Title> = DataInputStream(InflaterInputStream(ByteArrayInputStream(packed))).use { input ->
        fun string() = String(input.readNBytes(input.readInt()), Charsets.UTF_8)
        List(input.readInt()) {
            Title(string(),string(),string().ifEmpty { null },string(),section,string(),
                List(input.readInt()) { string() },string(),input.readInt(),string())
        }
    }
    companion object {
        fun of(rows: List<Title>): ShelfBlock {
            val bytes = ByteArrayOutputStream()
            val deflater = Deflater(Deflater.BEST_SPEED)
            try {
                DataOutputStream(DeflaterOutputStream(bytes,deflater)).use { out ->
                    fun string(value: String) {
                        val data = value.toByteArray()
                        out.writeInt(data.size)
                        out.write(data)
                    }
                    out.writeInt(rows.size)
                    for (row in rows) {
                        string(row.id); string(row.title); string(row.image.orEmpty()); string(row.note)
                        string(row.subtitle); out.writeInt(row.alternatives.size)
                        row.alternatives.forEach(::string)
                        string(row.score); out.writeInt(row.votes); string(row.year)
                    }
                }
            } finally { deflater.end() }
            return ShelfBlock(rows.first().section,bytes.toByteArray(),rows)
        }
    }
}

internal data class ShelfSlot(val id: String, val block: ShelfBlock, val position: Int, val rank: Double) {
    val row get() = block.loaded?.get(position)
}

internal class ShelfStream(
    val cards: List<ShelfSlot> = emptyList(), val seen: Set<String> = emptySet(),
    val blocks: List<ShelfBlock> = emptyList(), val trimmed: Boolean = false
) {
    // Sorting and compression take place off the main thread. Default-order pages only append.
    fun append(rows: List<Title>, lane: Channel, hidden: Set<String> = emptySet()): ShelfStream {
        if (rows.isEmpty()) return this
        val ids = seen.toMutableSet()
        val fresh = rows.filter { ids.add(it.id) && it.id !in hidden }
        val additions = lane.arrange(fresh)
        // Always retain visible keys. Limit older IDs even if every row was filtered out.
        fun recent(kept: List<ShelfSlot>): Set<String> {
            if (ids.size <= 6144) return ids
            val compact = ids.drop(ids.size - 3072).toCollection(linkedSetOf())
            kept.forEach { compact.add(it.id) }
            return compact
        }
        if (additions.isEmpty()) return ShelfStream(cards,recent(cards),blocks,trimmed)
        val batch = ShelfBlock.of(additions)
        val slots = additions.mapIndexed { i, row ->
            val rank = when(lane.sort) {
                SortOrder.DEFAULT -> 0.0
                SortOrder.HIGH -> row.score.toDoubleOrNull() ?: 0.0
                SortOrder.NEW -> lane.yearOf(row).toDoubleOrNull() ?: 0.0
            }
            ShelfSlot(row.id,batch,i,rank)
        }
        val active = (blocks + batch).toMutableList()
        var bytes = active.sumOf { it.packed.size.toLong() }
        var shortened = false
        // Bound the session archive even for a source that never reports its last page.
        while (active.size > 1 && (bytes > 768L * 1024 || active.size > 160)) {
            bytes -= active.removeAt(0).packed.size
            shortened = true
        }
        val merged = if (shortened) {
            val keep = active.toHashSet()
            (cards.filter { it.block in keep } + slots)
        } else cards + slots
        val ordered = if (lane.sort == SortOrder.DEFAULT) merged else merged.sortedByDescending { it.rank }
        return ShelfStream(ordered,recent(ordered),active,trimmed || shortened)
    }

    suspend fun keepNear(start: Int, stop: Int) {
        if (cards.isEmpty()) return
        val near = cards.subList((start-48).coerceIn(0,cards.size),(stop+49).coerceIn(0,cards.size))
            .mapTo(linkedSetOf()) { it.block }
        val missing = near.filter { it.loaded == null }
        if (missing.isNotEmpty()) {
            val restored = withContext(Dispatchers.Default) { missing.map { it to it.unpack() } }
            restored.forEach { (block,rows) -> block.loaded = rows }
        }
        for (block in blocks) if (block !in near) block.loaded = null
    }
}

internal enum class Tail { READY, END, RETRY, LIMITED, STALLED, FILTERED, MANUAL, RESTORE }

internal fun ShelfCursor.tail() = when {
    stalled -> Tail.STALLED
    end -> Tail.END
    next <= 0 -> Tail.RESTORE
    else -> Tail.READY
}

internal fun nearTail(lastVisible: Int, headerCount: Int, size: Int): Boolean =
    lastVisible >= 0 && lastVisible >= headerCount + size - 1 - 6
