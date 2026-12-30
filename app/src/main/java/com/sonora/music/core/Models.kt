package com.sonora.music.core

import kotlinx.serialization.Serializable

@Serializable
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val artistId: String? = null,
    val album: String = "",
    val albumId: String? = null,
    val artworkUrl: String? = null,
    val durationMs: Long = 0L,
    val previewUrl: String? = null,
    val storefront: String = "us",
    val isExplicit: Boolean = false,
    val trackNumber: Int = 0,
    val discNumber: Int = 0,
    val enhancedHls: String? = null,
    val appleMusicUrl: String? = null,
    val isLibrary: Boolean = false,
    val libraryId: String? = null,
    val catalogId: String? = null,
    val dateAdded: String = "",
    /** 0-based position from Apple's `sort=-dateAdded` response (0 = most recently added), or -1 if unknown. */
    val addedOrder: Int = -1,
    /** Same session scope as the library cache. Older download records have no scope. */
    val libraryScope: Int? = null,
    /** Apple library resource type (`library-songs`, `library-music-videos`) for targeted removal. */
    val libraryEntityType: String? = null,
    /** Library entry whose catalog counterpart is unavailable in the active Apple Music storefront. */
    val regionUnavailable: Boolean = false,
) {
    /** Apple catalog Adam ID when this track can be played in full, else null. */
    val playableCatalogId: String?
        get() = (catalogId ?: id).takeIf { it.isNotBlank() && !it.startsWith("i.") }

    /** Streamable Apple ID: the catalog Adam ID, or the library ID for library-only/cloud items. */
    val streamableId: String?
        get() = playableCatalogId ?: libraryId?.takeIf { it.isNotBlank() && it.startsWith("i.") }

    /** Stable identity for library/download lookups. */
    val stableKey: String
        get() = playableCatalogId ?: libraryId ?: id

    fun matches(other: Track): Boolean {
        val catalog = playableCatalogId
        val otherCatalog = other.playableCatalogId
        if (catalog != null && otherCatalog != null) return catalog == otherCatalog
        if (libraryScope != null && other.libraryScope != null && libraryScope != other.libraryScope) return false
        val library = libraryId ?: id
        return library.isNotBlank() && library == (other.libraryId ?: other.id)
    }
}

@Serializable
data class Album(
    val id: String,
    val title: String,
    val artist: String,
    val artworkUrl: String? = null,
    val trackCount: Int = 0,
    val releaseDate: String = "",
    val genre: String = "",
    val storefront: String = "us",
    val isLibrary: Boolean = false,
    val isSingle: Boolean = false,
    val dateAdded: String = "",
    val addedOrder: Int = -1,
    val catalogId: String? = null,
    val artistId: String? = null,
    val appleMusicUrl: String? = null,
    val recordLabel: String = "",
    val copyright: String = "",
    val editorialNotes: String = "",
    val audioTraits: List<String> = emptyList(),
    val isExplicit: Boolean = false,
    val catalogTrackCount: Int = 0,
)

@Serializable
data class Playlist(
    val id: String,
    val title: String,
    val curator: String = "",
    val artworkUrl: String? = null,
    val trackCount: Int = 0,
    val description: String = "",
    val storefront: String = "us",
    val isLibrary: Boolean = false,
    val dateAdded: String = "",
    val lastModifiedDate: String = "",
    val addedOrder: Int = -1,
)

@Serializable
data class Artist(
    val id: String,
    val name: String,
    val artworkUrl: String? = null,
    val storefront: String = "us",
)

@Serializable
data class AppleSession(
    val mediaUserToken: String,
    val developerToken: String,
    val storefront: String = "us",
    val cookieJar: String = "",
    val canPlayCatalog: Boolean = true,
    val subscriptionType: String = "",
    val savedAt: Long = System.currentTimeMillis(),
)

enum class SongSortOption(val label: String) {
    DEFAULT("Default Order"),
    DATE_ADDED_DESC("Date Added (Newest)"),
    DATE_ADDED_ASC("Date Added (Oldest)"),
    TITLE_ASC("Title (A–Z)"),
    TITLE_DESC("Title (Z–A)"),
    ARTIST_ASC("Artist (A–Z)"),
    ALBUM_ASC("Album (A–Z)"),
}

