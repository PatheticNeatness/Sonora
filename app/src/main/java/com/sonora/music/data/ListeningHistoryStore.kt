package com.sonora.music.data

import android.content.Context
import com.sonora.music.core.Track
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Calendar
import java.util.TimeZone

@Serializable
data class ListeningEvent(
    val trackKey: String,
    val playedAt: Long,
)

@Serializable
data class TrackListeningStats(
    val track: Track,
    val playCount: Int = 1,
    val firstPlayedAt: Long = 0L,
    val lastPlayedAt: Long = 0L,
)

@Serializable
data class ListeningHistoryData(
    val events: List<ListeningEvent> = emptyList(),
    val stats: Map<String, TrackListeningStats> = emptyMap(),
) {
    val totalPlayCount: Int
        get() = stats.values.sumOf { it.playCount }

    val uniqueTrackCount: Int
        get() = stats.size
}

data class HistoryDayEntry(
    val trackKey: String,
    val track: Track,
    val lastPlayedAtOnDay: Long,
    val dayPlayCount: Int,
    val totalPlayCount: Int,
)

data class HistoryDayGroup(
    val dayStartMs: Long,
    val totalPlaysOnDay: Int,
    val entries: List<HistoryDayEntry>,
)

data class MostPlayedEntry(
    val trackKey: String,
    val track: Track,
    val playCount: Int,
    val lastPlayedAt: Long,
    val firstPlayedAt: Long,
)

/**
 * Local persistent store for track listening history (timestamps + per-track play counts).
 * Persists atomically to `filesDir/listening_history.json` on a serialized IO writer.
 */
