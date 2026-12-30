package com.emaki.data.reader

import com.emaki.core.common.time.Clock
import com.emaki.core.common.time.SystemClock
import com.emaki.domain.reader.PageDiskCache
import com.emaki.domain.reader.PageDiskKey
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Disk LRU for encoded reader pages under [directory] (usually `cacheDir/reader_pages`).
 * Writes go to a temporary file and move atomically; entries are evicted by least-recent
 * access until the total stays within [maxBytes]. All failures are logged and degrade to a
 * cache miss/write skip so the reading pipeline never fails because of cache I/O.
 */
class DiskPageCacheImpl(
    private val directory: File,
    maxBytes: Long,
    private val clock: Clock = SystemClock,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val logSink: (String) -> Unit = {},
) : PageDiskCache {
    init {
        require(maxBytes > 0) { "maxBytes must be > 0" }
    }

    @Volatile
    override var maxBytes: Long = maxBytes
        private set

    private val mutex = Mutex()
    private val entries = LinkedHashMap<PageDiskKey, Long>(16, 0.75f, true)
    private var totalBytes: Long = 0L
    private var loaded: Boolean = false

    override suspend fun updateMaxBytes(maxBytes: Long) {
        require(maxBytes > 0) { "maxBytes must be > 0" }
        withContext(ioDispatcher) {
            mutex.withLock {
                this@DiskPageCacheImpl.maxBytes = maxBytes
                ensureLoadedLocked()
                evictLocked()
            }
        }
    }

    override suspend fun read(key: PageDiskKey): ByteArray? = withContext(ioDispatcher) {
        mutex.withLock {
            ensureLoadedLocked()
            val size = entries[key] ?: return@withLock null
            val file = fileFor(key)
            if (!file.isFile) {
                entries.remove(key)
                totalBytes -= size
                return@withLock null
            }
            val bytes = try {
                file.readBytes()
            } catch (e: IOException) {
                logSink("[page-cache] read failed ${file.name}: ${e.message}")
                null
            }
            if (bytes == null) {
                entries.remove(key)
                totalBytes -= size
                return@withLock null
            }
            try {
                file.setLastModified(clock.nowEpochMillis())
            } catch (_: IOException) {
            }
            bytes
        }
    }

    override suspend fun write(key: PageDiskKey, bytes: ByteArray) = withContext(ioDispatcher) {
        if (bytes.isEmpty() || bytes.size.toLong() > maxBytes) return@withContext
        mutex.withLock {
            ensureLoadedLocked()
            if (!directory.exists() && !directory.mkdirs()) {
                logSink("[page-cache] cannot create directory ${directory.path}")
                return@withLock
            }
            val target = fileFor(key)
            val temp = File(directory, "${target.name}.tmp")
            try {
                temp.writeBytes(bytes)
                temp.setLastModified(clock.nowEpochMillis())
                moveReplacing(temp, target)
            } catch (e: IOException) {
                logSink("[page-cache] write failed ${target.name}: ${e.message}")
                temp.delete()
                return@withLock
            }
            entries.remove(key)?.let { totalBytes -= it }
            entries[key] = bytes.size.toLong()
            totalBytes += bytes.size
            evictLocked()
        }
    }

    override suspend fun remove(key: PageDiskKey) = withContext(ioDispatcher) {
        mutex.withLock {
            ensureLoadedLocked()
            val size = entries.remove(key) ?: return@withLock
            totalBytes -= size
            fileFor(key).delete()
        }
    }

    override suspend fun clear() {
        withContext(ioDispatcher) {
            mutex.withLock {
                ensureLoadedLocked()
                for (key in entries.keys.toList()) fileFor(key).delete()
                entries.clear()
                totalBytes = 0L
                directory.listFiles()?.forEach { file ->
                    if (file.isFile && (file.name.endsWith(".tmp") || file.name.endsWith(".img"))) {
                        file.delete()
                    }
                }
            }
        }
    }

    override suspend fun sizeBytes(): Long = withContext(ioDispatcher) {
        mutex.withLock {
            ensureLoadedLocked()
            totalBytes
        }
    }

    override suspend fun keys(): List<PageDiskKey> = withContext(ioDispatcher) {
        mutex.withLock {
            ensureLoadedLocked()
            entries.keys.toList()
        }
    }

    private fun ensureLoadedLocked() {
        if (loaded) return
        loaded = true
        if (!directory.exists()) return
        val files = directory.listFiles()
            ?.filter { it.isFile && CACHE_FILE_PATTERN.matches(it.name) }
            ?.sortedWith(compareBy<File> { it.lastModified() }.thenBy { it.name })
            .orEmpty()
        for (file in files) {
            val match = CACHE_FILE_PATTERN.find(file.name) ?: continue
            val gid = match.groupValues[1].toLongOrNull() ?: continue
            val pageIndex = match.groupValues[2].toIntOrNull() ?: continue
            if (gid <= 0 || pageIndex < 0) continue
            val key = PageDiskKey(gid = gid, pageIndex = pageIndex)
            val size = file.length()
            entries[key] = size
            totalBytes += size
        }
        evictLocked()
    }

    private fun evictLocked() {
        while (totalBytes > maxBytes && entries.isNotEmpty()) {
            val iterator = entries.entries.iterator()
            val eldest = iterator.next()
            iterator.remove()
            totalBytes -= eldest.value
            fileFor(eldest.key).delete()
            logSink("[page-cache] evicted ${fileFor(eldest.key).name} bytes=${eldest.value}")
        }
    }

    private fun fileFor(key: PageDiskKey): File =
        File(directory, "${key.gid}_${key.pageIndex}.img")

    private fun moveReplacing(source: File, target: File) {
        try {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (e: AtomicMoveNotSupportedException) {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    companion object {
        const val DEFAULT_MAX_BYTES: Long = 256L * 1024 * 1024
        private val CACHE_FILE_PATTERN = Regex("^(\\d+)_(\\d+)\\.img$")
    }
}