enum class PlaylistSortOption(val label: String) {
    RECENTLY_ADDED("Default Order"),
    LAST_MODIFIED_DESC("Last Modified (Newest)"),
    LAST_MODIFIED_ASC("Last Modified (Oldest)"),
    DATE_ADDED_DESC("Date Added (Newest)"),
    DATE_ADDED_ASC("Date Added (Oldest)"),
    TITLE_ASC("Title (A–Z)"),
    TITLE_DESC("Title (Z–A)"),
    TRACK_COUNT_DESC("Most Tracks"),
}

enum class AlbumSortOption(val label: String) {
    RECENTLY_ADDED("Default Order"),
    DATE_ADDED_DESC("Date Added (Newest)"),
    DATE_ADDED_ASC("Date Added (Oldest)"),
    TITLE_ASC("Title (A–Z)"),
    ARTIST_ASC("Artist (A–Z)"),
    RELEASE_DATE_DESC("Newest Release"),
    RELEASE_DATE_ASC("Oldest Release"),
}

fun List<Track>.sortedByOption(option: SongSortOption): List<Track> = when (option) {
    SongSortOption.DEFAULT -> this
    SongSortOption.DATE_ADDED_DESC -> when {
        any { it.dateAdded.isNotBlank() } -> withIndex()
            .sortedWith(
                compareByDescending<IndexedValue<Track>> { it.value.dateAdded.isNotBlank() }
                    .thenByDescending { it.value.dateAdded }
                    .thenBy { if (it.value.addedOrder >= 0) it.value.addedOrder else Int.MAX_VALUE }
                    .thenByDescending { it.index },
            )
            .map { it.value }
        any { it.addedOrder >= 0 } -> sortedWith(
            compareBy<Track> { if (it.addedOrder >= 0) it.addedOrder else Int.MAX_VALUE },
        )
        else -> asReversed()
    }
    SongSortOption.DATE_ADDED_ASC -> when {
        any { it.dateAdded.isNotBlank() } -> withIndex()
            .sortedWith(
                compareBy<IndexedValue<Track>> { it.value.dateAdded.ifBlank { "9999" } }
                    .thenByDescending { it.value.addedOrder }
                    .thenBy { it.index },
            )
            .map { it.value }
        any { it.addedOrder >= 0 } -> sortedWith(
            compareByDescending<Track> { it.addedOrder },
        )
        else -> this
    }
    SongSortOption.TITLE_ASC -> sortedBy { it.title.lowercase() }
    SongSortOption.TITLE_DESC -> sortedByDescending { it.title.lowercase() }
    SongSortOption.ARTIST_ASC -> sortedWith(compareBy<Track> { it.artist.lowercase() }.thenBy { it.title.lowercase() })
    SongSortOption.ALBUM_ASC -> sortedWith(compareBy<Track> { it.album.lowercase() }.thenBy { it.trackNumber }.thenBy { it.title.lowercase() })
}