class ListeningHistoryStore internal constructor(
    private val storeFile: File,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1),
    private val persistSynchronously: Boolean = false,
) {
    constructor(context: Context) : this(
        storeFile = File(context.applicationContext.filesDir, STORE_FILE_NAME),
    )

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val lock = Any()
    private val writeScope = CoroutineScope(SupervisorJob() + ioDispatcher)

    private val _data = MutableStateFlow(load())
    val data: StateFlow<ListeningHistoryData> = _data.asStateFlow()

    val current: ListeningHistoryData
        get() = _data.value

    fun playCountFor(track: Track): Int {
        val state = _data.value
        val direct = state.stats[track.stableKey]
        if (direct != null) return direct.playCount
        return state.stats.values.firstOrNull { it.track.matches(track) }?.playCount ?: 0
    }

    fun recordListen(track: Track, playedAt: Long = System.currentTimeMillis()) {
        val canonicalKey = track.stableKey.takeIf { it.isNotBlank() } ?: return
        val timestamp = playedAt.coerceAtLeast(1L)
        updateLocked { state ->
            val existingByKey = state.stats[canonicalKey]
            val matchedEntry = if (existingByKey != null) {
                canonicalKey to existingByKey
            } else {
                state.stats.entries.firstOrNull { it.value.track.matches(track) }?.let { it.key to it.value }
            }

            val mergedTrack = matchedEntry?.second?.track?.let { prev -> mergeTrackMetadata(prev, track) } ?: track
            val nextStatsMap = LinkedHashMap(state.stats)
            var nextEvents = state.events

            val updatedStat = if (matchedEntry != null) {
                val (oldKey, prev) = matchedEntry
                if (oldKey != canonicalKey) {
                    nextStatsMap.remove(oldKey)
                    nextEvents = nextEvents.map { ev ->
                        if (ev.trackKey == oldKey) ev.copy(trackKey = canonicalKey) else ev
                    }
                }
                TrackListeningStats(
                    track = mergedTrack,
                    playCount = prev.playCount + 1,
                    firstPlayedAt = when {
                        prev.firstPlayedAt <= 0L -> timestamp
                        else -> minOf(prev.firstPlayedAt, timestamp)
                    },
                    lastPlayedAt = maxOf(prev.lastPlayedAt, timestamp),
                )
            } else {
                TrackListeningStats(
                    track = mergedTrack,
                    playCount = 1,
                    firstPlayedAt = timestamp,
                    lastPlayedAt = timestamp,
                )
            }

            nextStatsMap[canonicalKey] = updatedStat
            val combinedEvents = (listOf(ListeningEvent(canonicalKey, timestamp)) + nextEvents)
                .sortedByDescending { it.playedAt }
                .take(MAX_EVENTS)

            ListeningHistoryData(
                events = combinedEvents,
                stats = nextStatsMap,
            )
        }
    }

    fun removeTrack(trackKey: String) {
        if (trackKey.isBlank()) return
        updateLocked { state ->
            if (trackKey !in state.stats && state.events.none { it.trackKey == trackKey }) {
                return@updateLocked state
            }
            ListeningHistoryData(
                events = state.events.filterNot { it.trackKey == trackKey },
                stats = state.stats - trackKey,
            )
        }
    }

    fun clear() {
        updateLocked { state ->
            if (state.events.isEmpty() && state.stats.isEmpty()) state else ListeningHistoryData()
        }
    }

    /**
     * Merges restored listening history from a backup archive without duplicating identical
     * `(trackKey, playedAt)` events or losing local listening history.
     */
    fun importBackup(incoming: ListeningHistoryData): Int {
        if (incoming.events.isEmpty() && incoming.stats.isEmpty()) return 0
        var importedTracks = 0
        updateLocked { local ->
            val mergedStats = LinkedHashMap<String, TrackListeningStats>(local.stats)
            val keyRemap = mutableMapOf<String, String>()

            for ((rawKey, inStat) in incoming.stats) {
                val canonical = inStat.track.stableKey.ifBlank { rawKey }
                if (canonical.isBlank()) continue
                val existingEntry = mergedStats[canonical]?.let { canonical to it }
                    ?: mergedStats.entries.firstOrNull { it.value.track.matches(inStat.track) }?.let { it.key to it.value }
                val targetKey = existingEntry?.first ?: canonical
                if (rawKey != targetKey) keyRemap[rawKey] = targetKey
                if (canonical != targetKey) keyRemap[canonical] = targetKey

                val existing = existingEntry?.second
                if (existing == null) {
                    mergedStats[targetKey] = inStat.copy(
                        playCount = inStat.playCount.coerceAtLeast(1),
                        firstPlayedAt = inStat.firstPlayedAt.takeIf { it > 0L } ?: inStat.lastPlayedAt,
                    )
                    importedTracks++
                } else {
                    mergedStats[targetKey] = TrackListeningStats(
                        track = mergeTrackMetadata(existing.track, inStat.track),
                        playCount = maxOf(existing.playCount, inStat.playCount),
                        firstPlayedAt = listOf(existing.firstPlayedAt, inStat.firstPlayedAt)
                            .filter { it > 0L }
                            .minOrNull() ?: 0L,
                        lastPlayedAt = maxOf(existing.lastPlayedAt, inStat.lastPlayedAt),
                    )
                    importedTracks++
                }
            }

            val normalizedIncomingEvents = incoming.events.mapNotNull { ev ->
                val mappedKey = keyRemap[ev.trackKey] ?: ev.trackKey
                if (mappedKey in mergedStats && ev.playedAt > 0L) {
                    ListeningEvent(mappedKey, ev.playedAt)
                } else {
                    null
                }
            }

            val distinctEvents = (local.events + normalizedIncomingEvents)
                .distinctBy { it.trackKey to it.playedAt }
                .sortedByDescending { it.playedAt }
                .take(MAX_EVENTS)

            val eventCountsByKey = distinctEvents.groupingBy { it.trackKey }.eachCount()
            val finalizedStats = LinkedHashMap<String, TrackListeningStats>(mergedStats.size)
            for ((key, stat) in mergedStats) {
                val eventCount = eventCountsByKey[key] ?: 0
                val latestEventTs = distinctEvents.firstOrNull { it.trackKey == key }?.playedAt ?: 0L
                val earliestEventTs = distinctEvents.lastOrNull { it.trackKey == key }?.playedAt ?: 0L
                finalizedStats[key] = stat.copy(
                    playCount = maxOf(stat.playCount, eventCount, 1),
                    lastPlayedAt = maxOf(stat.lastPlayedAt, latestEventTs),
                    firstPlayedAt = listOf(stat.firstPlayedAt, earliestEventTs).filter { it > 0L }.minOrNull() ?: stat.lastPlayedAt,
                )
            }

            ListeningHistoryData(
                events = distinctEvents,
                stats = finalizedStats,
            )
        }
        return importedTracks
    }

    private fun mergeTrackMetadata(existing: Track, incoming: Track): Track = incoming.copy(
        artistId = incoming.artistId?.takeIf { it.isNotBlank() } ?: existing.artistId,
        album = incoming.album.ifBlank { existing.album },
        albumId = incoming.albumId?.takeIf { it.isNotBlank() } ?: existing.albumId,
        artworkUrl = incoming.artworkUrl?.takeIf { it.isNotBlank() } ?: existing.artworkUrl,
        durationMs = incoming.durationMs.takeIf { it > 0L } ?: existing.durationMs,
        previewUrl = incoming.previewUrl?.takeIf { it.isNotBlank() } ?: existing.previewUrl,
        enhancedHls = incoming.enhancedHls?.takeIf { it.isNotBlank() } ?: existing.enhancedHls,
        appleMusicUrl = incoming.appleMusicUrl?.takeIf { it.isNotBlank() } ?: existing.appleMusicUrl,
        libraryId = incoming.libraryId?.takeIf { it.isNotBlank() } ?: existing.libraryId,
        catalogId = incoming.catalogId?.takeIf { it.isNotBlank() } ?: existing.catalogId,
    )

    private fun updateLocked(transform: (ListeningHistoryData) -> ListeningHistoryData) {
        val snapshot: ListeningHistoryData
        synchronized(lock) {
            val prev = _data.value
            val next = transform(prev)
            if (next === prev) return
            _data.value = next
            snapshot = next
        }
        if (persistSynchronously) {
            persist(snapshot)
        } else {
            writeScope.launch { persist(snapshot) }
        }
    }

    private fun persist(data: ListeningHistoryData) {
        try {
            storeFile.parentFile?.mkdirs()
            val tmp = File(storeFile.parentFile, "${storeFile.name}.tmp")
            tmp.writeText(json.encodeToString(data))
            if (!tmp.renameTo(storeFile)) {
                tmp.copyTo(storeFile, overwrite = true)
                tmp.delete()
            }
        } catch (_: Exception) {
        }
    }

    private fun load(): ListeningHistoryData {
        if (!storeFile.exists()) return ListeningHistoryData()
        return runCatching { json.decodeFromString<ListeningHistoryData>(storeFile.readText()) }
            .getOrDefault(ListeningHistoryData())
    }

    companion object {
        const val STORE_FILE_NAME = "listening_history.json"
        const val MAX_EVENTS = 5_000
    }
}

