package com.emaki.data.reader

import com.emaki.domain.reader.DecodedPage
import com.emaki.domain.reader.PageCache
import com.emaki.domain.reader.PageCacheKey

/**
 * Access-order LRU of decoded pages bounded by [maxBytes]. Oversized pages are returned to the
 * caller but never cached; every removal (eviction, replacement, explicit remove/clear) is
 * reported through [onEvict] outside the lock.
 */
class MemoryPageCache<T : Any>(
    override val maxBytes: Long,
    private val onEvict: (PageCacheKey, DecodedPage<T>) -> Unit = { _, _ -> },
) : PageCache<T> {
    init {
        require(maxBytes > 0) { "maxBytes must be > 0" }
    }

    private val lock = Any()
    private val entries = LinkedHashMap<PageCacheKey, DecodedPage<T>>(16, 0.75f, true)
    private var bytes: Long = 0L

    override val currentBytes: Long
        get() = synchronized(lock) { bytes }

    override val size: Int
        get() = synchronized(lock) { entries.size }

    override fun get(key: PageCacheKey): DecodedPage<T>? = synchronized(lock) { entries[key] }

    override fun put(key: PageCacheKey, page: DecodedPage<T>) {
        require(page.byteSize >= 0) { "byteSize must be >= 0" }
        val evicted = ArrayList<Pair<PageCacheKey, DecodedPage<T>>>()
        synchronized(lock) {
            entries.remove(key)?.let { previous ->
                bytes -= previous.byteSize
                evicted += key to previous
            }
            if (page.byteSize <= maxBytes) {
                while (entries.isNotEmpty() && bytes + page.byteSize > maxBytes) {
                    val iterator = entries.entries.iterator()
                    val eldest = iterator.next()
                    iterator.remove()
                    bytes -= eldest.value.byteSize
                    evicted += eldest.key to eldest.value
                }
                entries[key] = page
                bytes += page.byteSize
            }
        }
        for ((evictedKey, evictedPage) in evicted) onEvict(evictedKey, evictedPage)
    }

    override fun remove(key: PageCacheKey) {
        val removed = synchronized(lock) {
            entries.remove(key)?.also { bytes -= it.byteSize }
        }
        removed?.let { onEvict(key, it) }
    }

    override fun removeIf(predicate: (PageCacheKey) -> Boolean) {
        val removed = ArrayList<Pair<PageCacheKey, DecodedPage<T>>>()
        synchronized(lock) {
            val iterator = entries.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                if (predicate(entry.key)) {
                    iterator.remove()
                    bytes -= entry.value.byteSize
                    removed += entry.key to entry.value
                }
            }
        }
        for ((key, page) in removed) onEvict(key, page)
    }

    override fun clear() {
        val snapshot = synchronized(lock) {
            val copy = entries.entries.map { it.key to it.value }
            entries.clear()
            bytes = 0L
            copy
        }
        for ((key, page) in snapshot) onEvict(key, page)
    }

    override fun keys(): List<PageCacheKey> = synchronized(lock) { entries.keys.toList() }
}