fun List<Playlist>.sortedByOption(option: PlaylistSortOption): List<Playlist> = when (option) {
    PlaylistSortOption.RECENTLY_ADDED -> this
    PlaylistSortOption.LAST_MODIFIED_DESC -> {
        val hasMod = any { it.lastModifiedDate.isNotBlank() || it.dateAdded.isNotBlank() }
        if (hasMod) {
            withIndex()
                .sortedWith(
                    compareByDescending<IndexedValue<Playlist>> {
                        (it.value.lastModifiedDate.ifBlank { it.value.dateAdded }).isNotBlank()
                    }
                        .thenByDescending { it.value.lastModifiedDate.ifBlank { it.value.dateAdded } }
                        .thenBy { if (it.value.addedOrder >= 0) it.value.addedOrder else Int.MAX_VALUE }
                        .thenByDescending { it.index },
                )
                .map { it.value }
        } else if (any { it.addedOrder >= 0 }) {
            sortedWith(compareBy<Playlist> { if (it.addedOrder >= 0) it.addedOrder else Int.MAX_VALUE })
        } else {
            asReversed()
        }
    }
    PlaylistSortOption.LAST_MODIFIED_ASC -> {
        val hasMod = any { it.lastModifiedDate.isNotBlank() || it.dateAdded.isNotBlank() }
        if (hasMod) {
            withIndex()
                .sortedWith(
                    compareBy<IndexedValue<Playlist>> {
                        it.value.lastModifiedDate.ifBlank { it.value.dateAdded }.ifBlank { "9999" }
                    }
                        .thenByDescending { it.value.addedOrder }
                        .thenBy { it.index },
                )
                .map { it.value }
        } else if (any { it.addedOrder >= 0 }) {
            sortedWith(compareByDescending<Playlist> { it.addedOrder })
        } else {
            this
        }
    }
    PlaylistSortOption.DATE_ADDED_DESC -> when {
        any { it.dateAdded.isNotBlank() } -> withIndex()
            .sortedWith(
                compareByDescending<IndexedValue<Playlist>> { it.value.dateAdded.isNotBlank() }
                    .thenByDescending { it.value.dateAdded }
                    .thenBy { if (it.value.addedOrder >= 0) it.value.addedOrder else Int.MAX_VALUE }
                    .thenByDescending { it.index },
            )
            .map { it.value }
        any { it.addedOrder >= 0 } -> sortedWith(
            compareBy<Playlist> { if (it.addedOrder >= 0) it.addedOrder else Int.MAX_VALUE },
        )
        else -> asReversed()
    }
    PlaylistSortOption.DATE_ADDED_ASC -> when {
        any { it.dateAdded.isNotBlank() } -> withIndex()
            .sortedWith(
                compareBy<IndexedValue<Playlist>> { it.value.dateAdded.ifBlank { "9999" } }
                    .thenByDescending { it.value.addedOrder }
                    .thenBy { it.index },
            )
            .map { it.value }
        any { it.addedOrder >= 0 } -> sortedWith(
            compareByDescending<Playlist> { it.addedOrder },
        )
        else -> this
    }
    PlaylistSortOption.TITLE_ASC -> sortedBy { it.title.lowercase() }
    PlaylistSortOption.TITLE_DESC -> sortedByDescending { it.title.lowercase() }
    PlaylistSortOption.TRACK_COUNT_DESC -> sortedWith(compareByDescending<Playlist> { it.trackCount }.thenBy { it.title.lowercase() })
}

fun List<Playlist>.sortedWithPinned(
    pinnedIds: List<String>,
    option: PlaylistSortOption,
): List<Playlist> {
    val sorted = sortedByOption(option)
    if (pinnedIds.isEmpty()) return sorted
    val byId = sorted.associateBy { it.id }
    val pinned = pinnedIds.distinct().mapNotNull { byId[it] }
    if (pinned.isEmpty()) return sorted
    val pinnedSet = pinned.mapTo(mutableSetOf()) { it.id }
    return pinned + sorted.filterNot { it.id in pinnedSet }
}

fun List<Album>.sortedByOption(option: AlbumSortOption): List<Album> = when (option) {
    AlbumSortOption.RECENTLY_ADDED -> this
    AlbumSortOption.DATE_ADDED_DESC -> when {
        any { it.dateAdded.isNotBlank() } -> withIndex()
            .sortedWith(
                compareByDescending<IndexedValue<Album>> { it.value.dateAdded.isNotBlank() }
                    .thenByDescending { it.value.dateAdded }
                    .thenBy { if (it.value.addedOrder >= 0) it.value.addedOrder else Int.MAX_VALUE }
                    .thenByDescending { it.index },
            )
            .map { it.value }
        any { it.addedOrder >= 0 } -> sortedWith(
            compareBy<Album> { if (it.addedOrder >= 0) it.addedOrder else Int.MAX_VALUE },
        )
        else -> asReversed()
    }
    AlbumSortOption.DATE_ADDED_ASC -> when {
        any { it.dateAdded.isNotBlank() } -> withIndex()
            .sortedWith(
                compareBy<IndexedValue<Album>> { it.value.dateAdded.ifBlank { "9999" } }
                    .thenByDescending { it.value.addedOrder }
                    .thenBy { it.index },
            )
            .map { it.value }
        any { it.addedOrder >= 0 } -> sortedWith(
            compareByDescending<Album> { it.addedOrder },
        )
        else -> this
    }
    AlbumSortOption.TITLE_ASC -> sortedBy { it.title.lowercase() }
    AlbumSortOption.ARTIST_ASC -> sortedWith(compareBy<Album> { it.artist.lowercase() }.thenBy { it.title.lowercase() })
    AlbumSortOption.RELEASE_DATE_DESC -> sortedByDescending { it.releaseDate }
    AlbumSortOption.RELEASE_DATE_ASC -> sortedBy { it.releaseDate.ifBlank { "9999" } }
}