private fun matchesHistoryQuery(track: Track, terms: List<String>): Boolean {
    if (terms.isEmpty()) return true
    val haystack = "${track.title} ${track.artist} ${track.album}".lowercase()
    return terms.all { haystack.contains(it) }
}

internal fun parseHistorySearchTerms(query: String): List<String> =
    query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }

internal fun localDayStartMs(timestampMs: Long, timeZone: TimeZone = TimeZone.getDefault()): Long {
    val cal = Calendar.getInstance(timeZone).apply {
        timeInMillis = timestampMs
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
}

/**
 * Groups listening events into reverse-chronological calendar-day sections, deduplicating repeated
 * plays of the same song on the same day while preserving both the per-day count and total count.
 */
fun buildHistoryDayGroups(
    data: ListeningHistoryData,
    query: String = "",
    timeZone: TimeZone = TimeZone.getDefault(),
): List<HistoryDayGroup> {
    if (data.stats.isEmpty()) return emptyList()
    val terms = parseHistorySearchTerms(query)
    val matchingStats = data.stats.filterValues { matchesHistoryQuery(it.track, terms) }
    if (matchingStats.isEmpty()) return emptyList()

    val validEvents = data.events.filter { it.trackKey in matchingStats && it.playedAt > 0L }
    val keysWithEvents = validEvents.mapTo(HashSet()) { it.trackKey }
    // Ensure older tracks whose individual events aged past MAX_EVENTS still appear on their last played date.
    val syntheticEvents = matchingStats.entries
        .filter { (key, stat) -> key !in keysWithEvents && stat.lastPlayedAt > 0L }
        .map { (key, stat) -> ListeningEvent(key, stat.lastPlayedAt) }

    val allEvents = (validEvents + syntheticEvents).sortedByDescending { it.playedAt }
    if (allEvents.isEmpty()) return emptyList()

    val byDay = linkedMapOf<Long, MutableList<ListeningEvent>>()
    for (event in allEvents) {
        val dayKey = localDayStartMs(event.playedAt, timeZone)
        byDay.getOrPut(dayKey) { mutableListOf() }.add(event)
    }

    return byDay.entries
        .sortedByDescending { it.key }
        .map { (dayStart, dayEvents) ->
            val byTrack = linkedMapOf<String, MutableList<ListeningEvent>>()
            for (ev in dayEvents) {
                byTrack.getOrPut(ev.trackKey) { mutableListOf() }.add(ev)
            }
            val entries = byTrack.entries.mapNotNull { (key, trackEvents) ->
                val stat = matchingStats[key] ?: return@mapNotNull null
                val latest = trackEvents.maxOf { it.playedAt }
                HistoryDayEntry(
                    trackKey = key,
                    track = stat.track,
                    lastPlayedAtOnDay = latest,
                    dayPlayCount = trackEvents.size,
                    totalPlayCount = stat.playCount.coerceAtLeast(trackEvents.size),
                )
            }.sortedByDescending { it.lastPlayedAtOnDay }

            HistoryDayGroup(
                dayStartMs = dayStart,
                totalPlaysOnDay = dayEvents.size,
                entries = entries,
            )
        }
        .filter { it.entries.isNotEmpty() }
}

/**
 * Returns tracks sorted by total play count descending (ties broken by most recently played).
 */
fun buildMostPlayedEntries(
    data: ListeningHistoryData,
    query: String = "",
): List<MostPlayedEntry> {
    if (data.stats.isEmpty()) return emptyList()
    val terms = parseHistorySearchTerms(query)
    return data.stats.entries
        .asSequence()
        .filter { (_, stat) -> stat.playCount > 0 && matchesHistoryQuery(stat.track, terms) }
        .map { (key, stat) ->
            MostPlayedEntry(
                trackKey = key,
                track = stat.track,
                playCount = stat.playCount,
                lastPlayedAt = stat.lastPlayedAt,
                firstPlayedAt = stat.firstPlayedAt,
            )
        }
        .sortedWith(
            compareByDescending<MostPlayedEntry> { it.playCount }
                .thenByDescending { it.lastPlayedAt }
                .thenBy { it.track.title.lowercase() },
        )
        .toList()
}
