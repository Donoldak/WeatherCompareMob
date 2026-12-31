package io.github.donoldak.weathercompare.data

import io.github.donoldak.weathercompare.domain.Slot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.Instant

@Serializable
data class CachedFeed(val fetchedAt: Long, val slots: List<Slot>)

/** Непрерывный отрезок истории [from; to] (секунды UTC), уже загруженный с сервера. */
@Serializable
private data class History(val from: Long, val to: Long, val slots: List<Slot>)

class WeatherRepository(
    private val source: WeatherSource,
    private val dir: File,
    private val clock: Clock = Clock.systemUTC(),
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val feedFile get() = File(dir, "feed.json")
    private val historyFile get() = File(dir, "history.json")
    private val feedLock = Mutex()
    private val historyLock = Mutex()

    suspend fun cachedFeed(): CachedFeed? = withContext(Dispatchers.IO) {
        feedLock.withLock { read<CachedFeed>(feedFile) }
    }

    /** Последние двое суток и весь доступный прогноз вперёд. */
    suspend fun loadFeed(): CachedFeed = withContext(Dispatchers.IO) {
        feedLock.withLock {
            val now = clock.instant()
            val slots = source.fetch(now.minus(Duration.ofHours(48)), null)
            ensureActive()
            CachedFeed(now.epochSecond, slots).also { write(feedFile, json.encodeToString(it)) }
        }
    }

    /**
     * История за [days] суток. Прошедшие часы на сервере уже не меняются, поэтому с сервера
     * запрашиваются только недостающие куски; каждый кусок сразу сохраняется на диск.
     */
    suspend fun loadHistory(days: Int, onProgress: (Float) -> Unit = {}): List<Slot> =
        withContext(Dispatchers.IO) {
            historyLock.withLock {
                val now = clock.instant()
                // Факт дописывается к часу не сразу: самые свежие часы в историю не берём.
                val end = now.minus(SETTLE).epochSecond
                val start = now.minus(Duration.ofDays(days.toLong())).epochSecond

                var history = read<History>(historyFile)?.takeIf { it.to <= end } ?: History(end, end, emptyList())
                val total = (end - history.to) + (history.from - start).coerceAtLeast(0)
                var done = 0L

                fun load(from: Long, to: Long) {
                    ensureActive()
                    val fresh = source.fetch(Instant.ofEpochSecond(from), Instant.ofEpochSecond(to))
                    ensureActive()
                    val merged = (history.slots + fresh).associateBy { it.target }.values.sortedBy { it.target }
                    history = History(minOf(history.from, from), maxOf(history.to, to), merged)
                    write(historyFile, json.encodeToString(history))
                    done += to - from
                    onProgress(done.toFloat() / total)
                }

                while (history.to < end) load(history.to, minOf(history.to + CHUNK, end))
                while (history.from > start) load(maxOf(history.from - CHUNK, start), history.from)

                history.slots.filter { it.target in start..end }
            }
        }

    suspend fun clear() = withContext(Dispatchers.IO) {
        feedLock.withLock { feedFile.delete() }
        historyLock.withLock { historyFile.delete() }
        Unit
    }

    private inline fun <reified T> read(file: File): T? =
        if (!file.exists()) null else runCatching { json.decodeFromString<T>(file.readText()) }.getOrNull()

    private fun write(file: File, text: String) {
        dir.mkdirs()
        val tmp = File(dir, file.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }

    private companion object {
        val SETTLE: Duration = Duration.ofHours(4)
        val CHUNK: Long = Duration.ofDays(7).seconds
    }
}