fun filterLibraryAlbums(albums: List<Album>, query: String): List<Album> {
    if (query.isBlank()) return albums
    val terms = query.trim().lowercase(java.util.Locale.ROOT)
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
    if (terms.isEmpty()) return albums
    return albums.filter { album ->
        val haystack = listOf(album.title, album.artist, album.genre, album.releaseDate)
            .joinToString(" ")
            .lowercase(java.util.Locale.ROOT)
        terms.all { haystack.contains(it) }
    }
}

data class MergedAlbumTrack(
    val track: Track,
    val inLibrary: Boolean,
)

/**
 * Merges a user's partial library album tracklist with the complete Apple Music catalog tracklist.
 * Tracks present in [libraryTracks] keep their library identity/metadata (while filling missing
 * catalog metadata), catalog-only tracks are flagged with `inLibrary = false`, and any unmatched
 * local/uploaded library tracks are preserved at the end.
 */
fun mergeLibraryAndCatalogAlbumTracks(
    libraryTracks: List<Track>,
    catalogTracks: List<Track>,
): List<MergedAlbumTrack> {
    if (catalogTracks.isEmpty()) {
        return libraryTracks.map { MergedAlbumTrack(track = it, inLibrary = true) }
    }
    val remainingLibrary = libraryTracks.toMutableList()

    fun normalizeTitle(raw: String): String =
        raw.trim().lowercase(java.util.Locale.ROOT).replace(Regex("\\s+"), " ")

    fun popMatchingLibraryTrack(catalogTrack: Track): Track? {
        val catId = catalogTrack.playableCatalogId
        val byIdIdx = remainingLibrary.indexOfFirst { lib ->
            (catId != null && lib.playableCatalogId == catId) ||
                lib.stableKey == catalogTrack.stableKey
        }
        if (byIdIdx >= 0) return remainingLibrary.removeAt(byIdIdx)

        val normTitle = normalizeTitle(catalogTrack.title)
        if (normTitle.isBlank()) return null
        val byTitleIdx = remainingLibrary.indexOfFirst { lib ->
            normalizeTitle(lib.title) == normTitle &&
                (catalogTrack.discNumber <= 0 || lib.discNumber <= 0 || catalogTrack.discNumber == lib.discNumber) &&
                (catalogTrack.trackNumber <= 0 || lib.trackNumber <= 0 || catalogTrack.trackNumber == lib.trackNumber)
        }
        if (byTitleIdx >= 0) return remainingLibrary.removeAt(byTitleIdx)

        val looseTitleIdx = remainingLibrary.indexOfFirst { lib ->
            normalizeTitle(lib.title) == normTitle
        }
        return if (looseTitleIdx >= 0) remainingLibrary.removeAt(looseTitleIdx) else null
    }

    val merged = ArrayList<MergedAlbumTrack>(maxOf(catalogTracks.size, libraryTracks.size))
    for (cat in catalogTracks) {
        val matched = popMatchingLibraryTrack(cat)
        if (matched != null) {
            val enriched = matched.copy(
                catalogId = matched.catalogId ?: cat.playableCatalogId,
                artworkUrl = matched.artworkUrl ?: cat.artworkUrl,
                durationMs = matched.durationMs.takeIf { it > 0L } ?: cat.durationMs,
                trackNumber = matched.trackNumber.takeIf { it > 0 } ?: cat.trackNumber,
                discNumber = matched.discNumber.takeIf { it > 0 } ?: cat.discNumber,
                artistId = matched.artistId ?: cat.artistId,
                albumId = matched.albumId ?: cat.albumId,
            )
            merged += MergedAlbumTrack(track = enriched, inLibrary = true)
        } else {
            merged += MergedAlbumTrack(track = cat, inLibrary = false)
        }
    }
    for (leftover in remainingLibrary) {
        merged += MergedAlbumTrack(track = leftover, inLibrary = true)
    }
    return merged
}

