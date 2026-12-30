package com.github.bumblebee202111.doubean.data

/** Short-lived public responses only. No user state, scroll positions or disk writes. */
internal class PreviewCache<K : Any, V : Any>(
    private val capacity: Int,
    private val ttlMs: Long,
    private val now: () -> Long = { System.nanoTime() / 1_000_000 }
) {
    private data class Entry<V>(val at: Long, val value: V)
    private val entries = LinkedHashMap<K, Entry<V>>(capacity, .75f, true)

    @Synchronized operator fun get(key: K): V? {
        val entry = entries[key] ?: return null
        if (now() - entry.at in 0L until ttlMs) return entry.value
        entries.remove(key)
        return null
    }

    @Synchronized operator fun set(key: K, value: V) {
        entries[key] = Entry(now(), value)
        if (entries.size > capacity) entries.remove(entries.keys.first())
    }

    @Synchronized fun remove(key: K) { entries.remove(key) }
}
