package com.emaki.data.reader

import com.emaki.data.FakeClock
import com.emaki.domain.reader.PageDiskKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DiskPageCacheTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val clock = FakeClock()

    private fun cache(
        dir: File = tempFolder.newFolder(),
        maxBytes: Long = 100L,
    ): DiskPageCacheImpl = DiskPageCacheImpl(
        directory = dir,
        maxBytes = maxBytes,
        clock = clock,
        ioDispatcher = Dispatchers.Unconfined,
    )

    private fun bytes(size: Int, fill: Byte = 7) = ByteArray(size) { fill }

    @Test
    fun writesReadsAndReportsBounds() = runBlocking {
        val dir = tempFolder.newFolder()
        val cache = cache(dir, maxBytes = 200L)
        assertEquals(200L, cache.maxBytes)

        cache.write(PageDiskKey(1L, 0), bytes(30, 1))
        cache.write(PageDiskKey(1L, 1), bytes(50, 2))

        assertArrayEquals(bytes(30, 1), cache.read(PageDiskKey(1L, 0)))
        assertEquals(80L, cache.sizeBytes())
        assertEquals(2, cache.keys().size)
        assertEquals(2, dir.listFiles()!!.count { it.name.endsWith(".img") })
        assertTailSizeWithinLimit(cache, dir)
    }

    @Test
    fun evictsLeastRecentlyAccessedWithinCapacity() = runBlocking {
        val dir = tempFolder.newFolder()
        val cache = cache(dir, maxBytes = 100L)

        cache.write(PageDiskKey(1L, 0), bytes(40, 1))
        cache.write(PageDiskKey(1L, 1), bytes(40, 2))
        cache.write(PageDiskKey(1L, 2), bytes(40, 3))
        // 3 * 40 > 100 -> page 0 evicted first.
        assertEquals(80L, cache.sizeBytes())
        assertNull(cache.read(PageDiskKey(1L, 0)))
        assertTrue(cache.read(PageDiskKey(1L, 1)) != null)
        assertTrue(cache.read(PageDiskKey(1L, 2)) != null)
        assertEquals(listOf(PageDiskKey(1L, 1), PageDiskKey(1L, 2)), cache.keys())
        assertFalse(File(dir, "1_0.img").exists())

        // Reading page 1 refreshes it; writing page 3 must evict page 2 now.
        cache.read(PageDiskKey(1L, 1))
        cache.write(PageDiskKey(1L, 3), bytes(40, 4))
        assertEquals(80L, cache.sizeBytes())
        assertTrue(cache.read(PageDiskKey(1L, 1)) != null)
        assertNull(cache.read(PageDiskKey(1L, 2)))
        assertFalse(File(dir, "1_2.img").exists())
        assertTrue(cache.read(PageDiskKey(1L, 3)) != null)
        assertTailSizeWithinLimit(cache, dir)
    }

    @Test
    fun survivesNewInstanceAndEnforcesCapacityOnReload() = runBlocking {
        val dir = tempFolder.newFolder()
        val first = cache(dir, maxBytes = 1_000L)
        first.write(PageDiskKey(1L, 0), bytes(40, 1))
        clock.advanceBy(1_000L)
        first.write(PageDiskKey(1L, 1), bytes(40, 2))
        clock.advanceBy(1_000L)
        first.write(PageDiskKey(1L, 2), bytes(40, 3))

        val reloaded = cache(dir, maxBytes = 1_000L)
        assertEquals(120L, reloaded.sizeBytes())
        assertEquals(
            listOf(PageDiskKey(1L, 0), PageDiskKey(1L, 1), PageDiskKey(1L, 2)),
            reloaded.keys(),
        )
        assertArrayEquals(bytes(40, 2), reloaded.read(PageDiskKey(1L, 1))!!)

        val bounded = cache(dir, maxBytes = 80L)
        assertEquals(80L, bounded.sizeBytes())
        assertEquals(listOf(PageDiskKey(1L, 1), PageDiskKey(1L, 2)), bounded.keys())
        assertNull(bounded.read(PageDiskKey(1L, 0)))
        assertFalse(File(dir, "1_0.img").exists())
        assertTailSizeWithinLimit(bounded, dir)
    }

    @Test
    fun oversizedAndEmptyPayloadsAreSkipped() = runBlocking {
        val dir = tempFolder.newFolder()
        val cache = cache(dir, maxBytes = 100L)
        cache.write(PageDiskKey(1L, 0), bytes(60, 1))

        cache.write(PageDiskKey(1L, 1), bytes(101, 2))
        cache.write(PageDiskKey(1L, 2), ByteArray(0))

        assertEquals(60L, cache.sizeBytes())
        assertEquals(listOf(PageDiskKey(1L, 0)), cache.keys())
        assertNull(cache.read(PageDiskKey(1L, 1)))
        assertNull(cache.read(PageDiskKey(1L, 2)))
        assertFalse(File(dir, "1_1.img").exists())
        assertTailSizeWithinLimit(cache, dir)
    }

    @Test
    fun missingFileTurnsIntoMissAndRemoveClearDeleteFiles() = runBlocking {
        val dir = tempFolder.newFolder()
        val cache = cache(dir, maxBytes = 1_000L)
        val unrelated = File(dir, "keep.txt").apply { writeText("user-data") }
        val temp = File(dir, "1_9.img.tmp").apply { writeText("stale") }
        cache.write(PageDiskKey(1L, 0), bytes(30, 1))
        cache.write(PageDiskKey(1L, 1), bytes(30, 2))

        File(dir, "1_0.img").delete()
        assertNull(cache.read(PageDiskKey(1L, 0)))
        assertEquals(30L, cache.sizeBytes())
        assertEquals(listOf(PageDiskKey(1L, 1)), cache.keys())

        cache.remove(PageDiskKey(1L, 1))
        assertEquals(0L, cache.sizeBytes())
        assertTrue(cache.keys().isEmpty())
        assertFalse(File(dir, "1_1.img").exists())

        cache.write(PageDiskKey(2L, 0), bytes(30, 3))
        cache.clear()
        assertEquals(0L, cache.sizeBytes())
        assertTrue(cache.keys().isEmpty())
        assertFalse(File(dir, "2_0.img").exists())
        assertFalse(temp.exists())
        assertTrue(unrelated.exists())
    }

    @Test
    fun rejectsNonPositiveBudget() {
        assertThrows(IllegalArgumentException::class.java) { cache(maxBytes = 0L) }
        assertThrows(IllegalArgumentException::class.java) { cache(maxBytes = -5L) }
    }

    @Test
    fun updateMaxBytesShrinksAndEvictsLeastRecentlyUsedEntries(): Unit = runBlocking {
        val dir = tempFolder.newFolder()
        val cache = cache(dir, maxBytes = 200L)
        cache.write(PageDiskKey(1L, 0), bytes(50, 1))
        cache.write(PageDiskKey(1L, 1), bytes(50, 2))
        clock.advanceBy(1_000L)
        cache.write(PageDiskKey(1L, 2), bytes(50, 3))
        assertEquals(150L, cache.sizeBytes())

        cache.updateMaxBytes(100L)
        assertEquals(100L, cache.maxBytes)
        assertEquals(100L, cache.sizeBytes())
        assertEquals(listOf(PageDiskKey(1L, 1), PageDiskKey(1L, 2)), cache.keys())
        assertFalse(File(dir, "1_0.img").exists())
        assertTailSizeWithinLimit(cache, dir)

        cache.updateMaxBytes(500L)
        cache.write(PageDiskKey(1L, 3), bytes(120, 4))
        assertEquals(220L, cache.sizeBytes())
        assertTailSizeWithinLimit(cache, dir)

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { cache.updateMaxBytes(0L) }
        }
        Unit
    }

    private suspend fun assertTailSizeWithinLimit(cache: DiskPageCacheImpl, dir: File) {
        assertTrue(cache.sizeBytes() <= cache.maxBytes)
        val onDisk = dir.listFiles()!!.filter { it.name.endsWith(".img") }.sumOf { it.length() }
        assertTrue(onDisk <= cache.maxBytes)
        assertEquals(onDisk, cache.sizeBytes())
    }
}