enum class AlbumQualityTier { HI_RES_LOSSLESS, LOSSLESS, DOLBY_ATMOS, SPATIAL, LOSSY }

data class AlbumQualityBadge(
    val label: String,
    val tier: AlbumQualityTier,
)

fun formatAudioQualityTrait(raw: String): String = when (raw.trim().lowercase(java.util.Locale.ROOT)) {
    "hi-res-lossless" -> "Hi-Res Lossless"
    "lossless" -> "Lossless"
    "dolby-atmos", "atmos" -> "Dolby Atmos"
    "dolby-audio" -> "Dolby Audio"
    "spatial" -> "Spatial Audio"
    "lossy-stereo" -> "AAC Stereo"
    else -> raw.trim().replace('-', ' ').replaceFirstChar { it.uppercase() }
}

/**
 * Picks concise, user-facing audio quality badges for an album row:
 * prefers Apple Music catalog [audioTraits] (e.g. Hi-Res Lossless, Lossless, Dolby Atmos),
 * and falls back to locally downloaded track qualities when catalog traits are absent.
 */
fun resolveAlbumQualityBadges(
    audioTraits: List<String>,
    offlineQualities: List<AudioQualityInfo> = emptyList(),
): List<AlbumQualityBadge> {
    val normalized = audioTraits
        .map { it.trim().lowercase(java.util.Locale.ROOT) }
        .filter { it.isNotBlank() }
        .toSet()
    val badges = mutableListOf<AlbumQualityBadge>()
    when {
        "hi-res-lossless" in normalized -> badges += AlbumQualityBadge("Hi-Res Lossless", AlbumQualityTier.HI_RES_LOSSLESS)
        "lossless" in normalized -> badges += AlbumQualityBadge("Lossless", AlbumQualityTier.LOSSLESS)
    }
    when {
        "atmos" in normalized || "dolby-atmos" in normalized ->
            badges += AlbumQualityBadge("Dolby Atmos", AlbumQualityTier.DOLBY_ATMOS)
        "spatial" in normalized ->
            badges += AlbumQualityBadge("Spatial Audio", AlbumQualityTier.SPATIAL)
        "dolby-audio" in normalized ->
            badges += AlbumQualityBadge("Dolby Audio", AlbumQualityTier.SPATIAL)
    }
    if (badges.isEmpty() && "lossy-stereo" in normalized) {
        badges += AlbumQualityBadge("AAC", AlbumQualityTier.LOSSY)
    }
    if (badges.isNotEmpty()) return badges

    val validOffline = offlineQualities.filter { it.hasAnyInfo }
    if (validOffline.isEmpty()) return emptyList()
    if (validOffline.any { it.isHiRes }) {
        return listOf(AlbumQualityBadge("Hi-Res Lossless", AlbumQualityTier.HI_RES_LOSSLESS))
    }
    if (validOffline.any { it.isLossless }) {
        return listOf(AlbumQualityBadge("Lossless", AlbumQualityTier.LOSSLESS))
    }
    val bestLossy = validOffline.maxByOrNull { it.effectiveBitrateKbps } ?: return emptyList()
    val tag = bestLossy.shortTag().removeSuffix(" (transcoded)").trim().ifBlank { "AAC" }
    return listOf(AlbumQualityBadge(tag, AlbumQualityTier.LOSSY))
}

