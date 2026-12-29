package com.sonora.music.api

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

class AppleApiException(
    val statusCode: Int,
    message: String,
) : Exception(message)

@Serializable
data class AppleErrorEnvelope(
    val errors: List<AppleErrorItem> = emptyList(),
)

@Serializable
data class AppleErrorItem(
    val title: String = "",
    val detail: String = "",
    val code: String = "",
)

@Serializable
data class AppleArtwork(
    val url: String = "",
    val width: Int? = null,
    val height: Int? = null,
)

@Serializable
data class ApplePreview(
    val url: String = "",
)

@Serializable
data class AppleText(
    val short: String = "",
    val standard: String = "",
    val stringForDisplay: String = "",
)

@Serializable
data class AppleAssetUrls(
    val enhancedHls: String = "",
    val lightweight: String = "",
    val lightweightPlus: String = "",
    val plus: String = "",
    val superLightweight: String = "",
)

@Serializable
data class ApplePlayParams(
    val id: String = "",
    val kind: String = "",
    val catalogId: String = "",
    val isLibrary: Boolean? = null,
)

@Serializable
data class AppleAttributes(
    val name: String = "",
    val artistName: String = "",
    val albumArtistName: String = "",
    val albumName: String = "",
    val albumId: String? = null,
    val composerName: String = "",
    val recordLabel: String = "",
    val copyright: String = "",
    val attribution: String = "",
    val durationInMillis: Long = 0L,
    val artwork: AppleArtwork = AppleArtwork(),
    val url: String = "",
    val previews: List<ApplePreview> = emptyList(),
    val isrc: String = "",
    val trackCount: Int = 0,
    val curatorName: String = "",
    val description: AppleText = AppleText(),
    val editorialNotes: AppleText = AppleText(),
    val artistBio: String = "",
    val bornOrFormed: String = "",
    val origin: String = "",
    val releaseDate: String = "",
    val dateAdded: String = "",
    val lastModifiedDate: String = "",
    val genreNames: List<String> = emptyList(),
    val audioTraits: List<String> = emptyList(),
    val audioVariants: List<String> = emptyList(),
    val hasLyrics: Boolean = false,
    val hasTimeSyncedLyrics: Boolean = false,
    val contentRating: String? = null,
    val trackNumber: Int? = null,
    val discNumber: Int? = null,
    val isSingle: Boolean? = null,
    val playlistType: String? = null,
    val playParams: ApplePlayParams = ApplePlayParams(),
    val extendedAssetUrls: AppleAssetUrls = AppleAssetUrls(),
)

@Serializable
data class ApplePageMeta(
    val total: Int = 0,
)

@Serializable
data class AppleTrackRelationship(
    val data: List<AppleResource> = emptyList(),
    val href: String = "",
    val next: String = "",
    val meta: ApplePageMeta = ApplePageMeta(),
)

@Serializable
data class AppleRelationships(
    val tracks: AppleTrackRelationship = AppleTrackRelationship(),
    val albums: AppleTrackRelationship = AppleTrackRelationship(),
    val artists: AppleTrackRelationship = AppleTrackRelationship(),
    val catalog: AppleTrackRelationship = AppleTrackRelationship(),
)

@Serializable
data class AppleResource(
    val id: String = "",
    val type: String = "",
    val attributes: AppleAttributes = AppleAttributes(),
    val relationships: AppleRelationships = AppleRelationships(),
)

@Serializable
data class AppleResourceResponse(
    val data: List<AppleResource> = emptyList(),
)

@Serializable
data class AppleResourceListResponse(
    val data: List<AppleResource> = emptyList(),
    val next: String = "",
    val meta: ApplePageMeta = ApplePageMeta(),
)

@Serializable
data class AppleDisplay(
    val kind: String = "",
)

@Serializable
data class AppleRecommendationAttributes(
    val title: AppleText = AppleText(),
    val titleWithoutName: AppleText = AppleText(),
    val display: AppleDisplay = AppleDisplay(),
    val hasSeeAll: Boolean = false,
)

@Serializable
data class AppleRecommendationRelationships(
    val contents: AppleTrackRelationship = AppleTrackRelationship(),
)

@Serializable
data class AppleRecommendation(
    val id: String = "",
    val type: String = "",
    val attributes: AppleRecommendationAttributes = AppleRecommendationAttributes(),
    val relationships: AppleRecommendationRelationships = AppleRecommendationRelationships(),
)

@Serializable
data class AppleRecommendationResponse(
    val data: List<AppleRecommendation> = emptyList(),
)

@Serializable
data class AppleResourceList(
    val data: List<AppleResource> = emptyList(),
    val next: String = "",
)

@Serializable
data class AppleSearchResults(
    val songs: AppleResourceList = AppleResourceList(),
    val albums: AppleResourceList = AppleResourceList(),
    val playlists: AppleResourceList = AppleResourceList(),
    val artists: AppleResourceList = AppleResourceList(),
)

@Serializable
data class AppleSearchResponse(
    val results: AppleSearchResults = AppleSearchResults(),
)

@Serializable
data class AppleChartGroup(
    val chart: String = "",
    val name: String = "",
    val order: Int = 0,
    val data: List<AppleResource> = emptyList(),
)

@Serializable
data class AppleChartResults(
    val songs: List<AppleChartGroup> = emptyList(),
    val albums: List<AppleChartGroup> = emptyList(),
    val playlists: List<AppleChartGroup> = emptyList(),
)

@Serializable
data class AppleChartsResponse(
    val results: AppleChartResults = AppleChartResults(),
)

@Serializable
data class ApplePlayAssetsResponse(
    val results: ApplePlayAssets = ApplePlayAssets(),
)

@Serializable
data class ApplePlayAssets(
    val assets: List<ApplePlayAsset> = emptyList(),
)

@Serializable
data class ApplePlayAsset(
    val url: String = "",
)

@Serializable
data class AppleWebPlaybackResponse(
    val songList: List<AppleWebPlaybackSong> = emptyList(),
)

@Serializable
data class AppleWebPlaybackSong(
    val songId: kotlinx.serialization.json.JsonElement? = null,
    val assets: List<AppleWebPlaybackAsset> = emptyList(),
)

@Serializable
data class AppleWebPlaybackAsset(
    val flavor: String = "",
    @kotlinx.serialization.SerialName("URL")
    val url: String = "",
    val metadata: AppleWebPlaybackAssetMetadata = AppleWebPlaybackAssetMetadata(),
)

@Serializable
data class AppleWebPlaybackAssetMetadata(
    val fileExtension: String = "",
    val bitRate: Int = 0,
    val sampleRate: Int = 0,
)

@Serializable
data class AppleStorefrontData(
    val id: String = "",
)

@Serializable
data class AppleStorefrontResponse(
    val data: List<AppleStorefrontData> = emptyList(),
)

@Serializable
data class AppleAccountAttributes(
    val storefront: String = "",
)

@Serializable
data class AppleSubscription(
    val active: Boolean? = null,
    val storefront: String = "",
)

@Serializable
data class AppleAccountMeta(
    val subscription: AppleSubscription = AppleSubscription(),
)

@Serializable
data class AppleAccountData(
    val attributes: AppleAccountAttributes = AppleAccountAttributes(),
    val meta: AppleAccountMeta = AppleAccountMeta(),
)

@Serializable
data class AppleAccountResponse(
    val data: List<AppleAccountData> = emptyList(),
    val meta: AppleAccountMeta = AppleAccountMeta(),
)
