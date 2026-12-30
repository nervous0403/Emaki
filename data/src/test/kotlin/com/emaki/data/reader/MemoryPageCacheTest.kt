package com.emaki.data.reader

import com.emaki.domain.reader.DecodedPage
import com.emaki.domain.reader.PageCacheKey
import com.emaki.domain.reader.PageTargetSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryPageCacheTest {
    private val target = PageTargetSize(width = 100, height = 100)

    private fun key(pageIndex: Int) = PageCacheKey(gid = 1L, pageIndex = pageIndex, target = target)

    private fun page(marker: String, bytes: Long = 40L) = DecodedPage(
        image = marker,
        width = 10,
        height = 10,
        byteSize = bytes,
    )

    @Test
    fun evictsLeastRecentlyUsedWhenOverBudget() {
        val evicted = mutableListOf<Pair<PageCacheKey, DecodedPage<String>>>()
        val cache = MemoryPageCache<String>(maxBytes = 100L) { key, page -> evicted += key to page }

        cache.put(key(0), page("p0"))
        cache.put(key(1), page("p1"))
        assertEquals(80L, cache.currentBytes)
        assertEquals(2, cache.size)

        // Touching p0 makes p1 the least recently used entry.
        assertEquals("p0", cache.get(key(0))?.image)
        cache.put(key(2), page("p2"))

        assertEquals(80L, cache.currentBytes)
        assertEquals(listOf(key(0), key(2)), cache.keys())
        assertNull(cache.get(key(1)))
        assertEquals(listOf(key(1) to page("p1")), evicted)
    }

    @Test
    fun oversizedPageIsNotCachedAndReplacementUpdatesBytes() {
        val evicted = mutableListOf<DecodedPage<String>>()
        val cache = MemoryPageCache<String>(maxBytes = 100L) { _, page -> evicted += page }

        cache.put(key(0), page("p0", bytes = 60L))
        cache.put(key(1), page("big", bytes = 101L))
        assertNull(cache.get(key(1)))
        assertEquals(60L, cache.currentBytes)
        assertEquals(listOf(key(0)), cache.keys())
        assertTrue(evicted.isEmpty())

        cache.put(key(0), page("p0-replaced", bytes = 90L))
        assertEquals(90L, cache.currentBytes)
        assertEquals(1, cache.size)
        assertEquals("p0-replaced", cache.get(key(0))?.image)
        assertEquals(listOf("p0"), evicted.map { it.image })

        // A new page that no longer fits evicts the replaced entry first.
        cache.put(key(2), page("p2", bytes = 20L))
        assertEquals(20L, cache.currentBytes)
        assertEquals(listOf(key(2)), cache.keys())
        assertNull(cache.get(key(0)))
    }

    @Test
    fun removeRemoveIfClearAndKeysFollowAccessOrder() {
        val evicted = mutableListOf<PageCacheKey>()
        val cache = MemoryPageCache<String>(maxBytes = 300L) { key, _ -> evicted += key }
        cache.put(key(0), page("p0"))
        cache.put(key(1), page("p1"))
        cache.put(key(2), page("p2"))
        assertEquals(listOf(key(0), key(1), key(2)), cache.keys())

        // Access updates LRU order.
        cache.get(key(0))
        assertEquals(listOf(key(1), key(2), key(0)), cache.keys())

        cache.remove(key(2))
        assertEquals(80L, cache.currentBytes)
        assertEquals(listOf(key(2)), evicted)

        cache.removeIf { it.pageIndex == 1 }
        assertEquals(40L, cache.currentBytes)
        assertEquals(listOf(key(0)), cache.keys())
        assertEquals(listOf(key(2), key(1)), evicted)

        cache.clear()
        assertEquals(0L, cache.currentBytes)
        assertEquals(0, cache.size)
        assertTrue(cache.keys().isEmpty())
        assertEquals(listOf(key(2), key(1), key(0)), evicted)

        cache.put(key(3), page("p3"))
        assertEquals(40L, cache.currentBytes)
        assertEquals(1, cache.size)
    }

    @Test
    fun rejectsNonPositiveBudget() {
        assertThrows(IllegalArgumentException::class.java) { MemoryPageCache<String>(maxBytes = 0L) }
        assertThrows(IllegalArgumentException::class.java) { MemoryPageCache<String>(maxBytes = -1L) }
    }
}