@Serializable
enum class AudioQuality(
    val label: String,
    val shortLabel: String,
    val detail: String,
) {
    LOW("High Efficiency", "HE-AAC 64k", "HE-AAC · 64 kbps · lowest data usage"),
    STANDARD("Standard", "AAC 128k", "AAC · 128 kbps · balanced data & quality"),
    HIGH("High Quality", "AAC 256k", "AAC · 256 kbps · Apple Music standard"),
    LOSSLESS("Lossless", "ALAC 24/48", "ALAC up to 24-bit/48 kHz · requires Native FairPlay sign-in"),
    HI_RES_LOSSLESS("Hi-Res Lossless", "ALAC 24/192", "ALAC up to 24-bit/192 kHz · requires Native FairPlay sign-in"),
    ;

    val wantsLossless: Boolean
        get() = this == LOSSLESS || this == HI_RES_LOSSLESS

    /**
     * Lossless tiers are usable only when the device can play lossless and native FairPlay is
     * signed in. Without native FairPlay, playback and downloads use High Quality AAC 256k.
     */
    fun effectiveForDevice(
        losslessAvailable: Boolean,
        nativeFairPlaySignedIn: Boolean = true,
    ): AudioQuality =
        if (wantsLossless && !(losslessAvailable && nativeFairPlaySignedIn)) HIGH else this

    companion object {
        fun bestSupported(
            losslessAvailable: Boolean,
            nativeFairPlaySignedIn: Boolean = true,
        ): AudioQuality =
            if (losslessAvailable && nativeFairPlaySignedIn) HI_RES_LOSSLESS else HIGH
    }
}

@Serializable
data class AudioQualityInfo(
    val codec: String = "",
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int = 0,
    val bitDepth: Int = 0,
    val channels: Int = 0,
    val isLossless: Boolean = false,
    val isHiRes: Boolean = false,
    val group: String = "",
    /** True when this stream was produced on-device from Apple's Widevine ALAC stream. */
    val transcoded: Boolean = false,
    /** Codec of the original Apple stream a transcoded output came from (e.g. "ALAC"). */
    val sourceCodec: String = "",
    val sourceBitDepth: Int = 0,
    val sourceSampleRateHz: Int = 0,
    val sourceBitrateKbps: Int = 0,
) {
    val hasAnyInfo: Boolean
        get() = codec.isNotBlank() || effectiveBitrateKbps > 0 || sampleRateHz > 0

    /**
     * Bitrate to show to the user. Some Apple HLS `#EXT-X-MEDIA` audio entries omit BANDWIDTH
     * attributes, leaving bitrateKbps at 0 even though their group encodes it (e.g. audio-stereo-256).
     */
    val effectiveBitrateKbps: Int
        get() {
            if (bitrateKbps > 0) return bitrateKbps
            val match = Regex("""(?:stereo-|HE-stereo-)(\d+)""").find(group) ?: return 0
            return match.groupValues.getOrNull(1)?.toIntOrNull() ?: 0
        }

    val transcodeLabel: String
        get() = when {
            !transcoded -> ""
            sourceCodec.isNotBlank() -> "Transcoded from $sourceCodec"
            else -> "Transcoded"
        }

    /** Description of the original Apple stream feeding a transcode, e.g. "ALAC · 24-bit/48 kHz · 1950 kbps". */
    val sourceSummary: String
        get() {
            if (!transcoded) return ""
            val parts = mutableListOf<String>()
            if (sourceCodec.isNotBlank()) parts += sourceCodec
            if (sourceBitDepth > 0 && sourceSampleRateHz > 0) {
                parts += "$sourceBitDepth-bit/${formatSampleRate(sourceSampleRateHz)}"
            } else if (sourceSampleRateHz > 0) {
                parts += formatSampleRate(sourceSampleRateHz)
            }
            if (sourceBitrateKbps > 0) parts += "$sourceBitrateKbps kbps"
            return parts.joinToString(" · ")
        }

    fun badgeLabel(includeTranscode: Boolean = true): String {
        val parts = mutableListOf<String>()
        val codecLabel = when {
            isHiRes -> if (codec.isNotBlank()) "$codec Hi-Res" else "Hi-Res Lossless"
            isLossless -> if (codec.isNotBlank()) "$codec Lossless" else "Lossless"
            codec.isNotBlank() -> codec
            else -> ""
        }
        if (codecLabel.isNotBlank()) parts += codecLabel
        if (bitDepth > 0 && sampleRateHz > 0) {
            parts += "${bitDepth}-bit/${formatSampleRate(sampleRateHz)}"
        } else if (sampleRateHz > 0) {
            parts += formatSampleRate(sampleRateHz)
        }
        if (effectiveBitrateKbps > 0) {
            parts += "$effectiveBitrateKbps kbps"
        }
        if (transcoded && includeTranscode) {
            parts += transcodeLabel
        }
        return parts.joinToString(" · ")
    }

    fun shortTag(): String {
        val base = if (isLossless && bitDepth > 0 && sampleRateHz > 0) {
            val khz = if (sampleRateHz % 1000 == 0) {
                "${sampleRateHz / 1000}k"
            } else {
                String.format(java.util.Locale.US, "%.1fk", sampleRateHz / 1000.0)
            }
            "${codec.ifBlank { "ALAC" }} ${bitDepth}b/$khz"
        } else {
            val parts = mutableListOf<String>()
            if (codec.isNotBlank()) parts += codec
            if (effectiveBitrateKbps > 0) parts += "${effectiveBitrateKbps}k"
            parts.joinToString(" ")
        }
        return if (transcoded) "$base (transcoded)" else base
    }

    companion object {
        fun formatSampleRate(hz: Int): String {
            if (hz <= 0) return ""
            return if (hz % 1000 == 0) "${hz / 1000} kHz"
            else String.format(java.util.Locale.US, "%.1f kHz", hz / 1000.0)
        }
    }
}

@Serializable
enum class OfflineKind { FULL, PREVIEW }

@Serializable
data class OfflineTrack(
    val track: Track,
    val kind: OfflineKind,
    val dirName: String,
    val mainFile: String? = null,
    val introFile: String? = null,
    val mainPssh: String? = null,
    val introPssh: String? = null,
    val mainKeySetId: String? = null,
    val introKeySetId: String? = null,
    val bytes: Long = 0L,
    val downloadedAt: Long = System.currentTimeMillis(),
    val note: String? = null,
    val quality: AudioQualityInfo? = null,
    val hasLyrics: Boolean = false,
    /** Catalog Adam ID matching the saved Widevine asset when it differs from the track's ID. */
    val licenseAdamId: String? = null,
    val licenseIsLibrary: Boolean? = null,
    /** Cached local artwork URI (file://...) stored alongside the downloaded audio. */
    val artworkUri: String? = null,
    /** Target pixel size used when the cached cover was fetched; null for older 600px covers. */
    val artworkQuality: Int? = null,
) {
    /** A complete audio file can still require an online license at playback time. */
    val requiresOnlineLicense: Boolean
        get() = kind == OfflineKind.FULL && !mainPssh.isNullOrBlank() &&
            (mainKeySetId.isNullOrBlank() ||
                (!introFile.isNullOrBlank() && !introPssh.isNullOrBlank() && introKeySetId.isNullOrBlank()))

    /** Artwork shown for this offline entry: local cached/custom cover when present, else remote. */
    val displayArtworkUrl: String?
        get() = artworkUri?.takeIf { it.isNotBlank() } ?: track.artworkUrl
}

data class TrackPage(
    val title: String,
    val subtitle: String = "",
    val description: String = "",
    val artworkUrl: String? = null,
    val tracks: List<Track>,
    val kind: String = "playlist",
)

@Serializable
data class ReleaseDetail(
    val id: String,
    val title: String,
    val artist: String,
    val artworkUrl: String? = null,
    val trackCount: Int = 0,
    val releaseDate: String = "",
    val genre: String = "",
    val description: String = "",
    val tracks: List<Track>,
    val isLibrary: Boolean = false,
    val catalogId: String? = null,
    val artistId: String? = null,
    val appleMusicUrl: String? = null,
    val recordLabel: String = "",
    val copyright: String = "",
    val audioTraits: List<String> = emptyList(),
    val isExplicit: Boolean = false,
    val isSingle: Boolean = false,
    val catalogTrackCount: Int = 0,
) {
    /**
     * True when this album only has 1 track in Apple Music (or is a known single / local
     * single-track album) and that single track is already displayed.
     */
    fun isCompleteSingleTrackAlbum(displayedTrackCount: Int = tracks.size): Boolean {
        if (displayedTrackCount != 1) return false
        return when {
            catalogTrackCount > 0 -> catalogTrackCount == 1
            isSingle -> true
            else -> trackCount <= 1 && catalogId.isNullOrBlank()
        }
    }
}

@Serializable
data class SongCreditContributor(
    val name: String,
    val roles: List<String> = emptyList(),
)

@Serializable
data class SongCreditGroup(
    val category: String,
    val contributors: List<SongCreditContributor> = emptyList(),
)

@Serializable
data class SongCredits(
    val trackKey: String,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val composer: String = "",
    val recordLabel: String = "",
    val copyright: String = "",
    val releaseDate: String = "",
    val genres: List<String> = emptyList(),
    val isrc: String = "",
    val trackNumber: Int = 0,
    val trackCount: Int = 0,
    val discNumber: Int = 0,
    val attribution: String = "",
    val audioTraits: List<String> = emptyList(),
    val hasLyrics: Boolean = false,
    val hasTimeSyncedLyrics: Boolean = false,
    val creditGroups: List<SongCreditGroup> = emptyList(),
    val fetchedAt: Long = System.currentTimeMillis(),
)

private val APPLE_ARTWORK_DIM_REGEX = Regex("""(/\d+x\d+)([^/?#]*)$""")

fun artworkAt(url: String?, size: Int): String? {
    if (url.isNullOrBlank()) return null
    var resolved = url.trim()
    if (resolved.startsWith("file:", ignoreCase = true) || resolved.startsWith("content:", ignoreCase = true)) {
        return resolved
    }
    if (resolved.startsWith("//")) resolved = "https:$resolved"
    if (resolved.startsWith("http://", ignoreCase = true)) {
        resolved = "https://" + resolved.substring(7)
    }
    resolved = resolved
        .replace("{w}", size.toString())
        .replace("{h}", size.toString())
        .replace("{c}", "bb")
        .replace("{f}", "jpg")
    // Some Apple/iTunes endpoints return concrete-size CDN URLs (e.g. .../100x100bb.jpg or
    // .../600x600bb.jpg) instead of {w}x{h} templates. Rewrite them to the requested size so
    // thumbnails stay lightweight while the fullscreen player always loads crisp high-res art.
    val thumbIdx = resolved.indexOf("/image/thumb/", ignoreCase = true)
    if (thumbIdx >= 0) {
        val queryIdx = resolved.indexOfAny(charArrayOf('?', '#'))
        val pathPart = if (queryIdx >= 0) resolved.substring(0, queryIdx) else resolved
        val suffixPart = if (queryIdx >= 0) resolved.substring(queryIdx) else ""
        val resizedPath = APPLE_ARTWORK_DIM_REGEX.replace(pathPart, "/${size}x${size}$2")
        resolved = resizedPath + suffixPart
    }
    return resolved
}

fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "--:--"
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return if (minutes >= 60) {
        val hours = minutes / 60
        "%d:%02d:%02d".format(hours, minutes % 60, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return "%.0f KB".format(kb)
    val mb = kb / 1024.0
    if (mb < 1024) return "%.1f MB".format(mb)
    return "%.2f GB".format(mb / 1024.0)
}

fun normalizePopularTrackTitle(title: String): String =
    title.trim()
        .lowercase()
        .replace(Regex("\\s+"), " ")

@Serializable
data class AlbumPopularTracks(
    val catalogIds: Set<String> = emptySet(),
    val discTrackKeys: Set<String> = emptySet(),
    val normalizedTitles: Set<String> = emptySet(),
) {
    val isEmpty: Boolean
        get() = catalogIds.isEmpty() && discTrackKeys.isEmpty() && normalizedTitles.isEmpty()

    fun matches(track: Track): Boolean {
        if (isEmpty) return false
        val catId = track.playableCatalogId?.takeIf { it.isNotBlank() }
        if (catId != null && catId in catalogIds) return true
        if (track.id.isNotBlank() && track.id in catalogIds) return true
        if (track.trackNumber > 0) {
            val disc = track.discNumber.coerceAtLeast(1)
            if ("$disc:${track.trackNumber}" in discTrackKeys) return true
        }
        val norm = normalizePopularTrackTitle(track.title)
        return norm.isNotBlank() && norm in normalizedTitles
    }
}
